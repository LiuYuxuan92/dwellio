package com.rental.platform.listing;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.pagination.SortDirection;
import com.rental.platform.common.pagination.SortSupport;
import com.rental.platform.common.security.InputGuard;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 房源检索服务（承租人视角，ListingService 的承租人查询部分）。
 *
 * <p>实现需求 2.1–2.10：多条件检索、详情、地图找房与关键字模糊搜索，统一约束为<b>仅暴露"在租"
 * （{@link ListingStatus#ON_RENT}）房源</b>。所有数据库访问经 MyBatis-Plus 条件构造器生成
 * {@code #{}} 参数化语句，杜绝字符串拼接，防止 SQL 注入（需求 26.7）。</p>
 *
 * <h2>职责划分（纯逻辑 vs 服务编排）</h2>
 * <ul>
 *   <li>过滤语义抽取为纯谓词 {@link ListingSearchPredicate#matches}（任务 6.2 / Property 4 直接驱动）；</li>
 *   <li>价格区间校验抽取为纯方法 {@link ListingSearchCriteria#validatePriceRange()}
 *       （任务 6.3 / Property 7 直接驱动）；</li>
 *   <li>分页与排序复用 {@link PageRequest}/{@link PageResult}/{@link SortSupport}
 *       （Property 5/6），保证集合守恒与分页不变量。</li>
 * </ul>
 *
 * <p>本服务的 DB 查询条件与纯谓词保持语义一致：对同一 (房源, 条件)，DB 命中与
 * {@link ListingSearchPredicate#matches} 判定结果相同。</p>
 */
@Service
public class ListingQueryService {

    /** 关键字模糊搜索长度上限（需求 2.7/2.10）。 */
    public static final int KEYWORD_MAX_LENGTH = 50;

    private final ListingMapper listingMapper;

    public ListingQueryService(ListingMapper listingMapper) {
        this.listingMapper = listingMapper;
    }

    // ---------------------------------------------------------------------
    // 多条件检索（需求 2.1/2.2/2.3/2.8/2.9）
    // ---------------------------------------------------------------------

    /**
     * 多条件检索在租房源，支持分页与单字段排序。
     *
     * <p>处理流程：</p>
     * <ol>
     *   <li>价格区间校验：下限大于上限或含负值则抛 {@link com.rental.platform.common.exception.ValidationException}
     *       且不返回列表（需求 2.9）。</li>
     *   <li>构造 {@code status = ON_RENT} + 全部已填写条件的参数化查询（未填视为不限，需求 2.1）。</li>
     *   <li>按所选单一字段与方向排序（未指定默认降序，需求 2.3）：
     *       {@code price}/{@code updateTime} 下推数据库排序并物理分页；{@code distance} 在内存中按与参考点
     *       距离排序后分页（保证集合守恒，Property 6）。</li>
     *   <li>分页上限 1–100（默认 20），返回 {@code total} 与 {@code totalPages}（需求 2.2，Property 5）。</li>
     * </ol>
     *
     * <p>无匹配时返回空记录页且 {@code total = 0}（需求 2.8，"无匹配房源"提示由控制层依据空结果给出）。</p>
     *
     * @param request 检索请求（过滤条件、排序、分页、距离参考点）
     * @return 分页检索结果（仅含在租且满足全部已填条件的房源）
     */
    public PageResult<Listing> search(ListingSearchRequest request) {
        ListingSearchCriteria criteria = request.getCriteria();
        // 需求 2.9：价格区间无效则拒绝，不返回列表
        criteria.validatePriceRange();

        PageRequest pageRequest = PageRequest.of(request.getPage(), request.getSize(), PageCaps.LIST_MAX);

        if (request.getSortField() == ListingSortField.DISTANCE) {
            return searchOrderByDistance(criteria, request, pageRequest);
        }
        return searchOrderByColumn(criteria, request.getSortField(), request.getSortDirection(), pageRequest);
    }

    /**
     * 价格/更新时间排序路径：将排序与分页下推数据库（物理分页）。
     */
    private PageResult<Listing> searchOrderByColumn(ListingSearchCriteria criteria,
                                                    ListingSortField sortField,
                                                    SortDirection direction,
                                                    PageRequest pageRequest) {
        LambdaQueryWrapper<Listing> wrapper = baseFilterWrapper(criteria);
        boolean asc = direction.isAsc();
        if (sortField == ListingSortField.PRICE) {
            wrapper.orderBy(true, asc, Listing::getPrice);
        } else {
            wrapper.orderBy(true, asc, Listing::getUpdatedAt);
        }
        // 以主键兜底，保证排序稳定、分页结果可预测
        wrapper.orderByDesc(Listing::getId);

        Page<Listing> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Listing> result = listingMapper.selectPage(page, wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 距离排序路径：拉取全部匹配项，在内存中按与参考点距离排序后分页（集合守恒，Property 6）。
     *
     * <p>距离非数据库列，无法下推排序，故在应用层计算。未提供参考点或房源缺坐标时距离为 {@code null}，
     * 由 {@link SortSupport} 统一排末尾。</p>
     */
    private PageResult<Listing> searchOrderByDistance(ListingSearchCriteria criteria,
                                                      ListingSearchRequest request,
                                                      PageRequest pageRequest) {
        List<Listing> matches = listingMapper.selectList(baseFilterWrapper(criteria));
        BigDecimal refLng = request.getRefLng();
        BigDecimal refLat = request.getRefLat();
        List<Listing> sorted = SortSupport.sortBy(
                matches, listing -> squaredDistance(listing, refLng, refLat), request.getSortDirection());
        return PageResult.paginate(sorted, pageRequest);
    }

    /**
     * 构造承租人检索的基础过滤条件：仅在租 + 全部已填写条件（参数化，未填视为不限）。
     *
     * @param criteria 检索条件
     * @return 已设置 ON_RENT 与各已填条件的查询包装器
     */
    private LambdaQueryWrapper<Listing> baseFilterWrapper(ListingSearchCriteria criteria) {
        LambdaQueryWrapper<Listing> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Listing::getStatus, ListingStatus.ON_RENT);
        if (criteria.hasDistrict()) {
            wrapper.eq(Listing::getDistrict, criteria.getDistrict());
        }
        if (criteria.hasLayout()) {
            wrapper.eq(Listing::getLayout, criteria.getLayout());
        }
        if (criteria.hasRentType()) {
            wrapper.eq(Listing::getRentType, criteria.getRentType());
        }
        if (criteria.getMinPrice() != null) {
            wrapper.ge(Listing::getPrice, criteria.getMinPrice());
        }
        if (criteria.getMaxPrice() != null) {
            wrapper.le(Listing::getPrice, criteria.getMaxPrice());
        }
        return wrapper;
    }

    // ---------------------------------------------------------------------
    // 房源详情（需求 2.4/2.5）
    // ---------------------------------------------------------------------

    /**
     * 查询房源详情，仅当房源存在且为"在租"时返回完整信息。
     *
     * <p>若房源不存在或已下架/非在租，抛出 {@link ResourceNotFoundException}（HTTP 404，"房源不可用"），
     * 不返回任何房源字段（需求 2.5）。</p>
     *
     * @param id 房源 ID
     * @return 在租房源的完整实体
     * @throws ResourceNotFoundException 房源不存在或不可用（非在租）
     */
    public Listing getAvailableDetail(Long id) {
        if (id == null) {
            throw new ResourceNotFoundException("房源不可用");
        }
        Listing listing = listingMapper.selectById(id);
        if (listing == null || !ListingStatus.isOnRent(listing.getStatus())) {
            throw new ResourceNotFoundException("房源不可用");
        }
        return listing;
    }

    // ---------------------------------------------------------------------
    // 地图找房（需求 2.6）
    // ---------------------------------------------------------------------

    /**
     * 返回地图视野范围内的在租房源坐标点，单次上限 500（需求 2.6，Property 5）。
     *
     * @param viewport 地图视野边界框（经纬度区间）
     * @return 视野内在租房源坐标点列表（最多 {@link PageCaps#MAP_POINT_MAX} 个）
     */
    public List<ListingMapPoint> mapSearch(MapViewport viewport) {
        viewport.validate();
        LambdaQueryWrapper<Listing> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Listing::getStatus, ListingStatus.ON_RENT)
                .ge(Listing::getLng, viewport.getMinLng())
                .le(Listing::getLng, viewport.getMaxLng())
                .ge(Listing::getLat, viewport.getMinLat())
                .le(Listing::getLat, viewport.getMaxLat())
                .orderByDesc(Listing::getUpdatedAt)
                .orderByDesc(Listing::getId);

        // 以物理分页截取首页 ≤500 条，避免一次性载入超限点集
        Page<Listing> page = Page.of(1, PageCaps.MAP_POINT_MAX);
        IPage<Listing> result = listingMapper.selectPage(page, wrapper);
        return result.getRecords().stream()
                .map(ListingMapPoint::from)
                .collect(Collectors.toList());
    }

    // ---------------------------------------------------------------------
    // 关键字模糊搜索（需求 2.7/2.8/2.10）
    // ---------------------------------------------------------------------

    /**
     * 按关键字对小区名、地址或标题进行模糊搜索，仅返回在租房源。
     *
     * <p>关键字长度须为 1–50 字符：为空或超过 50 字符则抛
     * {@link com.rental.platform.common.exception.ValidationException}（HTTP 400），不返回列表
     * （需求 2.10）。模糊匹配通过参数化 {@code LIKE} 完成（MyBatis-Plus {@code like}），无字符串拼接
     * （需求 26.7）。</p>
     *
     * @param keyword 关键字（1–50 字符）
     * @param page    页号（{@code null} 默认 1）
     * @param size    每页条数（{@code null} 默认 20，范围 1–100）
     * @return 分页搜索结果（命中小区/地址/标题且在租的房源）
     */
    public PageResult<Listing> searchByKeyword(String keyword, Integer page, Integer size) {
        // 需求 2.10：空或超长关键字拒绝；同时纵深防御注入特征（需求 26.7/26.8）
        InputGuard.requireValid("搜索关键字", keyword, KEYWORD_MAX_LENGTH, true);
        String trimmed = keyword.trim();

        PageRequest pageRequest = PageRequest.of(page, size, PageCaps.LIST_MAX);
        LambdaQueryWrapper<Listing> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Listing::getStatus, ListingStatus.ON_RENT)
                .and(w -> w.like(Listing::getCommunity, trimmed)
                        .or().like(Listing::getAddress, trimmed)
                        .or().like(Listing::getTitle, trimmed))
                .orderByDesc(Listing::getUpdatedAt)
                .orderByDesc(Listing::getId);

        Page<Listing> mpPage = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Listing> result = listingMapper.selectPage(mpPage, wrapper);
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    /**
     * 计算房源与参考坐标点的平方欧氏距离（用于距离排序的比较键）。
     *
     * <p>仅用于<b>排序比较</b>，无需开方（单调性一致）。当参考点或房源坐标缺失时返回 {@code null}，
     * 由 {@link SortSupport} 统一排末尾。</p>
     *
     * @param listing 房源
     * @param refLng  参考点经度
     * @param refLat  参考点纬度
     * @return 平方距离比较键，缺少坐标时为 {@code null}
     */
    private static Double squaredDistance(Listing listing, BigDecimal refLng, BigDecimal refLat) {
        if (refLng == null || refLat == null || listing.getLng() == null || listing.getLat() == null) {
            return null;
        }
        double dLng = listing.getLng().subtract(refLng).doubleValue();
        double dLat = listing.getLat().subtract(refLat).doubleValue();
        return dLng * dLng + dLat * dLat;
    }
}
