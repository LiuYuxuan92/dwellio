package com.rental.platform.listing.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.listing.AgentListingService;
import com.rental.platform.listing.entity.Listing;

/**
 * 经纪人房源管理控制器（需求 6.1–6.6），暴露以下端点：
 *
 * <table border="1">
 *   <caption>经纪人房源端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /agent/listings}</td><td>创建房源（全量校验→待审核归属本人）</td><td>6.1/6.2</td></tr>
 *   <tr><td>PUT</td><td>{@code /agent/listings/{id}}</td><td>编辑房源（归属校验→重置待审核）</td><td>6.3/6.6</td></tr>
 *   <tr><td>POST</td><td>{@code /agent/listings/{id}/offline}</td><td>下架房源（归属校验→已下架）</td><td>6.4/6.6</td></tr>
 *   <tr><td>GET</td><td>{@code /agent/listings}</td><td>本人房源分页列表</td><td>6.5</td></tr>
 * </table>
 *
 * <p>统一返回 {@link ApiResponse} 包络；校验失败（全部不合规字段，需求 6.2）/越权/资源缺失由全局
 * 异常处理器分别映射为 400/403/404。业务逻辑全部下沉到 {@link AgentListingService}。</p>
 */
@RestController
@RequestMapping("/agent/listings")
public class AgentListingController {

    private final AgentListingService agentListingService;

    public AgentListingController(AgentListingService agentListingService) {
        this.agentListingService = agentListingService;
    }

    /**
     * 创建房源（需求 6.1/6.2）。
     *
     * @param body 房源创建请求体
     * @return 已创建房源（状态"待审核"）
     */
    @PostMapping
    public ApiResponse<Listing> create(@RequestBody AgentListingBody body) {
        return ApiResponse.success(agentListingService.create(body.toDraft()));
    }

    /**
     * 编辑房源（需求 6.3/6.6）。
     *
     * @param id   房源 ID
     * @param body 编辑请求体（含归属经纪人 ID 用于归属校验）
     * @return 编辑后房源（状态重置"待审核"）
     */
    @PutMapping("/{id}")
    public ApiResponse<Listing> edit(@PathVariable("id") Long id,
                                     @RequestBody AgentListingBody body) {
        return ApiResponse.success(agentListingService.edit(id, body.getAgentId(), body.toDraft()));
    }

    /**
     * 下架房源（需求 6.4/6.6）。
     *
     * @param id      房源 ID
     * @param agentId 当前经纪人 ID（归属校验依据）
     * @return 下架后房源（状态"已下架"）
     */
    @PostMapping("/{id}/offline")
    public ApiResponse<Listing> offline(@PathVariable("id") Long id,
                                        @RequestParam("agentId") Long agentId) {
        return ApiResponse.success(agentListingService.offline(id, agentId));
    }

    /**
     * 本人房源分页列表（需求 6.5）。
     *
     * @param agentId 经纪人 ID
     * @param page    页号（默认 1）
     * @param size    每页条数（默认 20，范围 1–100）
     * @return 本人房源分页结果
     */
    @GetMapping
    public ApiResponse<PageResult<Listing>> listOwn(@RequestParam("agentId") Long agentId,
                                                    @RequestParam(value = "page", required = false) Integer page,
                                                    @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(agentListingService.listOwn(agentId, page, size));
    }
}
