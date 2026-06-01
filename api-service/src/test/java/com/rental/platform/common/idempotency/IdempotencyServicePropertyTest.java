package com.rental.platform.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/**
 * {@link IdempotencyService} 写接口幂等键保障的属性测试（任务 3.12）。
 *
 * <p>对应设计文档正确性属性 <b>Property 37（写接口幂等键保障）</b>，校验需求 <b>25.3</b>：
 * 对任意携带相同有效幂等键的重复写请求，在幂等键有效期内仅产生<b>一条</b>业务记录，
 * 并对每个重复请求返回与<b>首次成功请求一致</b>的结果。</p>
 *
 * <p>测试以 {@link InMemoryIdempotencyStore}（可注入时间源）替代真实 Redis，使核心幂等语义可被
 * 确定性地、跨大量随机输入地驱动验证；业务动作以一个执行计数器（{@link AtomicInteger}）建模——
 * “仅产生一条业务记录”即等价于该计数器在重复请求序列中<b>恰好自增一次</b>。</p>
 *
 * <p>本属性测试断言以下不变量（与 {@link IdempotencyServiceTest} 的示例/边界单元测试互补）：</p>
 * <ol>
 *   <li><b>单次执行</b>：对同一有效幂等键的 N（≥2）次顺序 {@code execute} 调用，业务动作恰好执行一次；</li>
 *   <li><b>结果一致</b>：N 次调用的每个返回值都等于首次成功调用的返回值；</li>
 *   <li><b>不同键相互独立</b>：不同幂等键各自独立执行（动作各执行一次，结果互不串扰）；</li>
 *   <li><b>有效期到期视为新请求</b>：推进注入时钟越过 TTL 后，相同键重新执行（计数器再次自增）；</li>
 *   <li><b>无幂等键不去重</b>：空白/{@code null} 键的请求每次都执行（不在幂等保障范围内）。</li>
 * </ol>
 *
 * <p><b>Validates: Requirements 25.3</b></p>
 */
// Feature: house-rental-platform, Property 37: 写接口幂等键保障——对任意 携带相同有效幂等键的重复写请求，ApiService 在幂等键有效期内仅产生一条业务记录，并对重复请求返回与首次成功请求一致的结果。
class IdempotencyServicePropertyTest {

    // ------------------------------------------------------------------
    // 生成器
    // ------------------------------------------------------------------

    /**
     * 有效幂等键：字母/数字/连字符组成、长度 1–40 的非空白串。
     *
     * <p>刻意排除纯空白串——服务对 {@code trim()} 后为空白的键不做去重（视为无幂等键），
     * 不属于本属性（“相同<b>有效</b>幂等键”）的输入空间。</p>
     */
    @Provide
    Arbitrary<String> validKeys() {
        return Arbitraries.strings()
                .withCharRange('a', 'z')
                .withCharRange('A', 'Z')
                .withCharRange('0', '9')
                .withChars('-', '_')
                .ofMinLength(1)
                .ofMaxLength(40);
    }

    /** 一组互不相同的有效幂等键（2–8 个），用于验证不同键相互独立。 */
    @Provide
    Arbitrary<List<String>> distinctKeySets() {
        return validKeys().list().ofMinSize(2).ofMaxSize(8).uniqueElements();
    }

    /** 空白/无效键：{@code null} 与各种纯空白串（不在幂等保障范围内，每次都执行）。 */
    @Provide
    Arbitrary<String> blankKeys() {
        return Arbitraries.of(null, "", " ", "   ", "\t", "\n", " \t \n ");
    }

    // ------------------------------------------------------------------
    // 属性
    // ------------------------------------------------------------------

    /**
     * Feature: house-rental-platform, Property 37: 写接口幂等键保障。
     *
     * <p>不变量 1（单次执行）+ 不变量 2（结果一致）：对同一有效幂等键的 N（≥2）次顺序调用，
     * 业务动作恰好执行一次（仅产生一条业务记录），且每次调用返回的结果都与首次成功结果一致。</p>
     */
    @Property(tries = 200)
    void sameKey_executesActionExactlyOnce_andReturnsConsistentResult(
            @ForAll("validKeys") String key,
            @ForAll @IntRange(min = 2, max = 20) int repeats,
            @ForAll @IntRange(min = 1, max = 72) int ttlHours) {

        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        Duration ttl = Duration.ofHours(ttlHours);

        // 业务动作：自增执行计数器，返回由“键 + 首次执行序号”派生的确定性结果。
        AtomicInteger executions = new AtomicInteger();
        java.util.function.Supplier<String> action =
                () -> key + "#" + executions.incrementAndGet();

        String firstResult = service.execute(key, action, ttl);

        // 余下 N-1 次重复请求逐一校验结果与首次一致。
        for (int i = 1; i < repeats; i++) {
            String result = service.execute(key, action, ttl);
            assertThat(result)
                    .as("第 %d 次重复请求应返回与首次成功一致的结果", i + 1)
                    .isEqualTo(firstResult);
        }

        // 不变量 1：仅产生一条业务记录——业务动作恰好执行一次。
        assertThat(executions.get())
                .as("相同幂等键的 %d 次请求，业务动作应恰好执行一次", repeats)
                .isEqualTo(1);

        // 首次结果是确定性的：由键派生（首次执行序号为 1）。
        assertThat(firstResult).isEqualTo(key + "#1");
    }

