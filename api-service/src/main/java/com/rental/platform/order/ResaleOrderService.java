package com.rental.platform.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.util.Money;
import com.rental.platform.commission.CommissionService;
import com.rental.platform.order.entity.OrderTransitionLog;
import com.rental.platform.order.entity.ResaleOrder;
import com.rental.platform.order.mapper.OrderTransitionLogMapper;
import com.rental.platform.order.mapper.ResaleOrderMapper;
import com.rental.platform.revenue.RevenueService;

/**
 * 二手交易订单服务（ResaleOrder，需求 24，可选业务，开关控制）。
 *
 * <p>仅当开关 {@code platform.resale.enabled} 开启时可创建二手交易订单（需求 24.1）。状态流转复用订单
 * 状态机守卫 {@link OrderStateMachine}（需求 24.4：非法后继拒绝且状态不变）。完成时按佣金比例计算经纪人
 * 佣金（CommissionService）与平台留存佣金（RevenueService 记二手交易佣金收入，需求 24.3/23.4）。</p>
 */
@Service
public class ResaleOrderService {

    private final boolean resaleEnabled;
    private final ResaleOrderMapper resaleOrderMapper;
    private final OrderTransitionLogMapper transitionLogMapper;
    private final CommissionService commissionService;
    private final RevenueService revenueService;

    public ResaleOrderService(
            @Value("${platform.resale.enabled:true}") boolean resaleEnabled,
            ResaleOrderMapper resaleOrderMapper,
            OrderTransitionLogMapper transitionLogMapper,
            CommissionService commissionService,
            RevenueService revenueService) {
        this.resaleEnabled = resaleEnabled;
        this.resaleOrderMapper = Objects.requireNonNull(resaleOrderMapper, "resaleOrderMapper 不能为空");
        this.transitionLogMapper = Objects.requireNonNull(transitionLogMapper, "transitionLogMapper 不能为空");
        this.commissionService = Objects.requireNonNull(commissionService, "commissionService 不能为空");
        this.revenueService = Objects.requireNonNull(revenueService, "revenueService 不能为空");
    }

    // ------------------------------------------------------------------
    // 创建（需求 24.1/24.2）
    // ------------------------------------------------------------------

    /**
     * 创建二手交易订单（需求 24.1/24.2）：开关开启时记录买卖双方/标的房源/成交金额；缺必填或金额越界拒绝不建单。
     *
     * @param buyerId   买方标识
     * @param sellerId  卖方标识
     * @param listingId 标的房源 ID
     * @param agentId   撮合经纪人 ID
     * @param amount    成交金额（0.01-999,999,999.99）
     * @return 已创建的二手交易订单（状态"待带看"）
     */
    @Transactional
    public ResaleOrder create(Long buyerId, Long sellerId, Long listingId, Long agentId, BigDecimal amount) {
        // 需求 24.1：开关关闭时不可创建
        if (!resaleEnabled) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "二手交易功能未开启");
        }
        if (buyerId == null || sellerId == null || listingId == null) {
            throw new ValidationException("买卖双方与标的房源标识不能为空");
        }
        // 需求 24.2：成交金额须落在大额域 [0.01, 999,999,999.99]
        if (!Money.isLargeAmount(amount)) {
            throw new ValidationException("二手交易成交金额无效：须落在 0.01–999,999,999.99 元之间");
        }

        ResaleOrder order = new ResaleOrder();
        order.setBuyerId(buyerId);
        order.setSellerId(sellerId);
        order.setListingId(listingId);
        order.setAgentId(agentId);
        order.setAmount(Money.round(amount));
        order.setStatus(OrderStatus.PENDING_VIEWING);
        LocalDateTime now = LocalDateTime.now();
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        resaleOrderMapper.insert(order);
        appendTransitionLog(order.getId(), agentId, null, OrderStatus.PENDING_VIEWING);
        return order;
    }

    // ------------------------------------------------------------------
    // 状态流转（需求 24.4）
    // ------------------------------------------------------------------

    /**
     * 推进二手交易订单状态：复用订单状态机守卫，非法后继拒绝且状态不变（需求 24.4）。
     *
     * <p>进入"已完成"时按佣金比例计算经纪人佣金与平台留存佣金收入（需求 24.3）。</p>
     *
     * @param orderId       订单 ID
     * @param target        目标状态
     * @param operatorId    操作人标识
     * @param agentRate     经纪人佣金比例（0–1）
     * @param platformRate  平台留存佣金比例（0–1）
     * @return 推进后的订单
     */
    @Transactional
    public ResaleOrder transition(Long orderId, String target, Long operatorId,
                                  BigDecimal agentRate, BigDecimal platformRate) {
        ResaleOrder order = requireOrder(orderId);
        String from = order.getStatus();
        OrderStateMachine.requireTransit(from, target);
        order.setStatus(target);
        order.setUpdatedAt(LocalDateTime.now());
        resaleOrderMapper.updateById(order);
        appendTransitionLog(orderId, operatorId, from, target);

        if (OrderStatus.COMPLETED.equals(target)) {
            // 需求 24.3：经纪人佣金 + 平台留存佣金收入
            if (order.getAgentId() != null) {
                commissionService.calculateOnOrderCompleted(
                        // 以负数区分二手交易订单源（避免与租赁订单 order_id 冲突）
                        -orderId, order.getAgentId(), order.getAmount(), agentRate);
            }
            BigDecimal platformRetained = Money.calcByRate(order.getAmount(), platformRate);
            revenueService.recordResaleCommission(orderId, platformRetained);
        }
        return order;
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private ResaleOrder requireOrder(Long orderId) {
        if (orderId == null) {
            throw new ResourceNotFoundException("二手交易订单不存在");
        }
        ResaleOrder order = resaleOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ResourceNotFoundException("二手交易订单不存在");
        }
        return order;
    }

    private void appendTransitionLog(Long orderId, Long operatorId, String from, String to) {
        OrderTransitionLog logEntry = new OrderTransitionLog();
        logEntry.setOrderId(orderId);
        logEntry.setOrderType(OrderTransitionLog.TYPE_RESALE);
        logEntry.setOperatorId(operatorId);
        logEntry.setFromState(from);
        logEntry.setToState(to);
        logEntry.setTs(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        transitionLogMapper.insert(logEntry);
    }
}
