package com.rental.platform.viewing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.viewing.entity.Viewing;
import org.apache.ibatis.annotations.Mapper;

/**
 * 带看记录 Mapper。
 *
 * <p>继承 {@link BaseMapper} 获得 CRUD 与条件构造器能力，均以 {@code #{}} 参数化语句执行，
 * 防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface ViewingMapper extends BaseMapper<Viewing> {
}
