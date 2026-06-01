package com.rental.platform.commission.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.commission.CommissionService;
import com.rental.platform.commission.entity.Commission;
import com.rental.platform.commission.entity.SettlementSheet;
import com.rental.platform.common.web.ApiResponse;

/**
 * 佣金与结算控制器（需求 8/16/22），暴露以下端点：
 *
 * <table border="1">
 *   <caption>佣金/结算端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>GET</td><td>{@code /agent/commissions}</td><td>经纪人佣金明细</td><td>8.6</td></tr>
 *   <tr><td>GET</td><td>{@code /agent/commissions/summary}</td><td>待结算+累计已结算汇总</td><td>8.7</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/settlements}</td><td>按周期生成结算单</td><td>16.1/22.2</td></tr>
 *   <tr><td>POST</td><td>{@code /admin/settlements/{id}/payout}</td><td>确认发放（含记账，失败回滚）</td><td>16.3/16.4</td></tr>
 *   <tr><td>GET</td><td>{@code /admin/settlements}</td><td>结算单列表+状态</td><td>16.7</td></tr>
 * </table>
 */
@RestController
public class CommissionController {

    private final CommissionService commissionService;

    public CommissionController(CommissionService commissionService) {
        this.commissionService = commissionService;
    }

    /** 经纪人佣金明细（需求 8.6）。 */
    @GetMapping("/agent/commissions")
    public ApiResponse<List<Commission>> listByAgent(@RequestParam("agentId") Long agentId) {
        return ApiResponse.success(commissionService.listByAgent(agentId));
    }

    /** 经纪人佣金汇总（需求 8.7）。 */
    @GetMapping("/agent/commissions/summary")
    public ApiResponse<CommissionService.CommissionSummary> summary(@RequestParam("agentId") Long agentId) {
        return ApiResponse.success(commissionService.summary(agentId));
    }

    /** 按周期生成结算单（需求 16.1/22.2）。 */
    @PostMapping("/admin/settlements")
    public ApiResponse<List<SettlementSheet>> generate(@RequestParam("period") String period) {
        return ApiResponse.success(commissionService.generateSettlements(period));
    }

    /** 确认发放结算单（需求 16.3/16.4）。 */
    @PostMapping("/admin/settlements/{id}/payout")
    public ApiResponse<SettlementSheet> payout(@PathVariable("id") Long id) {
        return ApiResponse.success(commissionService.payout(id));
    }

    /** 结算单列表（需求 16.7）。 */
    @GetMapping("/admin/settlements")
    public ApiResponse<List<SettlementSheet>> list(
            @RequestParam(value = "status", required = false) String status) {
        return ApiResponse.success(commissionService.listSettlements(status));
    }
}
