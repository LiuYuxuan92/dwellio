package com.rental.platform.contract.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.contract.ContractService;
import com.rental.platform.contract.entity.Contract;

/**
 * 合同控制器（需求 11/20），暴露以下端点：
 *
 * <table border="1">
 *   <caption>合同端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /contracts/draft}</td><td>订单进入签约生成草稿</td><td>11.4/20.1</td></tr>
 *   <tr><td>POST</td><td>{@code /contracts/{id}/sign}</td><td>签署（各方完成→生效归档）</td><td>20.3/20.4</td></tr>
 *   <tr><td>GET</td><td>{@code /admin/contracts}</td><td>合同分页列表</td><td>11.5</td></tr>
 *   <tr><td>GET</td><td>{@code /contracts/{id}/download}</td><td>已归档合同查看/下载</td><td>20.6/20.7</td></tr>
 * </table>
 */
@RestController
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    /** 生成合同草稿（需求 11.4/20.1）。 */
    @PostMapping("/contracts/draft")
    public ApiResponse<Contract> draft(@RequestBody DraftBody body) {
        return ApiResponse.success(contractService.generateDraft(body.getOrderId(), body.getTemplateId()));
    }

    /** 签署合同（需求 20.3/20.4）。 */
    @PostMapping("/contracts/{id}/sign")
    public ApiResponse<Contract> sign(@PathVariable("id") Long id, @RequestBody SignBody body) {
        return ApiResponse.success(contractService.sign(id, body.getSignerId(), body.getSealInfo()));
    }

    /** 合同分页列表（需求 11.5）。 */
    @GetMapping("/admin/contracts")
    public ApiResponse<PageResult<Contract>> list(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        return ApiResponse.success(contractService.list(status, page, size));
    }

    /** 已归档合同查看/下载（需求 20.6/20.7）。 */
    @GetMapping("/contracts/{id}/download")
    public ApiResponse<String> download(@PathVariable("id") Long id) {
        return ApiResponse.success(contractService.download(id));
    }

    /** 生成草稿请求体。 */
    public static class DraftBody {
        private Long orderId;
        private String templateId;

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }

        public String getTemplateId() {
            return templateId;
        }

        public void setTemplateId(String templateId) {
            this.templateId = templateId;
        }
    }

    /** 签署请求体。 */
    public static class SignBody {
        private Long signerId;
        private String sealInfo;

        public Long getSignerId() {
            return signerId;
        }

        public void setSignerId(Long signerId) {
            this.signerId = signerId;
        }

        public String getSealInfo() {
            return sealInfo;
        }

        public void setSealInfo(String sealInfo) {
            this.sealInfo = sealInfo;
        }
    }
}
