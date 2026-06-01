package com.rental.platform.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.rental.platform.customer.entity.Ticket;
import com.rental.platform.customer.mapper.TicketMapper;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.springframework.dao.DuplicateKeyException;

/**
 * Property 12 的属性测试：工单编号唯一（任务 17.5）。
 *
 * <p>Feature: house-rental-platform, Property 12: 工单编号唯一——对任意工单创建序列，所生成的工单编号互不相同，
 * 且每个新建工单的初始状态为"待处理"。</p>
 *
 * <p><b>Validates: Requirements 4.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link CustomerService} 为 SUT，用内存集合模拟 {@code ticket} 表与 {@code uk_ticket_no} 唯一约束：
 * insert 时若工单号已存在则抛 {@link DuplicateKeyException}（触发服务内重试换号）。连续创建 N（1–50）个工单，
 * 断言：全部工单号互不相同，且每个工单初始状态为"待处理"。</p>
 */
// Feature: house-rental-platform, Property 12: 工单编号唯一
class TicketNumberUniquenessPropertyTest {

    @Property(tries = 100)
    void ticketNumbers_areUnique_andInitialStatusPending(@ForAll @IntRange(min = 1, max = 50) int count) {
        TicketMapper mapper = mock(TicketMapper.class);
        Set<String> persistedNos = new HashSet<>();
        List<Ticket> table = new ArrayList<>();
        // 模拟唯一约束：重复工单号 insert 抛 DuplicateKeyException
        when(mapper.insert(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            if (!persistedNos.add(t.getTicketNo())) {
                throw new DuplicateKeyException("uk_ticket_no");
            }
            table.add(t);
            return 1;
        });

        CustomerService service = new CustomerService(mapper);
        List<String> issuedNos = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Ticket t = service.createTicket((long) (i + 1), "投诉内容" + i);
            issuedNos.add(t.getTicketNo());
            assertThat(t.getStatus())
                    .as("新建工单初始状态须为待处理")
                    .isEqualTo(CustomerService.STATUS_PENDING);
        }

        // 工单号互不相同
        assertThat(new HashSet<>(issuedNos))
                .as("工单编号须互不相同")
                .hasSize(issuedNos.size());
    }
}
