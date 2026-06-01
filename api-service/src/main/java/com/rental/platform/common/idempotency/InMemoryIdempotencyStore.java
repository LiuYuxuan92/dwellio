package com.rental.platform.common.idempotency;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 基于本地内存的幂等存储实现（测试 / 无 Redis 环境用）。
 *
 * <p>使用 {@link ConcurrentHashMap} 承载键到记录的映射，并以可注入的时间源（{@link LongSupplier}，
 * 默认 {@link System#currentTimeMillis()}）支持 TTL 过期判定。{@link #tryAcquire} 基于
 * {@link ConcurrentHashMap#putIfAbsent} 实现原子“不存在则占位”，与 Redis 实现的 {@code SET NX}
 * 语义一致，从而保证幂等核心去重逻辑在无真实 Redis 时也可被属性测试（Property 37 / task 3.12）验证。</p>
 *
 * <h2>过期语义</h2>
 * <p>每个条目记录其绝对过期时刻（毫秒）。读写时若发现条目已过期，则按“不存在”处理（惰性清除），
 * 使超出有效期的相同键被当作新请求。注入自定义时间源即可在测试中确定性地模拟 TTL 到期，无需真实等待。</p>
 *
 * <p>本实现线程安全。</p>
 */
public class InMemoryIdempotencyStore implements IdempotencyStore {

    /** 条目：幂等记录 + 绝对过期时刻（毫秒，epoch）。 */
    private static final class Entry {
        final IdempotencyRecord record;
        final long expireAtMillis;

        Entry(IdempotencyRecord record, long expireAtMillis) {
            this.record = record;
            this.expireAtMillis = expireAtMillis;
        }
    }

    private final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<>();

    /** 当前时间源（毫秒），可注入以便测试确定性地推进时间。 */
    private final LongSupplier clock;

    /** 使用系统时钟构造。 */
    public InMemoryIdempotencyStore() {
        this(System::currentTimeMillis);
    }

    /**
     * 使用自定义时间源构造（测试用）。
     *
     * @param clock 返回当前时间（毫秒，epoch）的时间源，不可为空
     */
    public InMemoryIdempotencyStore(LongSupplier clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock 不能为空");
        }
        this.clock = clock;
    }

    @Override
    public boolean tryAcquire(String key, Duration ttl) {
        requireKey(key);
        long now = clock.getAsLong();
        long expireAt = now + ttl.toMillis();
        // 先惰性清除可能已过期的旧条目，再原子占位
        Entry existing = store.get(key);
        if (existing != null && isExpired(existing, now)) {
            store.remove(key, existing);
        }
        Entry placeholder = new Entry(IdempotencyRecord.inProgress(), expireAt);
        Entry prev = store.putIfAbsent(key, placeholder);
        return prev == null;
    }

    @Override
    public void store(String key, Object result, Duration ttl) {
        requireKey(key);
        long expireAt = clock.getAsLong() + ttl.toMillis();
        store.put(key, new Entry(IdempotencyRecord.completed(result), expireAt));
    }

    @Override
    public IdempotencyRecord find(String key) {
        requireKey(key);
        Entry entry = store.get(key);
        if (entry == null) {
            return null;
        }
        if (isExpired(entry, clock.getAsLong())) {
            store.remove(key, entry);
            return null;
        }
        return entry.record;
    }

    @Override
    public void release(String key) {
        requireKey(key);
        store.remove(key);
    }

    /** 清空全部条目（测试辅助）。 */
    public void clear() {
        store.clear();
    }

    private static boolean isExpired(Entry entry, long now) {
        return now >= entry.expireAtMillis;
    }

    private static void requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("幂等键不能为空");
        }
    }
}
