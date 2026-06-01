package com.rental.platform.usercenter.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.rental.platform.usercenter.entity.Favorite;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 承租人收藏 Mapper。
 *
 * <p>继承 {@link BaseMapper} 获得 CRUD 与条件构造器能力，均以 {@code #{}} 参数化语句执行，
 * 防止 SQL 注入（需求 26.7）。</p>
 */
@Mapper
public interface FavoriteMapper extends BaseMapper<Favorite> {

    /**
     * 在当前事务中以 {@code FOR UPDATE} 锁住某承租人的全部收藏行（按唯一索引
     * {@code (tenant_id, listing_id)} 范围加锁）并返回收藏总数，用于保证 1000 上限的<b>原子性</b>判定
     * （需求 1.8）。
     *
     * <p><b>并发语义</b>（MySQL 8.x InnoDB 默认 REPEATABLE READ）：本查询通过命中唯一索引
     * {@code uk_favorite_tenant_listing} 的范围扫描，对该承租人现有收藏记录加 next-key 锁
     * （含相邻间隙锁），从而：</p>
     * <ul>
     *   <li>阻塞其他事务在<b>同一承租人</b>的收藏索引范围内的并发 {@code INSERT}；</li>
     *   <li>阻塞其他事务对该承租人现有收藏行的 {@code FOR UPDATE} 计数。</li>
     * </ul>
     *
     * <p>由此「计数 + 上限判定 + 插入」三步在<b>单一事务</b>内对同一承租人是串行化的，
     * 总数 ≤ {@link com.rental.platform.usercenter.FavoriteRules#MAX_FAVORITES} 的不变量
     * 不会因并发收藏请求被打破。配合 {@code (tenant_id, listing_id)} 唯一索引兜底重复插入，
     * 共同实现幂等与上限的 DB 端硬约束（需求 1.8）。</p>
     *
     * <p><b>必须在 {@code @Transactional} 方法内调用</b>，否则锁随语句结束立即释放、并发保护失效。</p>
     *
     * @param tenantId 承租人 ID
     * @return 该承租人的当前收藏总数（≥ 0）
     */
    @Select("SELECT COUNT(*) FROM favorite WHERE tenant_id = #{tenantId} FOR UPDATE")
    long countByTenantForUpdate(@Param("tenantId") Long tenantId);
}
