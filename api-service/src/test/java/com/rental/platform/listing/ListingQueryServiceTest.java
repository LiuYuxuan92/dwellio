package com.rental.platform.listing;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.pagination.SortDirection;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ListingQueryService} 行为单元测试（任务 6.1）。
 *
 * <p>在 {@link ListingMapper} 边界使用 Mockito 桩，聚焦验证服务自身的真实分支逻辑：</p>
 * <ul>
 *   <li>价格区间无效时拒绝且不查询数据库（需求 2.9）。</li>
 *   <li>详情仅对在租房源返回，下架/不存在抛 404"房源不可用"（需求 2.4/2.5）。</li>
 *   <li>地图找房按视野查询并转换为坐标点（需求 2.6）。</li>
 *   <li>关键字为空/超长拒绝（需求 2.10）。</li>
 *   <li>距离排序在内存中保持集合守恒并分页（需求 2.3）。</li>
 * </ul>
 */
class ListingQueryServiceTest {

    private ListingMapper listingMapper;
    private ListingQueryService service;

    @BeforeEach
    void setUp() {
        listingMapper = mock(ListingMapper.class);
        service = new ListingQueryService(listingMapper);
    }

    private Listing listing(long id, String status, String district, BigDecimal price) {
        Listing l = new Listing();
        l.setId(id);
        l.setStatus(status);
        l.setDistrict(district);
        l.setPrice(price);
        return l;
    }

    private ListingSearchRequest request(BigDecimal min, BigDecimal max, ListingSortField sortField) {
        ListingSearchCriteria criteria = new ListingSearchCriteria(null, min, max, null, null);
        return new ListingSearchRequest(criteria, sortField, SortDirection.DESC, 1, 20, null, null);
    }

    // ---- 检索：价格区间校验（需求 2.9） ----

    @Test
    void search_invalidPriceRange_rejectedWithoutQuery() {
        ListingSearchRequest req = request(new BigDecimal("6000"), new BigDecimal("3000"), ListingSortField.PRICE);
        assertThrows(ValidationException.class, () -> service.search(req));
        verify(listingMapper, never()).selectPage(any(), any());
        verify(listingMapper, never()).selectList(any());
    }

    @Test
    void search_negativePrice_rejectedWithoutQuery() {
        ListingSearchRequest req = request(new BigDecimal("-1"), null, ListingSortField.PRICE);
        assertThrows(ValidationException.class, () -> service.search(req));
        verify(listingMapper, never()).selectPage(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void search_byPrice_returnsPagedResult() {
        List<Listing> records = List.of(
                listing(1, ListingStatus.ON_RENT, "朝阳", new BigDecimal("5000.00")),
                listing(2, ListingStatus.ON_RENT, "海淀", new BigDecimal("4000.00")));
        when(listingMapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> p = inv.getArgument(0);
            p.setRecords(records);
            p.setTotal(2);
            return p;
        });

        PageResult<Listing> result = service.search(request(null, null, ListingSortField.PRICE));

        assertEquals(2, result.getTotal());
        assertEquals(2, result.getRecords().size());
        verify(listingMapper).selectPage(any(), any());
    }

    @Test
    void search_byDistance_sortsInMemoryAndConservesSet() {
        // 参考点 (0,0)；距离由近及远: id=3 (1,1) < id=1 (2,2) < id=2 (3,3)
        List<Listing> all = new ArrayList<>();
        all.add(coord(1, "2", "2"));
        all.add(coord(2, "3", "3"));
        all.add(coord(3, "1", "1"));
        when(listingMapper.selectList(any())).thenReturn(all);

        ListingSearchCriteria criteria = new ListingSearchCriteria(null, null, null, null, null);
        ListingSearchRequest req = new ListingSearchRequest(criteria, ListingSortField.DISTANCE,
                SortDirection.ASC, 1, 20, BigDecimal.ZERO, BigDecimal.ZERO);

        PageResult<Listing> result = service.search(req);

        // 集合守恒：仍为 3 条
        assertEquals(3, result.getTotal());
        assertEquals(3, result.getRecords().size());
        // 升序：距离最近的 id=3 在最前
        assertEquals(3L, result.getRecords().get(0).getId());
        assertEquals(1L, result.getRecords().get(1).getId());
        assertEquals(2L, result.getRecords().get(2).getId());
    }

    private Listing coord(long id, String lng, String lat) {
        Listing l = listing(id, ListingStatus.ON_RENT, "朝阳", new BigDecimal("5000.00"));
        l.setLng(new BigDecimal(lng));
        l.setLat(new BigDecimal(lat));
        return l;
    }

    // ---- 详情（需求 2.4/2.5） ----

    @Test
    void detail_onRent_returnsListing() {
        Listing l = listing(7, ListingStatus.ON_RENT, "朝阳", new BigDecimal("5000.00"));
        when(listingMapper.selectById(7L)).thenReturn(l);
        assertEquals(7L, service.getAvailableDetail(7L).getId());
    }

    @Test
    void detail_offline_throwsNotFound() {
        Listing l = listing(7, ListingStatus.OFFLINE, "朝阳", new BigDecimal("5000.00"));
        when(listingMapper.selectById(7L)).thenReturn(l);
        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> service.getAvailableDetail(7L));
        assertTrue(ex.getMessage().contains("房源不可用"));
    }

