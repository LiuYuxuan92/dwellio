package com.rental.platform.common.pagination;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分页结果与内存分页助手单元测试（任务 1.5）。
 *
 * <p>验证 {@link PageResult} 的核心不变量：total、totalPages=ceil(total/size)、当前页记录数 ≤ size。</p>
 */
class PageResultTest {

    private List<Integer> range(int n) {
        return IntStream.rangeClosed(1, n).boxed().collect(Collectors.toList());
    }

    @Test
    @DisplayName("totalPages = ceil(total/size)")
    void totalPagesIsCeil() {
        assertEquals(0, PageResult.computeTotalPages(0, 20));
        assertEquals(1, PageResult.computeTotalPages(1, 20));
        assertEquals(1, PageResult.computeTotalPages(20, 20));
        assertEquals(2, PageResult.computeTotalPages(21, 20));
        assertEquals(5, PageResult.computeTotalPages(100, 20));
        assertEquals(6, PageResult.computeTotalPages(101, 20));
    }

    @Test
    @DisplayName("computeTotalPages 对 size<1 抛异常")
    void totalPagesRejectsInvalidSize() {
        assertThrows(IllegalArgumentException.class, () -> PageResult.computeTotalPages(10, 0));
    }

    @Test
    @DisplayName("内存分页截取首页：记录数等于 size，total 为全集大小")
    void paginateFirstPage() {
        PageRequest req = PageRequest.of(1, 20, PageCaps.LIST_MAX);
        PageResult<Integer> result = PageResult.paginate(range(55), req);
        assertEquals(20, result.getRecords().size());
        assertEquals(55L, result.getTotal());
        assertEquals(3, result.getTotalPages());
        assertEquals(1, result.getRecords().get(0));
        assertEquals(20, result.getRecords().get(19));
    }

    @Test
    @DisplayName("内存分页截取末页：记录数为余数")
    void paginateLastPagePartial() {
        PageRequest req = PageRequest.of(3, 20, PageCaps.LIST_MAX);
        PageResult<Integer> result = PageResult.paginate(range(55), req);
        assertEquals(15, result.getRecords().size());
        assertEquals(55L, result.getTotal());
        assertEquals(3, result.getTotalPages());
        assertEquals(41, result.getRecords().get(0));
        assertEquals(55, result.getRecords().get(14));
    }

    @Test
    @DisplayName("页号越界返回空页，但 total 与 totalPages 仍反映全集")
    void paginateOutOfRangePage() {
        PageRequest req = PageRequest.of(99, 20, PageCaps.LIST_MAX);
        PageResult<Integer> result = PageResult.paginate(range(55), req);
        assertTrue(result.getRecords().isEmpty());
        assertEquals(55L, result.getTotal());
        assertEquals(3, result.getTotalPages());
    }

    @Test
    @DisplayName("空集合：total=0、totalPages=0、空记录")
    void paginateEmpty() {
        PageRequest req = PageRequest.of(1, 20, PageCaps.LIST_MAX);
        PageResult<Integer> result = PageResult.paginate(List.of(), req);
        assertTrue(result.getRecords().isEmpty());
        assertEquals(0L, result.getTotal());
        assertEquals(0, result.getTotalPages());
    }

    @Test
    @DisplayName("of 工厂：以已查询的记录与总数组装分页结果")
    void ofFactory() {
        PageRequest req = PageRequest.of(2, 10, PageCaps.LIST_MAX);
        PageResult<Integer> result = PageResult.of(range(10), 95L, req);
        assertEquals(10, result.getRecords().size());
        assertEquals(95L, result.getTotal());
        assertEquals(10, result.getTotalPages());
        assertEquals(2, result.getPage());
        assertEquals(10, result.getSize());
    }
}
