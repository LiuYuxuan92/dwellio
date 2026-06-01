package com.rental.platform.listing;

import static org.assertj.core.api.Assertions.assertThat;

import com.rental.platform.listing.entity.Listing;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 4 的属性测试：检索结果满足全部已填条件且仅含在租房源（任务 6.2）。
 *
 * <p>Feature: house-rental-platform, Property 4: 检索结果满足全部已填条件且仅含在租房源 ——
 * 对任意房源集合与检索条件（区域、价格区间、户型、租赁类型，其中未填字段视为不限），
 * ListingService 返回的每个房源都同时满足所有已填条件且状态为"在租"，且不遗漏任何满足条件的
 * 在租房源。地图找房（需求 2.6）与关键字搜索（需求 2.7）共享同一不变量：仅暴露在租房源、
 * 满足各自的匹配条件、且不遗漏。</p>
 *
 * <p><b>Validates: Requirements 2.1, 2.6, 2.7</b></p>
 *
 * <h2>测试策略</h2>
 * <p>任务 6.1 已将三类检索的过滤语义抽取为纯谓词（{@link ListingSearchPredicate#matches}、
 * {@link ListingSearchPredicate#matchesViewport}、{@link ListingSearchPredicate#matchesKeyword}），
 * 并在服务层 {@code ListingQueryService} 用语义等价的参数化 DB 条件实现同样的过滤。本测试以纯谓词
 * 为被测对象（SUT），不依赖数据库或 mock，对每一类检索断言两个方向：</p>
 * <ul>
 *   <li><b>可靠性（soundness）</b>：谓词判定为命中的房源，必为在租且满足全部已填条件——
 *       既不返回非在租房源，也不返回不满足条件的房源；</li>
 *   <li><b>完备性（completeness）</b>：凡是在租且满足全部已填条件的房源，谓词必判定为命中——
 *       不遗漏任何应返回的房源。</li>
 * </ul>
 *
 * <p>为避免与被测实现重言（tautology），断言对照的"期望集合"由测试内<b>独立编写</b>的验收规约
 * （oracle）逐字段重新推导，与谓词实现彼此独立。两者对同一 (房源集合, 条件) 必须给出完全相同的多重集合。</p>
 */
// Feature: house-rental-platform, Property 4: 检索结果满足全部已填条件且仅含在租房源
class ListingSearchPredicatePropertyTest {

    // 小取值域：远小于列表长度，确保不同房源在区域/户型/租赁类型/坐标/文本上高概率重叠，
    // 从而真正检验"满足全部已填条件且仅含在租"的过滤逻辑（而非平凡地全部命中或全部落选）。
    private static final List<String> STATUSES = List.of(
            ListingStatus.ON_RENT, ListingStatus.PENDING_AUDIT,
            ListingStatus.REJECTED, ListingStatus.OFFLINE);
    private static final List<String> DISTRICTS = List.of("朝阳", "海淀", "西城");
    private static final List<String> LAYOUTS = List.of("1室1厅", "2室1厅", "3室2厅");
    private static final List<String> RENT_TYPES = List.of("整租", "合租");

    // -----------------------------------------------------------------
    // Property 4 - 多条件检索（需求 2.1）
    // -----------------------------------------------------------------

    /**
     * Feature: house-rental-platform, Property 4: 检索结果满足全部已填条件且仅含在租房源。
     *
     * <p>对任意房源集合与多条件检索条件，{@link ListingSearchPredicate#matches} 过滤出的结果集，
     * 必须与独立验收规约（在租 ∧ 全部已填条件成立）推导的期望集合完全一致（多重集合相等），
     * 由此同时证明可靠性与完备性。</p>
     */
    @Property(tries = 300)
    void multiConditionSearch_returnsExactlyOnRentMatchingAllFilledConditions(
            @ForAll("listings") List<Listing> listings,
            @ForAll("criteria") ListingSearchCriteria criteria) {

        // SUT：以纯谓词过滤（与服务层 DB 过滤语义一致）
        List<Listing> actual = new ArrayList<>();
        for (Listing l : listings) {
            if (ListingSearchPredicate.matches(l, criteria)) {
                actual.add(l);
            }
        }

        // 独立 oracle：逐字段重写需求 2.1 的验收标准（与谓词实现彼此独立）
        List<Listing> expected = new ArrayList<>();
        for (Listing l : listings) {
            if (satisfiesCriteriaSpec(l, criteria)) {
                expected.add(l);
            }
        }

        // 多重集合相等 => 既无多余（soundness）也无遗漏（completeness）
        assertThat(actual)
                .as("多条件检索结果须恰好等于：在租且满足全部已填条件的房源集合")
                .containsExactlyInAnyOrderElementsOf(expected);

        // 显式复述可靠性：结果中每一项都在租且满足全部已填条件
        assertThat(actual).allSatisfy(l -> {
            assertThat(ListingStatus.isOnRent(l.getStatus()))
                    .as("检索结果不得包含非在租房源")
                    .isTrue();
            assertThat(satisfiesCriteriaSpec(l, criteria))
                    .as("检索结果每一项都须满足全部已填条件")
                    .isTrue();
        });
    }

    // -----------------------------------------------------------------
    // Property 4 - 地图找房（需求 2.6）
    // -----------------------------------------------------------------

    /**
     * Feature: house-rental-platform, Property 4: 检索结果满足全部已填条件且仅含在租房源（地图找房）。
     *
     * <p>对任意房源集合与地图视野边界框，{@link ListingSearchPredicate#matchesViewport} 命中的房源，
     * 必须恰好等于"在租 ∧ 坐标落入视野闭区间"的房源集合。</p>
     */
    @Property(tries = 300)
    void mapSearch_returnsExactlyOnRentWithinViewport(
            @ForAll("listings") List<Listing> listings,
            @ForAll("viewports") MapViewport viewport) {

        List<Listing> actual = new ArrayList<>();
        for (Listing l : listings) {
            if (ListingSearchPredicate.matchesViewport(l, viewport)) {
                actual.add(l);
            }
        }

        List<Listing> expected = new ArrayList<>();
        for (Listing l : listings) {
            if (satisfiesViewportSpec(l, viewport)) {
                expected.add(l);
            }
        }

        assertThat(actual)
                .as("地图找房结果须恰好等于「在租 ∧ 坐标落入视野范围」的房源集合")
                .containsExactlyInAnyOrderElementsOf(expected);

        assertThat(actual).allSatisfy(l ->
                assertThat(ListingStatus.isOnRent(l.getStatus()))
                        .as("地图找房结果不得包含非「在租」房源")
                        .isTrue());
    }

    // -----------------------------------------------------------------
    // Property 4 - 关键字模糊搜索（需求 2.7）
    // -----------------------------------------------------------------

    /**
     * Feature: house-rental-platform, Property 4: 检索结果满足全部已填条件且仅含在租房源（关键字搜索）。
     *
     * <p>对任意房源集合与 1–50 字符关键字，{@link ListingSearchPredicate#matchesKeyword} 命中的房源，
     * 必须恰好等于"在租 ∧ 关键字为小区名/地址/标题之一的子串"的房源集合。</p>
     */
    @Property(tries = 300)
    void keywordSearch_returnsExactlyOnRentContainingKeyword(
            @ForAll("listings") List<Listing> listings,
            @ForAll("keywords") String keyword) {

        List<Listing> actual = new ArrayList<>();
        for (Listing l : listings) {
            if (ListingSearchPredicate.matchesKeyword(l, keyword)) {
                actual.add(l);
            }
        }

        List<Listing> expected = new ArrayList<>();
        for (Listing l : listings) {
            if (satisfiesKeywordSpec(l, keyword)) {
                expected.add(l);
            }
        }

        assertThat(actual)
                .as("关键字搜索结果须恰好等于「在租 ∧ 命中小区/地址/标题」的房源集合")
                .containsExactlyInAnyOrderElementsOf(expected);

        assertThat(actual).allSatisfy(l ->
                assertThat(ListingStatus.isOnRent(l.getStatus()))
                        .as("关键字搜索结果不得包含非「在租」房源")
                        .isTrue());
    }

    // -----------------------------------------------------------------
    // 独立验收规约（oracle）—— 与被测谓词实现彼此独立地重写需求验收标准
    // -----------------------------------------------------------------

    /** 需求 2.1：在租 ∧ 全部已填条件（区域/价格区间/户型/租赁类型）成立。 */
    private static boolean satisfiesCriteriaSpec(Listing l, ListingSearchCriteria c) {
        if (!ListingStatus.ON_RENT.equals(l.getStatus())) {
            return false;
        }
        if (c.getDistrict() != null && !c.getDistrict().equals(l.getDistrict())) {
            return false;
        }
        if (c.getLayout() != null && !c.getLayout().equals(l.getLayout())) {
            return false;
        }
        if (c.getRentType() != null && !c.getRentType().equals(l.getRentType())) {
            return false;
        }
        boolean hasPriceCondition = c.getMinPrice() != null || c.getMaxPrice() != null;
        if (hasPriceCondition) {
            BigDecimal price = l.getPrice();
            if (price == null) {
                return false;
            }
            if (c.getMinPrice() != null && price.compareTo(c.getMinPrice()) < 0) {
                return false;
            }
            if (c.getMaxPrice() != null && price.compareTo(c.getMaxPrice()) > 0) {
                return false;
            }
        }
        return true;
    }

    /** 需求 2.6：在租 ∧ 坐标非空且落入视野闭区间 [minLng,maxLng]×[minLat,maxLat]。 */
    private static boolean satisfiesViewportSpec(Listing l, MapViewport v) {
        if (!ListingStatus.ON_RENT.equals(l.getStatus())) {
            return false;
        }
        if (l.getLng() == null || l.getLat() == null) {
            return false;
        }
        boolean lngIn = l.getLng().compareTo(v.getMinLng()) >= 0
                && l.getLng().compareTo(v.getMaxLng()) <= 0;
        boolean latIn = l.getLat().compareTo(v.getMinLat()) >= 0
                && l.getLat().compareTo(v.getMaxLat()) <= 0;
        return lngIn && latIn;
    }

    /** 需求 2.7：在租 ∧ 关键字（trim 后非空）为小区名/地址/标题之一的子串。 */
    private static boolean satisfiesKeywordSpec(Listing l, String keyword) {
        if (!ListingStatus.ON_RENT.equals(l.getStatus())) {
            return false;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        return (l.getCommunity() != null && l.getCommunity().contains(trimmed))
                || (l.getAddress() != null && l.getAddress().contains(trimmed))
                || (l.getTitle() != null && l.getTitle().contains(trimmed));
    }

    // -----------------------------------------------------------------
    // 生成器
    // -----------------------------------------------------------------

    /** 房源列表：状态/区域/户型/租赁类型取自小域以制造重叠，价格、坐标、文本字段可为空。 */
    @Provide
    Arbitrary<List<Listing>> listings() {
        return listing().list().ofMinSize(0).ofMaxSize(40);
    }

    @Provide
    Arbitrary<Listing> listing() {
        Arbitrary<String> status = Arbitraries.of(STATUSES);
        Arbitrary<String> district = Arbitraries.of(DISTRICTS).injectNull(0.15);
        Arbitrary<String> layout = Arbitraries.of(LAYOUTS).injectNull(0.15);
        Arbitrary<String> rentType = Arbitraries.of(RENT_TYPES).injectNull(0.15);
        Arbitrary<BigDecimal> price = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999.99"))
                .ofScale(2)
                .injectNull(0.1);
        // 坐标限定在小整数域，使其高概率落入/落出随机视野，从而检验边界判定
        Arbitrary<BigDecimal> lng = coordinate().injectNull(0.15);
        Arbitrary<BigDecimal> lat = coordinate().injectNull(0.15);
        // 文本字段由 1–2 个来自 {a,b,c} 的字符组成，使关键字（同字母表）高概率命中或不命中
        Arbitrary<String> text = Arbitraries.strings().withChars('a', 'b', 'c')
                .ofMinLength(1).ofMaxLength(2).injectNull(0.1);

        return Combinators.combine(status, district, layout, rentType, price, lng, lat)
                .as((st, dist, lay, rt, pr, lo, la) -> {
                    Listing l = new Listing();
                    l.setStatus(st);
                    l.setDistrict(dist);
                    l.setLayout(lay);
                    l.setRentType(rt);
                    l.setPrice(pr);
                    l.setLng(lo);
                    l.setLat(la);
                    return l;
                })
                // 文本字段单独叠加（Combinators 最多 8 元，故分两步组合）
                .flatMap(base -> Combinators.combine(text, text, text).as((community, address, title) -> {
                    Listing l = copyOf(base);
                    l.setCommunity(community);
                    l.setAddress(address);
                    l.setTitle(title);
                    return l;
                }));
    }

    private static Listing copyOf(Listing src) {
        Listing l = new Listing();
        l.setStatus(src.getStatus());
        l.setDistrict(src.getDistrict());
        l.setLayout(src.getLayout());
        l.setRentType(src.getRentType());
        l.setPrice(src.getPrice());
        l.setLng(src.getLng());
        l.setLat(src.getLat());
        return l;
    }

    /** 检索条件：每个维度均可为"未填写"（null），价格区间保证下限≤上限（无效区间属 Property 7）。 */
    @Provide
    Arbitrary<ListingSearchCriteria> criteria() {
        Arbitrary<String> district = Arbitraries.of(DISTRICTS).injectNull(0.5);
        Arbitrary<String> layout = Arbitraries.of(LAYOUTS).injectNull(0.5);
        Arbitrary<String> rentType = Arbitraries.of(RENT_TYPES).injectNull(0.5);
        Arbitrary<BigDecimal> bound = Arbitraries.bigDecimals()
                .between(new BigDecimal("0.01"), new BigDecimal("9999999.99"))
                .ofScale(2)
                .injectNull(0.5);

        return Combinators.combine(district, bound, bound, layout, rentType)
                .as((dist, b1, b2, lay, rt) -> {
                    BigDecimal min = b1;
                    BigDecimal max = b2;
                    // 仅保留合法区间：若两侧均填且下限>上限则交换，避免触发 Property 7 的无效场景
                    if (min != null && max != null && min.compareTo(max) > 0) {
                        BigDecimal tmp = min;
                        min = max;
                        max = tmp;
                    }
                    return new ListingSearchCriteria(dist, min, max, lay, rt);
                });
    }

    /** 地图视野：四界非空且各区间下界≤上界（合法视野），坐标域与房源坐标重叠。 */
    @Provide
    Arbitrary<MapViewport> viewports() {
        return Combinators.combine(coordinate(), coordinate(), coordinate(), coordinate())
                .as((a, b, c, d) -> {
                    BigDecimal minLng = a.min(b);
                    BigDecimal maxLng = a.max(b);
                    BigDecimal minLat = c.min(d);
                    BigDecimal maxLat = c.max(d);
                    return new MapViewport(minLng, maxLng, minLat, maxLat);
                });
    }

    /** 关键字：1–50 字符、来自 {a,b,c,空格} 的非空白串（trim 后非空），与文本字段同字母表以制造命中/未命中。 */
    @Provide
    Arbitrary<String> keywords() {
        return Arbitraries.strings().withChars('a', 'b', 'c', ' ')
                .ofMinLength(1).ofMaxLength(50)
                .filter(s -> !s.trim().isEmpty());
    }

    /** 坐标比较键生成器：小整数域 [-5, 5]（含 2 位小数），便于跨越随机视野边界。 */
    private static Arbitrary<BigDecimal> coordinate() {
        return Arbitraries.bigDecimals()
                .between(new BigDecimal("-5.00"), new BigDecimal("5.00"))
                .ofScale(2);
    }
}
