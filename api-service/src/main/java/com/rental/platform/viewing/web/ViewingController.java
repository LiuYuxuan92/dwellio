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
import com.rental.platform.viewing.ViewingService;
import com.rental.platform.viewing.entity.Viewing;

/**
 * 承租人带看控制器（需求 3.1–3.8），暴露以下端点：
 *
 * <table border="1">
 *   <caption>承租人带看端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /viewings}</td><td>预约带看（时间窗校验→待确认）</td><td>3.1/3.2/3.7</td></tr>
 *   <tr><td>POST</td><td>{@code /viewings/{id}/cancel}</td><td>取消带看（状态机守卫→已取消）</td><td>3.3/3.8</td></tr>
 *   <tr><td>GET</td><td>{@code /viewings/mine}</td><td>承租人带看列表（含状态）</td><td>3.6</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/viewings")
public class ViewingController {

    private final ViewingService viewingService;

    public ViewingController(ViewingService viewingService) {
        this.viewingService = viewingService;
    }

    /** 承租人预约带看（需求 3.1/3.2/3.7）。 */
    @PostMapping
    public ApiResponse<Viewing> reserve(@RequestBody ReserveViewingBody body) {
        return ApiResponse.success(viewingService.reserve(
                body.getTenantId(), body.getListingId(), body.getExpectTime()));
    }

    /** 承租人取消带看（需求 3.3/3.8）。 */
    @PostMapping("/{id}/cancel")
    public ApiResponse<Viewing> cancel(@PathVariable("id") Long id,
                                       @RequestParam("tenantId") Long tenantId) {
        return ApiResponse.success(viewingService.cancel(tenantId, id));
    }

    /** 承租人带看分页列表（需求 3.6）。 */
    @GetMapping("/mine")
    public ApiResponse<PageResult<Viewing>> listMine(
            @RequestParam("tenantId") Long tenantId,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(viewingService.listByTenant(tenantId, page, size));
    }

    /** 预约带看请求体。 */
    public static class ReserveViewingBody {
        private Long tenantId;
        private Long listingId;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime expectTime;

        public Long getTenantId() {
            return tenantId;
        }

        public void setTenantId(Long tenantId) {
            this.tenantId = tenantId;
        }

        public Long getListingId() {
            return listingId;
        }

        public void setListingId(Long listingId) {
            this.listingId = listingId;
        }

        public LocalDateTime getExpectTime() {
            return expectTime;
        }

        public void setExpectTime(LocalDateTime expectTime) {
            this.expectTime = expectTime;
        }
    }
}
