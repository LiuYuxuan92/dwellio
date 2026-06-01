/**
 * 通用分页与排序组件包（pagination）。
 *
 * <p>本包提供与数据库无关的纯逻辑组件，供各领域服务复用：</p>
 * <ul>
 *   <li>{@link com.rental.platform.common.pagination.PageRequest}：统一分页参数解析与上下界裁剪
 *       （page 默认 1、size 默认 20，按各接口上限裁剪）。</li>
 *   <li>{@link com.rental.platform.common.pagination.PageCaps}：各接口分页上限常量
 *       （列表 ≤100、待审核 ≤50、坐标点 ≤500、Banner ≤10、推荐位 ≤20、总账 ≤100）。</li>
 *   <li>{@link com.rental.platform.common.pagination.PageResult}：分页结果包络
 *       （records、total、page、size、totalPages=ceil(total/size)）及内存分页助手。</li>
 *   <li>{@link com.rental.platform.common.pagination.SortDirection}：排序方向（升/降，未指定默认降序）。</li>
 *   <li>{@link com.rental.platform.common.pagination.SortSupport}：单字段排序组件，保证集合守恒且有序。</li>
 * </ul>
 *
 * <p>设计目标：保持 API 纯净、无副作用、不依赖持久层，以便正确性属性
 * （Property 5 分页不变量、Property 6 排序守恒且有序）可直接对其做属性测试。</p>
 */
package com.rental.platform.common.pagination;
