package com.rental.platform.auth.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * 基于 Redis + 全局版本号的 {@link PermissionCache} 实现。
 *
 * <p>缓存键内嵌一个全局版本号 {@code rbac:perm:ver}；读写均使用「当前版本」拼接的键。
 * 发生任一权限变更时调用 {@link #invalidateAll()}，对版本号执行原子自增，使此后读取落到新版本
 * 键空间——所有旧版本缓存条目立即不可见，从而保证变更在 5 秒内（实际为下一次请求即刻）生效
 * （需求 13.2/13.4）。旧版本键由其 TTL 自然过期回收。</p>
 *
 * <p>仅当容器中存在 {@link StringRedisTemplate} 时才装配（{@link ConditionalOnBean}）；
 * 无 Redis 的测试/运行环境下本 Bean 不存在，{@code RbacService} 将退化为直连数据库解析权限。</p>
 */
@Component
@ConditionalOnBean(StringRedisTemplate.class)
public class RedisPermissionCache implements PermissionCache {

    /** 全局版本号键。 */
    static final String VERSION_KEY = "rbac:perm:ver";

    /** 缓存条目键前缀。 */
    static final String ENTRY_PREFIX = "rbac:perm:";

    /** 空集合哨兵成员：Redis Set 无法表示空集，用哨兵标记「已缓存且为空」以区别于未命中。 */
    static final String EMPTY_SENTINEL = "\u0000__EMPTY__";

    /** 缓存条目 TTL：作为版本失效之外的兜底过期，取 5 秒上界以满足时效约束（需求 13.2/13.4）。 */
    static final Duration ENTRY_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate redis;

    public RedisPermissionCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<Set<String>> get(String userType, long userId) {
        String key = entryKey(userType, userId);
        Set<String> members = redis.opsForSet().members(key);
        if (members == null || members.isEmpty()) {
            return Optional.empty();
        }
        if (members.contains(EMPTY_SENTINEL)) {
            return Optional.of(Collections.emptySet());
        }
        return Optional.of(new HashSet<>(members));
    }

    @Override
    public void put(String userType, long userId, Set<String> permissions) {
        String key = entryKey(userType, userId);
        redis.delete(key);
        if (permissions == null || permissions.isEmpty()) {
            redis.opsForSet().add(key, EMPTY_SENTINEL);
        } else {
            redis.opsForSet().add(key, permissions.toArray(new String[0]));
        }
        redis.expire(key, ENTRY_TTL);
    }

    @Override
    public void invalidateAll() {
        redis.opsForValue().increment(VERSION_KEY);
    }

    /** 读取当前全局版本号（不存在时视为 0）。 */
    private long currentVersion() {
        String v = redis.opsForValue().get(VERSION_KEY);
        if (v == null) {
            return 0L;
        }
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /** 构造内嵌当前版本号的缓存条目键。 */
    private String entryKey(String userType, long userId) {
        return ENTRY_PREFIX + currentVersion() + ':' + userType + ':' + userId;
    }
}
