package com.rental.platform.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.notification.entity.SubscriptionPref;
import org.apache.ibatis.annotations.Mapper;

/**
 * 消息订阅偏好 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface SubscriptionPrefMapper extends BaseMapper<SubscriptionPref> {
}
