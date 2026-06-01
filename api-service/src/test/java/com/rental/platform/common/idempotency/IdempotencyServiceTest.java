package com.rental.platform.common.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.rental.platform.common.exception.IdempotencyConflictException;

/**
 * {@link IdempotencyService} 与 {@link InMemoryIdempotencyStore} 示例与边界单元测试。
 *
 * <p>覆盖：首次执行落库、重复请求返回首次结果且不重复执行、无幂等键不去重、首次失败可重试、
 * TTL 过期后视为新请求、执行中并发重复请求冲突。全量随机重复序列的不变量由属性测试任务 3.12
 * （Property 37）覆盖。</p>
 */
class IdempotencyServiceTest {

    @Test
    void firstRequest_executesAndReturnsResult() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger counter = new AtomicInteger();

        String result = service.execute("key-1", () -> "biz-" + counter.incrementAndGet());

        assertEquals("biz-1", result);
        assertEquals(1, counter.get());
    }

    @Test
    void duplicateRequest_returnsFirstResultWithoutReexecuting() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        String first = service.execute("order-create-1", () -> "ORDER-" + executions.incrementAndGet());
        String second = service.execute("order-create-1", () -> "ORDER-" + executions.incrementAndGet());
        String third = service.execute("order-create-1", () -> "ORDER-" + executions.incrementAndGet());

        // 业务动作仅执行一次
        assertEquals(1, executions.get());
        // 重复请求返回与首次一致的结果
        assertEquals(first, second);
        assertEquals(first, third);
        assertEquals("ORDER-1", first);
    }

    @Test
    void differentKeys_executeIndependently() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        String a = service.execute("key-A", () -> "R" + executions.incrementAndGet());
        String b = service.execute("key-B", () -> "R" + executions.incrementAndGet());

        assertEquals(2, executions.get());
        assertEquals("R1", a);
        assertEquals("R2", b);
    }

    @Test
    void blankKey_doesNotDeduplicate() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        service.execute(null, executions::incrementAndGet);
        service.execute("", executions::incrementAndGet);
        service.execute("   ", executions::incrementAndGet);

        // 无幂等键的请求不去重，每次都执行
        assertEquals(3, executions.get());
    }

    @Test
    void nullResultIsCachedAndReturned() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger executions = new AtomicInteger();

        Object first = service.execute("k-null", () -> {
            executions.incrementAndGet();
            return null;
        });
        Object second = service.execute("k-null", () -> {
            executions.incrementAndGet();
            return "should-not-run";
        });

        assertEquals(1, executions.get());
        assertEquals(null, first);
        assertEquals(null, second);
    }

    @Test
    void firstExecutionFailure_releasesKeyAndAllowsRetry() {
        IdempotencyService service = new IdempotencyService(new InMemoryIdempotencyStore());
        AtomicInteger attempts = new AtomicInteger();

        // 首次执行抛异常：占位被释放，原异常向上抛出
        assertThrows(IllegalStateException.class, () -> service.execute("retry-key", () -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("下游失败");
        }));

        // 同一幂等键可重试并成功
        String result = service.execute("retry-key", () -> "ok-" + attempts.incrementAndGet());
        assertEquals("ok-2", result);
        assertEquals(2, attempts.get());
    }

    @Test
    void expiredKey_treatedAsNewRequest() {
        AtomicLong clock = new AtomicLong(0L);
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore(clock::get);
        IdempotencyService service = new IdempotencyService(store);
        AtomicInteger executions = new AtomicInteger();
        Duration ttl = Duration.ofHours(24);

        String first = service.execute("ttl-key", () -> "V" + executions.incrementAndGet(), ttl);
        assertEquals("V1", first);

        // 推进时间超过 TTL
        clock.set(Duration.ofHours(25).toMillis());

        String afterExpiry = service.execute("ttl-key", () -> "V" + executions.incrementAndGet(), ttl);
        assertEquals("V2", afterExpiry);
        assertEquals(2, executions.get());
    }

    @Test
    void inProgressKey_concurrentDuplicateRejectedAsConflict() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);

        // 模拟首个请求已占位但尚未完成（执行中）
        assertTrue(store.tryAcquire("inflight", IdempotencyService.DEFAULT_TTL));

        // 此时到达的重复请求应判定为并发冲突，且不执行业务
        AtomicInteger executions = new AtomicInteger();
        assertThrows(IdempotencyConflictException.class,
                () -> service.execute("inflight", executions::incrementAndGet));
        assertEquals(0, executions.get());
    }

    @Test
    void conflictException_mapsTo409Code() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        store.tryAcquire("k", IdempotencyService.DEFAULT_TTL);

        IdempotencyConflictException ex = assertThrows(IdempotencyConflictException.class,
                () -> service.execute("k", () -> "x"));
        assertEquals(4100, ex.getCode()); // IDEMPOTENCY_CONFLICT -> 409/4xxx
    }
}
