package com.rental.platform.listing.web;

import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.pagination.SortDirection;
import com.rental.platform.common.web.ApiResponse;
import com.rental.platform.listing.ListingMapPoint;
import com.rental.platform.listing.ListingQueryService;
import com.rental.platform.listing.ListingSearchCriteria;
import com.rental.platform.listing.ListingSearchRequest;
import com.rental.platform.listing.ListingSortField;
import com.rental.platform.listing.MapViewport;
import com.rental.platform.listing.entity.Listing;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * 房源检索控制器（承租人视角），实现需求 2.1–2.10 的承租人查询端点：
 *
 * <table border="1">
 *   <caption>承租人房源查询端点</caption>
 *   <tr><th>方法</th><th>路径</th><th>说明</th><th>需求</th></tr>
 *   <tr><td>POST</td><td>{@code /listings/search}</td><td>多条件检索（仅在租，分页、排序、价格区间校验）</td>
 *       <td>2.1/2.2/2.3/2.8/2.9</td></tr>
 *   <tr><td>GET</td><td>{@code /listings/{id}}</td><td>详情（下架/不存在返回不可用）</td><td>2.4/2.5</td></tr>
 *   <tr><td>GET</td><td>{@code /listings/map}</td><td>地图视野在租坐标点（≤500）</td><td>2.6</td></tr>
 *   <tr><td>GET</td><td>{@code /listings/keyword}</td><td>关键字模糊搜索（1–50 字符）</td><td>2.7/2.8/2.10</td></tr>
 * </table>
 *
 * <p>统一返回 {@link ApiResponse} 包络；校验失败/资源不可用经全局异常处理器映射为 400/404。
 * 业务逻辑全部下沉到 {@link ListingQueryService}，控制器仅负责入参装配与响应封装。</p>
 */
@RestController
@RequestMapping("/listings")
public class ListingQueryController {

    /** 空结果提示文案（需求 2.8）。 */
    static final String NO_MATCH_HINT = "无匹配房源";

    private final ListingQueryService listingQueryService;

    public ListingQueryController(ListingQueryService listingQueryService) {
        this.listingQueryService = listingQueryService;
    }

    /**
     * 多条件检索在租房源（需求 2.1/2.2/2.3/2.8/2.9）。
     *
     * @param body 检索请求体（过滤条件、排序、分页、距离参考点）
     * @return 分页检索结果；无匹配时记录为空且 {@code total = 0}、附"无匹配房源"提示
     */
    @PostMapping("/search")
    public ApiResponse<PageView<Listing>> search(@RequestBody(required = false) ListingSearchBody body) {
        ListingSearchBody b = body == null ? new ListingSearchBody() : body;
        ListingSearchCriteria criteria = new ListingSearchCriteria(
                b.getDistrict(), b.getMinPrice(), b.getMaxPrice(), b.getLayout(), b.getRentType());
        ListingSearchRequest request = new ListingSearchRequest(
                criteria,
                ListingSortField.fromNullable(b.getSortField()),
                SortDirection.fromNullable(b.getSortDirection()),
                b.getPage(), b.getSize(), b.getRefLng(), b.getRefLat());

        PageResult<Listing> result = listingQueryService.search(request);
        return ApiResponse.success(PageView.of(result, NO_MATCH_HINT));
    }

    /**
     * 房源详情（需求 2.4/2.5）。仅当房源存在且在租时返回完整信息；否则 404"房源不可用"。
     *
     * @param id 房源 ID
     * @return 在租房源完整实体
     */
    @GetMapping("/{id}")
    public ApiResponse<Listing> detail(@PathVariable("id") Long id) {
        return ApiResponse.success(listingQueryService.getAvailableDetail(id));
    }

    /**
     * 地图找房（需求 2.6）：返回视野范围内在租房源坐标点，单次上限 500。
     *
     * @param minLng 经度下界
     * @param maxLng 经度上界
     * @param minLat 纬度下界
     * @param maxLat 纬度上界
     * @return 视野内在租坐标点集合（≤500）
     */
    @GetMapping("/map")
    public ApiResponse<List<ListingMapPoint>> map(@RequestParam("minLng") BigDecimal minLng,
                                                  @RequestParam("maxLng") BigDecimal maxLng,
                                                  @RequestParam("minLat") BigDecimal minLat,
                                                  @RequestParam("maxLat") BigDecimal maxLat) {
        MapViewport viewport = new MapViewport(minLng, maxLng, minLat, maxLat);
        return ApiResponse.success(listingQueryService.mapSearch(viewport));
    }

    /**
     * 关键字模糊搜索（需求 2.7/2.8/2.10）：对小区名/地址/标题模糊匹配，仅返回在租房源。
     *
     * @param keyword 关键字（1–50 字符；为空或超长返回 400）
     * @param page    页号（默认 1）
     * @param size    每页条数（默认 20，范围 1–100）
     * @return 分页搜索结果；无匹配时附"无匹配房源"提示
     */
    @GetMapping("/keyword")
    public ApiResponse<PageView<Listing>> keyword(@RequestParam("keyword") String keyword,
                                                  @RequestParam(value = "page", required = false) Integer page,
                                                  @RequestParam(value = "size", required = false) Integer size) {
        PageResult<Listing> result = listingQueryService.searchByKeyword(keyword, page, size);
        return ApiResponse.success(PageView.of(result, NO_MATCH_HINT));
    }
}
