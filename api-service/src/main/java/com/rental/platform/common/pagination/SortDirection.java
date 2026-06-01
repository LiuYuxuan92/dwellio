package com.rental.platform.common.pagination;

/**
 * 排序方向。
 *
 * <p>对应需求 2.3 等："按所选单一字段及指定的升序或降序（未指定时默认降序）返回有序列表"。
 * 因此 {@link #fromNullable(String)} 在输入缺省或无法识别时一律回退为 {@link #DESC}。</p>
 */
public enum SortDirection {

    /** 升序。 */
    ASC,

    /** 降序（未指定方向时的默认值）。 */
    DESC;

    /**
     * 由字符串解析排序方向，未指定或无法识别时默认降序。
     *
     * <p>识别规则（大小写不敏感、忽略首尾空白）：{@code "asc"} → {@link #ASC}；其余一律 {@link #DESC}。</p>
     *
     * @param raw 外部输入的方向字符串，允许为 {@code null}
     * @return 解析后的方向，缺省为 {@link #DESC}
     */
    public static SortDirection fromNullable(String raw) {
        if (raw == null) {
            return DESC;
        }
        String normalized = raw.trim();
        if ("asc".equalsIgnoreCase(normalized)) {
            return ASC;
        }
        return DESC;
    }

    /** @return 是否为升序 */
    public boolean isAsc() {
        return this == ASC;
    }
}
