package com.rental.platform.common.pagination;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通用分页不变量属性测试（任务 1.6）。
 *
 * <p>Feature: house-rental-platform, Property 5: 通用分页不变量 —— 对任意结果集合与分页参数
 * （页号、每页大小），返回的每页记录数不超过该接口规定的上限（列表 ≤20/≤100、待审核房源 ≤50、
 * 坐标点 ≤500、Banner ≤10、推荐位 ≤20、总账 ≤100），且 {@code total} 等于实际匹配总数、
 * {@code totalPages = ceil(total/size)}。</p>
 *
 * <p><b>Validates: Requirements 1.7, 2.2, 4.5, 9.1, 11.1, 14.3, 16.7</b></p>
 *
 * <p>生成策略：随机全集大小（任意整数列表）、随机页号（含越界值）、随机每页大小
 * （含负值/零/超上限），上限从 {@link PageCaps} 的全部接口常量中抽取，从而以同一套不变量
 * 覆盖所有接口的分页上限约束。</p>
 */
class PaginationInvariantPropertyTest {

    /** 各接口分页上限，覆盖需求中出现的全部上限取值。 */
    @Provide
    Arbitrary<Integer> caps() {
        return Arbitraries.of(
                PageCaps.DEFAULT_SIZE,      // 20
                PageCaps.LIST_MAX,          // 100
                PageCaps.FAVORITE_MAX,      // 20
                PageCaps.PENDING_AUDIT_MAX, // 50
                PageCaps.MAP_POINT_MAX,     // 500
                PageCaps.BANNER_MAX,        // 10
                PageCaps.FEATURED_MAX,      // 20
                PageCaps.LEDGER_MAX         // 100
        );
    }

    /**
     * 随机全集：元素为任意整数的列表，规模 0–550。
     *
     * <p>上界取 550 是为了在最大上限（坐标点 500）下仍能跨越分页边界，产生多页结果，
     * 从而真实检验每页裁剪逻辑；同时规模可控，保证属性测试快速收敛。</p>
     */
    @Provide
    Arbitrary<List<Integer>> resultSets() {
        return Arbitraries.integers().between(-10_000, 10_000)
                .list().ofMinSize(0).ofMaxSize(550);
    }

    /**
     * Feature: house-rental-platform, Property 5: 通用分页不变量。
     *
     * <p>对 {@link PageResult#paginate(List, PageRequest)} 断言三条核心不变量：
     * （1）当前页记录数 ≤ size ≤ 接口上限；（2）{@code total} 等于全集实际大小；
     * （3）{@code totalPages == ceil(total/size)}。</p>
     */
    @Property(tries = 100)
    @Label("Property 5: paginate 满足分页三不变量（记录数≤上限、total准确、totalPages=ceil）")
    void paginateSatisfiesInvariants(
            @ForAll("resultSets") List<Integer> all,
            @ForAll @IntRange(min = -50, max = 100_000) int rawPage,
            @ForAll @IntRange(min = -50, max = 2_000) int rawSize,
            @ForAll("caps") int cap) {

        PageRequest req = PageRequest.of(rawPage, rawSize, cap);
        PageResult<Integer> result = PageResult.paginate(all, req);

        int size = req.size();

        // 不变量 1：每页记录数 ≤ size ≤ 该接口上限
        assertTrue(size <= cap,
                () -> "裁剪后的 size=" + size + " 不应超过接口上限 cap=" + cap);
        assertTrue(result.getRecords().size() <= size,
                () -> "当前页记录数 " + result.getRecords().size() + " 超过了 size=" + size);
        assertTrue(result.getRecords().size() <= cap,
                () -> "当前页记录数 " + result.getRecords().size() + " 超过了接口上限 cap=" + cap);

        // 不变量 2：total 等于实际匹配总数（全集大小）
        assertEquals((long) all.size(), result.getTotal(),
                "total 必须等于全集实际大小");

        // 不变量 3：totalPages == ceil(total/size)
        long expectedTotalPages = all.isEmpty() ? 0 : ((long) all.size() + size - 1) / size;
        assertEquals((int) expectedTotalPages, result.getTotalPages(),
                "totalPages 必须等于 ceil(total/size)");
    }

    /**
     * Feature: house-rental-platform, Property 5: 通用分页不变量（切片守恒）。
     *
     * <p>附加不变量：逐页截取并按页号顺序拼接，应精确还原原全集——既无重复也无遗漏，
     * 顺序保持一致。这保证了分页是对结果集的一次"划分"（partition）。</p>
     */
    @Property(tries = 100)
    @Label("Property 5: 各页切片按序拼接精确还原全集（无重复、无遗漏）")
    void pagesPartitionTheFullSet(
            @ForAll("resultSets") List<Integer> all,
            @ForAll @IntRange(min = -10, max = 2_000) int rawSize,
            @ForAll("caps") int cap) {

        int size = PageRequest.of(1, rawSize, cap).size();
        int totalPages = PageResult.computeTotalPages(all.size(), size);

        List<Integer> reassembled = new ArrayList<>();
        for (int page = 1; page <= totalPages; page++) {
            PageResult<Integer> r = PageResult.paginate(all, PageRequest.of(page, size, cap));
            assertTrue(r.getRecords().size() <= size,
                    () -> "某页记录数超过 size=" + size);
            reassembled.addAll(r.getRecords());
        }

        assertEquals(all, reassembled,
                "逐页拼接的结果必须与原全集完全一致（顺序、元素、数量）");
    }

    /**
     * Feature: house-rental-platform, Property 5: 通用分页不变量（数据库分页装配）。
     *
     * <p>对 {@link PageResult#of(List, long, PageRequest)} 断言：给定任意匹配总数
     * {@code total}（模拟由 DAO 查询得到），{@code totalPages == ceil(total/size)}
     * 且 {@code total} 原样保留。覆盖按数据库分页装配的接口（如支付记录 4.5、账户 9.1、
     * 订单 11.1、总账 14.3、结算单 16.7）。</p>
     */
    @Property(tries = 100)
    @Label("Property 5: PageResult.of 的 totalPages=ceil(total/size) 且 total 准确")
    void ofComputesTotalPagesAsCeil(
            @ForAll @LongRange(min = 0, max = 100_000_000L) long total,
            @ForAll @IntRange(min = -10, max = 2_000) int rawSize,
            @ForAll("caps") int cap) {

        PageRequest req = PageRequest.of(1, rawSize, cap);
        int size = req.size();

        PageResult<Integer> result = PageResult.of(List.<Integer>of(), total, req);

        long expectedTotalPages = total <= 0 ? 0 : (total + size - 1) / size;
        assertEquals((int) expectedTotalPages, result.getTotalPages(),
                "totalPages 必须等于 ceil(total/size)");
        assertEquals(total, result.getTotal(), "total 必须原样保留");
        assertTrue(size <= cap, "size 不应超过接口上限");
    }
}
