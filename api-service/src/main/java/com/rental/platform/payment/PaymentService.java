package com.rental.platform.payment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.util.Money;
import com.rental.platform.payment.channel.PaymentChannelClient;
import com.rental.platform.payment.entity.PaymentTxn;
import com.rental.platform.payment.entity.RefundOrder;
import com.rental.platform.payment.mapper.PaymentTxnMapper;
import com.rental.platform.payment.mapper.RefundOrderMapper;

/**
 * 支付服务（PaymentService，需求 4/19）。
 *
 * <p>提供统一的下单（预支付）、回调、退款与查询能力，供 OrderService 与 CommissionService 复用
 * （需求 19.1）：</p>
 * <ul>
 *   <li><b>预支付</b>（需求 4.1）：为"待支付"流水生成预支付参数。</li>
 *   <li><b>回调</b>（需求 4.2/4.3/4.9/19.5）：验签失败拒绝不改状态；首个成功回调将流水置"已支付"并触发
 *       一次通知；重复回调幂等（{@code callbackProcessed} 标记）——不重复处理、不重复通知。</li>
 *   <li><b>一对一映射</b>（需求 19.4）：平台流水号与渠道交易号各自唯一且双射（DB 唯一约束 + 应用层赋值）。</li>
 *   <li><b>退款</b>（需求 4.4/4.10/19.6）：仅当订单流水"已支付"且无关联退款单时创建退款单"退款处理中"；
 *       超额拒绝；流水/订单不存在拒绝（需求 19.7）。</li>
 *   <li><b>记录</b>（需求 4.5）：支付记录分页（≤20/页）。</li>
 * </ul>
 */
@Service
public class PaymentService {

    private final PaymentTxnMapper paymentTxnMapper;
    private final RefundOrderMapper refundOrderMapper;
    private final PaymentChannelClient channelClient;
    private final PaymentNotifier paymentNotifier;

    public PaymentService(PaymentTxnMapper paymentTxnMapper,
                          RefundOrderMapper refundOrderMapper,
                          PaymentChannelClient channelClient,
                          PaymentNotifier paymentNotifier) {
        this.paymentTxnMapper = Objects.requireNonNull(paymentTxnMapper, "paymentTxnMapper 不能为空");
        this.refundOrderMapper = Objects.requireNonNull(refundOrderMapper, "refundOrderMapper 不能为空");
        this.channelClient = Objects.requireNonNull(channelClient, "channelClient 不能为空");
        this.paymentNotifier = Objects.requireNonNull(paymentNotifier, "paymentNotifier 不能为空");
    }

    // ------------------------------------------------------------------
    // 预支付（需求 4.1/4.8）
    // ------------------------------------------------------------------

    /**
     * 为订单创建支付流水并生成预支付参数（需求 4.1）。
     *
     * <p>金额须落在大额域内（覆盖租赁/二手交易金额范围）；生成唯一平台流水号，状态置"待支付"，
     * 调用渠道生成预支付参数。</p>
     *
     * @param orderId 订单 ID
     * @param amount  支付金额
     * @return 预支付结果（平台流水号 + 预支付参数）
     */
    @Transactional
    public PrepayResult prepay(Long orderId, BigDecimal amount) {
        if (orderId == null) {
            throw new ValidationException("订单标识不能为空");
        }
        if (!Money.isLargeAmount(amount)) {
            throw new ValidationException("支付金额无效");
        }
        PaymentTxn txn = new PaymentTxn();
        txn.setPlatformNo(generatePlatformNo());
        txn.setOrderId(orderId);
        txn.setAmount(Money.round(amount));
        txn.setStatus(PaymentTxn.STATUS_PENDING_PAY);
        txn.setCallbackProcessed(false);
        LocalDateTime now = LocalDateTime.now();
        txn.setCreatedAt(now);
        txn.setUpdatedAt(now);
        paymentTxnMapper.insert(txn);

        long amountFen = txn.getAmount().movePointRight(2).longValueExact();
        String prepayParams = channelClient.createPrepay(txn.getPlatformNo(), amountFen);
        return new PrepayResult(txn.getPlatformNo(), prepayParams);
    }

    // ------------------------------------------------------------------
    // 回调（需求 4.2/4.3/4.9/19.5）
    // ------------------------------------------------------------------

