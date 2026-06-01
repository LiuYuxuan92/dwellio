package com.rental.platform.commission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.commission.entity.SettlementSheet;
import org.apache.ibatis.annotations.Mapper;

/**
 * 结算单 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 * (agent_id, period) 唯一约束在 DB 层（uk_settlement_agent_period）。
 */
@Mapper
public interface SettlementSheetMapper extends BaseMapper<SettlementSheet> {
}
