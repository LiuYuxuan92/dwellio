package com.rental.platform.usercenter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/**
 * {@link FavoriteRules} 的属性测试：收藏与取消收藏的幂等性与上限（任务 5.5）。
 *
 * <p>对应设计文档正确性属性 <b>Property 2（收藏与取消收藏的幂等性与上限）</b>，校验需求
 * 1.8/1.9：对任意承租人收藏列表与任意房源 ID 序列——
 * <ol>
 *   <li><b>重复收藏不产生重复记录</b>：对同一房源重复收藏不改变收藏集合，且收藏集合中该房源至多出现一次；</li>
 *   <li><b>重复取消等价于取消一次</b>：对同一房源重复取消收藏与仅取消一次得到完全相同的收藏集合；</li>
 *   <li><b>总数 ≤ 1000</b>：在任意收藏/取消操作序列下，任意时刻收藏总数都不超过
 *       {@link FavoriteRules#MAX_FAVORITES}。</li>
 * </ol>
 *
 * <p>测试以纯函数方式直接驱动 {@link FavoriteRules#applyAdd}/{@link FavoriteRules#applyRemove}
 * 在内存收藏集合（房源 ID 的 {@link Set}）上推进状态，无需真实 DB/Redis/Spring 容器
 * （参照 {@code RbacDecisionPropertyTest} 的同类设计）。所有不变量均以「操作前/操作后的集合状态」
 * 为预言机进行断言，独立于被测判定函数 {@link FavoriteRules#decideAdd}/{@link FavoriteRules#decideRemove}
 * 的内部分支，因此能真正检验其语义而非复述其实现。</p>
 *
 * <p><b>Validates: Requirements 1.8, 1.9</b></p>
 */
// Feature: house-rental-platform, Property 2: 收藏与取消收藏的幂等性与上限——对任意承租人收藏列表与任意房源 ID 序列，重复执行收藏操作不产生重复记录、重复执行取消收藏等价于执行一次，且收藏总数在任何时刻不超过 1000。
class FavoriteRulesPropertyTest {

    private static final int CAP = FavoriteRules.MAX_FAVORITES;

    // ------------------------------------------------------------------
    // 领域对象：收藏/取消收藏操作序列
    // ------------------------------------------------------------------

    /** 一次操作的类型。 */
    enum OpType {
        ADD,
        REMOVE
    }

    /**
     * 一次收藏域操作。
     *
     * @param type      操作类型（收藏 / 取消收藏）
     * @param listingId 目标房源 ID
     */
    record Op(OpType type, long listingId) {
        @Override
        public String toString() {
            return type + "(" + listingId + ")";
        }
    }

    // ------------------------------------------------------------------
    // 生成器
    // ------------------------------------------------------------------

    /**
     * 任意收藏/取消收藏操作序列生成器。
     *
     * <p>收藏操作以 3:1 的比例偏向 {@link OpType#ADD}，使收藏集合倾向于增长（更可能触及上限）；
     * 房源 ID 取自较小区间 {@code [1, 64]}，使同一房源被重复收藏/取消的概率显著提高，从而密集地
     * 检验幂等语义。序列长度 0–200，覆盖空序列与较长的交织序列。</p>
     */
    @Provide
    Arbitrary<List<Op>> operationSequences() {
        Arbitrary<OpType> typeArb =
                Arbitraries.of(OpType.ADD, OpType.ADD, OpType.ADD, OpType.REMOVE);
        Arbitrary<Long> idArb = Arbitraries.longs().between(1, 64);
        Arbitrary<Op> opArb = Combinators.combine(typeArb, idArb).as(Op::new);
        return opArb.list().ofMaxSize(200);
    }

    /** 一个随机收藏集合（房源 ID 子集），规模 0–32，远低于上限，用于幂等性单步属性。 */
    @Provide
    Arbitrary<Set<Long>> favoriteSets() {
        return Arbitraries.longs().between(1, 200).set().ofMaxSize(32);
    }

