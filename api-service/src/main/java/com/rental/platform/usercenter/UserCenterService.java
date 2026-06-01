package com.rental.platform.usercenter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.auth.AuthService;
import com.rental.platform.common.audit.AuditService;
import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.security.FieldCipher;
import com.rental.platform.usercenter.code.VerificationCode;
import com.rental.platform.usercenter.code.VerificationCodeStore;
import com.rental.platform.usercenter.dto.BindPhoneRequest;
import com.rental.platform.usercenter.dto.RealnameRequest;
import com.rental.platform.usercenter.dto.TenantProfileView;
import com.rental.platform.usercenter.dto.UpdateProfileRequest;
import com.rental.platform.usercenter.dto.WxLoginRequest;
import com.rental.platform.usercenter.dto.WxLoginResult;
import com.rental.platform.usercenter.entity.Tenant;
import com.rental.platform.usercenter.mapper.TenantMapper;
import com.rental.platform.usercenter.realname.IdentityVerifier;
import com.rental.platform.usercenter.validation.UserCenterValidators;
import com.rental.platform.usercenter.wechat.WeChatClient;

/**
 * 承租人用户中心编排服务（UserCenter）。
 *
 * <p>串联微信授权登录、手机号绑定、资料更新与实名认证四条用户中心核心流程（需求 1.1/1.2/1.3/1.4/1.6/1.10/1.11），
 * 复用任务 1–4 的基础设施：</p>
 * <ul>
 *   <li>{@link AuthService}：签发 7 天承租人令牌（需求 1.1）、验证码错误锁定（需求 1.5）；</li>
 *   <li>{@link WeChatClient}：以授权码兑换 openid（需求 1.1/1.2）；</li>
 *   <li>{@link VerificationCodeStore}：短信验证码下发与 300 秒有效期判定（需求 1.3/1.4）；</li>
 *   <li>{@link UserCenterValidators}：纯校验逻辑（手机号/验证码/实名/资料，Property 1/3）；</li>
 *   <li>{@link IdentityVerifier}：实名一致性判定（需求 1.10/1.11）；</li>
 *   <li>{@link FieldCipher}：手机号/姓名/身份证号落库加密（需求 26.3），输出经
 *       {@link TenantProfileView} 脱敏（需求 26.4）；</li>
 *   <li>{@link AuditService}：实名/资料变更写 append-only 审计（需求 9.8 复用）。</li>
 * </ul>
 *
 * <p>所有写操作在单一事务内完成；校验失败抛 {@link ValidationException}（HTTP 400）并保留承租人输入
 * （不改动持久态），授权失败由 {@link WeChatClient} 抛业务异常且不创建账户/不签发令牌（需求 1.2）。</p>
 */
@Service
public class UserCenterService {

    /** 账户状态：正常。 */
    public static final String STATUS_ACTIVE = "ACTIVE";

    private final TenantMapper tenantMapper;
    private final AuthService authService;
    private final WeChatClient weChatClient;
    private final VerificationCodeStore verificationCodeStore;
    private final IdentityVerifier identityVerifier;
    private final FieldCipher fieldCipher;
    private final AuditService auditService;

    public UserCenterService(TenantMapper tenantMapper,
                             AuthService authService,
                             WeChatClient weChatClient,
                             VerificationCodeStore verificationCodeStore,
                             IdentityVerifier identityVerifier,
                             FieldCipher fieldCipher,
                             AuditService auditService) {
        this.tenantMapper = Objects.requireNonNull(tenantMapper, "tenantMapper 不能为空");
        this.authService = Objects.requireNonNull(authService, "authService 不能为空");
        this.weChatClient = Objects.requireNonNull(weChatClient, "weChatClient 不能为空");
        this.verificationCodeStore = Objects.requireNonNull(verificationCodeStore, "verificationCodeStore 不能为空");
        this.identityVerifier = Objects.requireNonNull(identityVerifier, "identityVerifier 不能为空");
        this.fieldCipher = Objects.requireNonNull(fieldCipher, "fieldCipher 不能为空");
        this.auditService = Objects.requireNonNull(auditService, "auditService 不能为空");
    }

    // ------------------------------------------------------------------
    // 微信授权登录（需求 1.1/1.2）
    // ------------------------------------------------------------------

