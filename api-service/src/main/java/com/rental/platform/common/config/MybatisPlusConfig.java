package com.rental.platform.common.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 *
 * <p>注册分页内置拦截器（{@link PaginationInnerInterceptor}），适配 MySQL 方言，
 * 为各领域服务的分页查询（需求 1.7/2.2/9.1/11.1/14.3/16.7 等）提供统一的物理分页能力。</p>
 *
 * <p>数据源（HikariCP 连接池）与事务管理器由 Spring Boot 依据 {@code application.yml}
 * 自动装配，无需手工声明；本类仅补充 MyBatis-Plus 自身的插件配置。</p>
 *
 * <p>DAO 层统一通过 {@code BaseMapper} 与条件构造器生成 {@code #{}} 参数化语句，
 * 防止 SQL 注入（需求 26.7）。</p>
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * MyBatis-Plus 核心插件链：注册 MySQL 分页拦截器。
     *
     * @return 插件链实例
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 单页最大上限作为兜底保护，业务层再按各接口上限二次裁剪（需求 2.2 等）
        pagination.setMaxLimit(1000L);
        // 溢出总页数后是否进行处理：false 表示不自动跳到首页，保持调用方语义
        pagination.setOverflow(false);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }
}
