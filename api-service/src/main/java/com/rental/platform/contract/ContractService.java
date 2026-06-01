package com.rental.platform.contract;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.contract.entity.Contract;
import com.rental.platform.contract.entity.ContractSign;
import com.rental.platform.contract.esign.EContractClient;
import com.rental.platform.contract.mapper.ContractMapper;
import com.rental.platform.contract.mapper.ContractSignMapper;

/**
 * 合同服务（ContractService / EContractService，需求 11/20）。
 *
 * <p>承载合同草稿生成、签署状态机推进、各方完成生效与归档、7 自然日失效、列表与归档查看/下载：</p>
 * <ul>
 *   <li><b>生成</b>（需求 11.4/20.1/20.2）：订单进入签约阶段 → 对接第三方签章生成草稿（失败不建记录），
 *       关联订单，置"待签署"，记录生成时间与 7 自然日签署有效期。</li>
 *   <li><b>签署</b>（需求 20.3）：记录签署人/时间/签章 → "已签署"；各方（{@value #REQUIRED_SIGNERS} 人）
 *       签署完成 → "已生效"并归档（需求 20.4）。</li>
 *   <li><b>失效</b>（需求 20.5）：生成起 7 自然日未完成签署 → "已失效"，拒绝后续签署。</li>
 *   <li><b>查询/下载</b>（需求 11.5/20.6/20.7）：合同分页列表；已归档合同查看/下载（权限校验）。</li>
 * </ul>
 */
@Service
public class ContractService {

    /** 各方签署完成所需的签署人数（承租人 + 出租方）。 */
    public static final int REQUIRED_SIGNERS = 2;

    /** 签署有效期：生成后 7 自然日（需求 20.5）。 */
    public static final java.time.Duration SIGN_VALIDITY = java.time.Duration.ofDays(7);

    private final ContractMapper contractMapper;
    private final ContractSignMapper contractSignMapper;
    private final EContractClient eContractClient;

    public ContractService(ContractMapper contractMapper,
                           ContractSignMapper contractSignMapper,
                           EContractClient eContractClient) {
        this.contractMapper = Objects.requireNonNull(contractMapper, "contractMapper 不能为空");
        this.contractSignMapper = Objects.requireNonNull(contractSignMapper, "contractSignMapper 不能为空");
        this.eContractClient = Objects.requireNonNull(eContractClient, "eContractClient 不能为空");
    }

    // ------------------------------------------------------------------
    // 生成草稿（需求 11.4/20.1/20.2）
    // ------------------------------------------------------------------

    /**
     * 订单进入签约阶段生成合同草稿：对接签章生成文件（失败不建记录），置"待签署"（需求 11.4/20.1/20.2）。
     *
     * @param orderId    关联订单 ID
     * @param templateId 合同模板 ID
     * @return 已生成的合同（状态"待签署"）
     */
    @Transactional
    public Contract generateDraft(Long orderId, String templateId) {
        // 先对接签章生成文件；失败抛异常 → 不建记录（需求 20.1）
        String fileUrl = eContractClient.generateContractFile(orderId, templateId);

        Contract contract = new Contract();
        contract.setOrderId(orderId);
        contract.setTemplateId(templateId);
        contract.setStatus(ContractStatus.PENDING_SIGN);
        contract.setFileUrl(fileUrl);
        LocalDateTime now = LocalDateTime.now();
        contract.setGenTime(now);
        contract.setSignDeadline(now.plus(SIGN_VALIDITY));
        contract.setCreatedAt(now);
        contract.setUpdatedAt(now);
        contractMapper.insert(contract);
        return contract;
    }

    // ------------------------------------------------------------------
    // 签署（需求 20.3/20.4）
    // ------------------------------------------------------------------

