package com.rental.platform.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 14 的属性测试：编辑重置审核与下架可见性（任务 6.6）。
 *
 * <p>Feature: house-rental-platform, Property 14: 编辑重置审核与下架可见性——对任意原状态的本人房源，
 * 经纪人成功编辑后房源状态<b>重置为"待审核"</b>（无论编辑前处于何种状态）；下架后房源状态为"已下架"
 * 且不再出现在承租人检索结果（检索仅返回"在租"）。</p>
 *
 * <p><b>Validates: Requirements 6.3, 6.4</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link AgentListingService} 为 SUT，在 {@link ListingMapper} 边界打桩：{@code selectById} 返回
 * 一份随机初始状态、归属经纪人 7 的房源；{@code updateById} 将变更回写到该实体以便断言最终状态。
 * 编辑后断言状态恒为 {@link ListingStatus#PENDING_AUDIT}；下架后断言状态恒为 {@link ListingStatus#OFFLINE}
 * 且 {@link ListingSearchPredicate#matches}（承租人检索语义）对其返回 {@code false}（移出检索）。</p>
 */
// Feature: house-rental-platform, Property 14: 编辑重置审核与下架可见性
class AgentListingEditOfflinePropertyTest {

    private static final Long OWNER = 7L;

    /** 编辑成功后，状态恒重置为"待审核"，无论编辑前是何状态（需求 6.3）。 */
    @Property(tries = 300)
    void editResetsToPendingAudit_regardlessOfPriorStatus(@ForAll("anyStatus") String priorStatus) {
        ListingMapper mapper = mock(ListingMapper.class);
        AgentListingService service = new AgentListingService(mapper);
        Listing stored = listing(100L, OWNER, priorStatus);
        when(mapper.selectById(100L)).thenReturn(stored);
        // updateById 回写状态到 stored，便于断言
        doAnswer(inv -> {
            Listing arg = inv.getArgument(0);
            stored.setStatus(arg.getStatus());
            return 1;
        }).when(mapper).updateById(any(Listing.class));

        ListingDraft validDraft = validDraft();
        Listing result = service.edit(100L, OWNER, validDraft);

        assertThat(result.getStatus())
                .as("编辑成功后状态须重置为待审核")
                .isEqualTo(ListingStatus.PENDING_AUDIT);
    }

    /** 下架成功后，状态恒为"已下架"，且承租人检索不再返回它（需求 6.4）。 */
    @Property(tries = 300)
    void offlineSetsOffline_andRemovedFromTenantSearch(@ForAll("anyStatus") String priorStatus) {
        ListingMapper mapper = mock(ListingMapper.class);
        AgentListingService service = new AgentListingService(mapper);
        Listing stored = listing(100L, OWNER, priorStatus);
        when(mapper.selectById(100L)).thenReturn(stored);
        doAnswer(inv -> {
            Listing arg = inv.getArgument(0);
            stored.setStatus(arg.getStatus());
            return 1;
        }).when(mapper).updateById(any(Listing.class));

        Listing result = service.offline(100L, OWNER);

        assertThat(result.getStatus())
                .as("下架后状态须为已下架")
                .isEqualTo(ListingStatus.OFFLINE);
        // 检索仅返回在租：下架房源对任意检索条件均不匹配（移出检索结果）
        assertThat(ListingSearchPredicate.matches(result, null))
                .as("下架房源不得出现在承租人检索结果中")
                .isFalse();
    }

    // -----------------------------------------------------------------
    // 生成器与辅助
    // -----------------------------------------------------------------

    @Provide
    Arbitrary<String> anyStatus() {
        return Arbitraries.of(
                ListingStatus.PENDING_AUDIT,
                ListingStatus.ON_RENT,
                ListingStatus.REJECTED,
                ListingStatus.OFFLINE);
    }

    private static Listing listing(Long id, Long agentId, String status) {
        Listing l = new Listing();
        l.setId(id);
        l.setAgentId(agentId);
        l.setStatus(status);
        l.setPrice(new BigDecimal("5000.00"));
        return l;
    }

    /** 一份恒合规的编辑草稿（归属经纪人 7）。 */
    private static ListingDraft validDraft() {
        List<String> images = new ArrayList<>();
        images.add("img1.jpg");
        return new ListingDraft(OWNER, "标题", "北京朝阳", "朝阳", "2室1厅", "整租",
                new BigDecimal("6000.00"), "描述", images);
    }
}
