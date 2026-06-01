package com.rental.platform.revenue.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.revenue.entity.RevenueCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 盈利项类别 Mapper。访问以 {@code #{}} 参数化语句执行（需求 26.7）。
 * name 唯一约束在 DB 层（uk_revenue_category_name）。
 */
@Mapper
public interface RevenueCategoryMapper extends BaseMapper<RevenueCategory> {
}
