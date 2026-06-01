package com.rental.platform.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.order.entity.OrderTransitionLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单状态流转日志 Mapper（append-only，需求 21.7）。
 *
 * <p>仅以 insert/select 方式使用；不暴露更新/删除路径，保证流转日志不可篡改。
 * 所有访问以 {@code #{}} 参数化语句执行（需求 26.7）。</p>
 */
@Mapper
public interface OrderTransitionLogMapper extends BaseMapper<OrderTransitionLog> {
}
