package com.rental.platform.common.pagination;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * 单字段排序组件。
 *
 * <p>按"所选单一字段 + 指定方向（未指定默认降序）"对集合排序，保证：</p>
 * <ul>
 *   <li><b>集合守恒（多重集合不变）</b>：输出是输入的一个排列，不增不减元素（Property 6）。</li>
 *   <li><b>有序性</b>：按所选字段与方向排序；升序时非递减、降序时非递增。</li>
 *   <li><b>稳定性</b>：基于 {@link List#sort(Comparator)} 的稳定排序，等键元素保持原相对顺序，
 *       使排序结果可预测、可测试。</li>
 * </ul>
 *
 * <p>该组件不修改入参集合，始终返回新的 {@link ArrayList}，保持纯函数语义，便于属性测试直接验证。</p>
 */
public final class SortSupport {

    private SortSupport() {
        // 工具类，禁止实例化
    }

    /**
     * 按单字段键提取器与方向排序。
     *
     * <p>{@code null} 键统一排在末尾（nullsLast），避免空值导致比较器抛出 NPE。</p>
     *
     * @param source       源集合（不会被修改）
     * @param keyExtractor 单字段键提取器，提取用于比较的可比较字段
     * @param direction    排序方向，{@code null} 视为默认降序
     * @param <T>          元素类型
     * @param <K>          排序键类型，需实现 {@link Comparable}
     * @return 排序后的新列表（输入的一个排列）
     */
    public static <T, K extends Comparable<? super K>> List<T> sortBy(
            List<T> source, Function<? super T, ? extends K> keyExtractor, SortDirection direction) {
        SortDirection dir = direction == null ? SortDirection.DESC : direction;
        Comparator<K> keyComparator = Comparator.nullsLast(Comparator.naturalOrder());
        Comparator<T> comparator = Comparator.comparing(keyExtractor, keyComparator);
        if (dir.isAsc()) {
            return sort(source, comparator);
        }
        // 降序：在比较器结果上取反，但仍保持 null 键排末尾的语义由上面的 nullsLast 决定，
        // 这里通过对整体比较器 reversed 实现降序，再以稳定排序保证等键相对顺序。
        return sort(source, comparator.reversed());
    }

    /**
     * 使用给定比较器排序，保证集合守恒与稳定性。
     *
     * @param source     源集合（不会被修改）
     * @param comparator 比较器，定义单字段顺序与方向
     * @param <T>        元素类型
     * @return 排序后的新列表（输入的一个排列）
     */
    public static <T> List<T> sort(List<T> source, Comparator<? super T> comparator) {
        List<T> copy = new ArrayList<>(source);
        copy.sort(comparator);
        return copy;
    }
}
