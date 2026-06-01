package com.rental.platform.viewing;

import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.viewing.entity.Viewing;
import com.rental.platform.viewing.mapper.ViewingMapper;

/**
 * 经纪人带看服务（ViewingService 的经纪人视角，需求 7.1–7.7）。
 *
 * <p>承载经纪人对名下带看的确认、改约、反馈录入与列表查询，全部状态变更经集中式状态机
 * {@link ViewingStateMachine} 守卫（需求 7.2/7.5）：</p>
 * <ul>
 *   <li><b>确认</b>（需求 7.2）：仅"待确认"→"已确认"，并通知承租人；非法转移拒绝且状态不变。</li>
 *   <li><b>改约</b>（需求 7.3）：新期望时间须晚于当前，"待确认"→"待确认"（重置期望时间），并通知承租人。</li>
 *   <li><b>反馈</b>（需求 7.4/7.7）：仅"已确认"+反馈 1–1000 字符 → "已完成"并持久化反馈，可标记成交结果。</li>
 *   <li><b>列表</b>（需求 7.1）：经纪人名下带看分页列表，按期望时间近→远。</li>
 * </ul>
 */
@Service
public class AgentViewingService {

    /** 带看结果：成交。 */
    public static final String DEAL = "DEAL";

    /** 带看结果：未成交。 */
    public static final String NO_DEAL = "NO_DEAL";

    private final ViewingMapper viewingMapper;
    private final ViewingNotifier viewingNotifier;

    public AgentViewingService(ViewingMapper viewingMapper, ViewingNotifier viewingNotifier) {
        this.viewingMapper = Objects.requireNonNull(viewingMapper, "viewingMapper 不能为空");
        this.viewingNotifier = Objects.requireNonNull(viewingNotifier, "viewingNotifier 不能为空");
    }

    // ------------------------------------------------------------------
    // 确认（需求 7.2）
    // ------------------------------------------------------------------

    /**
     * 经纪人确认带看：仅"待确认"→"已确认"（状态机守卫），并通知承租人（需求 7.2）。
     *
     * @param agentId   经纪人 ID（归属校验）
     * @param viewingId 带看 ID
     * @return 确认后的带看（状态"已确认"）
     */
    @Transactional
    public Viewing confirm(Long agentId, Long viewingId) {
        Viewing viewing = requireOwnViewing(agentId, viewingId);
        ViewingStateMachine.requireTransit(viewing.getStatus(), ViewingStatus.CONFIRMED);
        viewing.setStatus(ViewingStatus.CONFIRMED);
        viewing.setUpdatedAt(LocalDateTime.now());
        viewingMapper.updateById(viewing);
        viewingNotifier.notifyTenantConfirmation(viewing.getTenantId(), viewing.getId());
        return viewing;
    }

    // ------------------------------------------------------------------
    // 改约（需求 7.3）
    // ------------------------------------------------------------------

    /**
     * 经纪人改约：新期望时间须晚于当前，"待确认"→"待确认"（重置期望时间），并通知承租人（需求 7.3）。
     *
     * @param agentId        经纪人 ID（归属校验）
     * @param viewingId      带看 ID
     * @param newExpectTime  新的期望看房时间（须晚于当前）
     * @return 改约后的带看（状态保持"待确认"，期望时间已更新）
     */
    @Transactional
    public Viewing reschedule(Long agentId, Long viewingId, LocalDateTime newExpectTime) {
        if (newExpectTime == null || !newExpectTime.isAfter(LocalDateTime.now())) {
            throw new ValidationException("改约时间无效：新的期望看房时间须晚于当前");
        }
        Viewing viewing = requireOwnViewing(agentId, viewingId);
        // 改约：待确认 → 待确认（自流转，状态机允许），其余状态拒绝
        ViewingStateMachine.requireTransit(viewing.getStatus(), ViewingStatus.PENDING_CONFIRM);
        viewing.setExpectTime(newExpectTime);
        viewing.setStatus(ViewingStatus.PENDING_CONFIRM);
        viewing.setUpdatedAt(LocalDateTime.now());
        viewingMapper.updateById(viewing);
        viewingNotifier.notifyTenantReschedule(viewing.getTenantId(), viewing.getId());
        return viewing;
    }

    // ------------------------------------------------------------------
    // 反馈（需求 7.4/7.7）
    // ------------------------------------------------------------------

    /**
     * 经纪人录入带看反馈：仅"已确认"+反馈 1–1000 字符 →"已完成"并持久化反馈，可标记成交（需求 7.4/7.7）。
     *
     * @param agentId   经纪人 ID（归属校验）
     * @param viewingId 带看 ID
     * @param feedback  反馈内容（1–1000 字符）
     * @param dealt     是否成交（{@code true} 标记 DEAL，{@code false} 标记 NO_DEAL）
     * @return 反馈录入后的带看（状态"已完成"）
     */
    @Transactional
    public Viewing feedback(Long agentId, Long viewingId, String feedback, boolean dealt) {
        // 需求 7.4/7.7：反馈长度 1–1000 校验（先于状态变更）
        if (!ViewingRules.isFeedbackValid(feedback)) {
            throw new ValidationException("带看反馈无效：长度须为 1–1000 字符");
        }
        Viewing viewing = requireOwnViewing(agentId, viewingId);
        // 仅"已确认"可转"已完成"，非法转移拒绝且状态不变
        ViewingStateMachine.requireTransit(viewing.getStatus(), ViewingStatus.COMPLETED);
        viewing.setStatus(ViewingStatus.COMPLETED);
        viewing.setFeedback(feedback);
        viewing.setDealResult(dealt ? DEAL : NO_DEAL);
        viewing.setUpdatedAt(LocalDateTime.now());
        viewingMapper.updateById(viewing);
        return viewing;
    }

    // ------------------------------------------------------------------
    // 列表（需求 7.1）
    // ------------------------------------------------------------------

    /**
     * 经纪人名下带看分页列表，按期望时间近→远（升序，需求 7.1）。
     *
     * @param agentId 经纪人 ID
     * @param rawPage 外部输入页号（裁剪）
     * @param rawSize 外部输入每页条数（裁剪至 1–100）
     * @return 经纪人带看分页结果
     */
    public PageResult<Viewing> listByAgent(Long agentId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<Viewing> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Viewing> result = viewingMapper.selectPage(page,
                new LambdaQueryWrapper<Viewing>()
                        .eq(Viewing::getAgentId, agentId)
                        .orderByAsc(Viewing::getExpectTime)
                        .orderByAsc(Viewing::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 取经纪人本人名下的带看，不存在抛 404，非本人抛 403。 */
    private Viewing requireOwnViewing(Long agentId, Long viewingId) {
        if (viewingId == null) {
            throw new ResourceNotFoundException("带看记录不存在");
        }
        Viewing viewing = viewingMapper.selectById(viewingId);
        if (viewing == null) {
            throw new ResourceNotFoundException("带看记录不存在");
        }
        if (!Objects.equals(viewing.getAgentId(), agentId)) {
            throw new ForbiddenException("无权操作非本人名下的带看");
        }
        return viewing;
    }
}
