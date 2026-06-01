package com.rental.platform.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.LongRange;

/**
 * Property 15 的属性测试：房源操作授权不变量（任务 6.7）。
 *
 * <p>Feature: house-rental-platform, Property 15: 房源操作授权不变量——对任意非归属经纪人对房源发起的
 * 编辑/下架操作，ListingService 一律拒绝（抛 {@link ForbiddenException}）且房源数据保持不变
 * （不发生任何 {@code updateById} 写操作）。</p>
 *
 * <p><b>Validates: Requirements 6.6</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link AgentListingService} 为 SUT，在 {@link ListingMapper} 边界打桩：{@code selectById} 返回
 * 一份归属 {@code ownerId} 的房源；以任意不等于 {@code ownerId} 的 {@code actorId} 发起编辑/下架，
 * 断言抛 {@link ForbiddenException} 且 {@code updateById} 从未被调用（数据不变）。</p>
 */
// Feature: house-rental-platform, Property 15: 房源操作授权不变量
class AgentListingAuthorizationPropertyTest {

    /** 非归属经纪人编辑被拒，且不发生任何写操作（需求 6.6）。 */
    @Property(tries = 300)
    void nonOwnerEdit_rejected_andNoWrite(
            @ForAll @LongRange(min = 1, max = 1_000_000) long ownerId,
            @ForAll @LongRange(min = 1, max = 1_000_000) long actorId) {
        if (ownerId == actorId) {
            return; // 仅检验非归属场景
        }
        ListingMapper mapper = mock(ListingMapper.class);
        AgentListingService service = new AgentListingService(mapper);
        Listing stored = listing(100L, ownerId);
        when(mapper.selectById(100L)).thenReturn(stored);

        assertThatThrownBy(() -> service.edit(100L, actorId, validDraft(actorId)))
                .as("非归属经纪人编辑须被拒绝")
                .isInstanceOf(ForbiddenException.class);

        // 房源数据不变：从未发生写操作
        verify(mapper, never()).updateById(any(Listing.class));
        assertThat(stored.getAgentId()).isEqualTo(ownerId);
    }

    /** 非归属经纪人下架被拒，且不发生任何写操作（需求 6.6）。 */
    @Property(tries = 300)
    void nonOwnerOffline_rejected_andNoWrite(
            @ForAll @LongRange(min = 1, max = 1_000_000) long ownerId,
            @ForAll @LongRange(min = 1, max = 1_000_000) long actorId) {
        if (ownerId == actorId) {
            return;
        }
        ListingMapper mapper = mock(ListingMapper.class);
        AgentListingService service = new AgentListingService(mapper);
        Listing stored = listing(100L, ownerId);
        String originalStatus = stored.getStatus();
        when(mapper.selectById(100L)).thenReturn(stored);

        assertThatThrownBy(() -> service.offline(100L, actorId))
                .as("非归属经纪人下架须被拒绝")
                .isInstanceOf(ForbiddenException.class);

        verify(mapper, never()).updateById(any(Listing.class));
        assertThat(stored.getStatus())
                .as("被拒后房源状态须保持不变")
                .isEqualTo(originalStatus);
    }

    // -----------------------------------------------------------------
    // 生成器与辅助
    // -----------------------------------------------------------------

    @Provide
    Arbitrary<Long> agentIds() {
        return Arbitraries.longs().between(1L, 1_000_000L);
    }

    private static Listing listing(Long id, Long agentId) {
        Listing l = new Listing();
        l.setId(id);
        l.setAgentId(agentId);
        l.setStatus(ListingStatus.ON_RENT);
        l.setPrice(new BigDecimal("5000.00"));
        return l;
    }

    private static ListingDraft validDraft(Long actorId) {
        List<String> images = new ArrayList<>();
        images.add("img1.jpg");
        return new ListingDraft(actorId, "标题", "北京朝阳", "朝阳", "2室1厅", "整租",
                new BigDecimal("6000.00"), "描述", images);
    }
}
