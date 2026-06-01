package com.rental.platform.listing;

import static org.assertj.core.api.Assertions.assertThat;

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
 * Property 13 的属性测试：房源创建校验与归属（任务 6.5）。
 *
 * <p>Feature: house-rental-platform, Property 13: 房源创建校验与归属——对任意经纪人提交的房源数据，
 * ListingService 当且仅当全部必填字段合规（位置非空、价格落在 0.01–9,999,999.99 元、图片 1–20 张、
 * 描述 ≤2000 字符）时创建状态为"待审核"且归属该经纪人的房源；否则返回包含<b>全部</b>不合规字段的清单，
 * 不创建记录、保留经纪人输入。</p>
 *
 * <p><b>Validates: Requirements 6.1, 6.2</b></p>
 *
 * <h2>测试策略</h2>
 * <p>被测对象（SUT）为纯校验器 {@link ListingCreateValidator}。为避免与实现重言，断言对照一个测试内
 * <b>独立编写</b>的验收规约（oracle）——逐字段重新推导需求 6.1/6.2 的合规判定，与校验器实现彼此独立。
 * 两者对同一草稿必须给出完全一致的不合规字段集合（含顺序）。同时显式断言：合规当且仅当清单为空。</p>
 */
// Feature: house-rental-platform, Property 13: 房源创建校验与归属
class ListingCreateValidatorPropertyTest {

    private static final BigDecimal PRICE_MIN = new BigDecimal("0.01");
    private static final BigDecimal PRICE_MAX = new BigDecimal("9999999.99");

    /**
     * 不合规字段清单恒等于独立 oracle 的推导结果；合规当且仅当清单为空（需求 6.1/6.2）。
     */
    @Property(tries = 500)
    void violations_equalIndependentOracle_andValidIffEmpty(@ForAll("drafts") ListingDraft draft) {
        List<ListingField> actual = ListingCreateValidator.collectViolations(draft);
        List<ListingField> expected = oracleViolations(draft);

        // 完全一致（含顺序：位置→价格→图片→描述）
        assertThat(actual)
                .as("不合规字段清单须与独立验收规约完全一致")
                .isEqualTo(expected);

        // 合规判定与清单为空互为充要
        assertThat(ListingCreateValidator.isValid(draft))
                .as("isValid 为真 当且仅当 不合规清单为空")
                .isEqualTo(actual.isEmpty());
    }

    /**
     * 合规草稿（全部字段合规）必返回空清单且 isValid 为真——刻画"当且仅当全部合规才可创建"的正向。
     */
    @Property(tries = 300)
    void fullyValidDraft_hasNoViolations(@ForAll("validDrafts") ListingDraft draft) {
        assertThat(ListingCreateValidator.collectViolations(draft)).isEmpty();
        assertThat(ListingCreateValidator.isValid(draft)).isTrue();
    }

    // -----------------------------------------------------------------
    // 独立验收规约（oracle）——与被测校验器实现彼此独立地重写需求 6.1/6.2
    // -----------------------------------------------------------------

    private static List<ListingField> oracleViolations(ListingDraft draft) {
        List<ListingField> v = new ArrayList<>();
        if (draft == null) {
            v.add(ListingField.LOCATION);
            v.add(ListingField.PRICE);
            v.add(ListingField.IMAGES);
            return v;
        }
        // 位置：非空且 trim 后非空
        String loc = draft.getLocation();
        if (loc == null || loc.trim().isEmpty()) {
            v.add(ListingField.LOCATION);
        }
        // 价格：非空、两位小数、落在 [0.01, 9999999.99]
        BigDecimal price = draft.getPrice();
        boolean priceOk = price != null
                && price.scale() <= 2
                && price.compareTo(PRICE_MIN) >= 0
                && price.compareTo(PRICE_MAX) <= 0;
        if (!priceOk) {
            v.add(ListingField.PRICE);
        }
        // 图片：1–20 张
        int images = draft.imageCount();
        if (images < 1 || images > 20) {
            v.add(ListingField.IMAGES);
        }
        // 描述：可选，≤2000 字符
        String desc = draft.getDescription();
        if (desc != null && desc.length() > 2000) {
            v.add(ListingField.DESCRIPTION);
        }
        return v;
    }

    // -----------------------------------------------------------------
    // 生成器
    // -----------------------------------------------------------------

    /** 任意草稿：各字段在合规/不合规之间高概率交叉，覆盖全部不合规组合。 */
    @Provide
    Arbitrary<ListingDraft> drafts() {
        Arbitrary<String> location = Arbitraries.of("北京朝阳", "  ", "", "上海浦东").injectNull(0.2);
        Arbitrary<BigDecimal> price = Arbitraries.of(
                new BigDecimal("0.01"), new BigDecimal("5000.00"), new BigDecimal("9999999.99"),
                new BigDecimal("0.00"), new BigDecimal("-1.00"), new BigDecimal("10000000.00"),
                new BigDecimal("100.123")).injectNull(0.2);
        Arbitrary<Integer> imageCount = Arbitraries.integers().between(0, 25);
        Arbitrary<Integer> descLen = Arbitraries.of(0, 1, 100, 2000, 2001, 3000);

        return Combinators.combine(location, price, imageCount, descLen)
                .as((loc, pr, imgCount, dLen) -> {
                    List<String> images = new ArrayList<>();
                    for (int i = 0; i < imgCount; i++) {
                        images.add("img" + i + ".jpg");
                    }
                    String desc = dLen == 0 ? null : "d".repeat(dLen);
                    return new ListingDraft(1L, "标题", loc, "朝阳", "2室1厅", "整租", pr, desc, images);
                });
    }

    /** 全合规草稿：位置非空、价格在域内（两位小数）、图片 1–20 张、描述 ≤2000。 */
    @Provide
    Arbitrary<ListingDraft> validDrafts() {
        Arbitrary<String> location = Arbitraries.of("北京朝阳", "上海浦东", "广州天河");
        Arbitrary<BigDecimal> price = Arbitraries.bigDecimals()
                .between(PRICE_MIN, PRICE_MAX).ofScale(2);
        Arbitrary<Integer> imageCount = Arbitraries.integers().between(1, 20);
        Arbitrary<Integer> descLen = Arbitraries.integers().between(0, 2000);

        return Combinators.combine(location, price, imageCount, descLen)
                .as((loc, pr, imgCount, dLen) -> {
                    List<String> images = new ArrayList<>();
                    for (int i = 0; i < imgCount; i++) {
                        images.add("img" + i + ".jpg");
                    }
                    String desc = dLen == 0 ? null : "d".repeat(dLen);
                    return new ListingDraft(7L, "标题", loc, "朝阳", "2室1厅", "整租", pr, desc, images);
                });
    }
}
