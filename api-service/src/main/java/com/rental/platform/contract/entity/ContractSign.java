package com.rental.platform.contract.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 合同签署记录实体，对应表 {@code contract_sign}（需求 20.3）。
 *
 * <p>记录签署人、签署时间与签章信息。</p>
 */
@TableName("contract_sign")
public class ContractSign {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 合同 ID。 */
    private Long contractId;

    /** 签署人标识。 */
    private Long signerId;

    /** 签署时间。 */
    private LocalDateTime signTime;

    /** 签章信息。 */
    private String sealInfo;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getContractId() {
        return contractId;
    }

    public void setContractId(Long contractId) {
        this.contractId = contractId;
    }

    public Long getSignerId() {
        return signerId;
    }

    public void setSignerId(Long signerId) {
        this.signerId = signerId;
    }

    public LocalDateTime getSignTime() {
        return signTime;
    }

    public void setSignTime(LocalDateTime signTime) {
        this.signTime = signTime;
    }

    public String getSealInfo() {
        return sealInfo;
    }

    public void setSealInfo(String sealInfo) {
        this.sealInfo = sealInfo;
    }
}
