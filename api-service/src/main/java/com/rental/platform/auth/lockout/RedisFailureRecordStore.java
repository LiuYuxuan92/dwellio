package com.rental.platform.auth.lockout;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

/**
 * 失败记录的 Redis 实现（生产环境默认）。
 *
 * <p>使用 Redis 有序集合（ZSET）存储某键的失败时间戳：成员为 {@code <epochMillis>-<seq>}（保证唯一），
 * 分值（score）为失败时刻的 epoch 毫秒。借助 ZSET 的按分值范围操作天然支持：</p>
 * <ul>
 *   <li>追加：{@code ZADD}；</li>
 *   <li>窗口裁剪：{@code ZREMRANGEBYSCORE} 移除早于 {@code now - retention} 的过旧记录；</li>
 *   <li>读取：{@code ZRANGE} 取回全部时间戳，交由 {@link LockoutPolicy} 判定；</li>
 *   <li>自动过期：每次写入刷新键的 TTL = {@code retention}，长期无失败的键自动消失。</li>
 * </ul>
 *
 * <p>计数器存于 Redis 与设计文档「计数器存于 Redis」一致（需求 26.5 / 1.5）。判定逻辑仍由纯函数
 * {@link LockoutPolicy} 完成，本类只做存储，便于离线测试与确定性属性验证。</p>
 */
public class RedisFailureRecordStore implements FailureRecordStore {

    /** Redis 键前缀，避免与其他业务键冲突。 */
    public static final String KEY_PREFIX = "auth:lockout:";

    private final StringRedisTemplate redisTemplate;

    /**
     * @param redisTemplate 字符串 Redis 模板，不能为空
     */
    public RedisFailureRecordStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate 不能为空");
    }

    @Override
    public void append(String key, Instant timestamp, Duration retention) {
        if (key == null || timestamp == null) {
            throw new IllegalArgumentException("key 与 timestamp 不能为空");
        }
        String redisKey = redisKey(key);
        long epochMillis = timestamp.toEpochMilli();
        // 成员附加纳秒序列，避免同一毫秒内的多次失败因成员相同而被去重
        String member = epochMillis + "-" + timestamp.getNano();

        ZSetOperations<String, String> zset = redisTemplate.opsForZSet();
        zset.add(redisKey, member, (double) epochMillis);

        if (retention != null && !retention.isZero() && !retention.isNegative()) {
            // 裁剪过旧记录并刷新 TTL
            double cutoff = (double) timestamp.minus(retention).toEpochMilli();
            zset.removeRangeByScore(redisKey, Double.NEGATIVE_INFINITY, cutoff - 1);
            redisTemplate.expire(redisKey, retention.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public List<Instant> list(String key) {
        String redisKey = redisKey(key);
        Set<String> members = redisTemplate.opsForZSet().range(redisKey, 0, -1);
        if (members == null || members.isEmpty()) {
            return List.of();
        }
        List<Instant> result = new ArrayList<>(members.size());
        for (String member : members) {
            Instant ts = parseMember(member);
            if (ts != null) {
                result.add(ts);
            }
        }
        return result;
    }

    @Override
    public void clear(String key) {
        redisTemplate.delete(redisKey(key));
    }

    /** 拼接带前缀的 Redis 键。 */
    private static String redisKey(String key) {
        return KEY_PREFIX + key;
    }

    /** 解析成员 {@code <epochMillis>-<nano>} 为 {@link Instant}；非法成员返回 {@code null}。 */
    private static Instant parseMember(String member) {
        if (member == null) {
            return null;
        }
        int dash = member.indexOf('-');
        try {
            if (dash < 0) {
                return Instant.ofEpochMilli(Long.parseLong(member));
            }
            long epochMillis = Long.parseLong(member.substring(0, dash));
            int nanoOfMember = Integer.parseInt(member.substring(dash + 1));
            // 以毫秒为主、用成员纳秒补足亚毫秒精度
            return Instant.ofEpochMilli(epochMillis)
                    .plusNanos(nanoOfMember % 1_000_000L);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
