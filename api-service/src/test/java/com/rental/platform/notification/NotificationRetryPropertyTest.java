package com.rental.platform.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicInteger;

import com.rental.platform.notification.entity.Notification;
import com.rental.platform.notification.entity.SubscriptionPref;
import com.rental.platform.notification.mapper.NotificationMapper;
import com.rental.platform.notification.mapper.SubscriptionPrefMapper;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Property 35 的属性测试：消息重试上限与记录完整（任务 17.7）。
 *
 * <p>Feature: house-rental-platform, Property 35: 消息重试上限与记录完整——单条消息以递增间隔最多重试 3 次，
 * 超限后标记失败不再重试；记录五要素（接收人/渠道/内容/发送时间/结果）齐全；订阅关闭时不推订阅消息。</p>
 *
 * <p><b>Validates: Requirements 18.3, 18.5, 18.6</b></p>
 *
 * <h2>测试策略</h2>
 * <p>以 {@link NotificationService} 为 SUT。注入按"前 k 次失败、其后成功/始终失败"行为的 Sender：</p>
 * <ul>
 *   <li>始终失败：断言 retryCount == 3（最多重试 3 次）、状态 FAILED、留有失败原因；</li>
 *   <li>第 k 次（1≤k≤3）成功：断言状态 SUCCESS、发送时间非空、retryCount == k；</li>
 *   <li>订阅关闭 + SUBSCRIBE 渠道：断言不推送（返回 null）。</li>
 * </ul>
 */
// Feature: house-rental-platform, Property 35: 消息重试上限与记录完整
class NotificationRetryPropertyTest {

    /** 始终失败：最多重试 3 次后标记 FAILED，记录完整。 */
    @Property(tries = 50)
    void alwaysFailing_retriesAtMost3_thenFailed(@ForAll @IntRange(min = 0, max = 0) int unused) {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        SubscriptionPrefMapper prefMapper = mock(SubscriptionPrefMapper.class);
        when(notificationMapper.insert(any(Notification.class))).thenReturn(1);

        NotificationService.Sender alwaysFail = (ch, rid, c) -> false;
        NotificationService service = new NotificationService(notificationMapper, prefMapper, alwaysFail);

        Notification msg = service.send(1L, NotificationService.CHANNEL_IN_APP, "内容", "EVENT", "TYPE");
        assertThat(msg.getStatus()).isEqualTo(NotificationService.STATUS_FAILED);
        assertThat(msg.getRetryCount())
                .as("最多重试 3 次")
                .isEqualTo(NotificationRetryPolicy.MAX_RETRIES);
        // 五要素齐全（接收人/渠道/内容/结果 + 失败原因留档）
        assertThat(msg.getReceiverId()).isNotNull();
        assertThat(msg.getChannel()).isNotNull();
        assertThat(msg.getContent()).isNotNull();
        assertThat(msg.getFailReason()).isNotBlank();
    }

    /** 第 k 次尝试成功（k=1 为首发，k=2..4 为重试）：成功并记录发送时间。 */
    @Property(tries = 50)
    void succeedsOnKthAttempt_recordsSuccess(@ForAll @IntRange(min = 1, max = 4) int successAt) {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        SubscriptionPrefMapper prefMapper = mock(SubscriptionPrefMapper.class);
        when(notificationMapper.insert(any(Notification.class))).thenReturn(1);

        AtomicInteger attempts = new AtomicInteger(0);
        NotificationService.Sender sender = (ch, rid, c) -> attempts.incrementAndGet() >= successAt;
        NotificationService service = new NotificationService(notificationMapper, prefMapper, sender);

        Notification msg = service.send(1L, NotificationService.CHANNEL_IN_APP, "内容", "EVENT", "TYPE");
        assertThat(msg.getStatus()).isEqualTo(NotificationService.STATUS_SUCCESS);
        assertThat(msg.getSendTime()).as("成功须记录发送时间").isNotNull();
        // 成功时 retryCount = 已重试次数 = successAt - 1（首发不算重试）
        assertThat(msg.getRetryCount()).isEqualTo(successAt - 1);
    }

    /** 订阅关闭 + 订阅消息渠道：不推送（返回 null，需求 18.6）。 */
    @Property(tries = 20)
    void subscribeChannel_whenUnsubscribed_notPushed(@ForAll @IntRange(min = 0, max = 0) int unused) {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        SubscriptionPrefMapper prefMapper = mock(SubscriptionPrefMapper.class);
        SubscriptionPref off = new SubscriptionPref();
        off.setSubscribed(false);
        when(prefMapper.selectOne(any())).thenReturn(off);
        NotificationService.Sender sender = (ch, rid, c) -> true;
        NotificationService service = new NotificationService(notificationMapper, prefMapper, sender);

        Notification msg = service.send(1L, NotificationService.CHANNEL_SUBSCRIBE, "内容", "EVENT", "PROMO");
        assertThat(msg).as("订阅关闭时订阅消息不推送").isNull();
    }
}
