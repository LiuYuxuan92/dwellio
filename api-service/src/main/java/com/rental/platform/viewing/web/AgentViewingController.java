package com.rental.platform.viewing.web;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.viewing.AgentViewingService;
import com.rental.platform.viewing.entity.Viewing;

/**
 * 经纪人带看控制器（需求 7.1–7.7），暴露以下端点：
 *
 * <table border="1">
 *   <caption>经纪人带看端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>GET</td><td>{@code /agent/viewings}</td><td>名下带看列表（时间近→远）</td><td>7.1</td></tr>
 *   <tr><td>POST</td><td>{@code /agent/viewings/{id}/confirm}</td><td>确认（待确认→已确认）</td><td>7.2</td></tr>
 *   <tr><td>POST</td><td>{@code /agent/viewings/{id}/reschedule}</td><td>改约（新时间→待确认）</td><td>7.3</td></tr>
 *   <tr><td>POST</td><td>{@code /agent/viewings/{id}/feedback}</td><td>反馈（已确认+1–1000字→已完成）</td><td>7.4/7.7</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/agent/viewings")
public class AgentViewingController {

    private final AgentViewingService agentViewingService;

    public AgentViewingController(AgentViewingService agentViewingService) {
        this.agentViewingService = agentViewingService;
    }

    /** 经纪人名下带看分页列表（需求 7.1）。 */
    @GetMapping
    public ApiResponse<PageResult<Viewing>> list(
            @RequestParam("agentId") Long agentId,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(agentViewingService.listByAgent(agentId, page, size));
    }

    /** 确认带看（需求 7.2）。 */
    @PostMapping("/{id}/confirm")
    public ApiResponse<Viewing> confirm(@PathVariable("id") Long id,
                                        @RequestParam("agentId") Long agentId) {
        return ApiResponse.success(agentViewingService.confirm(agentId, id));
    }

    /** 改约带看（需求 7.3）。 */
    @PostMapping("/{id}/reschedule")
    public ApiResponse<Viewing> reschedule(@PathVariable("id") Long id,
                                           @RequestBody RescheduleBody body) {
        return ApiResponse.success(agentViewingService.reschedule(
                body.getAgentId(), id, body.getNewExpectTime()));
    }

    /** 录入带看反馈（需求 7.4/7.7）。 */
    @PostMapping("/{id}/feedback")
    public ApiResponse<Viewing> feedback(@PathVariable("id") Long id,
                                         @RequestBody FeedbackBody body) {
        return ApiResponse.success(agentViewingService.feedback(
                body.getAgentId(), id, body.getFeedback(), body.isDealt()));
    }

    /** 改约请求体。 */
    public static class RescheduleBody {
        private Long agentId;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime newExpectTime;

        public Long getAgentId() {
            return agentId;
        }

        public void setAgentId(Long agentId) {
            this.agentId = agentId;
        }

        public LocalDateTime getNewExpectTime() {
            return newExpectTime;
        }

        public void setNewExpectTime(LocalDateTime newExpectTime) {
            this.newExpectTime = newExpectTime;
        }
    }

    /** 反馈请求体。 */
    public static class FeedbackBody {
        private Long agentId;
        private String feedback;
        private boolean dealt;

        public Long getAgentId() {
            return agentId;
        }

        public void setAgentId(Long agentId) {
            this.agentId = agentId;
        }

        public String getFeedback() {
            return feedback;
        }

        public void setFeedback(String feedback) {
            this.feedback = feedback;
        }

        public boolean isDealt() {
            return dealt;
        }

        public void setDealt(boolean dealt) {
            this.dealt = dealt;
        }
    }
}
