package com.rental.platform.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.notification.entity.Notification;
import org.apache.ibatis.annotations.Mapper;

/**
 * 消息 Mapper。
 *
 * <p>继承 {@link BaseMapper}，以 {@code #{}} 参数化语句执行，防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {
}
