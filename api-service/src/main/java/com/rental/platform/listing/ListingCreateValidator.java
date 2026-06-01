package com.rental.platform.listing;

import com.rental.platform.common.util.Money;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 房源创建校验器（纯函数，需求 6.1/6.2，对应设计文档 Property 13）。
 *
 * <p>本类不依赖数据库、缓存或 Spring 容器，仅依据 {@link ListingDraft} 判定一份房源提交是否合规，
 * 并在不合规时返回<b>包含全部不合规字段的清单</b>（需求 6.2）。将校验语义与数据访问彻底解耦，使其可被
 * 属性测试（Property 13：房源创建校验与归属，任务 6.5）以纯函数方式直接驱动，无需真实 DB。</p>
 *
 * <h2>校验规则（需求 6.1/6.2）</h2>
 * <p>一份房源提交<b>合规</b>当且仅当<b>同时</b>满足下列全部条件：</p>
 * <ol>
 *   <li><b>位置</b>必填：{@code location} 非空且去除首尾空白后非空（{@link ListingField#LOCATION}）；</li>
 *   <li><b>价格</b>必填且在域内：{@code price} 非空且落在每月 0.01–9,999,999.99 元的小额域内、
 *       保留两位小数（{@link Money#isSmallAmount}，{@link ListingField#PRICE}）；</li>
 *   <li><b>图片</b>数量合规：图片数量在 1–20 张之间（{@link ListingField#IMAGES}）；</li>
 *   <li><b>描述</b>长度合规：{@code description} 为空或长度不超过 2000 个字符
 *       （{@link ListingField#DESCRIPTION}）。</li>
 * </ol>
 *
 * <p>任一条件不满足，则对应字段被加入「不合规字段清单」。清单按 {@link ListingField} 的声明顺序
 * 排列（位置、价格、图片、描述），保证输出确定且可预期。</p>
 *
 * <p>设计为无状态静态方法，禁止实例化。状态置位与归属落库由上层 {@code ListingService} 在校验通过后完成
 * （创建状态为"待审核"且归属提交经纪人，需求 6.1）。</p>
 */
public final class ListingCreateValidator {

    /** 图片数量下限（含），需求 6.1/6.2。 */
    public static final int MIN_IMAGES = 1;

    /** 图片数量上限（含），需求 6.1/6.2。 */
    public static final int MAX_IMAGES = 20;

    /** 描述最大长度（字符数，含），需求 6.1/6.2。 */
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    private ListingCreateValidator() {
        throw new AssertionError("工具类禁止实例化");
    }

    /**
     * 返回房源提交的全部不合规字段清单（纯函数，需求 6.2）。
     *
     * @param draft 房源创建草稿，{@code null} 视为位置/价格/图片三项均不合规
     * @return 不可修改的不合规字段清单，按 {@link ListingField} 声明顺序排列；
     *         当提交完全合规时返回空列表
     */
    public static List<ListingField> collectViolations(ListingDraft draft) {
        List<ListingField> violations = new ArrayList<>();
        if (draft == null) {
            // 空提交：位置、价格、图片三项必填均缺失（描述可选，不计入）。
            violations.add(ListingField.LOCATION);
            violations.add(ListingField.PRICE);
            violations.add(ListingField.IMAGES);
            return Collections.unmodifiableList(violations);
        }
        if (!isLocationValid(draft.getLocation())) {
            violations.add(ListingField.LOCATION);
        }
        if (!isPriceValid(draft.getPrice())) {
            violations.add(ListingField.PRICE);
        }
        if (!isImageCountValid(draft.imageCount())) {
            violations.add(ListingField.IMAGES);
        }
        if (!isDescriptionValid(draft.getDescription())) {
            violations.add(ListingField.DESCRIPTION);
        }
        return Collections.unmodifiableList(violations);
    }

    /**
     * 判定房源提交是否合规（纯函数）。
     *
     * @param draft 房源创建草稿
     * @return 当且仅当不存在任何不合规字段时返回 {@code true}
     */
    public static boolean isValid(ListingDraft draft) {
        return collectViolations(draft).isEmpty();
    }

    /**
     * 校验位置：必填，去除首尾空白后非空。
     *
     * @param location 位置
     * @return 合规返回 {@code true}
     */
    public static boolean isLocationValid(String location) {
        return location != null && !location.trim().isEmpty();
    }

    /**
     * 校验价格：必填且落在每月 0.01–9,999,999.99 元的小额域内、保留两位小数（需求 6.1/6.2）。
     *
     * @param price 月租金
     * @return 合规返回 {@code true}
     */
    public static boolean isPriceValid(BigDecimal price) {
        return Money.isSmallAmount(price);
    }

    /**
     * 校验图片数量：须在 1–20 张之间（需求 6.1/6.2）。
     *
     * @param imageCount 图片数量
     * @return 合规返回 {@code true}
     */
    public static boolean isImageCountValid(int imageCount) {
        return imageCount >= MIN_IMAGES && imageCount <= MAX_IMAGES;
    }

    /**
     * 校验描述：可选，长度不超过 2000 个字符（需求 6.1/6.2）。
     *
     * @param description 描述，{@code null} 视为合规（描述非必填）
     * @return 合规返回 {@code true}
     */
    public static boolean isDescriptionValid(String description) {
        return description == null || description.length() <= MAX_DESCRIPTION_LENGTH;
    }
}
