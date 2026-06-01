package com.rental.platform.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.payment.entity.PaymentTxn;
import org.apache.ibatis.annotations.Mapper;

/**
 * 支付流水 Mapper。
 *
 * <p>继承 {@link BaseMapper}，访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 * 平台流水号/渠道交易号唯一约束在 DB 层（uk_payment_platform_no / uk_payment_channel_no）。</p>
 */
@Mapper
public interface PaymentTxnMapper extends BaseMapper<PaymentTxn> {
}
