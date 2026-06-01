package com.rental.platform.notification.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.notification.NotificationService;
import com.rental.platform.notification.entity.Notification;

/**
 * 消息控制器（需求 18），暴露消息发送与接收人消息记录查询端点。
 */
@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** 发送消息（需求 18.1）。 */
    @PostMapping
    public ApiResponse<Notification> send(@RequestBody SendBody body) {
        return ApiResponse.success(notificationService.send(
                body.getReceiverId(), body.getChannel(), body.getContent(),
                body.getEventType(), body.getMsgType()));
    }

    /** 接收人消息记录（需求 18.4）。 */
    @GetMapping
    public ApiResponse<List<Notification>> list(@RequestParam("receiverId") Long receiverId) {
        return ApiResponse.success(notificationService.listByReceiver(receiverId));
    }

    /** 发送请求体。 */
    public static class SendBody {
        private Long receiverId;
        private String channel;
        private String content;
        private String eventType;
        private String msgType;

        public Long getReceiverId() {
            return receiverId;
        }

        public void setReceiverId(Long receiverId) {
            this.receiverId = receiverId;
        }

        public String getChannel() {
            return channel;
        }

        public void setChannel(String channel) {
            this.channel = channel;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        public String getMsgType() {
            return msgType;
        }

        public void setMsgType(String msgType) {
            this.msgType = msgType;
        }
    }
}
