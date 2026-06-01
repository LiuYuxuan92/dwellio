package com.rental.platform.notification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.notification.entity.Notification;
import com.rental.platform.notification.entity.SubscriptionPref;
import com.rental.platform.notification.mapper.NotificationMapper;
import com.rental.platform.notification.mapper.SubscriptionPrefMapper;

/**
 * 消息推送服务（NotificationService，需求 18）。
 *
 * <p>三渠道（站内信 IN_APP / 短信 SMS / 订阅消息 SUBSCRIBE）发送，记录五要素（接收人/渠道/内容/发送时间/结果），
 * 失败按递增间隔最多重试 3 次（{@link NotificationRetryPolicy}），超限标记失败并留档：</p>
 * <ul>
 *   <li><b>订阅偏好</b>（需求 18.6）：订阅消息渠道在用户关闭订阅时不推送。</li>
 *   <li><b>短信内容</b>（需求 18.7）：内容为空或 &gt;500 字符拒发。</li>
 *   <li><b>重试</b>（需求 18.3/18.5）：发送失败递增重试最多 3 次，超限置 FAILED 并留档；每条消息记录五要素。</li>
 * </ul>
 *
 * <p>实际渠道投递通过注入的 {@link Sender} 抽象完成，便于在无外部网关时以桩驱动测试。</p>
 */
@Service
public class NotificationService {

    /** 渠道：站内信。 */
    public static final String CHANNEL_IN_APP = "IN_APP";

    /** 渠道：短信。 */
    public static final String CHANNEL_SMS = "SMS";

    /** 渠道：订阅消息。 */
    public static final String CHANNEL_SUBSCRIBE = "SUBSCRIBE";

    /** 状态：发送成功。 */
    public static final String STATUS_SUCCESS = "SUCCESS";

    /** 状态：发送失败（超过重试上限）。 */
    public static final String STATUS_FAILED = "FAILED";

    /** 状态：重试中。 */
    public static final String STATUS_RETRYING = "RETRYING";

    /** 短信内容最大长度（需求 18.7）。 */
    public static final int SMS_MAX_LENGTH = 500;

    /**
     * 渠道投递抽象：返回 {@code true} 表示投递成功，{@code false} 或抛异常表示失败（触发重试）。
     */
    public interface Sender {
        boolean deliver(String channel, Long receiverId, String content);
    }

    private final NotificationMapper notificationMapper;
    private final SubscriptionPrefMapper subscriptionPrefMapper;
    private final Sender sender;

    public NotificationService(NotificationMapper notificationMapper,
                               SubscriptionPrefMapper subscriptionPrefMapper,
                               Sender sender) {
        this.notificationMapper = Objects.requireNonNull(notificationMapper, "notificationMapper 不能为空");
        this.subscriptionPrefMapper = Objects.requireNonNull(subscriptionPrefMapper, "subscriptionPrefMapper 不能为空");
        this.sender = Objects.requireNonNull(sender, "sender 不能为空");
    }

    /**
     * 发送一条消息（含失败递增重试，最多 3 次，需求 18.1/18.3/18.5）。
     *
     * <p>订阅消息渠道在用户关闭订阅时不推送（需求 18.6，返回 {@code null}）；短信内容为空或超长拒发
     * （需求 18.7）。发送结果与五要素持久化到 {@code notification}。</p>
     *
     * @param receiverId 接收人标识
     * @param channel    渠道（IN_APP/SMS/SUBSCRIBE）
     * @param content    消息内容
     * @param eventType  事件类型
     * @param msgType    消息类型（用于订阅偏好判定）
     * @return 持久化后的消息记录；订阅关闭不推送时返回 {@code null}
     */
    @Transactional
    public Notification send(Long receiverId, String channel, String content,
                             String eventType, String msgType) {
        if (receiverId == null || channel == null) {
            throw new ValidationException("接收人与渠道不能为空");
        }
        // 需求 18.7：短信内容为空或超长拒发
        if (CHANNEL_SMS.equals(channel)) {
            if (content == null || content.isEmpty()) {
                throw new ValidationException("短信内容不能为空");
            }
            if (content.length() > SMS_MAX_LENGTH) {
                throw new ValidationException("短信内容长度不得超过 " + SMS_MAX_LENGTH + " 字符");
            }
        }
        // 需求 18.6：订阅消息渠道，用户关闭订阅则不推送
        if (CHANNEL_SUBSCRIBE.equals(channel) && !isSubscribed(receiverId, msgType)) {
            return null;
        }

        Notification msg = new Notification();
        msg.setReceiverId(receiverId);
        msg.setChannel(channel);
        msg.setContent(content);
        msg.setEventType(eventType);
        msg.setRetryCount(0);
        msg.setCreatedAt(LocalDateTime.now());

        deliverWithRetry(msg);
        notificationMapper.insert(msg);
        return msg;
    }

    /**
     * 投递并按策略递增重试（最多 {@link NotificationRetryPolicy#MAX_RETRIES} 次）。
     *
     * <p>首次投递失败后进入重试；每次重试递增间隔（此处不实际 sleep，仅推进重试计数与状态语义，
     * 真实调度由定时器/消息队列承载）。超过上限标记 FAILED 并留档失败原因（需求 18.5）。</p>
     */
    private void deliverWithRetry(Notification msg) {
        if (attempt(msg)) {
            return;
        }
        int retryCount = 0;
        while (NotificationRetryPolicy.shouldRetry(retryCount)) {
            retryCount++;
            msg.setRetryCount(retryCount);
            if (attempt(msg)) {
                return;
            }
        }
        // 超过重试上限：标记失败并留档
        msg.setStatus(STATUS_FAILED);
        msg.setFailReason("超过最大重试次数(" + NotificationRetryPolicy.MAX_RETRIES + ")仍未送达");
    }

    /** 单次投递尝试：成功置 SUCCESS 并记录发送时间；失败置 RETRYING。 */
    private boolean attempt(Notification msg) {
        boolean ok;
        try {
            ok = sender.deliver(msg.getChannel(), msg.getReceiverId(), msg.getContent());
        } catch (RuntimeException e) {
            ok = false;
            msg.setFailReason(e.getMessage());
        }
        if (ok) {
            msg.setStatus(STATUS_SUCCESS);
            msg.setSendTime(LocalDateTime.now());
        } else {
            msg.setStatus(STATUS_RETRYING);
        }
        return ok;
    }

    /** 判定用户是否订阅了某消息类型（无记录默认订阅）。 */
    private boolean isSubscribed(Long userId, String msgType) {
        if (msgType == null) {
            return true;
        }
        SubscriptionPref pref = subscriptionPrefMapper.selectOne(new LambdaQueryWrapper<SubscriptionPref>()
                .eq(SubscriptionPref::getUserId, userId)
                .eq(SubscriptionPref::getMsgType, msgType));
        return pref == null || Boolean.TRUE.equals(pref.getSubscribed());
    }

    /**
     * 查询接收人的消息记录（含五要素），按创建时间倒序。
     *
     * @param receiverId 接收人标识
     * @return 消息记录列表
     */
    public List<Notification> listByReceiver(Long receiverId) {
        return notificationMapper.selectList(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getReceiverId, receiverId)
                .orderByDesc(Notification::getCreatedAt)
                .orderByDesc(Notification::getId));
    }
}
