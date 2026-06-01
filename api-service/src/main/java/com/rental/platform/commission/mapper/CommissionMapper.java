package com.rental.platform.commission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.commission.entity.Commission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 佣金 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 * order_id 唯一约束在 DB 层（uk_commission_order_id）。
 */
@Mapper
public interface CommissionMapper extends BaseMapper<Commission> {
}
