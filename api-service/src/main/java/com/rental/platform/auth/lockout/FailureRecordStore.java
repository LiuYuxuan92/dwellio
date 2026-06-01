package com.rental.platform.auth.lockout;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 失败时间戳存储抽象。
 *
 * <p>仅负责持久化"某个键自上次重置以来的失败时间戳序列"，<b>不参与任何锁定判定逻辑</b>
 * （判定由纯函数 {@link LockoutPolicy} 完成）。将存储与判定分离，使得：</p>
 * <ul>
 *   <li>生产环境用 {@link RedisFailureRecordStore} 以 Redis 持久化，支持分布式与自动过期；</li>
 *   <li>单元测试用 {@link InMemoryFailureRecordStore}，无需连接 Redis 即可验证
 *       {@link DefaultLockoutService} 的行为；</li>
 *   <li>判定核心 {@link LockoutPolicy#decide} 可被属性测试独立驱动。</li>
 * </ul>
 */
public interface FailureRecordStore {

    /**
     * 追加一条失败记录。
     *
     * @param key       锁定键（如 {@code login:13800000000} 或 {@code code:13800000000}）
     * @param timestamp 失败发生时刻
     * @param retention 该键下记录的保留时长（通常为 窗口 + 锁定时长）；实现应在该时长后自动清除，
     *                  并可据此裁剪过旧记录以限制内存/存储占用
     */
    void append(String key, Instant timestamp, Duration retention);

    /**
     * 读取某键当前保留的全部失败时间戳（顺序不保证，调用方/策略会自行排序）。
     *
     * @param key 锁定键
     * @return 失败时间戳列表（无记录时为空列表，绝不为 {@code null}）
     */
    List<Instant> list(String key);

    /**
     * 清除某键的全部失败记录（一次成功登录/验证或显式解锁时调用）。
     *
     * @param key 锁定键
     */
    void clear(String key);
}
