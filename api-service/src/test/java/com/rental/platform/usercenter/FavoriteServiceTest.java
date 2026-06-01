package com.rental.platform.usercenter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.RentalOrderMapper;
import com.rental.platform.usercenter.entity.BrowseHistory;
import com.rental.platform.usercenter.entity.Favorite;
import com.rental.platform.usercenter.mapper.BrowseHistoryMapper;
import com.rental.platform.usercenter.mapper.FavoriteMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DuplicateKeyException;

/**
 * {@link FavoriteService} 行为单元测试（任务 5.4）。
 *
 * <p>在 mapper 边界使用 Mockito 桩，聚焦验证服务自身的真实分支逻辑（需求 1.7/1.8/1.9）：</p>
 * <ul>
 *   <li>收藏幂等：已收藏时不再插入；未收藏且未达上限时插入（需求 1.8）。</li>
 *   <li>上限 1000：达上限时收藏新房源被拒绝、不插入（需求 1.8）。</li>
 *   <li>并发兜底：插入触发唯一索引冲突时转译为「已存在」（需求 1.8）。</li>
 *   <li>取消收藏幂等：存在则移除、不存在则保持不变（需求 1.9）。</li>
 *   <li>三类列表分页：每页上限 20，返回正确的 total 与 totalPages（需求 1.7）。</li>
 * </ul>
 *
 * <p>注：{@code addFavorite} 内部先调用一次 {@code selectCount}（存在性检查）再调用一次
 * {@code selectCount}（统计总数），调用顺序确定，故以 {@code thenReturn(first, second)} 顺序桩注入。</p>
 */
class FavoriteServiceTest {

    private FavoriteMapper favoriteMapper;
    private BrowseHistoryMapper browseHistoryMapper;
    private RentalOrderMapper rentalOrderMapper;
    private FavoriteService service;

    @BeforeEach
    void setUp() {
        favoriteMapper = mock(FavoriteMapper.class);
        browseHistoryMapper = mock(BrowseHistoryMapper.class);
        rentalOrderMapper = mock(RentalOrderMapper.class);
        service = new FavoriteService(favoriteMapper, browseHistoryMapper, rentalOrderMapper);
    }

    // ------------------------------------------------------------------
    // 收藏（需求 1.8）
    // ------------------------------------------------------------------

    @Test
    void addFavorite_newListingBelowCap_inserts() {
        // FOR UPDATE 计数返回 5（未达上限），存在性检查 selectCount 返回 0（未收藏）
        when(favoriteMapper.countByTenantForUpdate(1L)).thenReturn(5L);
        when(favoriteMapper.selectCount(any())).thenReturn(0L);

        FavoriteRules.AddOutcome outcome = service.addFavorite(1L, 100L);

        assertEquals(FavoriteRules.AddOutcome.ADDED, outcome);
        verify(favoriteMapper, times(1)).insert(any(Favorite.class));
        verify(favoriteMapper, times(1)).countByTenantForUpdate(1L);
    }

    @Test
    void addFavorite_alreadyFavorited_isIdempotentNoInsert() {
        // 已存在该收藏：当前总数无论多少都视为幂等无操作
        when(favoriteMapper.countByTenantForUpdate(1L)).thenReturn(1L);
        when(favoriteMapper.selectCount(any())).thenReturn(1L);

        FavoriteRules.AddOutcome outcome = service.addFavorite(1L, 100L);

        assertEquals(FavoriteRules.AddOutcome.ALREADY_EXISTS, outcome);
        verify(favoriteMapper, never()).insert(any(Favorite.class));
    }

    @Test
    void addFavorite_newListingAtCap_rejectedNoInsert() {
        // 当前总数已达上限 1000，且未收藏（0）
        when(favoriteMapper.countByTenantForUpdate(1L)).thenReturn(1000L);
        when(favoriteMapper.selectCount(any())).thenReturn(0L);

        FavoriteRules.AddOutcome outcome = service.addFavorite(1L, 100L);

        assertEquals(FavoriteRules.AddOutcome.REJECTED_CAP_EXCEEDED, outcome);
        verify(favoriteMapper, never()).insert(any(Favorite.class));
    }

    @Test
    void addFavorite_duplicateKeyOnInsert_translatedToAlreadyExists() {
        // 通过 FOR UPDATE 计数(5) 与存在性检查(0)，但插入时唯一索引兜底冲突
        when(favoriteMapper.countByTenantForUpdate(1L)).thenReturn(5L);
        when(favoriteMapper.selectCount(any())).thenReturn(0L);
        when(favoriteMapper.insert(any(Favorite.class)))
                .thenThrow(new DuplicateKeyException("uk_favorite_tenant_listing"));

        FavoriteRules.AddOutcome outcome = service.addFavorite(1L, 100L);

        assertEquals(FavoriteRules.AddOutcome.ALREADY_EXISTS, outcome);
    }

    @Test
    void addFavorite_acquiresForUpdateLockBeforeExistenceCheckAndInsert() {
        // 验证调用顺序：FOR UPDATE 计数 → 存在性检查 → 插入。
        // 顺序错乱会导致 1000 上限的原子性失效（需求 1.8）。
        when(favoriteMapper.countByTenantForUpdate(1L)).thenReturn(0L);
        when(favoriteMapper.selectCount(any())).thenReturn(0L);

        FavoriteRules.AddOutcome outcome = service.addFavorite(1L, 100L);

        assertEquals(FavoriteRules.AddOutcome.ADDED, outcome);
        InOrder inOrder = inOrder(favoriteMapper);
        inOrder.verify(favoriteMapper).countByTenantForUpdate(1L);
        inOrder.verify(favoriteMapper).selectCount(any());
        inOrder.verify(favoriteMapper).insert(any(Favorite.class));
    }

