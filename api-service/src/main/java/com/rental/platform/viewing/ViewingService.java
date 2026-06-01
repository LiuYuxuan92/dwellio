package com.rental.platform.viewing;

import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.listing.ListingStatus;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.viewing.entity.Viewing;
import com.rental.platform.viewing.mapper.ViewingMapper;

/**
 * 承租人带看服务（ViewingService 的承租人视角，需求 3.1–3.8）。
 *
 * <p>承载承租人预约、取消与查询带看：</p>
 * <ul>
 *   <li><b>预约</b>（需求 3.1/3.2/3.7）：期望时间须落在 {@code (now, now+30天]} 且房源处于"在租"，
 *       创建状态为"待确认"的带看；否则拒绝且不创建记录。创建后通知经纪人（{@link ViewingNotifier}）。</li>
 *   <li><b>取消</b>（需求 3.3/3.4）：仅"待确认"/"已确认"可取消为"已取消"（经状态机守卫），其他状态拒绝
 *       且状态不变；取消后通知经纪人。</li>
 *   <li><b>查询</b>（需求 3.6/3.8）：承租人带看分页列表（含状态）。</li>
 * </ul>
 *
 * <p>状态变更统一经 {@link ViewingStateMachine} 守卫，预约时间窗校验经纯函数 {@link ViewingRules}。</p>
 */
@Service
public class ViewingService {

    /** 带看结果：未定。 */
    public static final String DEAL_UNDECIDED = "UNDECIDED";

    private final ViewingMapper viewingMapper;
    private final ListingMapper listingMapper;
    private final ViewingNotifier viewingNotifier;

    public ViewingService(ViewingMapper viewingMapper,
                          ListingMapper listingMapper,
                          ViewingNotifier viewingNotifier) {
        this.viewingMapper = Objects.requireNonNull(viewingMapper, "viewingMapper 不能为空");
        this.listingMapper = Objects.requireNonNull(listingMapper, "listingMapper 不能为空");
        this.viewingNotifier = Objects.requireNonNull(viewingNotifier, "viewingNotifier 不能为空");
    }

    // ------------------------------------------------------------------
    // 预约（需求 3.1/3.2/3.7）
    // ------------------------------------------------------------------

    /**
     * 承租人预约带看：期望时间合法且房源在租 → 创建"待确认"带看并通知经纪人（需求 3.1/3.2/3.7）。
     *
     * @param tenantId   承租人 ID
     * @param listingId  房源 ID
     * @param expectTime 期望看房时间
     * @return 已创建的带看（状态"待确认"）
     */
    @Transactional
    public Viewing reserve(Long tenantId, Long listingId, LocalDateTime expectTime) {
        // 需求 3.2/3.7：时间须 > now 且 ≤ now+30 天，否则拒绝、不建记录
        if (!ViewingRules.isReservationTimeValid(expectTime, LocalDateTime.now())) {
            throw new ValidationException("期望看房时间无效：须晚于当前且不超过 30 个自然日");
        }
        Listing listing = listingMapper.selectById(listingId);
        // 需求 3.1：仅可对"在租"房源预约
        if (listing == null || !ListingStatus.isOnRent(listing.getStatus())) {
            throw new ValidationException("房源不可预约：房源不存在或不在租");
        }

        Viewing viewing = new Viewing();
        viewing.setTenantId(tenantId);
        viewing.setListingId(listingId);
        viewing.setAgentId(listing.getAgentId());
        viewing.setExpectTime(expectTime);
        viewing.setStatus(ViewingStatus.PENDING_CONFIRM);
        viewing.setDealResult(DEAL_UNDECIDED);
        LocalDateTime now = LocalDateTime.now();
        viewing.setCreatedAt(now);
        viewing.setUpdatedAt(now);
        viewingMapper.insert(viewing);

        // 需求 3.4：5s 内通知经纪人（同步触发，落地由通知服务保证时延）
        viewingNotifier.notifyAgentReservation(viewing.getAgentId(), viewing.getId());
        return viewing;
    }

    // ------------------------------------------------------------------
    // 取消（需求 3.3/3.4/3.8）
    // ------------------------------------------------------------------

    /**
     * 承租人取消带看：仅"待确认"/"已确认"可取消（经状态机守卫），否则拒绝且状态不变（需求 3.3/3.8）。
     *
     * @param tenantId  承租人 ID（归属校验）
     * @param viewingId 带看 ID
     * @return 取消后的带看（状态"已取消"）
     */
    @Transactional
    public Viewing cancel(Long tenantId, Long viewingId) {
        Viewing viewing = requireOwnViewing(tenantId, viewingId);
        // 需求 3.3/3.8：经状态机守卫，仅合法转移被接受，非法转移拒绝且状态不变
        ViewingStateMachine.requireTransit(viewing.getStatus(), ViewingStatus.CANCELLED);
        viewing.setStatus(ViewingStatus.CANCELLED);
        viewing.setUpdatedAt(LocalDateTime.now());
        viewingMapper.updateById(viewing);
        viewingNotifier.notifyAgentCancellation(viewing.getAgentId(), viewing.getId());
        return viewing;
    }

    // ------------------------------------------------------------------
    // 查询（需求 3.6）
    // ------------------------------------------------------------------

    /**
     * 承租人带看分页列表，按期望时间倒序（需求 3.6，含状态）。
     *
     * @param tenantId 承租人 ID
     * @param rawPage  外部输入页号（裁剪）
     * @param rawSize  外部输入每页条数（裁剪至 1–100）
     * @return 承租人带看分页结果
     */
    public PageResult<Viewing> listByTenant(Long tenantId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<Viewing> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Viewing> result = viewingMapper.selectPage(page,
                new LambdaQueryWrapper<Viewing>()
                        .eq(Viewing::getTenantId, tenantId)
                        .orderByDesc(Viewing::getExpectTime)
                        .orderByDesc(Viewing::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 取承租人本人的带看，不存在/非本人抛 404。 */
    private Viewing requireOwnViewing(Long tenantId, Long viewingId) {
        if (viewingId == null) {
            throw new ResourceNotFoundException("带看记录不存在");
        }
        Viewing viewing = viewingMapper.selectById(viewingId);
        if (viewing == null || !Objects.equals(viewing.getTenantId(), tenantId)) {
            throw new ResourceNotFoundException("带看记录不存在");
        }
        return viewing;
    }
}
