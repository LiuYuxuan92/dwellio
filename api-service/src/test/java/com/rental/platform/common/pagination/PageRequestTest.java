package com.rental.platform.common.pagination;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 分页参数解析与上下界裁剪单元测试（任务 1.5）。
 *
 * <p>验证 {@link PageRequest} 的归一化规则：page 默认/裁剪、size 默认/裁剪到接口上限。</p>
 */
class PageRequestTest {

    @Test
    @DisplayName("合法参数原样保留")
    void keepsValidValues() {
        PageRequest req = PageRequest.of(2, 30, PageCaps.LIST_MAX);
        assertEquals(2, req.page());
        assertEquals(30, req.size());
        assertEquals(PageCaps.LIST_MAX, req.maxSize());
    }

    @Test
    @DisplayName("page < 1 裁剪为 1")
    void clampsPageBelowOne() {
        assertEquals(1, PageRequest.of(0, 20, PageCaps.LIST_MAX).page());
        assertEquals(1, PageRequest.of(-5, 20, PageCaps.LIST_MAX).page());
    }

    @Test
    @DisplayName("size < 1 回退为默认值 20")
    void clampsSizeBelowOneToDefault() {
        assertEquals(PageCaps.DEFAULT_SIZE, PageRequest.of(1, 0, PageCaps.LIST_MAX).size());
        assertEquals(PageCaps.DEFAULT_SIZE, PageRequest.of(1, -10, PageCaps.LIST_MAX).size());
    }

    @Test
    @DisplayName("size 超过接口上限裁剪为上限")
    void clampsSizeAboveCap() {
        assertEquals(PageCaps.LIST_MAX, PageRequest.of(1, 1000, PageCaps.LIST_MAX).size());
        assertEquals(PageCaps.PENDING_AUDIT_MAX, PageRequest.of(1, 200, PageCaps.PENDING_AUDIT_MAX).size());
        assertEquals(PageCaps.MAP_POINT_MAX, PageRequest.of(1, 9999, PageCaps.MAP_POINT_MAX).size());
        assertEquals(PageCaps.BANNER_MAX, PageRequest.of(1, 50, PageCaps.BANNER_MAX).size());
        assertEquals(PageCaps.FEATURED_MAX, PageRequest.of(1, 50, PageCaps.FEATURED_MAX).size());
        assertEquals(PageCaps.LEDGER_MAX, PageRequest.of(1, 500, PageCaps.LEDGER_MAX).size());
    }

    @Test
    @DisplayName("默认值同样不超过接口上限：Banner 上限 10 时默认 20 被裁剪为 10")
    void defaultSizeRespectsLowCap() {
        assertEquals(PageCaps.BANNER_MAX, PageRequest.of(1, 0, PageCaps.BANNER_MAX).size());
    }

    @Test
    @DisplayName("null 包装值采用默认 page=1、size=20")
    void nullWrappersUseDefaults() {
        PageRequest req = PageRequest.of((Integer) null, (Integer) null, PageCaps.LIST_MAX);
        assertEquals(1, req.page());
        assertEquals(PageCaps.DEFAULT_SIZE, req.size());
    }

    @Test
    @DisplayName("offset 等于 (page-1)*size")
    void offsetComputation() {
        assertEquals(0L, PageRequest.of(1, 20, PageCaps.LIST_MAX).offset());
        assertEquals(20L, PageRequest.of(2, 20, PageCaps.LIST_MAX).offset());
        assertEquals(60L, PageRequest.of(4, 20, PageCaps.LIST_MAX).offset());
    }

    @Test
    @DisplayName("maxSize < 1 抛出异常")
    void rejectsInvalidMaxSize() {
        assertThrows(IllegalArgumentException.class, () -> PageRequest.of(1, 20, 0));
        assertThrows(IllegalArgumentException.class, () -> PageRequest.of(1, 20, -1));
    }
}
