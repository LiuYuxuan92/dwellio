package com.rental.platform.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 19 的属性测试：非"在租"房源审核操作被拒（任务 6.9）。
 *
 * <p>Feature: house-rental-platform, Property 19: 非"在租"房源审核操作被拒——对任意非"在租"状态的房源，
 * 运营执行<b>强制下架</b>一律被拒绝且房源状态保持不变；对称地，对任意非"待审核"状态的房源执行
 * <b>审核通过</b>一律被拒绝且状态保持不变。仅当房源处于该操作要求的前置状态时，状态机方允许流转。</p>
 *
 * <p><b>Validates: Requirements 10.6</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link ListingReviewService} 为 SUT，在 {@link ListingMapper} 边界打桩：{@code selectById}
 * 返回随机状态的房源，{@code updateById} 回写状态以便断言。对"强制下架"，遍历所有非"在租"状态断言
 * 抛 {@link IllegalTransitionException} 且状态不变、无写库；对"审核通过"，遍历所有非"待审核"状态做
 * 对称断言。强制下架的合法前置态为"在租"，审核通过为"待审核"，二者由集中式状态守卫统一裁决。</p>
 */
// Feature: house-rental-platform, Property 19: 非"在租"房源审核操作被拒
class ListingReviewStateGuardPropertyTest {

    /** 强制下架：任意非"在租"状态一律被拒且状态不变、无写库（需求 10.6）。 */
    @Property(tries = 200)
    void forceOffline_nonOnRent_alwaysRejected_andUnchanged(
            @ForAll("nonOnRentStatuses") String status) {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingReviewService service = new ListingReviewService(mapper, mock(AgentNotifier.class));
        Listing stored = listing(1L, status);
        when(mapper.selectById(1L)).thenReturn(stored);

        assertThatThrownBy(() -> service.forceOffline(1L, "原因"))
                .as("非在租房源强制下架须被拒绝")
                .isInstanceOf(IllegalTransitionException.class);

        assertThat(stored.getStatus()).as("被拒后状态不变").isEqualTo(status);
        verify(mapper, never()).updateById(any(Listing.class));
    }

    /** 审核通过：任意非"待审核"状态一律被拒且状态不变、无写库（需求 10.6 对称约束）。 */
    @Property(tries = 200)
    void approve_nonPending_alwaysRejected_andUnchanged(
            @ForAll("nonPendingStatuses") String status) {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingReviewService service = new ListingReviewService(mapper, mock(AgentNotifier.class));
        Listing stored = listing(1L, status);
        when(mapper.selectById(1L)).thenReturn(stored);

        assertThatThrownBy(() -> service.approve(1L))
                .as("非待审核房源审核通过须被拒绝")
                .isInstanceOf(IllegalTransitionException.class);

        assertThat(stored.getStatus()).as("被拒后状态不变").isEqualTo(status);
        verify(mapper, never()).updateById(any(Listing.class));
    }

    /** 正向对照：在租房源可被强制下架（合法前置态），证明守卫并非一律拒绝。 */
    @Property(tries = 1)
    void forceOffline_onRent_succeeds() {
        ListingMapper mapper = mock(ListingMapper.class);
        AgentNotifier notifier = mock(AgentNotifier.class);
        ListingReviewService service = new ListingReviewService(mapper, notifier);
        Listing stored = listing(1L, ListingStatus.ON_RENT);
        when(mapper.selectById(1L)).thenReturn(stored);
        doAnswer(inv -> {
            Listing arg = inv.getArgument(0);
            stored.setStatus(arg.getStatus());
            return 1;
        }).when(mapper).updateById(any(Listing.class));

        Listing result = service.forceOffline(1L, "违规");
        assertThat(result.getStatus()).isEqualTo(ListingStatus.OFFLINE);
        verify(notifier).notifyListingDecision(anyLong(), anyLong(), anyString(), anyString());
    }

    // -----------------------------------------------------------------
    // 生成器与辅助
    // -----------------------------------------------------------------

    @Provide
    Arbitrary<String> nonOnRentStatuses() {
        return Arbitraries.of(
                ListingStatus.PENDING_AUDIT,
                ListingStatus.REJECTED,
                ListingStatus.OFFLINE);
    }

    @Provide
    Arbitrary<String> nonPendingStatuses() {
        return Arbitraries.of(
                ListingStatus.ON_RENT,
                ListingStatus.REJECTED,
                ListingStatus.OFFLINE);
    }

    private static Listing listing(long id, String status) {
        Listing l = new Listing();
        l.setId(id);
        l.setAgentId(7L);
        l.setStatus(status);
        l.setPrice(new BigDecimal("5000.00"));
        return l;
    }
}
