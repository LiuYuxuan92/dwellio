package com.rental.platform.listing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.listing.entity.Listing;
import org.apache.ibatis.annotations.Mapper;

/**
 * 房源 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface ListingMapper extends BaseMapper<Listing> {
}
