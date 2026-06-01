package com.rental.platform.common.idempotency;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

/**
 * {@link InMemoryIdempotencyStore} 单元测试：验证原子占位、完成升级、释放与 TTL 过期语义。
 */
class InMemoryIdempotencyStoreTest {

    private static final Duration TTL = Duration.ofHours(24);

    @Test
    void tryAcquire_firstSucceeds_secondFails() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        assertTrue(store.tryAcquire("k", TTL));
        assertFalse(store.tryAcquire("k", TTL));
    }

    @Test
    void find_inProgressThenCompleted() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        store.tryAcquire("k", TTL);

        IdempotencyRecord inProgress = store.find("k");
        assertFalse(inProgress.isCompleted());

        store.store("k", "result", TTL);
        IdempotencyRecord completed = store.find("k");
        assertTrue(completed.isCompleted());
        org.junit.jupiter.api.Assertions.assertEquals("result", completed.getResult());
    }

    @Test
    void release_removesPlaceholderAllowingReacquire() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        assertTrue(store.tryAcquire("k", TTL));
        store.release("k");
        assertNull(store.find("k"));
        assertTrue(store.tryAcquire("k", TTL));
    }

    @Test
    void expiry_findReturnsNullAndReacquireSucceeds() {
        AtomicLong clock = new AtomicLong(1000L);
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore(clock::get);
        store.tryAcquire("k", Duration.ofSeconds(10));
        store.store("k", "v", Duration.ofSeconds(10));

        // 未过期
        org.junit.jupiter.api.Assertions.assertNotNull(store.find("k"));

        // 过期后
        clock.set(1000L + Duration.ofSeconds(11).toMillis());
        assertNull(store.find("k"));
        assertTrue(store.tryAcquire("k", Duration.ofSeconds(10)));
    }

    @Test
    void blankKey_throws() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        assertThrows(IllegalArgumentException.class, () -> store.tryAcquire("", TTL));
        assertThrows(IllegalArgumentException.class, () -> store.find(null));
    }

    @Test
    void nullClock_throws() {
        assertThrows(IllegalArgumentException.class, () -> new InMemoryIdempotencyStore(null));
    }
}