    // ------------------------------------------------------------------
    // 属性 1：任意操作序列下，总数恒 ≤ 1000，且每步结果与集合状态自洽
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 2: 收藏与取消收藏的幂等性与上限
    @Property(tries = 300)
    @Label("Property 2: 任意操作序列下收藏总数恒 ≤1000，且每步判定结果与集合前后状态一致")
    void capNeverExceeded_andEachStepConsistent(@ForAll("operationSequences") List<Op> ops) {
        Set<Long> favorites = new HashSet<>();

        for (Op op : ops) {
            boolean presentBefore = favorites.contains(op.listingId());
            int sizeBefore = favorites.size();

            if (op.type() == OpType.ADD) {
                FavoriteRules.AddOutcome outcome = FavoriteRules.applyAdd(favorites, op.listingId());
                switch (outcome) {
                    case ADDED -> {
                        // 仅当此前未收藏且未达上限时才新增，集合恰好增长 1 且现包含该房源
                        assertThat(presentBefore).as("ADDED 仅发生在此前未收藏时").isFalse();
                        assertThat(sizeBefore).as("ADDED 仅发生在未达上限时").isLessThan(CAP);
                        assertThat(favorites).contains(op.listingId());
                        assertThat(favorites).hasSize(sizeBefore + 1);
                    }
                    case ALREADY_EXISTS -> {
                        // 重复收藏：此前已收藏，集合不变（不产生重复记录）
                        assertThat(presentBefore).as("ALREADY_EXISTS 仅发生在此前已收藏时").isTrue();
                        assertThat(favorites).hasSize(sizeBefore);
                        assertThat(favorites).contains(op.listingId());
                    }
                    case REJECTED_CAP_EXCEEDED -> {
                        // 达上限收藏新房源被拒：此前未收藏且已达上限，集合不变
                        assertThat(presentBefore).as("REJECTED 仅发生在此前未收藏时").isFalse();
                        assertThat(sizeBefore).as("REJECTED 仅发生在已达上限时").isGreaterThanOrEqualTo(CAP);
                        assertThat(favorites).hasSize(sizeBefore);
                        assertThat(favorites).doesNotContain(op.listingId());
                    }
                }
            } else {
                FavoriteRules.RemoveOutcome outcome =
                        FavoriteRules.applyRemove(favorites, op.listingId());
                switch (outcome) {
                    case REMOVED -> {
                        assertThat(presentBefore).as("REMOVED 仅发生在此前已收藏时").isTrue();
                        assertThat(favorites).doesNotContain(op.listingId());
                        assertThat(favorites).hasSize(sizeBefore - 1);
                    }
                    case NOT_PRESENT -> {
                        // 取消不存在项：集合保持不变（幂等）
                        assertThat(presentBefore).as("NOT_PRESENT 仅发生在此前未收藏时").isFalse();
                        assertThat(favorites).hasSize(sizeBefore);
                    }
                }
            }

            // 核心不变量（需求 1.8）：任意时刻收藏总数都不超过上限
            assertThat(favorites.size())
                    .as("收藏总数任何时刻都不得超过上限 " + CAP)
                    .isLessThanOrEqualTo(CAP);
        }
    }

    // ------------------------------------------------------------------
    // 属性 2：重复收藏不产生重复记录（幂等）
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 2: 收藏与取消收藏的幂等性与上限
    @Property(tries = 300)
    @Label("Property 2: 重复收藏同一房源不改变集合且不产生重复记录")
    void repeatedAdd_isIdempotent_noDuplicate(@ForAll("favoriteSets") Set<Long> initial,
                                              @ForAll @IntRange(min = 1, max = 220) long listingId) {
        Set<Long> favorites = new HashSet<>(initial);

        // 首次收藏（初始集合规模 ≤32 < 上限，故未收藏过的房源必定 ADDED）
        boolean presentInitially = favorites.contains(listingId);
        FavoriteRules.AddOutcome first = FavoriteRules.applyAdd(favorites, listingId);
        if (presentInitially) {
            assertThat(first).isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
        } else {
            assertThat(first).isEqualTo(FavoriteRules.AddOutcome.ADDED);
        }
        // 收藏后该房源必定在集合中
        assertThat(favorites).contains(listingId);

        Set<Long> afterFirst = new HashSet<>(favorites);

        // 连续多次重复收藏：均为 ALREADY_EXISTS，且集合始终保持不变（不产生重复记录）
        for (int i = 0; i < 5; i++) {
            FavoriteRules.AddOutcome repeat = FavoriteRules.applyAdd(favorites, listingId);
            assertThat(repeat)
                    .as("重复收藏同一房源应视为已存在的无操作")
                    .isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
            assertThat(favorites)
                    .as("重复收藏不得改变收藏集合（不产生重复记录）")
                    .isEqualTo(afterFirst);
        }
        // 该房源在集合中至多出现一次（Set 语义下即「恰好一次」）
        long occurrences = favorites.stream().filter(id -> id == listingId).count();
        assertThat(occurrences).as("同一房源在收藏集合中至多出现一次").isEqualTo(1L);
    }

