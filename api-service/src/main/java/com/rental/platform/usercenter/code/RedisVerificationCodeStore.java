package com.rental.platform.usercenter.code;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;

import com.rental.platform.usercenter.validation.UserCenterValidators;

/**
 * 基于 Redis 的验证码存储实现（生产用）。
 *
 * <p>以 Redis 字符串键保存验证码，键 TTL 设为 {@link UserCenterValidators#CODE_VALIDITY}（300 秒），
 * 使验证码自动过期，跨实例共享（需求 1.3/1.4）。键统一加 {@value #KEY_PREFIX} 前缀做命名空间隔离；
 * 值编码为 {@code <code>|<issuedAtEpochMillis>}，读取时还原为 {@link VerificationCode} 并复用纯函数
 * 校验有效期（双重保险：即便 Redis TTL 边界稍有偏差，有效期判定仍以发送时刻为准）。</p>
 *
 * <p>安全约束：本实现不记录验证码明文到日志。本类无可变状态，作为单例 Bean 线程安全。</p>
 */
public class RedisVerificationCodeStore implements VerificationCodeStore {

    /** Redis 键前缀（命名空间隔离）。 */
    public static final String KEY_PREFIX = "usercenter:smscode:";

    /** 值分隔符。 */
    private static final String SEP = "|";

    private final StringRedisTemplate redisTemplate;

    /**
     * @param redisTemplate 字符串 Redis 模板，不能为空
     */
    public RedisVerificationCodeStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate 不能为空");
    }

    @Override
    public void save(String phone, VerificationCode code) {
        requirePhone(phone);
        Objects.requireNonNull(code, "验证码记录不能为空");
        String value = code.code() + SEP + code.issuedAt().toEpochMilli();
        Duration ttl = UserCenterValidators.CODE_VALIDITY;
        redisTemplate.opsForValue().set(redisKey(phone), value, ttl.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public VerificationCode find(String phone) {
        requirePhone(phone);
        String value = redisTemplate.opsForValue().get(redisKey(phone));
        if (value == null) {
            return null;
        }
        int sep = value.lastIndexOf(SEP);
        if (sep <= 0 || sep == value.length() - 1) {
            // 值格式异常：保守按不存在处理
            return null;
        }
        try {
            String code = value.substring(0, sep);
            long epochMillis = Long.parseLong(value.substring(sep + 1));
            return new VerificationCode(code, Instant.ofEpochMilli(epochMillis));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public void clear(String phone) {
        requirePhone(phone);
        redisTemplate.delete(redisKey(phone));
    }

    private static String redisKey(String phone) {
        return KEY_PREFIX + phone;
    }

    private static void requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("手机号不能为空");
        }
    }
}