    @Test
    void detail_nonExistent_throwsNotFound() {
        when(listingMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.getAvailableDetail(404L));
    }

    @Test
    void detail_nullId_throwsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> service.getAvailableDetail(null));
        verify(listingMapper, never()).selectById(any());
    }

    // ---- 地图找房（需求 2.6） ----

    @Test
    void map_returnsPointsWithinViewport() {
        Listing l = coord(5, "116.40", "39.90");
        l.setTitle("近地铁两居");
        when(listingMapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> p = inv.getArgument(0);
            p.setRecords(List.of(l));
            p.setTotal(1);
            return p;
        });

        MapViewport viewport = new MapViewport(
                new BigDecimal("116.0"), new BigDecimal("117.0"),
                new BigDecimal("39.0"), new BigDecimal("40.0"));
        List<ListingMapPoint> points = service.mapSearch(viewport);

        assertEquals(1, points.size());
        assertEquals(5L, points.get(0).id());
        assertEquals("近地铁两居", points.get(0).title());
    }

    @Test
    void map_invalidViewport_rejected() {
        MapViewport bad = new MapViewport(
                new BigDecimal("117.0"), new BigDecimal("116.0"),
                new BigDecimal("39.0"), new BigDecimal("40.0"));
        assertThrows(ValidationException.class, () -> service.mapSearch(bad));
        verify(listingMapper, never()).selectPage(any(), any());
    }

    // ---- 关键字搜索（需求 2.7/2.8/2.10） ----

    @Test
    void keyword_empty_rejected() {
        assertThrows(ValidationException.class, () -> service.searchByKeyword("", 1, 20));
        assertThrows(ValidationException.class, () -> service.searchByKeyword("   ", 1, 20));
        verify(listingMapper, never()).selectPage(any(), any());
    }

    @Test
    void keyword_tooLong_rejected() {
        String longKeyword = "a".repeat(ListingQueryService.KEYWORD_MAX_LENGTH + 1);
        assertThrows(ValidationException.class, () -> service.searchByKeyword(longKeyword, 1, 20));
        verify(listingMapper, never()).selectPage(any(), any());
    }

    @Test
    void keyword_valid_returnsPagedResult() {
        when(listingMapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> p = inv.getArgument(0);
            p.setRecords(List.of(listing(1, ListingStatus.ON_RENT, "朝阳", new BigDecimal("5000.00"))));
            p.setTotal(1);
            return p;
        });

        PageResult<Listing> result = service.searchByKeyword("阳光", 1, 20);
        assertEquals(1, result.getTotal());
    }

    @Test
    void keyword_maxLength_accepted() {
        String maxKeyword = "x".repeat(ListingQueryService.KEYWORD_MAX_LENGTH);
        when(listingMapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> p = inv.getArgument(0);
            p.setRecords(List.of());
            p.setTotal(0);
            return p;
        });

        PageResult<Listing> result = service.searchByKeyword(maxKeyword, 1, 20);
        assertEquals(0, result.getTotal());
        assertEquals(0, result.getRecords().size());
    }
}
