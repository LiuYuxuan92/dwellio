package com.rental.platform.listing.web;

import java.math.BigDecimal;
import java.util.List;

import com.rental.platform.listing.ListingDraft;

/**
 * 经纪人房源创建/编辑请求体（需求 6.1/6.2/6.3）。
 *
 * <p>仅承载入参；位置/价格/图片/描述的权威校验由服务层纯校验器
 * {@link com.rental.platform.listing.ListingCreateValidator} 完成，以便一次性返回全部不合规字段
 * （需求 6.2）。归属经纪人 ID 由认证上下文提供（此处随请求显式传入以便测试与解耦）。</p>
 */
public class AgentListingBody {

    /** 归属经纪人 ID。 */
    private Long agentId;

    /** 标题。 */
    private String title;

    /** 位置（必填）。 */
    private String location;

    /** 区域。 */
    private String district;

    /** 户型。 */
    private String layout;

    /** 租赁类型。 */
    private String rentType;

    /** 月租金（0.01–9,999,999.99）。 */
    private BigDecimal price;

    /** 描述（≤2000 字符）。 */
    private String description;

    /** 图片 URL 列表（1–20 张）。 */
    private List<String> images;

    /**
     * 转换为不可变的房源草稿值对象。
     *
     * @return 房源创建草稿
     */
    public ListingDraft toDraft() {
        return new ListingDraft(agentId, title, location, district, layout, rentType,
                price, description, images);
    }

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public String getLayout() {
        return layout;
    }

    public void setLayout(String layout) {
        this.layout = layout;
    }

    public String getRentType() {
        return rentType;
    }

    public void setRentType(String rentType) {
        this.rentType = rentType;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<String> getImages() {
        return images;
    }

    public void setImages(List<String> images) {
        this.images = images;
    }
}
