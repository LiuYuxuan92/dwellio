package com.rental.platform.operation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.operation.entity.Banner;
import org.apache.ibatis.annotations.Mapper;

/**
 * Banner Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface BannerMapper extends BaseMapper<Banner> {
}
