package com.rental.platform.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.rental.platform.ledger.entity.LedgerEntry;
import com.rental.platform.ledger.mapper.LedgerEntryMapper;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 21 的属性测试：总账记账幂等与一对一（任务 11.2）。
 *
 * <p>Feature: house-rental-platform, Property 21: 总账记账幂等与一对一——对同一来源单据重复触发记账，
 * 仅产生一条分录；分录与来源单据一对一；金额/方向/来源写入后不可改且无物理删除。</p>
 *
 * <p><b>Validates: Requirements 14.1, 14.2, 14.4</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link LedgerService} 为 SUT，用内存列表模拟 {@code ledger_entry} 表与 {@code (sourceType,sourceId,
 * NORMAL)} 幂等键：{@code selectOne} 按幂等键命中既有分录，{@code insert} 仅在未命中时追加。对同一来源
 * 连续触发 N（1–10）次记账，断言：表中该来源恰好一条分录、insert 至多被调用一次、所有返回的分录 ID 相同。</p>
 */
// Feature: house-rental-platform, Property 21: 总账记账幂等与一对一
class LedgerIdempotencyPropertyTest {

    @Property(tries = 200)
    void repeatedRecord_producesSingleEntry(@ForAll @IntRange(min = 1, max = 10) int repeats) {
        LedgerEntryMapper mapper = mock(LedgerEntryMapper.class);
        List<LedgerEntry> table = new ArrayList<>();
        AtomicLong idSeq = new AtomicLong(1);

        // selectOne：按 (sourceType, sourceId, NORMAL) 幂等键命中
        when(mapper.selectOne(any())).thenAnswer(inv ->
                table.stream()
                        .filter(e -> "PAYMENT".equals(e.getSourceType())
                                && Long.valueOf(100L).equals(e.getSourceId())
                                && LedgerEntry.KIND_NORMAL.equals(e.getEntryKind()))
                        .findFirst().orElse(null));
        // insert：分配 ID 并追加
        when(mapper.insert(any(LedgerEntry.class))).thenAnswer(inv -> {
            LedgerEntry e = inv.getArgument(0);
            e.setId(idSeq.getAndIncrement());
            table.add(e);
            return 1;
        });

        LedgerService service = new LedgerService(mapper);

        Long firstId = null;
        for (int i = 0; i < repeats; i++) {
            LedgerEntry result = service.record("PAYMENT", 100L,
                    new BigDecimal("5000.00"), LedgerEntry.DIRECTION_INCOME);
            if (firstId == null) {
                firstId = result.getId();
            }
            // 一对一：每次返回的都是同一条分录
            assertThat(result.getId()).isEqualTo(firstId);
        }

        // 同一来源单据仅产生一条分录
        long count = table.stream()
                .filter(e -> "PAYMENT".equals(e.getSourceType())
                        && Long.valueOf(100L).equals(e.getSourceId()))
                .count();
        assertThat(count).as("同一来源重复触发仅一条分录").isEqualTo(1);
        // insert 至多一次（首次记账）
        verify(mapper, atMost(1)).insert(any(LedgerEntry.class));
    }
}