    // ------------------------------------------------------------------
    // 属性 3：重复取消收藏等价于取消一次（幂等）
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 2: 收藏与取消收藏的幂等性与上限
    @Property(tries = 300)
    @Label("Property 2: 重复取消收藏与仅取消一次得到完全相同的收藏集合")
    void repeatedRemove_equivalentToRemoveOnce(@ForAll("favoriteSets") Set<Long> initial,
                                               @ForAll @IntRange(min = 1, max = 220) long listingId) {
        // 路径 A：仅取消一次
        Set<Long> removeOnce = new HashSet<>(initial);
        FavoriteRules.RemoveOutcome firstOutcome = FavoriteRules.applyRemove(removeOnce, listingId);

        // 路径 B：连续取消多次
        Set<Long> removeMany = new HashSet<>(initial);
        FavoriteRules.RemoveOutcome firstOfMany = FavoriteRules.applyRemove(removeMany, listingId);
        for (int i = 0; i < 5; i++) {
            FavoriteRules.RemoveOutcome repeat = FavoriteRules.applyRemove(removeMany, listingId);
            // 第二次及以后的取消必定是「不存在」的无操作
            assertThat(repeat)
                    .as("已移除后再次取消应为不存在的无操作")
                    .isEqualTo(FavoriteRules.RemoveOutcome.NOT_PRESENT);
        }

        // 首次结果两路一致
        assertThat(firstOfMany).isEqualTo(firstOutcome);
        // 关键等价性：重复取消的最终集合 == 仅取消一次的最终集合
        assertThat(removeMany)
                .as("重复取消收藏应与仅取消一次得到相同的收藏集合")
                .isEqualTo(removeOnce);
        // 取消后该房源必定不在集合中
        assertThat(removeOnce).doesNotContain(listingId);
    }

    // ------------------------------------------------------------------
    // 属性 4：连续收藏大量不同房源时，总数严格封顶于 1000，超出部分一律被拒
    // ------------------------------------------------------------------

    // Feature: house-rental-platform, Property 2: 收藏与取消收藏的幂等性与上限
    @Property(tries = 100)
    @Label("Property 2: 收藏任意数量的不同房源，集合规模严格封顶于 1000，超出部分被拒")
    void addingManyDistinctListings_capsAtMax(@ForAll @IntRange(min = 0, max = 1300) int distinctCount) {
        Set<Long> favorites = new HashSet<>();
        List<Long> ids = new ArrayList<>(distinctCount);
        for (long id = 1; id <= distinctCount; id++) {
            ids.add(id);
        }

        for (long id : ids) {
            FavoriteRules.AddOutcome outcome = FavoriteRules.applyAdd(favorites, id);
            if (id <= CAP) {
                assertThat(outcome)
                        .as("第 " + id + " 个不同房源（未达上限）应被收藏")
                        .isEqualTo(FavoriteRules.AddOutcome.ADDED);
            } else {
                assertThat(outcome)
                        .as("第 " + id + " 个不同房源（已达上限）应被拒绝")
                        .isEqualTo(FavoriteRules.AddOutcome.REJECTED_CAP_EXCEEDED);
            }
            // 任意时刻不超过上限
            assertThat(favorites.size()).isLessThanOrEqualTo(CAP);
        }

        // 最终规模恰为 min(distinctCount, 1000)
        assertThat(favorites).hasSize(Math.min(distinctCount, CAP));
    }
}
