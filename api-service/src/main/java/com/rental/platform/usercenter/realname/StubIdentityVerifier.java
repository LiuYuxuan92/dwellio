package com.rental.platform.usercenter.realname;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import com.rental.platform.usercenter.validation.UserCenterValidators;

/**
 * {@link IdentityVerifier} 的桩实现：基于格式与姓名合法性判定一致性，<b>不发起任何外部核验调用</b>。
 *
 * <p>实现本平台约定的一致性规则（见 {@link IdentityVerifier} 文档）：身份证号为 18 位合法格式且姓名
 * 非空白、长度合法（1–50 字符）即视为一致。委托
 * {@link UserCenterValidators#canVerifyRealname(String, String)} 完成判定，确保与属性测试（Property 3）
 * 的充要条件一致。</p>
 *
 * <p>以 {@code @ConditionalOnMissingBean} 装配：生产可提供对接真实实名核验 API 的实现覆盖之。</p>
 */
@Component
@ConditionalOnMissingBean(IdentityVerifier.class)
public class StubIdentityVerifier implements IdentityVerifier {

    @Override
    public boolean isConsistent(String idCard, String name) {
        return UserCenterValidators.canVerifyRealname(idCard, name);
    }
}
