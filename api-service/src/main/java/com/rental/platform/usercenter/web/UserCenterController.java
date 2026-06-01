package com.rental.platform.usercenter.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.usercenter.UserCenterService;
import com.rental.platform.usercenter.dto.BindPhoneRequest;
import com.rental.platform.usercenter.dto.RealnameRequest;
import com.rental.platform.usercenter.dto.TenantProfileView;
import com.rental.platform.usercenter.dto.UpdateProfileRequest;
import com.rental.platform.usercenter.dto.WxLoginRequest;
import com.rental.platform.usercenter.dto.WxLoginResult;

import jakarta.validation.Valid;

/**
 * 承租人用户中心控制器（需求 1.1–1.11），暴露以下端点：
 *
 * <table border="1">
 *   <caption>用户中心端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /user/wx-login}</td><td>微信授权登录（建/返账户 + 签发 7 天令牌）</td><td>1.1/1.2</td></tr>
 *   <tr><td>POST</td><td>{@code /user/bind-phone}</td><td>手机号绑定（11 位 + 6 位验证码 + 300s）</td><td>1.3/1.4/1.5</td></tr>
 *   <tr><td>PUT</td><td>{@code /user/profile}</td><td>资料更新（昵称/头像/联系方式）</td><td>1.6</td></tr>
 *   <tr><td>POST</td><td>{@code /user/realname}</td><td>实名认证（18 位身份证 + 姓名一致）</td><td>1.10/1.11</td></tr>
 * </table>
 *
 * <p>统一返回 {@link ApiResponse} 包络；校验失败/授权失败/资源缺失由全局异常处理器映射为
 * 400/422/404。业务逻辑全部下沉到 {@link UserCenterService}，控制器仅负责入参绑定与响应封装。</p>
 */
@RestController
@RequestMapping("/user")
public class UserCenterController {

    private final UserCenterService userCenterService;

    public UserCenterController(UserCenterService userCenterService) {
        this.userCenterService = userCenterService;
    }

    /**
     * 微信授权登录（需求 1.1/1.2）。
     *
     * @param request 微信登录请求（授权码）
     * @return 登录结果（令牌 + 脱敏资料 + 是否新建账户）
     */
    @PostMapping("/wx-login")
    public ApiResponse<WxLoginResult> wxLogin(@Valid @RequestBody WxLoginRequest request) {
        return ApiResponse.success(userCenterService.wxLogin(request));
    }

    /**
     * 手机号绑定（需求 1.3/1.4/1.5）。
     *
     * @param request 绑定请求（承租人 ID、手机号、验证码）
     * @return 绑定后的脱敏资料视图
     */
    @PostMapping("/bind-phone")
    public ApiResponse<TenantProfileView> bindPhone(@Valid @RequestBody BindPhoneRequest request) {
        return ApiResponse.success(userCenterService.bindPhone(request));
    }

    /**
     * 资料更新（需求 1.6）。
     *
     * @param request 资料更新请求
     * @return 更新后的脱敏资料视图
     */
    @PutMapping("/profile")
    public ApiResponse<TenantProfileView> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.success(userCenterService.updateProfile(request));
    }

    /**
     * 实名认证（需求 1.10/1.11）。
     *
     * @param request 实名认证请求（承租人 ID、姓名、身份证号）
     * @return 实名后的脱敏资料视图
     */
    @PostMapping("/realname")
    public ApiResponse<TenantProfileView> verifyRealname(@Valid @RequestBody RealnameRequest request) {
        return ApiResponse.success(userCenterService.verifyRealname(request));
    }
}
