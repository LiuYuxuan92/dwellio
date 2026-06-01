package com.rental.platform.listing.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.listing.ListingReviewService;
import com.rental.platform.listing.entity.Listing;

/**
 * 房源审核控制器（运营视角，需求 10.1–10.6），暴露以下端点：
 *
 * <table border="1">
 *   <caption>运营房源审核端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>GET</td><td>{@code /admin/listings/pending}</td><td>待审核列表（提交时间升序，≤50/页）</td><td>10.1</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/listings/{id}/approve}</td><td>审核通过→在租</td><td>10.2/10.6</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/listings/{id}/reject}</td><td>驳回→已驳回（原因 1–500）</td><td>10.3</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/listings/{id}/force-offline}</td><td>强制下架→已下架（原因 1–500）</td><td>10.5/10.6</td></tr>
 * </table>
 *
 * <p>统一返回 {@link ApiResponse} 包络；非法状态流转/原因校验失败/资源缺失由全局异常处理器映射为
 * 409/400/404。业务逻辑全部下沉到 {@link ListingReviewService}。</p>
 */
@RestController
@RequestMapping("/admin/listings")
public class ListingReviewController {

    private final ListingReviewService listingReviewService;

    public ListingReviewController(ListingReviewService listingReviewService) {
        this.listingReviewService = listingReviewService;
    }

    /**
     * 待审核房源列表（需求 10.1）。
     *
     * @param page 页号（默认 1）
     * @param size 每页条数（默认 20，范围 1–50）
     * @return 待审核房源分页结果
     */
    @GetMapping("/pending")
    public ApiResponse<PageResult<Listing>> pending(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(listingReviewService.listPending(page, size));
    }

    /**
     * 审核通过（需求 10.2/10.6）。
     *
     * @param id 房源 ID
     * @return 审核通过后的房源（状态"在租"）
     */
    @PostMapping("/{id}/approve")
    public ApiResponse<Listing> approve(@PathVariable("id") Long id) {
        return ApiResponse.success(listingReviewService.approve(id));
    }

    /**
     * 驳回（需求 10.3）。
     *
     * @param id   房源 ID
     * @param body 处置请求体（原因 1–500 字符）
     * @return 驳回后的房源（状态"已驳回"）
     */
    @PostMapping("/{id}/reject")
    public ApiResponse<Listing> reject(@PathVariable("id") Long id,
                                       @RequestBody ListingDecisionBody body) {
        return ApiResponse.success(listingReviewService.reject(id, body == null ? null : body.getReason()));
    }

    /**
     * 强制下架（需求 10.5/10.6）。
     *
     * @param id   房源 ID
     * @param body 处置请求体（原因 1–500 字符）
     * @return 强制下架后的房源（状态"已下架"）
     */
    @PostMapping("/{id}/force-offline")
    public ApiResponse<Listing> forceOffline(@PathVariable("id") Long id,
                                             @RequestBody ListingDecisionBody body) {
        return ApiResponse.success(listingReviewService.forceOffline(id, body == null ? null : body.getReason()));
    }
}
