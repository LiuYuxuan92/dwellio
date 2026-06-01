package com.rental.platform.customer.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.customer.entity.Ticket;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工单 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface TicketMapper extends BaseMapper<Ticket> {
}
