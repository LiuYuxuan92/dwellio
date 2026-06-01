package com.rental.platform.operation.web;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.operation.OperationService;
import com.rental.platform.operation.entity.Banner;

/**
 * 运营管理控制器（需求 12），暴露 Banner、推荐位与活动下线端点。
 */
@RestController
@RequestMapping("/admin/operation")
public class OperationController {

    private final OperationService operationService;

    public OperationController(OperationService operationService) {
        this.operationService = operationService;
    }

    /** 发布 Banner（需求 12.1）。 */
    @PostMapping("/banners")
    public ApiResponse<Banner> publishBanner(@RequestBody BannerBody body) {
        return ApiResponse.success(operationService.publishBanner(
                body.getImageUrl(), body.getLink(), body.getStartTime(), body.getEndTime()));
    }

    /** 当前生效 Banner（需求 12.2）。 */
    @GetMapping("/banners/active")
    public ApiResponse<List<Banner>> activeBanners() {
        return ApiResponse.success(operationService.listActiveBanners(LocalDateTime.now()));
    }

    /** 下线 Banner/活动（需求 12.4/12.7）。 */
    @PostMapping("/banners/{id}/offline")
    public ApiResponse<Banner> offlineBanner(@PathVariable("id") Long id) {
        return ApiResponse.success(operationService.offlineBanner(id));
    }

    /** 设置房源推荐位（需求 12.5）。 */
    @PostMapping("/featured/{listingId}")
    public ApiResponse<Listing> setFeatured(@PathVariable("listingId") Long listingId,
                                            @RequestParam("order") Integer order) {
        return ApiResponse.success(operationService.setFeatured(listingId, order));
    }

    /** 首页推荐房源（需求 12.5）。 */
    @GetMapping("/featured")
    public ApiResponse<List<Listing>> listFeatured() {
        return ApiResponse.success(operationService.listFeatured());
    }

    /** Banner 请求体。 */
    public static class BannerBody {
        private String imageUrl;
        private String link;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime startTime;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private LocalDateTime endTime;

        public String getImageUrl() {
            return imageUrl;
        }

        public void setImageUrl(String imageUrl) {
            this.imageUrl = imageUrl;
        }

        public String getLink() {
            return link;
        }

        public void setLink(String link) {
            this.link = link;
        }

        public LocalDateTime getStartTime() {
            return startTime;
        }

        public void setStartTime(LocalDateTime startTime) {
            this.startTime = startTime;
        }

        public LocalDateTime getEndTime() {
            return endTime;
        }

        public void setEndTime(LocalDateTime endTime) {
            this.endTime = endTime;
        }
    }
}
