package com.rental.platform.usercenter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * {@link FavoriteRules} 收藏规则纯函数的示例/边界单元测试（任务 5.4）。
 *
 * <p>以确定性的具体场景验证收藏 add/remove 的幂等性与上限判定（需求 1.8/1.9）；
 * 全量输入空间的不变量由属性测试任务 5.5（Property 2）覆盖。</p>
 */
class FavoriteRulesTest {

    // ------------------------------------------------------------------
    // decideAdd（需求 1.8）
    // ------------------------------------------------------------------

    @Test
    void decideAdd_newListingBelowCap_added() {
        assertThat(FavoriteRules.decideAdd(0, false)).isEqualTo(FavoriteRules.AddOutcome.ADDED);
        assertThat(FavoriteRules.decideAdd(999, false)).isEqualTo(FavoriteRules.AddOutcome.ADDED);
    }

    @Test
    void decideAdd_alreadyFavorited_isIdempotentNoOp() {
        // 已收藏：无论当前总数多少（含恰好/超过上限），重复收藏都视为成功的无操作
        assertThat(FavoriteRules.decideAdd(0, true)).isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
        assertThat(FavoriteRules.decideAdd(1000, true)).isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
        assertThat(FavoriteRules.decideAdd(5000, true)).isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
    }

    @Test
    void decideAdd_newListingAtCap_rejected() {
        assertThat(FavoriteRules.decideAdd(1000, false))
                .isEqualTo(FavoriteRules.AddOutcome.REJECTED_CAP_EXCEEDED);
        assertThat(FavoriteRules.decideAdd(1001, false))
                .isEqualTo(FavoriteRules.AddOutcome.REJECTED_CAP_EXCEEDED);
    }

    @Test
    void maxFavorites_is1000() {
        assertThat(FavoriteRules.MAX_FAVORITES).isEqualTo(1000);
    }

    // ------------------------------------------------------------------
    // decideRemove（需求 1.9）
    // ------------------------------------------------------------------

    @Test
    void decideRemove_present_removed_absent_notPresent() {
        assertThat(FavoriteRules.decideRemove(true)).isEqualTo(FavoriteRules.RemoveOutcome.REMOVED);
        assertThat(FavoriteRules.decideRemove(false)).isEqualTo(FavoriteRules.RemoveOutcome.NOT_PRESENT);
    }

    // ------------------------------------------------------------------
    // applyAdd / applyRemove（内存集合上的状态推进）
    // ------------------------------------------------------------------

    @Test
    void applyAdd_repeatedAdd_doesNotDuplicate() {
        Set<Long> favorites = new HashSet<>();

        assertThat(FavoriteRules.applyAdd(favorites, 42L)).isEqualTo(FavoriteRules.AddOutcome.ADDED);
        assertThat(FavoriteRules.applyAdd(favorites, 42L))
                .isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);

        // 重复收藏不产生重复记录：集合中 42 只出现一次（Set 语义 + 幂等判定）
        assertThat(favorites).containsExactly(42L);
    }

    @Test
    void applyRemove_repeatedRemove_equivalentToRemoveOnce() {
        Set<Long> favorites = new HashSet<>(Set.of(7L));

        assertThat(FavoriteRules.applyRemove(favorites, 7L)).isEqualTo(FavoriteRules.RemoveOutcome.REMOVED);
        assertThat(favorites).isEmpty();

        // 再次取消：列表保持不变（幂等）
        assertThat(FavoriteRules.applyRemove(favorites, 7L))
                .isEqualTo(FavoriteRules.RemoveOutcome.NOT_PRESENT);
        assertThat(favorites).isEmpty();
    }

    @Test
    void applyAdd_neverExceedsCap_evenUnderManyAdds() {
        Set<Long> favorites = new HashSet<>();
        // 填满到上限
        for (long i = 0; i < FavoriteRules.MAX_FAVORITES; i++) {
            assertThat(FavoriteRules.applyAdd(favorites, i)).isEqualTo(FavoriteRules.AddOutcome.ADDED);
        }
        assertThat(favorites).hasSize(FavoriteRules.MAX_FAVORITES);

        // 收藏一个新房源被拒绝，总数不超过上限
        assertThat(FavoriteRules.applyAdd(favorites, 100_000L))
                .isEqualTo(FavoriteRules.AddOutcome.REJECTED_CAP_EXCEEDED);
        assertThat(favorites).hasSize(FavoriteRules.MAX_FAVORITES);

        // 重新收藏一个已存在项仍是无操作成功，且不增加总数
        assertThat(FavoriteRules.applyAdd(favorites, 0L))
                .isEqualTo(FavoriteRules.AddOutcome.ALREADY_EXISTS);
        assertThat(favorites).hasSize(FavoriteRules.MAX_FAVORITES);
    }
}