    // ------------------------------------------------------------------
    // 取消收藏（需求 1.9）
    // ------------------------------------------------------------------

    @Test
    void removeFavorite_existing_removed() {
        when(favoriteMapper.delete(any())).thenReturn(1);

        FavoriteRules.RemoveOutcome outcome = service.removeFavorite(1L, 100L);

        assertEquals(FavoriteRules.RemoveOutcome.REMOVED, outcome);
    }

    @Test
    void removeFavorite_absent_keepsListUnchanged() {
        when(favoriteMapper.delete(any())).thenReturn(0);

        FavoriteRules.RemoveOutcome outcome = service.removeFavorite(1L, 999L);

        assertEquals(FavoriteRules.RemoveOutcome.NOT_PRESENT, outcome);
    }

    // ------------------------------------------------------------------
    // 分页列表（需求 1.7，每页 ≤ 20）
    // ------------------------------------------------------------------

    @Test
    @SuppressWarnings("unchecked")
    void listFavorites_paginates_withTotalAndTotalPages() {
        List<Favorite> records = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Favorite f = new Favorite();
            f.setId((long) i);
            f.setTenantId(1L);
            f.setListingId((long) (100 + i));
            f.setCreatedAt(LocalDateTime.now());
            records.add(f);
        }
        // 模拟物理分页：填充当前页 20 条、总数 45 条
        when(favoriteMapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<Favorite> page = inv.getArgument(0);
            page.setRecords(records);
            page.setTotal(45L);
            return page;
        });

        PageResult<Favorite> result = service.listFavorites(1L, 1, 20);

        assertEquals(45L, result.getTotal());
        assertEquals(20, result.getRecords().size());
        assertEquals(20, result.getSize());
        assertEquals(3, result.getTotalPages()); // ceil(45/20) = 3
    }

    @Test
    @SuppressWarnings("unchecked")
    void listFavorites_sizeClampedTo20() {
        when(favoriteMapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<Favorite> page = inv.getArgument(0);
            page.setRecords(new ArrayList<>());
            page.setTotal(0L);
            return page;
        });

        // 请求每页 100 条，应被裁剪到收藏列表上限 20（PageCaps.FAVORITE_MAX）
        PageResult<Favorite> result = service.listFavorites(1L, 1, 100);

        assertEquals(20, result.getSize());
        assertEquals(0L, result.getTotal());
        assertEquals(0, result.getTotalPages());
    }

    @Test
    @SuppressWarnings("unchecked")
    void listHistory_paginates_withTotalAndTotalPages() {
        List<BrowseHistory> records = new ArrayList<>();
        BrowseHistory h = new BrowseHistory();
        h.setId(1L);
        h.setTenantId(1L);
        h.setListingId(100L);
        h.setViewedAt(LocalDateTime.now());
        records.add(h);
        when(browseHistoryMapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<BrowseHistory> page = inv.getArgument(0);
            page.setRecords(records);
            page.setTotal(1L);
            return page;
        });

        PageResult<BrowseHistory> result = service.listHistory(1L, 1, 20);

        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getRecords().size());
        assertEquals(1, result.getTotalPages());
    }

    @Test
    @SuppressWarnings("unchecked")
    void listLeases_paginates_withTotalAndTotalPages() {
        List<RentalOrder> records = new ArrayList<>();
        RentalOrder o = new RentalOrder();
        o.setId(1L);
        o.setTenantId(1L);
        records.add(o);
        when(rentalOrderMapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<RentalOrder> page = inv.getArgument(0);
            page.setRecords(records);
            page.setTotal(21L);
            return page;
        });

        PageResult<RentalOrder> result = service.listLeases(1L, 1, 20);

        assertEquals(21L, result.getTotal());
        assertEquals(1, result.getRecords().size());
        assertEquals(2, result.getTotalPages()); // ceil(21/20) = 2
    }

    // ------------------------------------------------------------------
    // 浏览记录写入（需求 1.7 历史列表数据来源）
    // ------------------------------------------------------------------

    @Test
    void recordBrowse_existing_updatesViewedTime() {
        BrowseHistory existing = new BrowseHistory();
        existing.setId(1L);
        existing.setTenantId(1L);
        existing.setListingId(100L);
        existing.setViewedAt(LocalDateTime.now().minusDays(1));
        when(browseHistoryMapper.selectOne(any())).thenReturn(existing);

        service.recordBrowse(1L, 100L);

        verify(browseHistoryMapper, times(1)).updateById(any(BrowseHistory.class));
        verify(browseHistoryMapper, never()).insert(any(BrowseHistory.class));
    }

    @Test
    void recordBrowse_new_inserts() {
        when(browseHistoryMapper.selectOne(any())).thenReturn(null);

        service.recordBrowse(1L, 100L);

        verify(browseHistoryMapper, times(1)).insert(any(BrowseHistory.class));
        verify(browseHistoryMapper, never()).updateById(any(BrowseHistory.class));
    }
}
