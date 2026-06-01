package com.rental.platform.common.pagination;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 6 的属性测试：排序保持集合守恒且有序。
 *
 * <p>校验 {@link SortSupport#sortBy(List, Function, SortDirection)} 满足以下不变量：</p>
 * <ol>
 *   <li><b>多重集合守恒</b>：排序输出是输入的一个排列——相同元素、相同重数（以频次表比较，而非仅比较 size）。</li>
 *   <li><b>有序性</b>：升序时按所选单字段非递减、降序时非递增；方向未指定（{@code null}）时默认降序。</li>
 *   <li><b>入参不可变</b>：排序不修改源集合，源集合在调用前后保持一致。</li>
 * </ol>
 *
 * <p>排序键统一生成为非空值：需求 2.3/7.1/10.1/15.3 针对的是按真实领域字段（价格、距离、更新时间、
 * 成交金额、带看时间）排序，这些字段不取空值；空值排序属于实现细节（nullsLast），不在本属性的验收范围内。</p>
 *
 * <p>Validates: Requirements 2.3, 7.1, 10.1, 15.3</p>
 */
// Feature: house-rental-platform, Property 6: 排序保持集合守恒且有序
class SortSupportPropertyTest {

    /** 仅含一个整型排序键的元素；小取值域使重复键与重复元素高概率出现，从而真正检验多重集合重数。 */
    record IntItem(int key) {
    }

    /** 房源风格的领域对象：唯一标识 + BigDecimal 价格键，用于检验真实字段（价格）排序。 */
    record PricedListing(long id, BigDecimal price) {
    }

    // Feature: house-rental-platform, Property 6: 排序保持集合守恒且有序
    @Property(tries = 200)
    void sortByIntKey_conservesMultisetAndIsOrdered_andDoesNotMutateInput(
            @ForAll("intItemLists") List<IntItem> source,
            @ForAll("directionsIncludingNull") SortDirection direction) {

        List<IntItem> snapshot = new ArrayList<>(source);

        List<IntItem> sorted = SortSupport.sortBy(source, IntItem::key, direction);

        // 3) 入参不可变：源集合在调用前后内容与顺序保持一致
        assertThat(source).isEqualTo(snapshot);

        // 1) 多重集合守恒：频次表完全一致（同元素、同重数）
        assertThat(frequency(sorted)).isEqualTo(frequency(snapshot));

        // 2) 有序性：null 方向默认降序
        boolean ascending = (direction == null ? SortDirection.DESC : direction).isAsc();
        for (int i = 0; i + 1 < sorted.size(); i++) {
            int current = sorted.get(i).key();
            int next = sorted.get(i + 1).key();
            if (ascending) {
                assertThat(current).as("ASC 应非递减，位置 %d", i).isLessThanOrEqualTo(next);
            } else {
                assertThat(current).as("DESC 应非递增，位置 %d", i).isGreaterThanOrEqualTo(next);
            }
        }
    }

    // Feature: house-rental-platform, Property 6: 排序保持集合守恒且有序
    @Property(tries = 200)
    void sortByBigDecimalPrice_conservesMultisetAndIsOrdered_andDoesNotMutateInput(
            @ForAll("listingLists") List<PricedListing> source,
            @ForAll("directionsIncludingNull") SortDirection direction) {

        List<PricedListing> snapshot = new ArrayList<>(source);

        List<PricedListing> sorted = SortSupport.sortBy(source, PricedListing::price, direction);

        // 3) 入参不可变
        assertThat(source).isEqualTo(snapshot);

        // 1) 多重集合守恒
        assertThat(frequency(sorted)).isEqualTo(frequency(snapshot));

        // 2) 有序性：按价格字段，null 方向默认降序；BigDecimal 必须以 compareTo 比较
        boolean ascending = (direction == null ? SortDirection.DESC : direction).isAsc();
        for (int i = 0; i + 1 < sorted.size(); i++) {
            int cmp = sorted.get(i).price().compareTo(sorted.get(i + 1).price());
            if (ascending) {
                assertThat(cmp).as("ASC 价格应非递减，位置 %d", i).isLessThanOrEqualTo(0);
            } else {
                assertThat(cmp).as("DESC 价格应非递增，位置 %d", i).isGreaterThanOrEqualTo(0);
            }
        }
    }

    // ---------- 生成器 ----------

    @Provide
    Arbitrary<List<IntItem>> intItemLists() {
        // 取值域 [-20, 20]：远小于列表长度，确保重复键/重复元素高概率出现，检验多重集合重数守恒
        Arbitrary<IntItem> item = Arbitraries.integers().between(-20, 20).map(IntItem::new);
        return item.list().ofMinSize(0).ofMaxSize(60);
    }

    @Provide
    Arbitrary<List<PricedListing>> listingLists() {
        // 合法价格域 0.01–9,999,999.99，保留 2 位小数；id 在小范围内取值以允许重复元素出现
        Arbitrary<BigDecimal> price = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999.99"))
                .ofScale(2);
        Arbitrary<Long> id = Arbitraries.longs().between(1L, 30L);
        Arbitrary<PricedListing> listing = Combinators.combine(id, price).as(PricedListing::new);
        return listing.list().ofMinSize(0).ofMaxSize(60);
    }

    @Provide
    Arbitrary<SortDirection> directionsIncludingNull() {
        // 含 null：用于检验"未指定方向默认降序"的语义
        return Arbitraries.of("asc", "desc", "none").map(token -> switch (token) {
            case "asc" -> SortDirection.ASC;
            case "desc" -> SortDirection.DESC;
            default -> null;
        });
    }

    // ---------- 辅助方法 ----------

    private static <T> Map<T, Long> frequency(List<T> items) {
        return items.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }
}
