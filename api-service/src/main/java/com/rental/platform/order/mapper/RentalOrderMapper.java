package com.rental.platform.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.order.entity.RentalOrder;
import org.apache.ibatis.annotations.Mapper;

/**
 * 租赁订单 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface RentalOrderMapper extends BaseMapper<RentalOrder> {
}
