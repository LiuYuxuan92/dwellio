package com.rental.platform.usercenter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.order.entity.RentalOrder;
import com.rental.platform.order.mapper.RentalOrderMapper;
import com.rental.platform.usercenter.entity.BrowseHistory;
import com.rental.platform.usercenter.entity.Favorite;
import com.rental.platform.usercenter.mapper.BrowseHistoryMapper;
import com.rental.platform.usercenter.mapper.FavoriteMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 收藏、历史浏览与租约服务（UserCenter 的列表与收藏部分，需求 1.7/1.8/1.9）。
 *
 * <p>对应设计文档「UserCenter」小节的以下接口契约：</p>
 * <ul>
 *   <li>{@code POST /user/favorites/{listingId}} → {@link #addFavorite}（收藏，幂等，上限 1000）。</li>
 *   <li>{@code DELETE /user/favorites/{listingId}} → {@link #removeFavorite}（取消收藏，幂等）。</li>
 *   <li>{@code GET /user/favorites} → {@link #listFavorites}（收藏分页列表，每页 ≤20）。</li>
 *   <li>{@code GET /user/history} → {@link #listHistory}（历史浏览分页列表，每页 ≤20）。</li>
 *   <li>{@code GET /user/leases} → {@link #listLeases}（当前租约分页列表，每页 ≤20）。</li>
 * </ul>
 *
 * <p><b>幂等与上限（需求 1.8/1.9）</b>：收藏 add/remove 的核心判定下沉到纯函数 {@link FavoriteRules}，
 * 使「重复收藏不产生重复记录、重复取消等价取消一次、总数 ≤1000」可被属性测试（Property 2，任务 5.5）
 * 直接驱动；本服务在其判定结果上叠加数据库读写，由两道 DB 端硬约束保障并发正确性：</p>
 * <ol>
 *   <li><b>上限原子化</b>：{@link #addFavorite} 在单一事务内首先调用
 *       {@link FavoriteMapper#countByTenantForUpdate}（{@code SELECT COUNT(*) ... FOR UPDATE}），
 *       借 InnoDB 唯一索引 {@code (tenant_id, listing_id)} 上的 next-key 锁，将「计数 + 上限判定 +
 *       插入」对同一承租人串行化；任何并发 {@code addFavorite} 在此承租人范围内的 {@code INSERT}
 *       都会被阻塞，从而 1000 上限不会被竞态打破（需求 1.8）。</li>
 *   <li><b>重复收藏兜底</b>：唯一索引 {@code (tenant_id, listing_id)} 拒绝同一 (承租人, 房源) 的
 *       第二条插入，捕获 {@link DuplicateKeyException} 后转译为幂等的
 *       {@link FavoriteRules.AddOutcome#ALREADY_EXISTS}。</li>
 * </ol>
 *
 * <p><b>分页（需求 1.7）</b>：收藏/历史/租约三类列表统一以 {@link PageCaps#FAVORITE_MAX}（20）为每页上限，
 * 经 {@link PageRequest} 裁剪后用 MyBatis-Plus 物理分页查询，返回携带 {@code total} 与
 * {@code totalPages} 的 {@link PageResult}。</p>
 */
@Service
public class FavoriteService {

    private final FavoriteMapper favoriteMapper;
    private final BrowseHistoryMapper browseHistoryMapper;
    private final RentalOrderMapper rentalOrderMapper;

    public FavoriteService(FavoriteMapper favoriteMapper,
                           BrowseHistoryMapper browseHistoryMapper,
                           RentalOrderMapper rentalOrderMapper) {
        this.favoriteMapper = favoriteMapper;
        this.browseHistoryMapper = browseHistoryMapper;
        this.rentalOrderMapper = rentalOrderMapper;
    }

    // ---------------------------------------------------------------------
    // 收藏（需求 1.8）
    // ---------------------------------------------------------------------

    /**
     * 收藏一个房源（幂等，单承租人上限 {@link FavoriteRules#MAX_FAVORITES}）。
     *
     * <p>语义（需求 1.8）：</p>
     * <ul>
     *   <li>该房源已被该承租人收藏 → 返回 {@link FavoriteRules.AddOutcome#ALREADY_EXISTS}，
     *       不新增重复记录（幂等无操作）。</li>
     *   <li>该房源未被收藏且当前收藏总数已达上限 1000 → 返回
     *       {@link FavoriteRules.AddOutcome#REJECTED_CAP_EXCEEDED}，不新增记录。</li>
     *   <li>否则插入一条收藏记录并返回 {@link FavoriteRules.AddOutcome#ADDED}。</li>
     * </ul>
     *
     * <p><b>原子性保证</b>：先调用
     * {@link FavoriteMapper#countByTenantForUpdate} 在事务内对该承租人的收藏索引范围加 next-key 锁，
     * 而后顺序执行存在性检查与插入。由此并发场景下「检查 + 插入」对同一承租人串行化（需求 1.8）：
     * 即便 1000 个并发请求同时调用本方法，最多只有上限内的若干个会得到 {@code ADDED}，
     * 超出部分要么因已存在被识别为 {@code ALREADY_EXISTS}（幂等），要么因总数达上限被拒绝
     * （{@code REJECTED_CAP_EXCEEDED}），收藏总数永远不会越界。</p>
     *
     * @param tenantId  承租人 ID
     * @param listingId 房源 ID
     * @return 收藏操作判定结果
     */
    @Transactional
    public FavoriteRules.AddOutcome addFavorite(Long tenantId, Long listingId) {
        // 1) 在事务内对该承租人的收藏索引范围加锁并取得当前总数（FOR UPDATE 串行化「检查+插入」）。
        //    锁必须在存在性检查之前获取，否则两并发事务可能各自先读到 alreadyFavorited=false、
        //    随后都通过上限检查并各自插入不同的 listingId，导致总数突破 1000（需求 1.8）。
        long currentCount = favoriteMapper.countByTenantForUpdate(tenantId);

        boolean alreadyFavorited = favoriteExists(tenantId, listingId);

        FavoriteRules.AddOutcome outcome = FavoriteRules.decideAdd(currentCount, alreadyFavorited);
        if (outcome != FavoriteRules.AddOutcome.ADDED) {
            return outcome;
        }

        Favorite favorite = new Favorite();
        favorite.setTenantId(tenantId);
        favorite.setListingId(listingId);
        favorite.setCreatedAt(LocalDateTime.now());
        try {
            favoriteMapper.insert(favorite);
        } catch (DuplicateKeyException e) {
            // 唯一索引 (tenant_id, listing_id) 兜底：理论上 FOR UPDATE 已串行化同承租人的写入，
            // 但若本服务在事务边界外被错误调用、或同一事务内重复触发收藏，仍可能命中唯一约束；
            // 任意情况下都将其转译为幂等的「已存在」语义，不向上抛错（需求 1.8）。
            return FavoriteRules.AddOutcome.ALREADY_EXISTS;
        }
        return FavoriteRules.AddOutcome.ADDED;
    }

    // ---------------------------------------------------------------------
    // 取消收藏（需求 1.9）
    // ---------------------------------------------------------------------

    /**
     * 取消收藏一个房源（幂等）。
     *
     * <p>语义（需求 1.9）：该房源在收藏列表中则移除并返回
     * {@link FavoriteRules.RemoveOutcome#REMOVED}；不在列表中则保持收藏列表不变并返回
     * {@link FavoriteRules.RemoveOutcome#NOT_PRESENT}（幂等无操作，不报错）。</p>
     *
     * @param tenantId  承租人 ID
     * @param listingId 房源 ID
     * @return 取消收藏操作判定结果
     */
    @Transactional
    public FavoriteRules.RemoveOutcome removeFavorite(Long tenantId, Long listingId) {
        int removed = favoriteMapper.delete(
                new LambdaQueryWrapper<Favorite>()
                        .eq(Favorite::getTenantId, tenantId)
                        .eq(Favorite::getListingId, listingId));
        return FavoriteRules.decideRemove(removed > 0);
    }

    // ---------------------------------------------------------------------
    // 分页列表（需求 1.7）
    // ---------------------------------------------------------------------

    /**
     * 分页查询承租人的收藏列表（每页 ≤ {@link PageCaps#FAVORITE_MAX}，按收藏时间倒序）。
     *
     * @param tenantId 承租人 ID
     * @param rawPage  外部输入页号（将被裁剪，{@code null} 视为第 1 页）
     * @param rawSize  外部输入每页条数（将被裁剪至 1–20，{@code null} 视为默认）
     * @return 收藏分页结果（含 total 与 totalPages）
     */
    public PageResult<Favorite> listFavorites(Long tenantId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.FAVORITE_MAX);
        Page<Favorite> page = newPage(pageRequest);
        favoriteMapper.selectPage(page,
                new LambdaQueryWrapper<Favorite>()
                        .eq(Favorite::getTenantId, tenantId)
                        .orderByDesc(Favorite::getCreatedAt)
                        .orderByDesc(Favorite::getId));
        return PageResult.of(page.getRecords(), page.getTotal(), pageRequest);
    }

    /**
     * 分页查询承租人的历史浏览记录（每页 ≤ {@link PageCaps#FAVORITE_MAX}，按浏览时间倒序）。
     *
     * @param tenantId 承租人 ID
     * @param rawPage  外部输入页号
     * @param rawSize  外部输入每页条数
     * @return 历史浏览分页结果（含 total 与 totalPages）
     */
    public PageResult<BrowseHistory> listHistory(Long tenantId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.FAVORITE_MAX);
        Page<BrowseHistory> page = newPage(pageRequest);
        browseHistoryMapper.selectPage(page,
                new LambdaQueryWrapper<BrowseHistory>()
                        .eq(BrowseHistory::getTenantId, tenantId)
                        .orderByDesc(BrowseHistory::getViewedAt)
                        .orderByDesc(BrowseHistory::getId));
        return PageResult.of(page.getRecords(), page.getTotal(), pageRequest);
    }

    /**
     * 分页查询承租人的当前租约列表（每页 ≤ {@link PageCaps#FAVORITE_MAX}，按创建时间倒序）。
     *
     * <p>租约以承租人归属的租赁订单（{@code rental_order}）建模（需求 1.7）。</p>
     *
     * @param tenantId 承租人 ID
     * @param rawPage  外部输入页号
     * @param rawSize  外部输入每页条数
     * @return 租约分页结果（含 total 与 totalPages）
     */
    public PageResult<RentalOrder> listLeases(Long tenantId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.FAVORITE_MAX);
        Page<RentalOrder> page = newPage(pageRequest);
        rentalOrderMapper.selectPage(page,
                new LambdaQueryWrapper<RentalOrder>()
                        .eq(RentalOrder::getTenantId, tenantId)
                        .orderByDesc(RentalOrder::getCreatedAt)
                        .orderByDesc(RentalOrder::getId));
        return PageResult.of(page.getRecords(), page.getTotal(), pageRequest);
    }

    // ---------------------------------------------------------------------
    // 浏览记录写入（供房源详情浏览时调用，回填历史列表数据，需求 1.7）
    // ---------------------------------------------------------------------

    /**
     * 记录一次房源浏览（用于历史浏览列表）。
     *
     * <p>同一 (承租人, 房源) 已存在记录则更新其浏览时间为当前时刻，避免历史记录重复堆积；
     * 否则新增一条。依赖唯一索引 {@code (tenant_id, listing_id)} 作为并发兜底：并发插入冲突时
     * 退化为更新浏览时间。</p>
     *
     * @param tenantId  承租人 ID
     * @param listingId 房源 ID
     */
    @Transactional
    public void recordBrowse(Long tenantId, Long listingId) {
        LocalDateTime now = LocalDateTime.now();
        BrowseHistory existing = browseHistoryMapper.selectOne(
                new LambdaQueryWrapper<BrowseHistory>()
                        .eq(BrowseHistory::getTenantId, tenantId)
                        .eq(BrowseHistory::getListingId, listingId));
        if (existing != null) {
            existing.setViewedAt(now);
            browseHistoryMapper.updateById(existing);
            return;
        }
        BrowseHistory history = new BrowseHistory();
        history.setTenantId(tenantId);
        history.setListingId(listingId);
        history.setViewedAt(now);
        history.setCreatedAt(now);
        try {
            browseHistoryMapper.insert(history);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引冲突时改为更新浏览时间
            BrowseHistory conflict = browseHistoryMapper.selectOne(
                    new LambdaQueryWrapper<BrowseHistory>()
                            .eq(BrowseHistory::getTenantId, tenantId)
                            .eq(BrowseHistory::getListingId, listingId));
            if (conflict != null) {
                conflict.setViewedAt(now);
                browseHistoryMapper.updateById(conflict);
            }
        }
    }

    // ---------------------------------------------------------------------
    // 内部辅助
    // ---------------------------------------------------------------------

    /** 判断某承租人是否已收藏某房源。 */
    private boolean favoriteExists(Long tenantId, Long listingId) {
        Long count = favoriteMapper.selectCount(
                new LambdaQueryWrapper<Favorite>()
                        .eq(Favorite::getTenantId, tenantId)
                        .eq(Favorite::getListingId, listingId));
        return count != null && count > 0;
    }

    /** 由已裁剪的分页参数构造 MyBatis-Plus 物理分页对象。 */
    private static <T> Page<T> newPage(PageRequest pageRequest) {
        return Page.of(pageRequest.page(), pageRequest.size());
    }
}
