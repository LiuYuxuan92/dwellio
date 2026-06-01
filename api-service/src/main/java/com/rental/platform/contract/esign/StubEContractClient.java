package com.rental.platform.contract.esign;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * {@link EContractClient} 的桩实现：确定性生成合同文件 URL，<b>不发起真实签章渠道调用</b>。
 *
 * <p>用途（需求 20.1、设计「Testing Strategy」）：使合同端点在无外部依赖下可端到端运行与测试。
 * 以 {@code @ConditionalOnMissingBean} 装配，生产可提供对接真实电子签章平台的实现覆盖之。</p>
 */
@Component
@ConditionalOnMissingBean(EContractClient.class)
public class StubEContractClient implements EContractClient {

    @Override
    public String generateContractFile(Long orderId, String templateId) {
        return "https://contract.local/" + templateId + "/" + orderId + ".pdf";
    }
}
