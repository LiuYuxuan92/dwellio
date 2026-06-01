package com.rental.platform.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.auth.entity.RolePermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-权限关联 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermission> {
}