    /**
     * 微信授权登录：以授权码兑换 openid，创建或返回对应承租人账户并签发 7 天令牌（需求 1.1）。
     *
     * <p>授权失败（{@link WeChatClient#exchangeOpenid} 抛
     * {@link com.rental.platform.usercenter.wechat.WeChatAuthException}）时不创建账户、不签发令牌（需求 1.2）。
     * 同一用户（同一 openid）重复登录返回既有账户，不重复建号。</p>
     *
     * @param request 微信登录请求（含授权码）
     * @return 登录结果（令牌 + 脱敏资料 + 是否新建）
     */
    @Transactional
    public WxLoginResult wxLogin(WxLoginRequest request) {
        Objects.requireNonNull(request, "登录请求不能为空");
        // 兑换 openid；失败抛 WeChatAuthException，事务回滚、不建号（需求 1.2）
        String openid = weChatClient.exchangeOpenid(request.code());

        Tenant tenant = tenantMapper.selectOne(
                new LambdaQueryWrapper<Tenant>().eq(Tenant::getOpenid, openid));
        boolean newlyCreated = false;
        if (tenant == null) {
            tenant = new Tenant();
            tenant.setOpenid(openid);
            tenant.setStatus(STATUS_ACTIVE);
            tenant.setRealnameVerified(false);
            LocalDateTime now = LocalDateTime.now();
            tenant.setCreatedAt(now);
            tenant.setUpdatedAt(now);
            tenantMapper.insert(tenant);
            newlyCreated = true;
        }

        String token = authService.issueTenantToken(tenant.getId());
        return new WxLoginResult(token, toView(tenant), newlyCreated);
    }

    // ------------------------------------------------------------------
    // 手机号绑定（需求 1.3/1.4/1.5）
    // ------------------------------------------------------------------

