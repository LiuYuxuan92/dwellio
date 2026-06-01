package com.rental.platform.usercenter.realname;

/**
 * 实名身份核验抽象：判定身份证号与姓名是否"一致"（需求 1.10/1.11）。
 *
 * <p>真实场景下"身份证号与姓名一致"需对接公安部/第三方实名核验 API。平台无该外部能力，故将一致性
 * 判定抽象化，并提供默认桩实现 {@link StubIdentityVerifier}。</p>
 *
 * <h2>一致性规则（本平台明确约定）</h2>
 * <p>在无外部身份核验 API 的前提下，本设计将"与姓名一致"建模为：</p>
 * <ol>
 *   <li>身份证号通过 18 位合法格式校验（17 位数字 + 合法校验码）；</li>
 *   <li>姓名非空白且长度合法（1–50 字符）。</li>
 * </ol>
 * <p>二者同时满足即视为"一致"。该规则与
 * {@link com.rental.platform.usercenter.validation.UserCenterValidators#canVerifyRealname(String, String)}
 * 保持一致，确保属性测试（Property 3）与运行期行为统一。生产部署时可替换为对接真实核验 API 的实现，
 * 以"证件号 + 姓名"向上游查询并返回真实一致性结果。</p>
 */
public interface IdentityVerifier {

    /**
     * 判定身份证号与姓名是否一致。
     *
     * @param idCard 身份证号
     * @param name   姓名
     * @return 一致返回 {@code true}，否则 {@code false}
     */
    boolean isConsistent(String idCard, String name);
}
