package com.rental.platform.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.common.entity.AuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志 Mapper（只追加 append-only）。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。
 * 业务层仅使用 insert/select，禁止调用 update/delete（需求 9.8/13.5/21.7）。</p>
 */
@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLog> {
}
