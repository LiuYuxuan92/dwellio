package com.rental.platform.common.audit;

/**
 * 审计操作类型常量（generic，可被各领域复用）。
 *
 * <p>仅作为 {@code action} 字段的推荐取值，避免散落的魔法字符串；审计组件本身对 {@code action}
 * 不做枚举约束，调用方可按需扩展。覆盖需求 9.8（账户状态变更）、13.5（权限变更）、
 * 21.7（订单状态流转）三类典型场景。</p>
 *
 * <p>本类为不可实例化的常量持有类。</p>
 */
public final class AuditAction {

    /** 账户状态变更（启用/禁用等，需求 9.8）。 */
    public static final String ACCOUNT_STATUS_CHANGE = "ACCOUNT_STATUS_CHANGE";

    /** 权限变更（角色权限分配、用户-角色关联增减，需求 13.5）。 */
    public static final String PERMISSION_CHANGE = "PERMISSION_CHANGE";

    /** 订单状态流转（需求 21.7）。 */
    public static final String ORDER_TRANSITION = "ORDER_TRANSITION";

    private AuditAction() {
        throw new AssertionError("常量类禁止实例化");
    }
}
