package com.rental.platform.contract.esign;

/**
 * 第三方电子签章客户端抽象（EContractService，需求 20.1/20.2）。
 *
 * <p>将合同生成（模板 + 订单数据）与签章对接抽象化，使合同服务可在无外部签章渠道下完整运行与测试。
 * 默认提供 {@link StubEContractClient} 桩实现；生产可提供对接真实电子签章平台的实现覆盖之。</p>
 */
public interface EContractClient {

    /**
     * 依据模板与订单数据生成合同文件，返回文件 URL（需求 20.1，≤10s，失败抛异常不建记录）。
     *
     * @param orderId    订单 ID
     * @param templateId 合同模板 ID
     * @return 生成的合同文件 URL
     */
    String generateContractFile(Long orderId, String templateId);
}
