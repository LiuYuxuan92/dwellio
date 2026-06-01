package com.rental.platform.listing;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.common.pagination.SortDirection;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 价格区间校验属性测试（任务 6.3）。
 *
 * <p>Feature: house-rental-platform, Property 7: 价格区间校验 —— 对任意价格区间输入，当下限大于上限
 * 或包含负值时，ListingService 拒绝该检索请求且不返回房源列表。</p>
 *
 * <p><b>Validates: Requirements 2.9</b></p>
 *
 * <h2>测试对象与策略</h2>
 * <p>直接驱动真实的 {@link ListingQueryService}（ListingService 的承租人检索实现），在
 * {@link ListingMapper} 边界使用 Mockito 桩。这样既验证了价格区间校验的纯语义，又验证了"拒绝即
 * 不返回房源列表"的服务级行为——非法区间下 <b>根本不触达数据库查询</b>。</p>
 *
 * <p>采用<b>独立 oracle</b> 重新表达需求 2.9 的非法判定（下限&lt;0 或 上限&lt;0 或 下限&gt;上限），
 * 而非复用 {@link ListingSearchCriteria#isPriceRangeValid()}，以避免同义反复。为使该属性具有真正的
 * 判别力（而非被"全部拒绝"这类平凡实现满足），同时断言相反方向：合法区间必须放行并进入查询。</p>
 *
 * <p>每个 try 内部新建独立 mock 与服务实例，确保 {@code verify} 计数在用例间互不串扰。</p>
 */
class PriceRangeValidationPropertyTest {

    /**
     * 价格生成器：覆盖 [-1,000,000.00, 1,000,000.00] 的两位小数 BigDecimal，并按 20% 概率注入
     * {@code null}（表示该侧不限）。
     *
     * <p>区间跨越 0，使 jqwik 的 edge cases 自动覆盖 0、正负边界；注入 {@code null} 用于覆盖
     * "仅单侧价格""两侧均不限"等组合。负值与 {@code null} 的混合可充分触发"含负值"与
     * "下限&gt;上限"两类非法分支及其叠加。</p>
     */
    @Provide
    Arbitrary<BigDecimal> nullablePrices() {
        return Arbitraries.bigDecimals()
                .between(new BigDecimal("-1000000.00"), new BigDecimal("1000000.00"))
                .ofScale(2)
                .injectNull(0.2);
    }

    /**
     * Feature: house-rental-platform, Property 7: 价格区间校验。
     *
     * <p>对任意（可空）价格下限与上限：</p>
     * <ul>
     *   <li>当下限&lt;0 或 上限&lt;0 或（两侧均给定且）下限&gt;上限时——
     *       {@link ListingQueryService#search} 抛出 {@link ValidationException}，且不调用任何
     *       Mapper 查询（不返回房源列表，需求 2.9）；</li>
     *   <li>否则——检索照常进入数据库查询并返回结果（保证属性具备判别力）。</li>
     * </ul>
     */
    @Property(tries = 500)
    @Label("Property 7: 下限>上限或含负值时拒绝检索且不查询，合法区间放行")
    void rejectsInvalidPriceRangeAndDoesNotReturnListings(
            @ForAll("nullablePrices") BigDecimal minPrice,
            @ForAll("nullablePrices") BigDecimal maxPrice) {

        // 独立 oracle：需求 2.9 的非法判定（与被测代码实现解耦）。
        boolean expectInvalid =
                (minPrice != null && minPrice.signum() < 0)
                        || (maxPrice != null && maxPrice.signum() < 0)
                        || (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0);

        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = new ListingQueryService(mapper);
        // 合法分支会进入此查询；非法分支必须永不触达。
        when(mapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> page = inv.getArgument(0);
            page.setRecords(List.of());
            page.setTotal(0);
            return page;
        });

        ListingSearchCriteria criteria = new ListingSearchCriteria(null, minPrice, maxPrice, null, null);
        ListingSearchRequest request = new ListingSearchRequest(
                criteria, ListingSortField.PRICE, SortDirection.DESC, 1, 20, null, null);

        if (expectInvalid) {
            assertThatThrownBy(() -> service.search(request))
                    .as("非法价格区间 (min=%s, max=%s) 必须被拒绝", minPrice, maxPrice)
                    .isInstanceOf(ValidationException.class);
            // 拒绝即不返回房源列表：根本不触达数据库查询。
            verify(mapper, never()).selectPage(any(), any());
            verify(mapper, never()).selectList(any());
        } else {
            PageResult<Listing> result = service.search(request);
            assertThat(result)
                    .as("合法价格区间 (min=%s, max=%s) 应放行并返回结果", minPrice, maxPrice)
                    .isNotNull();
            verify(mapper, times(1)).selectPage(any(), any());
        }
    }

    // ---------------------------------------------------------------------
    // 边界 / 示例单元测试（固定具体场景，补充属性测试）
    // ---------------------------------------------------------------------

    private ListingQueryService serviceWithStub(ListingMapper mapper) {
        when(mapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<Listing> page = inv.getArgument(0);
            page.setRecords(List.of());
            page.setTotal(0);
            return page;
        });
        return new ListingQueryService(mapper);
    }

    private ListingSearchRequest priceRequest(String min, String max) {
        ListingSearchCriteria criteria = new ListingSearchCriteria(
                null,
                min == null ? null : new BigDecimal(min),
                max == null ? null : new BigDecimal(max),
                null, null);
        return new ListingSearchRequest(criteria, ListingSortField.PRICE, SortDirection.DESC, 1, 20, null, null);
    }

    /** 下限大于上限：拒绝且不查询。 */
    @Example
    void minGreaterThanMax_rejectedWithoutQuery() {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = new ListingQueryService(mapper);
        assertThatThrownBy(() -> service.search(priceRequest("6000", "3000")))
                .isInstanceOf(ValidationException.class);
        verify(mapper, never()).selectPage(any(), any());
    }

    /** 含负值（下限）：拒绝且不查询。 */
    @Example
    void negativeMin_rejectedWithoutQuery() {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = new ListingQueryService(mapper);
        assertThatThrownBy(() -> service.search(priceRequest("-0.01", "6000")))
                .isInstanceOf(ValidationException.class);
        verify(mapper, never()).selectPage(any(), any());
    }

    /** 含负值（上限）：拒绝且不查询。 */
    @Example
    void negativeMax_rejectedWithoutQuery() {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = new ListingQueryService(mapper);
        assertThatThrownBy(() -> service.search(priceRequest("3000", "-5")))
                .isInstanceOf(ValidationException.class);
        verify(mapper, never()).selectPage(any(), any());
    }

    /** 合法闭区间 min == max：放行并查询。 */
    @Example
    void equalBounds_accepted() {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = serviceWithStub(mapper);
        assertThatCode(() -> service.search(priceRequest("5000", "5000"))).doesNotThrowAnyException();
        verify(mapper, times(1)).selectPage(any(), any());
    }

    /** 仅单侧/两侧均不限：放行并查询。 */
    @Example
    void singleSidedAndUnbounded_accepted() {
        ListingMapper mapper = mock(ListingMapper.class);
        ListingQueryService service = serviceWithStub(mapper);
        assertThatCode(() -> service.search(priceRequest("3000", null))).doesNotThrowAnyException();
        assertThatCode(() -> service.search(priceRequest(null, "6000"))).doesNotThrowAnyException();
        assertThatCode(() -> service.search(priceRequest(null, null))).doesNotThrowAnyException();
        verify(mapper, times(3)).selectPage(any(), any());
    }
}
