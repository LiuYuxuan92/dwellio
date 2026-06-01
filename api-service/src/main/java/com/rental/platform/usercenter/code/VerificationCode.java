package com.rental.platform.usercenter.code;

import java.time.Instant;
import java.util.Objects;

/**
 * 已下发的短信验证码记录（不可变值对象）。
 *
 * <p>承载验证码明文与其发送时刻，供服务层做"验证码一致性 + 有效期（300 秒）"判定（需求 1.4）。
 * 该对象仅在服务端短时驻留（随 {@link VerificationCodeStore} 的 TTL 过期），不持久化、不入审计日志，
 * 且<b>严禁</b>随响应返回或写入日志（安全约束：不泄露验证码）。</p>
 *
 * @param code     6 位数字验证码明文
 * @param issuedAt 验证码发送时刻（用于 300 秒有效期判定）
 */
public record VerificationCode(String code, Instant issuedAt) {

    /**
     * 紧凑构造器：校验必填项。
     */
    public VerificationCode {
        Objects.requireNonNull(code, "code 不能为空");
        Objects.requireNonNull(issuedAt, "issuedAt 不能为空");
    }
}