    /**
     * 处理渠道支付回调：验签 → 首个成功回调置"已支付"并通知；重复回调幂等（需求 4.2/4.3/4.9/19.5）。
     *
     * <p>处理流程：</p>
     * <ol>
     *   <li>验签失败 → 拒绝、不改状态（{@link BusinessException}，需求 4.3/19.3）；</li>
     *   <li>平台流水不存在 → 拒绝（需求 19.7）；</li>
     *   <li>已处理过（{@code callbackProcessed=true}）→ 幂等返回，不重复处理/通知（需求 4.9/19.5）；</li>
     *   <li>首次成功 → 绑定渠道交易号（一对一，需求 19.4）、置"已支付"、标记已处理、触发一次通知。</li>
     * </ol>
     *
     * @param platformNo 平台支付流水号
     * @param channelNo  渠道交易号
     * @param payload    回调报文（验签用）
     * @param signature  回调签名
     * @return 回调处理结果（是否首次处理）
     */
    @Transactional
    public CallbackResult handleCallback(String platformNo, String channelNo,
                                         String payload, String signature) {
        // 需求 4.3/19.3：验签失败拒绝、不改状态、记日志
        if (!channelClient.verifyCallbackSignature(payload, signature)) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "支付回调验签失败");
        }
        PaymentTxn txn = paymentTxnMapper.selectOne(
                new LambdaQueryWrapper<PaymentTxn>().eq(PaymentTxn::getPlatformNo, platformNo));
        // 需求 19.7：流水不存在拒绝
        if (txn == null) {
            throw new ResourceNotFoundException("支付流水不存在");
        }
        // 需求 4.9/19.5：重复回调幂等——已处理则直接返回，不重复变更/通知
        if (Boolean.TRUE.equals(txn.getCallbackProcessed())) {
            return new CallbackResult(false, txn.getPlatformNo());
        }

        // 首个成功回调：绑定渠道号（一对一）、置已支付、标记已处理
        txn.setChannelNo(channelNo);
        txn.setStatus(PaymentTxn.STATUS_PAID);
        txn.setCallbackProcessed(true);
        txn.setUpdatedAt(LocalDateTime.now());
        paymentTxnMapper.updateById(txn);

        // 需求 4.2：首次成功触发一次通知
        paymentNotifier.notifyPaid(txn.getOrderId(), txn.getPlatformNo());
        return new CallbackResult(true, txn.getPlatformNo());
    }

    // ------------------------------------------------------------------
    // 退款（需求 4.4/4.10/19.6）
    // ------------------------------------------------------------------

    /**
     * 创建退款单：仅当订单流水"已支付"且无关联退款单时（需求 4.4/4.10/19.6）。
     *
     * <p>不符合条件拒绝、不建单：流水/订单不存在拒绝（需求 19.7）；流水非"已支付"拒绝；已存在退款单拒绝
     * （需求 4.10）；退款金额超过支付金额拒绝（需求 19.6）。退款单创建后置"退款处理中"。</p>
     *
     * @param orderId 订单 ID
     * @param amount  退款金额
     * @return 已创建的退款单（状态"退款处理中"）
     */
    @Transactional
    public RefundOrder refund(Long orderId, BigDecimal amount) {
        if (orderId == null) {
            throw new ResourceNotFoundException("订单不存在");
        }
        PaymentTxn txn = paymentTxnMapper.selectOne(
                new LambdaQueryWrapper<PaymentTxn>().eq(PaymentTxn::getOrderId, orderId));
        // 需求 19.7：流水/订单不存在拒绝
        if (txn == null) {
            throw new ResourceNotFoundException("支付流水不存在");
        }
        // 需求 4.4：仅"已支付"可退款
        if (!PaymentTxn.STATUS_PAID.equals(txn.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "订单未支付，不可退款");
        }
        // 需求 4.10：已存在关联退款单则拒绝
        Long existing = refundOrderMapper.selectCount(
                new LambdaQueryWrapper<RefundOrder>().eq(RefundOrder::getOrderId, orderId));
        if (existing != null && existing > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "该订单已存在退款单");
        }
        // 需求 19.6：退款金额不得超过支付金额
        if (amount == null || amount.signum() <= 0 || amount.compareTo(txn.getAmount()) > 0) {
            throw new ValidationException("退款金额无效：须大于 0 且不超过支付金额");
        }

        RefundOrder refund = new RefundOrder();
        refund.setPaymentTxnId(txn.getId());
        refund.setOrderId(orderId);
        refund.setAmount(Money.round(amount));
        refund.setStatus(RefundOrder.STATUS_REFUNDING);
        LocalDateTime now = LocalDateTime.now();
        refund.setCreatedAt(now);
        refund.setUpdatedAt(now);
        try {
            refundOrderMapper.insert(refund);
        } catch (DuplicateKeyException e) {
            // 并发兜底：order_id 唯一约束（uk_refund_order_id）防止重复退款单
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "该订单已存在退款单");
        }
        return refund;
    }

    // ------------------------------------------------------------------
    // 支付记录查询（需求 4.5）
    // ------------------------------------------------------------------

    /**
     * 订单支付记录分页（每页 ≤20，需求 4.5），按创建时间倒序。
     *
     * @param orderId 订单 ID
     * @param rawPage 页号
     * @param rawSize 每页条数（≤20）
     * @return 支付流水分页结果
     */
    public PageResult<PaymentTxn> listRecords(Long orderId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.FAVORITE_MAX);
        Page<PaymentTxn> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<PaymentTxn> result = paymentTxnMapper.selectPage(page,
                new LambdaQueryWrapper<PaymentTxn>()
                        .eq(orderId != null, PaymentTxn::getOrderId, orderId)
                        .orderByDesc(PaymentTxn::getCreatedAt)
                        .orderByDesc(PaymentTxn::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 生成唯一平台支付流水号。 */
    private static String generatePlatformNo() {
        return "PAY" + UUID.randomUUID().toString().replace("-", "");
    }

    /** 预支付结果。 */
    public record PrepayResult(String platformNo, String prepayParams) {
    }

    /** 回调处理结果（{@code firstTime} 标识本次是否为首个成功回调）。 */
    public record CallbackResult(boolean firstTime, String platformNo) {
    }
}
