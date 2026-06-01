package com.rental.platform.usercenter.dto;

import com.rental.platform.common.security.MaskUtil;
import com.rental.platform.usercenter.entity.Tenant;

/**
 * 承租人资料视图（对外返回对象，敏感字段已脱敏）。
 *
 * <p>用于资料更新（需求 1.6）、手机号绑定、实名认证等接口的响应体。手机号与身份证号在返回前经
 * {@link MaskUtil} 脱敏（手机号保留前 3 后 4、身份证保留前 1 后 1，需求 26.4），真实姓名仅保留姓氏、
 * 其余掩码，<b>绝不</b>返回任何敏感字段明文（安全约束）。</p>
 *
 * @param id               承租人 ID
 * @param openid           微信 openid
 * @param nickname         昵称
 * @param avatarUrl        头像 URL
 * @param phoneMasked      脱敏后的手机号（未绑定时为 {@code null}）
 * @param realnameMasked   脱敏后的真实姓名（未实名时为 {@code null}）
 * @param idCardMasked     脱敏后的身份证号（未实名时为 {@code null}）
 * @param realnameVerified 是否已实名
 * @param status           账户状态（ACTIVE/DISABLED）
 */
public record TenantProfileView(
        Long id,
        String openid,
        String nickname,
        String avatarUrl,
        String phoneMasked,
        String realnameMasked,
        String idCardMasked,
        boolean realnameVerified,
        String status) {

    /**
     * 由承租人实体与已解密的敏感字段明文构造脱敏视图。
     *
     * <p>调用方负责在持有 {@link com.rental.platform.common.security.FieldCipher} 的上下文中解密密文列，
     * 并将明文传入此处统一脱敏，避免明文在响应链路上扩散。</p>
     *
     * @param tenant       承租人实体
     * @param phonePlain   手机号明文（可为 {@code null}）
     * @param realnamePlain 真实姓名明文（可为 {@code null}）
     * @param idCardPlain  身份证号明文（可为 {@code null}）
     * @return 脱敏后的资料视图
     */
    public static TenantProfileView of(Tenant tenant, String phonePlain,
                                       String realnamePlain, String idCardPlain) {
        return new TenantProfileView(
                tenant.getId(),
                tenant.getOpenid(),
                tenant.getNickname(),
                tenant.getAvatarUrl(),
                phonePlain == null ? null : MaskUtil.maskPhone(phonePlain),
                realnamePlain == null ? null : maskName(realnamePlain),
                idCardPlain == null ? null : MaskUtil.maskIdCard(idCardPlain),
                Boolean.TRUE.equals(tenant.getRealnameVerified()),
                tenant.getStatus());
    }

    /**
     * 姓名脱敏：保留首字（姓），其余以掩码字符替代，长度不变。
     *
     * @param name 姓名明文
     * @return 脱敏后的姓名
     */
    private static String maskName(String name) {
        return MaskUtil.mask(name, 1, 0, MaskUtil.MASK_CHAR);
    }
}
