package com.rental.platform.listing;

import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;

/**
 * 房源审核服务（运营视角，ListingService 的运营审核部分，需求 10.1–10.6）。
 *
 * <p>承载运营对房源的审核处置与待审核列表查询，核心状态约束（需求 10.6）：</p>
 * <ul>
 *   <li><b>待审核列表</b>（需求 10.1）：仅"待审核"房源，按提交时间升序，每页 ≤50；</li>
 *   <li><b>审核通过</b>（需求 10.2）：仅"待审核"→"在租"，审核通过后承租人检索可见；</li>
 *   <li><b>驳回</b>（需求 10.3）：仅"待审核"→"已驳回"，原因 1–500 字符必填，通知经纪人；</li>
 *   <li><b>强制下架</b>（需求 10.5）：仅"在租"→"已下架"，原因 1–500 字符必填，通知经纪人；</li>
 *   <li><b>状态约束</b>（需求 10.6）：非"在租"房源执行审核通过/强制下架一律被拒
 *       （抛 {@link IllegalTransitionException}）且状态不变。</li>
 * </ul>
 *
 * <p>注：审核通过的前置态为"待审核"，而需求 10.6 要求"非在租房源执行<b>审核通过/强制下架</b>被拒"。
 * 二者在此统一为集中式状态守卫 {@link #requireStatus}：审核通过要求当前为"待审核"，强制下架要求当前为
 * "在租"，任一不满足即拒绝且不改动状态。</p>
 */
@Service
public class ListingReviewService {

    /** 驳回/强制下架原因最大长度（字符，需求 10.3/10.5）。 */
    public static final int REASON_MAX_LENGTH = 500;

    /** 处置动作标识：驳回。 */
    public static final String ACTION_REJECT = "REJECT";

    /** 处置动作标识：强制下架。 */
    public static final String ACTION_FORCE_OFFLINE = "FORCE_OFFLINE";

    private final ListingMapper listingMapper;
    private final AgentNotifier agentNotifier;

    public ListingReviewService(ListingMapper listingMapper, AgentNotifier agentNotifier) {
        this.listingMapper = Objects.requireNonNull(listingMapper, "listingMapper 不能为空");
        this.agentNotifier = Objects.requireNonNull(agentNotifier, "agentNotifier 不能为空");
    }

    // ------------------------------------------------------------------
    // 待审核列表（需求 10.1）
    // ------------------------------------------------------------------

    /**
     * 分页查询待审核房源，按提交时间升序，每页 ≤50（需求 10.1）。
     *
     * @param rawPage 外部输入页号（裁剪）
     * @param rawSize 外部输入每页条数（裁剪至 1–50）
     * @return 待审核房源分页结果
     */
    public PageResult<Listing> listPending(Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.PENDING_AUDIT_MAX);
        Page<Listing> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Listing> result = listingMapper.selectPage(page,
                new LambdaQueryWrapper<Listing>()
                        .eq(Listing::getStatus, ListingStatus.PENDING_AUDIT)
                        .orderByAsc(Listing::getSubmittedAt)
                        .orderByAsc(Listing::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 审核通过（需求 10.2/10.6）
    // ------------------------------------------------------------------

    /**
     * 审核通过：仅"待审核"→"在租"（需求 10.2）。
     *
     * <p>当前状态非"待审核"时拒绝（{@link IllegalTransitionException}）且状态不变（需求 10.6 的子约束：
     * 仅待审核房源可被审核通过）。</p>
     *
     * @param listingId 房源 ID
     * @return 审核通过后的房源（状态"在租"）
     */
    @Transactional
    public Listing approve(Long listingId) {
        Listing listing = requireListing(listingId);
        requireStatus(listing, ListingStatus.PENDING_AUDIT, "审核通过");
        listing.setStatus(ListingStatus.ON_RENT);
        listing.setRejectReason(null);
        listing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(listing);
        return listing;
    }

    // ------------------------------------------------------------------
    // 驳回（需求 10.3）
    // ------------------------------------------------------------------

    /**
     * 驳回：仅"待审核"→"已驳回"，原因 1–500 字符必填，并通知经纪人（需求 10.3）。
     *
     * @param listingId 房源 ID
     * @param reason    驳回原因（1–500 字符）
     * @return 驳回后的房源（状态"已驳回"）
     */
    @Transactional
    public Listing reject(Long listingId, String reason) {
        validateReason(reason);
        Listing listing = requireListing(listingId);
        requireStatus(listing, ListingStatus.PENDING_AUDIT, "驳回");
        listing.setStatus(ListingStatus.REJECTED);
        listing.setRejectReason(reason);
        listing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(listing);
        agentNotifier.notifyListingDecision(listing.getAgentId(), listing.getId(), ACTION_REJECT, reason);
        return listing;
    }

    // ------------------------------------------------------------------
    // 强制下架（需求 10.5/10.6）
    // ------------------------------------------------------------------

    /**
     * 强制下架：仅"在租"→"已下架"，原因 1–500 字符必填，并通知经纪人（需求 10.5）。
     *
     * <p>当前状态非"在租"时拒绝（{@link IllegalTransitionException}）且状态不变（需求 10.6）。</p>
     *
     * @param listingId 房源 ID
     * @param reason    强制下架原因（1–500 字符）
     * @return 强制下架后的房源（状态"已下架"）
     */
    @Transactional
    public Listing forceOffline(Long listingId, String reason) {
        validateReason(reason);
        Listing listing = requireListing(listingId);
        requireStatus(listing, ListingStatus.ON_RENT, "强制下架");
        listing.setStatus(ListingStatus.OFFLINE);
        listing.setRejectReason(reason);
        listing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(listing);
        agentNotifier.notifyListingDecision(listing.getAgentId(), listing.getId(), ACTION_FORCE_OFFLINE, reason);
        return listing;
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 取房源，不存在抛 404。 */
    private Listing requireListing(Long listingId) {
        if (listingId == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        return listing;
    }

    /**
     * 状态守卫：要求房源当前状态等于期望状态，否则拒绝且不改动状态（需求 10.6）。
     *
     * @param listing  房源
     * @param expected 期望的当前状态
     * @param action   处置动作名称（用于错误信息）
     */
    private void requireStatus(Listing listing, String expected, String action) {
        if (!expected.equals(listing.getStatus())) {
            throw new IllegalTransitionException(
                    "房源当前状态[" + listing.getStatus() + "]不允许执行「" + action + "」操作");
        }
    }

    /** 校验原因 1–500 字符必填（需求 10.3/10.5）。 */
    private static void validateReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new ValidationException("原因不能为空");
        }
        if (reason.length() > REASON_MAX_LENGTH) {
            throw new ValidationException("原因长度不得超过 " + REASON_MAX_LENGTH + " 字符");
        }
    }
}
