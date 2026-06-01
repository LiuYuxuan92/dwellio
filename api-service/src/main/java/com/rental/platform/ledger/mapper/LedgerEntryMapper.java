package com.rental.platform.ledger.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.ledger.entity.LedgerEntry;
import org.apache.ibatis.annotations.Mapper;

/**
 * 总账分录 Mapper。
 *
 * <p>继承 {@link BaseMapper}，访问以 {@code #{}} 参数化语句执行（需求 26.7）。幂等键
 * {@code (source_type, source_id, entry_kind)} 唯一约束在 DB 层（uk_ledger_source）。
 * 仅以 insert/select 方式使用，不暴露分录金额/方向/来源的更新路径，保证不可篡改（需求 14.4）。</p>
 */
@Mapper
public interface LedgerEntryMapper extends BaseMapper<LedgerEntry> {
}
