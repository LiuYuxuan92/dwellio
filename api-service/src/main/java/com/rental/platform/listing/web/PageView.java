package com.rental.platform.listing.web;

import com.rental.platform.common.pagination.PageResult;

import java.util.List;

/**
 * 分页响应视图，作为 {@code ApiResponse.data} 的载荷。
 *
 * <p>对外暴露分页四要素：当前页记录、总条数、总页数、提示信息。提示信息用于承载"无匹配房源"
 * 等空结果文案（需求 2.8）。</p>
 *
 * @param <T> 记录元素类型
 */
public class PageView<T> {

    /** 当前页记录。 */
    private final List<T> records;

    /** 实际匹配总条数。 */
    private final long total;

    /** 总页数 = ceil(total/size)。 */
    private final int totalPages;

    /** 当前页号。 */
    private final int page;

    /** 每页条数。 */
    private final int size;

    /** 可读提示（如"无匹配房源"）。 */
    private final String hint;

    /**
     * 全参构造。
     *
     * @param records    当前页记录
     * @param total      总条数
     * @param totalPages 总页数
     * @param page       当前页号
     * @param size       每页条数
     * @param hint       可读提示
     */
    public PageView(List<T> records, long total, int totalPages, int page, int size, String hint) {
        this.records = records;
        this.total = total;
        this.totalPages = totalPages;
        this.page = page;
        this.size = size;
        this.hint = hint;
    }

    /**
     * 由分页结果构造视图；当结果为空（{@code total == 0}）时填充给定空结果提示（需求 2.8）。
     *
     * @param result   分页结果
     * @param emptyHint 空结果提示文案（如"无匹配房源"）
     * @param <T>       记录元素类型
     * @return 分页响应视图
     */
    public static <T> PageView<T> of(PageResult<T> result, String emptyHint) {
        String hint = result.getTotal() == 0 ? emptyHint : null;
        return new PageView<>(result.getRecords(), result.getTotal(), result.getTotalPages(),
                result.getPage(), result.getSize(), hint);
    }

    public List<T> getRecords() {
        return records;
    }

    public long getTotal() {
        return total;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public int getPage() {
        return page;
    }

    public int getSize() {
        return size;
    }

    public String getHint() {
        return hint;
    }
}
