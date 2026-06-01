package com.rental.platform.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import com.rental.platform.common.util.Money;
import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.RentalOrderMapper;

/**
 * 订单服务（OrderService，需求 8/11/21）。
 *
 * <p>承载租赁订单的建单、状态机推进、流转审计、签约超时处置、后台/经纪人查询，以及完成时触发下游
 * 计佣与记收入：</p>
 * <ul>
 *   <li><b>建单</b>（需求 8.1/8.2/21.1）：带看成交 → 创建"待带看"订单（金额须落在 0.01–99,999,999.99），
 *       记录成交金额与时间；金额无效拒绝不建单。</li>
 *   <li><b>状态机推进</b>（需求 21.2/21.3/21.4）：经集中式 {@link OrderStateMachine} 守卫，仅允许直接后继
 *       （含取消/签约超时分支），非法转移拒绝且状态不变；推进成功写 append-only 流转日志（需求 21.7）。</li>
 *   <li><b>完成触发下游</b>（需求 21.5/21.6）：进入"已完成"触发 {@link OrderCompletionHandler}（计佣 + 记收入），
 *       下游失败不回退订单状态。</li>
 *   <li><b>签约超时</b>（需求 11.6）：进入签约阶段 72h 未签约 → "签约超时"。</li>
 *   <li><b>查询</b>（需求 8.3/11.1/11.2/11.3）：经纪人订单列表、后台分页（按后台标签/时间区间/经纪人筛选）、详情。</li>
 * </ul>
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    /** 签约超时阈值：进入签约阶段 72 小时（需求 11.6）。 */
    public static final java.time.Duration CONTRACT_TIMEOUT = java.time.Duration.ofHours(72);

    /** 后台时间区间筛选上限：365 天（需求 11.1）。 */
    public static final long ADMIN_RANGE_MAX_DAYS = 365L;

    private final RentalOrderMapper rentalOrderMapper;
    private final OrderTransitionLogMapper transitionLogMapper;
    private final OrderCompletionHandler completionHandler;

    public OrderService(RentalOrderMapper rentalOrderMapper,
                        OrderTransitionLogMapper transitionLogMapper,
                        OrderCompletionHandler completionHandler) {
        this.rentalOrderMapper = Objects.requireNonNull(rentalOrderMapper, "rentalOrderMapper 不能为空");
        this.transitionLogMapper = Objects.requireNonNull(transitionLogMapper, "transitionLogMapper 不能为空");
        this.completionHandler = Objects.requireNonNull(completionHandler, "completionHandler 不能为空");
    }

    // ------------------------------------------------------------------
    // 建单（需求 8.1/8.2/21.1）
    // ------------------------------------------------------------------

    /**
     * 由成交带看创建租赁订单：金额须落在 0.01–99,999,999.99，创建"待带看"订单并归属经纪人（需求 8.1/8.2）。
     *
     * @param viewingId 来源带看 ID
     * @param agentId   归属经纪人 ID
     * @param tenantId  承租人 ID
     * @param listingId 房源 ID
     * @param amount    成交金额（0.01–99,999,999.99）
     * @return 已创建的订单（状态"待带看"）
     */
    @Transactional
    public RentalOrder createFromViewing(Long viewingId, Long agentId, Long tenantId,
                                         Long listingId, BigDecimal amount) {
        // 需求 8.2：成交金额须落在中额域 [0.01, 99,999,999.99]，否则拒绝不建单
        if (!Money.isMediumAmount(amount)) {
            throw new ValidationException("成交金额无效：须落在 0.01–99,999,999.99 元之间");
        }
        RentalOrder order = new RentalOrder();
        order.setViewingId(viewingId);
        order.setAgentId(agentId);
        order.setTenantId(tenantId);
        order.setListingId(listingId);
        order.setAmount(Money.round(amount));
        order.setStatus(OrderStatus.PENDING_VIEWING);
        LocalDateTime now = LocalDateTime.now();
        order.setDealTime(now);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        rentalOrderMapper.insert(order);

        // append-only 建单流转日志（from=null → 待带看）
        appendTransitionLog(order.getId(), agentId, null, OrderStatus.PENDING_VIEWING);
        return order;
    }

    // ------------------------------------------------------------------
    // 状态机推进（需求 21.2/21.3/21.4/21.5/21.6/21.7）
    // ------------------------------------------------------------------

    /**
     * 推进订单到目标状态：经状态机守卫，仅允许直接后继（含取消/超时分支），否则拒绝且状态不变（需求 21.2/21.3）。
     *
     * <p>推进成功写 append-only 流转日志（需求 21.7）。进入"待签约"时记录签约阶段进入时刻（用于 72h 超时）。
     * 进入"已完成"时触发下游计佣与记收入；下游失败不回退订单状态（需求 21.5/21.6）。</p>
     *
     * @param orderId    订单 ID
     * @param target     目标状态
     * @param operatorId 操作人标识
     * @return 推进后的订单
     */
    @Transactional
    public RentalOrder transition(Long orderId, String target, Long operatorId) {
        RentalOrder order = requireOrder(orderId);
        String from = order.getStatus();
        // 需求 21.3/21.4：非法转移拒绝且状态不变（跳级/回退/自流转/终止态再流转/非法目标）
        OrderStateMachine.requireTransit(from, target);

        order.setStatus(target);
        LocalDateTime now = LocalDateTime.now();
        order.setUpdatedAt(now);
        // 进入签约阶段（待签约）记录进入时刻，作为 72h 超时计时起点（需求 11.6）
        if (OrderStatus.PENDING_SIGN.equals(target) && order.getContractEnterTime() == null) {
            order.setContractEnterTime(now);
        }
        rentalOrderMapper.updateById(order);
        appendTransitionLog(orderId, operatorId, from, target);

        // 需求 21.5/21.6：进入"已完成"触发下游；失败不回退订单状态
        if (OrderStatus.COMPLETED.equals(target)) {
            triggerDownstream(order);
        }
        return order;
    }

    /**
     * 触发下游计佣与记收入；下游失败仅记录（保留订单"已完成"），不回退状态（需求 21.6）。
     */
    private void triggerDownstream(RentalOrder order) {
        try {
            completionHandler.onOrderCompleted(order);
        } catch (RuntimeException e) {
            // 需求 21.6：下游失败不回退订单状态，保留触发记录供重试
            log.error("订单完成下游触发失败（订单保持已完成，待重试）：订单={}", order.getId(), e);
        }
    }

    // ------------------------------------------------------------------
    // 签约超时（需求 11.6）
    // ------------------------------------------------------------------

    /**
     * 将进入签约阶段超过 72h 仍未完成签约的订单置为"签约超时"（需求 11.6）。
     *
     * <p>仅作用于处于"待签约"/"已签约"且 {@code contractEnterTime} 距今超过 72h 的订单，经状态机守卫流转。</p>
     *
     * @param now 当前时刻（便于测试注入）
     * @return 本次处置的订单数量
     */
    @Transactional
    public int expireContractTimeouts(LocalDateTime now) {
        LocalDateTime threshold = now.minus(CONTRACT_TIMEOUT);
        List<RentalOrder> candidates = rentalOrderMapper.selectList(
                new LambdaQueryWrapper<RentalOrder>()
                        .in(RentalOrder::getStatus, OrderStatus.PENDING_SIGN, OrderStatus.SIGNED)
                        .isNotNull(RentalOrder::getContractEnterTime)
                        .le(RentalOrder::getContractEnterTime, threshold));
        int count = 0;
        for (RentalOrder order : candidates) {
            String from = order.getStatus();
            OrderStateMachine.requireTransit(from, OrderStatus.CONTRACT_TIMEOUT);
            order.setStatus(OrderStatus.CONTRACT_TIMEOUT);
            order.setUpdatedAt(now);
            rentalOrderMapper.updateById(order);
            appendTransitionLog(order.getId(), null, from, OrderStatus.CONTRACT_TIMEOUT);
            count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // 查询（需求 8.3/11.1/11.2/11.3）
    // ------------------------------------------------------------------

    /**
     * 经纪人订单分页列表（需求 8.3），按创建时间倒序。
     */
    public PageResult<RentalOrder> listByAgent(Long agentId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<RentalOrder> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<RentalOrder> result = rentalOrderMapper.selectPage(page,
                new LambdaQueryWrapper<RentalOrder>()
                        .eq(RentalOrder::getAgentId, agentId)
                        .orderByDesc(RentalOrder::getCreatedAt)
                        .orderByDesc(RentalOrder::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 后台订单分页（需求 11.1）：按后台标签（映射到内部状态集）、时间区间（≤365天）、经纪人筛选。
     *
     * @param label     后台筛选标签（{@code null} 不按状态筛选）
     * @param agentId   经纪人筛选（{@code null} 不筛选）
     * @param start     时间区间起（含，{@code null} 不限）
     * @param end       时间区间止（含，{@code null} 不限）
     * @param rawPage   页号
     * @param rawSize   每页条数（≤100）
     * @return 后台订单分页结果
     */
    public PageResult<RentalOrder> listForAdmin(String label, Long agentId,
                                                LocalDateTime start, LocalDateTime end,
                                                Integer rawPage, Integer rawSize) {
        if (start != null && end != null) {
            if (start.isAfter(end)) {
                throw new ValidationException("时间区间无效：起始时间晚于结束时间");
            }
            if (start.plusDays(ADMIN_RANGE_MAX_DAYS).isBefore(end)) {
                throw new ValidationException("时间区间过大：不得超过 365 天");
            }
        }
        List<String> states = OrderBackendLabel.toInternalStates(label);
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<RentalOrder> page = Page.of(pageRequest.page(), pageRequest.size());
        LambdaQueryWrapper<RentalOrder> wrapper = new LambdaQueryWrapper<>();
        if (!states.isEmpty()) {
            wrapper.in(RentalOrder::getStatus, states);
        }
        if (agentId != null) {
            wrapper.eq(RentalOrder::getAgentId, agentId);
        }
        if (start != null) {
            wrapper.ge(RentalOrder::getCreatedAt, start);
        }
        if (end != null) {
            wrapper.le(RentalOrder::getCreatedAt, end);
        }
        wrapper.orderByDesc(RentalOrder::getCreatedAt).orderByDesc(RentalOrder::getId);
        IPage<RentalOrder> result = rentalOrderMapper.selectPage(page, wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 订单详情（需求 11.2/11.3），不存在抛 404。
     */
    public RentalOrder getDetail(Long orderId) {
        return requireOrder(orderId);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 取订单，不存在抛 404。 */
    private RentalOrder requireOrder(Long orderId) {
        if (orderId == null) {
            throw new ResourceNotFoundException("订单不存在");
        }
        RentalOrder order = rentalOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ResourceNotFoundException("订单不存在");
        }
        return order;
    }

    /** 追加 append-only 订单流转日志（需求 21.7），时间戳精确到秒。 */
    private void appendTransitionLog(Long orderId, Long operatorId, String from, String to) {
        OrderTransitionLog logEntry = new OrderTransitionLog();
        logEntry.setOrderId(orderId);
        logEntry.setOrderType(OrderTransitionLog.TYPE_RENTAL);
        logEntry.setOperatorId(operatorId);
        logEntry.setFromState(from);
        logEntry.setToState(to);
        logEntry.setTs(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        transitionLogMapper.insert(logEntry);
    }
}