    /**
     * 绑定手机号：校验 11 位格式 + 6 位验证码 + 300 秒有效期 + 验证码一致（需求 1.3/1.4）。
     *
     * <p>处理流程：</p>
     * <ol>
     *   <li>验证码错误锁定前置检查（需求 1.5）：手机号若处于锁定期直接拒绝；</li>
     *   <li>格式校验：手机号非 11 位或验证码非 6 位数字 → 拒绝（{@link ValidationException}），保留输入；</li>
     *   <li>取出已下发验证码：不存在/已过期（超 300 秒）→ 记一次失败并拒绝，保留输入；</li>
     *   <li>验证码不一致 → 记一次失败并拒绝，保留输入（需求 1.4）；</li>
     *   <li>全部通过 → 加密落库手机号、清除验证码、重置失败计数。</li>
     * </ol>
     *
     * @param request 绑定请求（承租人 ID、手机号、验证码）
     * @return 绑定成功后的脱敏资料视图
     */
    @Transactional
    public TenantProfileView bindPhone(BindPhoneRequest request) {
        Objects.requireNonNull(request, "绑定请求不能为空");
        String phone = request.phone();
        String code = request.code();

        // 需求 1.5：验证码错误锁定期内直接拒绝
        authService.ensureCodeVerifyAllowed(phone);

        // 需求 1.3：格式校验（保留输入，不改动持久态）
        if (!UserCenterValidators.isPhoneFormatValid(phone)) {
            throw new ValidationException("手机号格式无效：须为 11 位数字且以 1 开头");
        }
        if (!UserCenterValidators.isSmsCodeFormatValid(code)) {
            throw new ValidationException("验证码格式无效：须为 6 位数字");
        }

        Tenant tenant = requireTenant(request.tenantId());

        VerificationCode issued = verificationCodeStore.find(phone);
        // 需求 1.4：验证码不存在或已过期（超 300 秒）→ 计失败并拒绝，保留输入
        if (issued == null
                || !UserCenterValidators.isCodeWithinValidity(issued.issuedAt(), Instant.now())) {
            authService.recordCodeFailure(phone);
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "验证码已失效，请重新获取");
        }
        // 需求 1.4：验证码错误 → 计失败并拒绝，保留输入
        if (!issued.code().equals(code)) {
            authService.recordCodeFailure(phone);
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "验证码错误");
        }

        // 全部通过：加密落库手机号（需求 26.3），清除验证码防重放，重置失败计数
        tenant.setPhone(fieldCipher.encrypt(phone));
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);
        verificationCodeStore.clear(phone);
        authService.resetCodeFailures(phone);

        return toView(tenant, phone, null, null);
    }

    // ------------------------------------------------------------------
    // 资料更新（需求 1.6）
    // ------------------------------------------------------------------

    /**
     * 更新承租人资料：昵称 1–20 字符、头像 ≤5MB、联系方式 11 位手机号（需求 1.6）。
     *
     * <p>部分更新语义：请求中为 {@code null} 的字段不更新。任一提供的字段校验失败即整体拒绝
     * （{@link ValidationException}），不改动持久态、保留承租人原有资料。</p>
     *
     * @param request 资料更新请求
     * @return 更新后的脱敏资料视图
     */
    @Transactional
    public TenantProfileView updateProfile(UpdateProfileRequest request) {
        Objects.requireNonNull(request, "资料更新请求不能为空");
        Tenant tenant = requireTenant(request.tenantId());

        if (request.nickname() != null) {
            if (!UserCenterValidators.isNicknameValid(request.nickname())) {
                throw new ValidationException("昵称长度无效：须为 1–20 字符");
            }
        }
        if (request.avatarUrl() != null) {
            long bytes = request.avatarBytes() == null ? 0L : request.avatarBytes();
            if (!UserCenterValidators.isAvatarSizeValid(bytes)) {
                throw new ValidationException("头像大小无效：不得超过 5MB");
            }
        }
        if (request.contact() != null && !UserCenterValidators.isPhoneFormatValid(request.contact())) {
            throw new ValidationException("联系方式格式无效：须为 11 位手机号");
        }

        String beforeNickname = tenant.getNickname();
        if (request.nickname() != null) {
            tenant.setNickname(request.nickname());
        }
        if (request.avatarUrl() != null) {
            tenant.setAvatarUrl(request.avatarUrl());
        }
        if (request.contact() != null) {
            // 联系方式作为手机号加密落库（需求 26.3）
            tenant.setPhone(fieldCipher.encrypt(request.contact()));
        }
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);

        // 资料变更写 append-only 审计（复用账户变更审计动作）
        auditService.append(tenant.getId(),
                com.rental.platform.common.audit.AuditAction.ACCOUNT_STATUS_CHANGE,
                "tenant:" + tenant.getId(),
                "nickname=" + beforeNickname,
                "nickname=" + tenant.getNickname());

        String contactPlain = request.contact() != null ? request.contact() : null;
        return toView(tenant, contactPlain, null, null);
    }

    // ------------------------------------------------------------------
    // 实名认证（需求 1.10/1.11）
    // ------------------------------------------------------------------

    /**
     * 实名认证：身份证 18 位合法格式 + 与姓名一致才标记已实名（需求 1.10/1.11）。
     *
     * <p>校验不通过（格式非法或不一致）则不标记实名、不改动持久态（{@link ValidationException}）。
     * 通过后加密落库姓名与身份证号（需求 26.3），置 {@code realnameVerified=true}，并写实名审计。</p>
     *
     * @param request 实名认证请求（承租人 ID、姓名、身份证号）
     * @return 实名后的脱敏资料视图
     */
    @Transactional
    public TenantProfileView verifyRealname(RealnameRequest request) {
        Objects.requireNonNull(request, "实名认证请求不能为空");
        String name = request.name();
        String idCard = request.idCard();

        // 需求 1.10：18 位合法格式校验
        if (!UserCenterValidators.isIdCardFormatValid(idCard)) {
            throw new ValidationException("身份证号格式无效：须为 18 位合法身份证号");
        }
        if (!UserCenterValidators.isRealnameValid(name)) {
            throw new ValidationException("姓名无效：须为 1–50 字符");
        }
        // 需求 1.11：身份证与姓名一致性判定
        if (!identityVerifier.isConsistent(idCard, name)) {
            throw new BusinessException(ErrorCode.BUSINESS_PRECONDITION, "实名信息不一致，认证失败");
        }

        Tenant tenant = requireTenant(request.tenantId());
        boolean before = Boolean.TRUE.equals(tenant.getRealnameVerified());

        tenant.setRealname(fieldCipher.encrypt(name.trim()));
        tenant.setIdCard(fieldCipher.encrypt(idCard));
        tenant.setRealnameVerified(true);
        tenant.setUpdatedAt(LocalDateTime.now());
        tenantMapper.updateById(tenant);

        auditService.append(tenant.getId(),
                com.rental.platform.common.audit.AuditAction.ACCOUNT_STATUS_CHANGE,
                "tenant-realname:" + tenant.getId(),
                "realnameVerified=" + before,
                "realnameVerified=true");

        return toView(tenant, null, name.trim(), idCard);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /** 按 ID 取承租人，不存在抛 404。 */
    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new ResourceNotFoundException("承租人不存在");
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new ResourceNotFoundException("承租人不存在");
        }
        return tenant;
    }

    /** 解密敏感字段后构造脱敏视图（用于登录返回既有账户）。 */
    private TenantProfileView toView(Tenant tenant) {
        String phonePlain = tenant.getPhone() == null ? null : fieldCipher.decrypt(tenant.getPhone());
        String realnamePlain = tenant.getRealname() == null ? null : fieldCipher.decrypt(tenant.getRealname());
        String idCardPlain = tenant.getIdCard() == null ? null : fieldCipher.decrypt(tenant.getIdCard());
        return TenantProfileView.of(tenant, phonePlain, realnamePlain, idCardPlain);
    }

    /** 以已知明文构造脱敏视图（避免重复解密刚写入的字段）。 */
    private TenantProfileView toView(Tenant tenant, String phonePlain,
                                     String realnamePlain, String idCardPlain) {
        String phone = phonePlain != null ? phonePlain
                : (tenant.getPhone() == null ? null : fieldCipher.decrypt(tenant.getPhone()));
        String realname = realnamePlain != null ? realnamePlain
                : (tenant.getRealname() == null ? null : fieldCipher.decrypt(tenant.getRealname()));
        String idCard = idCardPlain != null ? idCardPlain
                : (tenant.getIdCard() == null ? null : fieldCipher.decrypt(tenant.getIdCard()));
        return TenantProfileView.of(tenant, phone, realname, idCard);
    }
}
