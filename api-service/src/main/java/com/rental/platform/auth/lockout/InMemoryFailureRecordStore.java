package com.rental.platform.auth.lockout;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 失败记录的内存实现。
 *
 * <p>主要用于单元测试与无 Redis 的本地开发环境，使 {@link DefaultLockoutService} 与
 * {@link com.rental.platform.auth.AuthService} 的锁定逻辑可在不连接 Redis 的前提下完整验证。</p>
 *
 * <p><b>注意：</b>本实现仅在单进程内有效，不具备分布式一致性，<b>不应</b>用于多实例生产部署；
 * 生产环境请使用 {@link RedisFailureRecordStore}。</p>
 *
 * <h2>过期与裁剪</h2>
 * <p>追加时会按 {@code retention} 裁剪掉早于 {@code timestamp - retention} 的过旧记录，
 * {@link #list(String)} 读取时同样以最近一次写入的保留时长进行惰性清理，近似 Redis 的 TTL 语义。</p>
 */
public class InMemoryFailureRecordStore implements FailureRecordStore {

    /** 单个键的失败时间戳及其保留时长。 */
    private static final class Bucket {
        final List<Instant> timestamps = new ArrayList<>();
        Duration retention = Duration.ZERO;
    }

    private final Map<String, Bucket> store = new ConcurrentHashMap<>();

    @Override
    public void append(String key, Instant timestamp, Duration retention) {
        if (key == null || timestamp == null) {
            throw new IllegalArgumentException("key 与 timestamp 不能为空");
        }
        Duration effectiveRetention = retention == null ? Duration.ZERO : retention;
        Bucket bucket = store.computeIfAbsent(key, k -> new Bucket());
        synchronized (bucket) {
            bucket.retention = effectiveRetention;
            bucket.timestamps.add(timestamp);
            prune(bucket, timestamp);
        }
    }

    @Override
    public List<Instant> list(String key) {
        Bucket bucket = store.get(key);
        if (bucket == null) {
            return List.of();
        }
        synchronized (bucket) {
            // 以"列表中最新时间戳"为基准进行惰性裁剪，保证读取到的均在保留窗口内
            Instant reference = latest(bucket.timestamps);
            if (reference != null) {
                prune(bucket, reference);
            }
            return new ArrayList<>(bucket.timestamps);
        }
    }

    @Override
    public void clear(String key) {
        store.remove(key);
    }

    /** 裁剪掉早于 {@code reference - retention} 的记录。 */
    private static void prune(Bucket bucket, Instant reference) {
        if (bucket.retention.isZero() || bucket.retention.isNegative()) {
            return;
        }
        Instant cutoff = reference.minus(bucket.retention);
        bucket.timestamps.removeIf(ts -> ts.isBefore(cutoff));
    }

    /** @return 列表中最大的时间戳，空列表返回 {@code null}。 */
    private static Instant latest(List<Instant> timestamps) {
        Instant max = null;
        for (Instant ts : timestamps) {
            if (max == null || ts.isAfter(max)) {
                max = ts;
            }
        }
        return max;
    }
}
