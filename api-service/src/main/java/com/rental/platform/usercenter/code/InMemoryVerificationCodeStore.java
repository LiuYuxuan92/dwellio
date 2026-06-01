package com.rental.platform.usercenter.code;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.rental.platform.usercenter.validation.UserCenterValidators;

/**
 * 基于本地内存的验证码存储实现（测试 / 无 Redis 环境用）。
 *
 * <p>使用 {@link ConcurrentHashMap} 承载手机号到验证码记录的映射，并以可注入的时间源
 * （{@link Supplier}&lt;{@link Instant}&gt;，默认 {@link Instant#now()}）支持 300 秒 TTL 的惰性过期判定。
 * 注入固定/可推进时间源即可在测试中确定性地模拟验证码过期，无需真实等待，使
 * {@code UserCenterService} 的绑定逻辑可在无活动 Redis 时被完整验证。</p>
 *
 * <p>过期语义：读取时若发现记录已超过 {@link UserCenterValidators#CODE_VALIDITY}（300 秒）则按"不存在"
 * 处理并惰性清除。本实现线程安全。</p>
 */
public class InMemoryVerificationCodeStore implements VerificationCodeStore {

    private final Map<String, VerificationCode> store = new ConcurrentHashMap<>();

    /** 当前时间源，可注入以便测试确定性地推进时间。 */
    private final Supplier<Instant> clock;

    /** 使用系统时钟构造。 */
    public InMemoryVerificationCodeStore() {
        this(Instant::now);
    }

    /**
     * 使用自定义时间源构造（测试用）。
     *
     * @param clock 返回当前时刻的时间源，不能为空
     */
    public InMemoryVerificationCodeStore(Supplier<Instant> clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock 不能为空");
        }
        this.clock = clock;
    }

    @Override
    public void save(String phone, VerificationCode code) {
        requirePhone(phone);
        if (code == null) {
            throw new IllegalArgumentException("验证码记录不能为空");
        }
        store.put(phone, code);
    }

    @Override
    public VerificationCode find(String phone) {
        requirePhone(phone);
        VerificationCode record = store.get(phone);
        if (record == null) {
            return null;
        }
        if (!UserCenterValidators.isCodeWithinValidity(record.issuedAt(), clock.get())) {
            // 惰性清除已过期记录
            store.remove(phone, record);
            return null;
        }
        return record;
    }

    @Override
    public void clear(String phone) {
        requirePhone(phone);
        store.remove(phone);
    }

    /** 清空全部记录（测试辅助）。 */
    public void clearAll() {
        store.clear();
    }

    private static void requirePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("手机号不能为空");
        }
    }
}
