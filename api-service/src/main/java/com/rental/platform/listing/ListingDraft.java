package com.rental.platform.listing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 经纪人提交的房源创建草稿（不可变纯值对象，需求 6.1/6.2）。
 *
 * <p>承载经纪人发布新房源时提交的全部数据。本对象<b>不可变</b>：图片列表在构造时被防御性拷贝为
 * 不可修改列表，{@code null} 归一化为空列表。不可变性直接满足需求 6.2「保留经纪人已输入的数据」
 * ——校验拒绝不会修改提交内容。</p>
 *
 * <p>参与创建校验的关键字段（见 {@link ListingCreateValidator}）：</p>
 * <ul>
 *   <li>{@code agentId}：归属经纪人 ID，创建成功后房源归属设为该经纪人（需求 6.1）；</li>
 *   <li>{@code location}：位置，必填（需求 6.2）；</li>
 *   <li>{@code price}：月租金，必填且须落在每月 0.01–9,999,999.99 元区间（需求 6.1/6.2）；</li>
 *   <li>{@code images}：图片 URL 列表，数量须为 1–20 张（需求 6.1/6.2）；</li>
 *   <li>{@code description}：描述，可选，长度不超过 2000 个字符（需求 6.1/6.2）。</li>
 * </ul>
 *
 * <p>{@code layout}（户型）、{@code rentType}（租赁类型）等字段随房源一并提交，但不属于需求 6.2
 * 的强制校验项，故不参与「不合规字段清单」的判定。</p>
 */
public final class ListingDraft {

    private final Long agentId;
    private final String title;
    private final String location;
    private final String district;
    private final String layout;
    private final String rentType;
    private final BigDecimal price;
    private final String description;
    private final List<String> images;

    /**
     * 构造房源创建草稿。
     *
     * @param agentId     归属经纪人 ID
     * @param title       标题
     * @param location    位置（必填项，需求 6.2）
     * @param district    区域
     * @param layout      户型
     * @param rentType    租赁类型
     * @param price       月租金（必填项且须落在小额域 [0.01, 9,999,999.99]，需求 6.1/6.2）
     * @param description 描述（可选，长度 ≤2000，需求 6.1/6.2）
     * @param images      图片 URL 列表（数量须 1–20，需求 6.1/6.2），{@code null} 视为空列表
     */
    public ListingDraft(Long agentId, String title, String location, String district,
                        String layout, String rentType, BigDecimal price,
                        String description, List<String> images) {
        this.agentId = agentId;
        this.title = title;
        this.location = location;
        this.district = district;
        this.layout = layout;
        this.rentType = rentType;
        this.price = price;
        this.description = description;
        this.images = images == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(images));
    }

    /** @return 归属经纪人 ID。 */
    public Long getAgentId() {
        return agentId;
    }

    /** @return 标题。 */
    public String getTitle() {
        return title;
    }

    /** @return 位置（必填项）。 */
    public String getLocation() {
        return location;
    }

    /** @return 区域。 */
    public String getDistrict() {
        return district;
    }

    /** @return 户型。 */
    public String getLayout() {
        return layout;
    }

    /** @return 租赁类型。 */
    public String getRentType() {
        return rentType;
    }

    /** @return 月租金。 */
    public BigDecimal getPrice() {
        return price;
    }

    /** @return 描述（可为 {@code null}）。 */
    public String getDescription() {
        return description;
    }

    /** @return 图片 URL 列表（不可修改，永不为 {@code null}）。 */
    public List<String> getImages() {
        return images;
    }

    /** @return 提交的图片数量。 */
    public int imageCount() {
        return images.size();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ListingDraft that)) {
            return false;
        }
        return Objects.equals(agentId, that.agentId)
                && Objects.equals(title, that.title)
                && Objects.equals(location, that.location)
                && Objects.equals(district, that.district)
                && Objects.equals(layout, that.layout)
                && Objects.equals(rentType, that.rentType)
                && Objects.equals(price, that.price)
                && Objects.equals(description, that.description)
                && Objects.equals(images, that.images);
    }

    @Override
    public int hashCode() {
        return Objects.hash(agentId, title, location, district, layout, rentType, price, description, images);
    }

    @Override
    public String toString() {
        return "ListingDraft{agentId=" + agentId
                + ", location=" + location
                + ", price=" + price
                + ", imageCount=" + imageCount()
                + ", descriptionLength=" + (description == null ? 0 : description.length()) + '}';
    }
}
