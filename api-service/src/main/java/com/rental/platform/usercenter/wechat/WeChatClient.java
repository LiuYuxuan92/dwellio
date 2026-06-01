package com.rental.platform.usercenter.wechat;

/**
 * 微信授权登录客户端抽象：将微信授权码（{@code code}）兑换为用户唯一标识（{@code openid}）。
 *
 * <p>真实微信小程序登录通过 {@code code2Session} 接口以 {@code code} 换取 {@code openid}/{@code session_key}。
 * 为保证用户中心可在<b>无外部网络/无真实微信凭证</b>的前提下完整运行与测试（需求 1.1/1.2、设计「Testing
 * Strategy - PBT 不适用部分的替代策略」），本接口将该兑换过程抽象化：</p>
 * <ul>
 *   <li>默认提供 {@link StubWeChatClient} 桩实现——以确定性方式从 {@code code} 派生 {@code openid}，
 *       <b>绝不</b>发起真实微信网络调用；</li>
 *   <li>生产部署时可替换为对接微信开放平台 {@code code2Session} 的实现（提供同名 Bean 覆盖默认桩）。</li>
 * </ul>
 *
 * <h2>失败语义（需求 1.2）</h2>
 * <p>当授权码为空白或被判定为无效（如承租人拒绝授权）时，实现应抛出 {@link WeChatAuthException}，
 * 由服务层据此返回错误且<b>不创建账户、不签发令牌</b>。</p>
 */
public interface WeChatClient {

    /**
     * 以微信授权码兑换 {@code openid}。
     *
     * @param code 微信授权登录码（{@code wx.login} 返回的临时 code），不能为空白
     * @return 与该用户对应、稳定唯一的 {@code openid}
     * @throws WeChatAuthException 当授权码为空白或无效（授权失败/拒绝授权）时
     */
    String exchangeOpenid(String code);
}
