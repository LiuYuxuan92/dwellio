package com.rental.platform.common.pagination;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 分页结果包络。
 *
 * <p>持有当前页记录与分页元数据，满足分页不变量（Property 5）：</p>
 * <ul>
 *   <li>{@code records.size()} 不超过 {@code size}（即不超过该接口规定上限）。</li>
 *   <li>{@code total} 等于实际匹配总数。</li>
 *   <li>{@code totalPages = ceil(total / size)}（当 {@code total = 0} 时为 0）。</li>
 * </ul>
 *
 * @param <T> 记录元素类型
 */
public final class PageResult<T> {

    /** 当前页记录（不可变视图）。 */
    private final List<T> records;

    /** 实际匹配总数。 */
    private final long total;

    /** 当前页号（从 1 起算）。 */
    private final int page;

    /** 每页条数。 */
    private final int size;

    /** 总页数，等于 ceil(total/size)。 */
    private final int totalPages;

    private PageResult(List<T> records, long total, int page, int size) {
        this.records = Collections.unmodifiableList(records);
        this.total = total;
        this.page = page;
        this.size = size;
        this.totalPages = computeTotalPages(total, size);
    }

    /**
     * 计算总页数：{@code ceil(total / size)}。
     *
     * <p>当 {@code total <= 0} 时返回 0；{@code size} 恒 ≥ 1（由 {@link PageRequest} 保证）。</p>
     *
     * @param total 匹配总数
     * @param size  每页条数（必须 ≥ 1）
     * @return 总页数
     */
    public static int computeTotalPages(long total, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size 必须大于等于 1，实际为: " + size);
        }
        if (total <= 0) {
            return 0;
        }
        return (int) ((total + size - 1) / size);
    }

    /**
     * 以给定的当前页记录与匹配总数构造分页结果。
     *
     * <p>适用于数据库分页：由 DAO 查出当前页记录与总数后直接组装。</p>
     *
     * @param records 当前页记录
     * @param total   匹配总数
     * @param request 分页参数（提供 page/size）
     * @param <T>     记录元素类型
     * @return 分页结果
     */
    public static <T> PageResult<T> of(List<T> records, long total, PageRequest request) {
        return new PageResult<>(new ArrayList<>(records), total, request.page(), request.size());
    }

    /**
     * 对内存中的完整结果集应用分页参数，截取当前页。
     *
     * <p>满足分页不变量：{@code total} 取自传入集合的实际大小，当前页记录数不超过 {@code size}，
     * 越界页号返回空记录页但 {@code total} 与 {@code totalPages} 仍如实反映全集（Property 5）。</p>
     *
     * @param all     完整结果集（调用方负责其已满足过滤/排序条件）
     * @param request 分页参数
     * @param <T>     记录元素类型
     * @return 截取后的分页结果
     */
    public static <T> PageResult<T> paginate(List<T> all, PageRequest request) {
        long total = all.size();
        long offset = request.offset();
        List<T> pageRecords;
        if (offset >= all.size()) {
            // 页号越界：返回空页，但 total/totalPages 仍反映全集
            pageRecords = new ArrayList<>();
        } else {
            int from = (int) offset;
            int to = (int) Math.min((long) from + request.size(), all.size());
            pageRecords = new ArrayList<>(all.subList(from, to));
        }
        return new PageResult<>(pageRecords, total, request.page(), request.size());
    }

    /** @return 当前页记录（不可变） */
    public List<T> getRecords() {
        return records;
    }

    /** @return 实际匹配总数 */
    public long getTotal() {
        return total;
    }

    /** @return 当前页号（从 1 起算） */
    public int getPage() {
        return page;
    }

    /** @return 每页条数 */
    public int getSize() {
        return size;
    }

    /** @return 总页数，等于 ceil(total/size) */
    public int getTotalPages() {
        return totalPages;
    }

    @Override
    public String toString() {
        return "PageResult{total=" + total + ", page=" + page + ", size=" + size
                + ", totalPages=" + totalPages + ", recordCount=" + records.size() + '}';
    }
}
