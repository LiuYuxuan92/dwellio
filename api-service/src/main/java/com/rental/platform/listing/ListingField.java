package com.rental.platform.listing;

/**
 * 房源可校验字段枚举（房源创建/编辑校验，需求 6.1/6.2）。
 *
 * <p>当经纪人提交的新房源不合规时，{@code ListingService} 需返回<b>包含全部不合规字段的清单</b>
 * （需求 6.2）。本枚举集中定义参与创建校验的字段及其面向经纪人的中文名称，避免散落魔法字符串，
 * 并为「不合规字段清单」提供稳定、确定的取值集合与顺序。</p>
 *
 * <table border="1">
 *   <caption>创建校验字段</caption>
 *   <tr><th>常量</th><th>含义</th><th>校验规则（需求 6.1/6.2）</th></tr>
 *   <tr><td>{@link #LOCATION}</td><td>位置</td><td>必填，不可为空白</td></tr>
 *   <tr><td>{@link #PRICE}</td><td>价格</td><td>必填，且在每月 0.01–9,999,999.99 元区间内（保留两位小数）</td></tr>
 *   <tr><td>{@link #IMAGES}</td><td>图片</td><td>至少 1 张、至多 20 张</td></tr>
 *   <tr><td>{@link #DESCRIPTION}</td><td>描述</td><td>可选，长度不超过 2000 个字符</td></tr>
 * </table>
 *
 * <p>枚举的声明顺序即为「不合规字段清单」的规范化输出顺序。</p>
 */
public enum ListingField {

    /** 位置（必填，需求 6.1/6.2）。 */
    LOCATION("位置"),

    /** 价格（必填且须落在每月 0.01–9,999,999.99 元区间，需求 6.1/6.2）。 */
    PRICE("价格"),

    /** 图片（数量须为 1–20 张，需求 6.1/6.2）。 */
    IMAGES("图片"),

    /** 描述（可选，长度不超过 2000 个字符，需求 6.1/6.2）。 */
    DESCRIPTION("描述");

    /** 面向经纪人的中文字段名。 */
    private final String label;

    ListingField(String label) {
        this.label = label;
    }

    /** @return 面向经纪人的中文字段名。 */
    public String label() {
        return label;
    }
}
