package com.rental.platform.revenue.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.revenue.entity.RevenueItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 收入记录 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 */
@Mapper
public interface RevenueItemMapper extends BaseMapper<RevenueItem> {
}
