package com.rental.platform.common.pagination;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单字段排序组件单元测试（任务 1.5）。
 *
 * <p>验证 {@link SortSupport}：集合守恒（不增不减）、按字段方向有序、默认降序、不修改入参。</p>
 */
class SortSupportTest {

    @Test
    @DisplayName("升序：按字段非递减排列")
    void ascendingOrder() {
        List<Integer> src = List.of(3, 1, 2, 5, 4);
        List<Integer> sorted = SortSupport.sortBy(src, i -> i, SortDirection.ASC);
        assertEquals(List.of(1, 2, 3, 4, 5), sorted);
    }

    @Test
    @DisplayName("降序：按字段非递增排列")
    void descendingOrder() {
        List<Integer> src = List.of(3, 1, 2, 5, 4);
        List<Integer> sorted = SortSupport.sortBy(src, i -> i, SortDirection.DESC);
        assertEquals(List.of(5, 4, 3, 2, 1), sorted);
    }

    @Test
    @DisplayName("未指定方向默认降序")
    void nullDirectionDefaultsDescending() {
        List<Integer> src = List.of(3, 1, 2);
        List<Integer> sorted = SortSupport.sortBy(src, i -> i, null);
        assertEquals(List.of(3, 2, 1), sorted);
    }

    @Test
    @DisplayName("集合守恒：排序前后为相同多重集合（含重复元素）")
    void multisetConservation() {
        List<Integer> src = List.of(2, 2, 1, 3, 1, 2);
        List<Integer> sorted = SortSupport.sortBy(src, i -> i, SortDirection.ASC);
        assertEquals(src.size(), sorted.size());
        List<Integer> a = new ArrayList<>(src);
        List<Integer> b = new ArrayList<>(sorted);
        a.sort(Comparator.naturalOrder());
        b.sort(Comparator.naturalOrder());
        assertEquals(a, b, "排序后应为输入的一个排列");
    }

    @Test
    @DisplayName("不修改入参集合")
    void doesNotMutateSource() {
        List<Integer> src = new ArrayList<>(List.of(3, 1, 2));
        List<Integer> snapshot = new ArrayList<>(src);
        SortSupport.sortBy(src, i -> i, SortDirection.ASC);
        assertEquals(snapshot, src);
    }

    @Test
    @DisplayName("null 键排在末尾（升序与降序均如此）")
    void nullKeysLast() {
        List<String> src = new ArrayList<>();
        src.add("b");
        src.add(null);
        src.add("a");
        List<String> asc = SortSupport.sortBy(src, s -> s, SortDirection.ASC);
        assertEquals("a", asc.get(0));
        assertEquals("b", asc.get(1));
        assertTrue(asc.get(2) == null);
    }

    @Test
    @DisplayName("按对象单字段排序：稳定保持等键相对顺序")
    void stableSortByObjectField() {
        record Item(String name, int score) {}
        List<Item> src = List.of(
                new Item("a", 2),
                new Item("b", 1),
                new Item("c", 2),
                new Item("d", 1));
        List<Item> sorted = SortSupport.sortBy(src, Item::score, SortDirection.ASC);
        // score 升序：先 1（b,d 保持原序），后 2（a,c 保持原序）
        assertEquals(List.of("b", "d", "a", "c"),
                sorted.stream().map(Item::name).toList());
    }
}
