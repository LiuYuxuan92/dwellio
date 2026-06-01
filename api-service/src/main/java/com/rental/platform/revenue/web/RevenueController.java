package com.rental.platform.revenue.web;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.revenue.RevenueService;
import com.rental.platform.revenue.RevenueSummary;
import com.rental.platform.revenue.entity.RevenueCategory;

/**
 * 收益核算控制器（需求 23），暴露以下端点：
 *
 * <table border="1">
 *   <caption>收益端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>GET</td><td>{@code /admin/revenue/summary}</td><td>按盈利项分类汇总（各项之和=总收入）</td><td>23.6</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/revenue/categories}</td><td>新增盈利项类别（历史不变）</td><td>23.7</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/admin/revenue")
public class RevenueController {

    private final RevenueService revenueService;

    public RevenueController(RevenueService revenueService) {
        this.revenueService = revenueService;
    }

    /** 按盈利项分类汇总（需求 23.6）。 */
    @GetMapping("/summary")
    public ApiResponse<RevenueSummary> summary(
            @RequestParam(value = "start", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(value = "end", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(revenueService.summarize(start, end));
    }

    /** 新增盈利项类别（需求 23.7）。 */
    @PostMapping("/categories")
    public ApiResponse<RevenueCategory> addCategory(@RequestParam("name") String name) {
        return ApiResponse.success(revenueService.addCategory(name));
    }
}