    /**
     * Feature: house-rental-platform, Property 37: 写接口幂等键保障。
     *
     * <p>不变量 3（不同键相互独立）：一组互不相同的有效幂等键，各自独立执行——业务动作的总执行次数
     * 等于不同键的个数，且每个键返回由其自身派生的、互不串扰的结果。再次重复请求任一键不会增加执行次数。</p>
     */
    @Property(tries = 100)
    void distinctKeys_executeIndependently(@ForAll("distinctKeySets") List<String> keys) {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        Set<String> firstResults = new HashSet<>();
        for (String key : keys) {
            String result = service.execute(key, () -> key + "#" + executions.incrementAndGet());
            // 每个键的结果由其自身派生，互不串扰。
            assertThat(result).startsWith(key + "#");
            firstResults.add(result);
        }

        // 不同键各执行一次：总执行次数 == 不同键个数。
        assertThat(executions.get())
                .as("%d 个不同幂等键应各自独立执行一次", keys.size())
                .isEqualTo(keys.size());
        assertThat(firstResults)
                .as("不同键的结果应互不相同")
                .hasSize(keys.size());

        // 对每个键再次发起重复请求：不增加执行次数，且返回首次结果。
        for (String key : keys) {
            String repeated = service.execute(key, () -> key + "#" + executions.incrementAndGet());
            assertThat(repeated).isEqualTo(key + "#" + indexOfFirst(keys, key));
        }
        assertThat(executions.get())
                .as("重复请求不应再触发任何业务执行")
                .isEqualTo(keys.size());
    }

    /**
     * Feature: house-rental-platform, Property 37: 写接口幂等键保障。
     *
     * <p>不变量 4（有效期到期视为新请求）：在幂等键有效期内重复请求只执行一次；一旦注入时钟推进越过 TTL，
     * 相同键被当作新请求重新执行（计数器再次自增），返回首次结果之外的新结果——验证“在<b>有效期内</b>”这一限定。</p>
     */
    @Property(tries = 100)
    void afterTtlExpiry_sameKeyExecutesAgain(
            @ForAll("validKeys") String key,
            @ForAll @IntRange(min = 1, max = 48) int ttlHours) {

        AtomicLong clock = new AtomicLong(0L);
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore(clock::get);
        IdempotencyService service = new IdempotencyService(store);
        Duration ttl = Duration.ofHours(ttlHours);

        AtomicInteger executions = new AtomicInteger();
        java.util.function.Supplier<String> action =
                () -> key + "#" + executions.incrementAndGet();

        // 有效期内：首次执行 + 一次重复，仅执行一次，结果一致。
        String first = service.execute(key, action, ttl);
        String dupWithinTtl = service.execute(key, action, ttl);
        assertThat(dupWithinTtl).isEqualTo(first);
        assertThat(executions.get()).isEqualTo(1);

        // 推进时钟越过 TTL（+1ms 确保严格超过过期时刻）。
        clock.set(ttl.toMillis() + 1);

        String afterExpiry = service.execute(key, action, ttl);
        assertThat(executions.get())
                .as("越过 TTL 后相同键应作为新请求重新执行")
                .isEqualTo(2);
        assertThat(afterExpiry)
                .as("到期后的执行应返回新结果（不同于首次结果）")
                .isEqualTo(key + "#2")
                .isNotEqualTo(first);
    }

    /**
     * Feature: house-rental-platform, Property 37: 写接口幂等键保障。
     *
     * <p>不变量 5（无幂等键不去重）：空白/{@code null} 幂等键的请求不在幂等保障范围内，
     * 每次调用都执行业务动作——N 次调用产生 N 次执行（与“相同有效键”形成对照）。</p>
     */
    @Property(tries = 100)
    void blankKey_executesEveryTime(
            @ForAll("blankKeys") String blankKey,
            @ForAll @IntRange(min = 2, max = 20) int repeats) {

        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        for (int i = 0; i < repeats; i++) {
            service.execute(blankKey, executions::incrementAndGet);
        }

        assertThat(executions.get())
                .as("空白/null 幂等键不去重，%d 次请求应执行 %d 次", repeats, repeats)
                .isEqualTo(repeats);
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    /** 返回 key 在列表中首次出现的位置（1-based），用于推导该键的确定性首次结果序号。 */
    private static int indexOfFirst(List<String> keys, String key) {
        return keys.indexOf(key) + 1;
    }
}
