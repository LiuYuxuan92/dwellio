package com.rental.platform.common.pagination;

/**
 * 统一分页参数（已解析、已裁剪）。
 *
 * <p>负责将外部输入的 {@code page} 与 {@code size} 归一化到合法区间，规则如下：</p>
 * <ul>
 *   <li>{@code page}：默认 1；小于 1（含 0、负值）一律裁剪为 1。</li>
 *   <li>{@code size}：默认 20；小于 1（含 0、负值）裁剪为默认值 {@link PageCaps#DEFAULT_SIZE}；
 *       大于该接口上限 {@code maxSize} 裁剪为 {@code maxSize}。</li>
 * </ul>
 *
 * <p>每个接口通过 {@code maxSize} 指定自身上限（参见 {@link PageCaps}），从而复用同一套裁剪逻辑。
 * 本类为不可变值对象，{@link #offset()} 提供从 0 起算的偏移量，供内存或数据库分页使用。</p>
 *
 * <p>设计为纯逻辑、无副作用，可直接被属性测试覆盖（Property 5 分页不变量）。</p>
 */
public final class PageRequest {

    /** 页号，从 1 起算（已裁剪，恒 ≥ 1）。 */
    private final int page;

    /** 每页条数（已裁剪，恒满足 1 ≤ size ≤ maxSize）。 */
    private final int size;

    /** 该接口允许的每页上限。 */
    private final int maxSize;

    private PageRequest(int page, int size, int maxSize) {
        this.page = page;
        this.size = size;
        this.maxSize = maxSize;
    }

    /**
     * 解析并裁剪分页参数。
     *
     * @param rawPage 外部输入页号（可为任意整数，将被裁剪）
     * @param rawSize 外部输入每页条数（可为任意整数，将被裁剪）
     * @param maxSize 该接口允许的每页上限，必须 ≥ 1
     * @return 已归一化的分页参数
     * @throws IllegalArgumentException 当 {@code maxSize < 1}
     */
    public static PageRequest of(int rawPage, int rawSize, int maxSize) {
        if (maxSize < 1) {
            throw new IllegalArgumentException("maxSize 必须大于等于 1，实际为: " + maxSize);
        }
        int clampedPage = rawPage < 1 ? 1 : rawPage;
        int clampedSize;
        if (rawSize < 1) {
            // 非法每页条数回退默认值，但默认值同样不得超过该接口上限
            clampedSize = Math.min(PageCaps.DEFAULT_SIZE, maxSize);
        } else {
            clampedSize = Math.min(rawSize, maxSize);
        }
        return new PageRequest(clampedPage, clampedSize, maxSize);
    }

    /**
     * 使用包装类型解析并裁剪分页参数，{@code null} 视为未提供而采用默认值。
     *
     * @param rawPage 外部输入页号，{@code null} 表示采用默认页号 1
     * @param rawSize 外部输入每页条数，{@code null} 表示采用默认每页条数
     * @param maxSize 该接口允许的每页上限
     * @return 已归一化的分页参数
     */
    public static PageRequest of(Integer rawPage, Integer rawSize, int maxSize) {
        int p = rawPage == null ? 1 : rawPage;
        int s = rawSize == null ? PageCaps.DEFAULT_SIZE : rawSize;
        return of(p, s, maxSize);
    }

    /** @return 已裁剪的页号（恒 ≥ 1） */
    public int page() {
        return page;
    }

    /** @return 已裁剪的每页条数（恒满足 1 ≤ size ≤ maxSize） */
    public int size() {
        return size;
    }

    /** @return 该接口的每页上限 */
    public int maxSize() {
        return maxSize;
    }

    /**
     * @return 从 0 起算的记录偏移量，等于 {@code (page - 1) * size}
     */
    public long offset() {
        return (long) (page - 1) * size;
    }

    @Override
    public String toString() {
        return "PageRequest{page=" + page + ", size=" + size + ", maxSize=" + maxSize + '}';
    }
}
