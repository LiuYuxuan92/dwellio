package com.rental.platform.analytics.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.analytics.AnalyticsService;
import com.rental.platform.analytics.StatResult;
import com.rental.platform.analytics.StatRow;
import com.rental.platform.analytics.TimeGranularity;
import com.rental.platform.common.web.ApiResponse;

/**
 * 多维度统计控制器（需求 15），暴露以下端点：
 *
 * <table border="1">
 *   <caption>统计端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /admin/analytics/time}</td><td>时间维度（日/周/月）</td><td>15.1/15.2</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/analytics/region}</td><td>区域维度（金额降序）</td><td>15.3</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/analytics/agent}</td><td>经纪人维度</td><td>15.4</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/analytics/export}</td><td>导出（与查询一致，≤100万行）</td><td>15.7/15.8</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/admin/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    /** 时间维度统计（需求 15.1/15.2）。 */
    @PostMapping("/time")
    public ApiResponse<StatResult> byTime(
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(value = "granularity", required = false) String granularity) {
        return ApiResponse.success(
                analyticsService.byTime(start, end, TimeGranularity.fromNullable(granularity)));
    }

    /** 区域维度统计（需求 15.3）。 */
    @PostMapping("/region")
    public ApiResponse<StatResult> byRegion(
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ApiResponse.success(analyticsService.byRegion(start, end));
    }

    /** 经纪人维度统计（需求 15.4）。 */
    @PostMapping("/agent")
    public ApiResponse<StatResult> byAgent(
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(value = "dimension", required = false) String dimension) {
        return ApiResponse.success(analyticsService.byAgent(start, end));
    }

    /**
     * 导出当前统计结果（需求 15.7/15.8）。先按维度查询，再导出，保证导出内容与查询一致。
     */
    @PostMapping("/export")
    public ApiResponse<List<StatRow>> export(
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(value = "dimension", required = false) String dimension,
            @RequestParam(value = "granularity", required = false) String granularity) {
        StatResult result;
        if ("region".equalsIgnoreCase(dimension)) {
            result = analyticsService.byRegion(start, end);
        } else if ("agent".equalsIgnoreCase(dimension)) {
            result = analyticsService.byAgent(start, end);
        } else {
            result = analyticsService.byTime(start, end, TimeGranularity.fromNullable(granularity));
        }
        return ApiResponse.success(analyticsService.export(result));
    }
}
