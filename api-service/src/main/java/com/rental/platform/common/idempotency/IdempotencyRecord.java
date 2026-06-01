package com.rental.platform.common.idempotency;

/**
 * 幂等记录：表示某个幂等键在存储中的状态与（完成时的）首次执行结果。
 *
 * <p>一个幂等键的生命周期为两阶段：</p>
 * <ol>
 *   <li><b>执行中（in-progress）</b>：{@code completed == false}，{@code result == null}。
 *       由 {@link IdempotencyStore#tryAcquire} 原子占位产生，表示首个请求已抢占执行权但尚未完成。</li>
 *   <li><b>已完成（completed）</b>：{@code completed == true}，{@code result} 为首次成功执行的结果。
 *       由 {@link IdempotencyStore#store} 写入；后续携带相同幂等键的重复请求据此返回与首次一致的结果。</li>
 * </ol>
 *
 * <p>设计为带无参构造与可变属性的普通 POJO（而非 record），以便 Redis 的 JSON 序列化器
 * 稳定地序列化/反序列化（含 {@code result} 的多态类型信息）。</p>
 *
 * <p>Requirements: 25.3（写接口幂等保障）。校验属性 Property 37。</p>
 */
public class IdempotencyRecord {

    /** 是否已完成首次执行（true 表示 {@link #result} 为有效首次结果）。 */
    private boolean completed;

    /** 首次成功执行的结果（仅 {@link #completed} 为 true 时有效，可为 {@code null}）。 */
    private Object result;

    /** 无参构造（供 JSON 序列化框架使用）。 */
    public IdempotencyRecord() {
    }

    /**
     * 全参构造。
     *
     * @param completed 是否已完成
     * @param result    首次执行结果
     */
    public IdempotencyRecord(boolean completed, Object result) {
        this.completed = completed;
        this.result = result;
    }

    /**
     * 构造一个“执行中”占位记录。
     *
     * @return 未完成、无结果的占位记录
     */
    public static IdempotencyRecord inProgress() {
        return new IdempotencyRecord(false, null);
    }

    /**
     * 构造一个“已完成”记录。
     *
     * @param result 首次执行结果
     * @return 已完成记录
     */
    public static IdempotencyRecord completed(Object result) {
        return new IdempotencyRecord(true, result);
    }

    /** @return 是否已完成首次执行。 */
    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    /** @return 首次成功执行的结果（仅已完成时有效）。 */
    public Object getResult() {
        return result;
    }

    public void setResult(Object result) {
        this.result = result;
    }
}
