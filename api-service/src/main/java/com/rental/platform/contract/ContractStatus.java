package com.rental.platform.contract;

/**
 * 合同状态（ContractService 全域共享，需求 20）。
 *
 * <p>状态机：</p>
 * <pre>
 * 待签署 → 已签署 → 已生效 → 已归档
 * 待签署/已签署 →(生成后7自然日未签署完成)→ 已失效
 * </pre>
 */
public final class ContractStatus {

    /** 待签署（草稿生成后初始态）。 */
    public static final String PENDING_SIGN = "PENDING_SIGN";

    /** 已签署（已有签署记录但未全部完成）。 */
    public static final String SIGNED = "SIGNED";

    /** 已生效（各方签署完成）。 */
    public static final String EFFECTIVE = "EFFECTIVE";

    /** 已归档（生效后归档，可查看/下载）。 */
    public static final String ARCHIVED = "ARCHIVED";

    /** 已失效（生成后 7 自然日未完成签署）。 */
    public static final String EXPIRED = "EXPIRED";

    private ContractStatus() {
        throw new AssertionError("常量类禁止实例化");
    }
}
