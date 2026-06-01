package com.rental.platform.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.order.entity.ResaleOrder;
import org.apache.ibatis.annotations.Mapper;

/**
 * 二手交易订单 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 */
@Mapper
public interface ResaleOrderMapper extends BaseMapper<ResaleOrder> {
}