    /**
     * 签署合同：记录签署人/时间/签章 → "已签署"；各方完成 → "已生效"并归档（需求 20.3/20.4）。
     *
     * <p>若合同已失效或已为终止态则拒绝（需求 20.5）。每位签署人记录一条签署记录；当签署人数达到
     * {@value #REQUIRED_SIGNERS} 时，合同 已签署 → 已生效 → 已归档。</p>
     *
     * @param contractId 合同 ID
     * @param signerId   签署人标识
     * @param sealInfo   签章信息
     * @return 签署后的合同
     */
    @Transactional
    public Contract sign(Long contractId, Long signerId, String sealInfo) {
        Contract contract = requireContract(contractId);
        // 已失效/已生效/已归档不可再签署（需求 20.5）
        if (ContractStatus.EXPIRED.equals(contract.getStatus())
                || ContractStatus.EFFECTIVE.equals(contract.getStatus())
                || ContractStatus.ARCHIVED.equals(contract.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "合同当前状态不可签署");
        }

        // 记录签署
        ContractSign sign = new ContractSign();
        sign.setContractId(contractId);
        sign.setSignerId(signerId);
        sign.setSignTime(LocalDateTime.now());
        sign.setSealInfo(sealInfo);
        contractSignMapper.insert(sign);

        // 待签署 → 已签署（首次签署）
        if (ContractStatus.PENDING_SIGN.equals(contract.getStatus())) {
            ContractStateMachine.requireTransit(contract.getStatus(), ContractStatus.SIGNED);
            contract.setStatus(ContractStatus.SIGNED);
        }

        long signCount = countSigns(contractId);
        if (signCount >= REQUIRED_SIGNERS) {
            // 各方完成 → 已生效 → 已归档（需求 20.4）
            ContractStateMachine.requireTransit(contract.getStatus(), ContractStatus.EFFECTIVE);
            contract.setStatus(ContractStatus.EFFECTIVE);
            ContractStateMachine.requireTransit(contract.getStatus(), ContractStatus.ARCHIVED);
            contract.setStatus(ContractStatus.ARCHIVED);
            contract.setArchivedAt(LocalDateTime.now());
        }
        contract.setUpdatedAt(LocalDateTime.now());
        contractMapper.updateById(contract);
        return contract;
    }

    // ------------------------------------------------------------------
    // 失效（需求 20.5）
    // ------------------------------------------------------------------

    /**
     * 将生成起超过 7 自然日仍未完成签署（待签署/已签署）的合同置"已失效"（需求 20.5）。
     *
     * @param now 当前时刻（便于测试注入）
     * @return 本次失效处置的合同数量
     */
    @Transactional
    public int expireOverdueContracts(LocalDateTime now) {
        List<Contract> candidates = contractMapper.selectList(new LambdaQueryWrapper<Contract>()
                .in(Contract::getStatus, ContractStatus.PENDING_SIGN, ContractStatus.SIGNED)
                .isNotNull(Contract::getSignDeadline)
                .lt(Contract::getSignDeadline, now));
        int count = 0;
        for (Contract c : candidates) {
            ContractStateMachine.requireTransit(c.getStatus(), ContractStatus.EXPIRED);
            c.setStatus(ContractStatus.EXPIRED);
            c.setUpdatedAt(now);
            contractMapper.updateById(c);
            count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // 查询与下载（需求 11.5/20.6/20.7）
    // ------------------------------------------------------------------

    /**
     * 合同分页列表（需求 11.5），可按签署状态筛选，按创建时间倒序。
     *
     * @param status  状态筛选（{@code null} 不筛选）
     * @param rawPage 页号
     * @param rawSize 每页条数（≤100）
     * @return 合同分页结果
     */
    public PageResult<Contract> list(String status, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<Contract> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Contract> result = contractMapper.selectPage(page, new LambdaQueryWrapper<Contract>()
                .eq(status != null, Contract::getStatus, status)
                .orderByDesc(Contract::getCreatedAt)
                .orderByDesc(Contract::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 查看/下载已归档合同（需求 20.6/20.7）：仅"已归档"合同可下载，否则拒绝。
     *
     * @param contractId 合同 ID
     * @return 合同文件 URL
     */
    public String download(Long contractId) {
        Contract contract = requireContract(contractId);
        if (!ContractStatus.ARCHIVED.equals(contract.getStatus())) {
            throw new ForbiddenException("仅已归档合同可查看/下载");
        }
        return contract.getFileUrl();
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private Contract requireContract(Long contractId) {
        if (contractId == null) {
            throw new ResourceNotFoundException("合同不存在");
        }
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw new ResourceNotFoundException("合同不存在");
        }
        return contract;
    }

    private long countSigns(Long contractId) {
        Long count = contractSignMapper.selectCount(
                new LambdaQueryWrapper<ContractSign>().eq(ContractSign::getContractId, contractId));
        return count == null ? 0 : count;
    }
}
