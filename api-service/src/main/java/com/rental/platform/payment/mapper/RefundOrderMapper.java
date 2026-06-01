package com.rental.platform.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.payment.entity.RefundOrder;
import org.apache.ibatis.annotations.Mapper;

/**
 * 退款单 Mapper。
 *
 * <p>继承 {@link BaseMapper}，访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 * order_id 唯一约束在 DB 层（uk_refund_order_id）防止同一订单重复退款（需求 4.10）。</p>
 */
@Mapper
public interface RefundOrderMapper extends BaseMapper<RefundOrder> {
}
