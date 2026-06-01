package com.rental.platform;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 房屋租赁业务平台 - 后端接口服务（ApiService）启动类。
 *
 * <p>采用模块化单体架构，按领域服务划分包：auth / usercenter / listing / viewing /
 * order / contract / payment / commission / ledger / revenue / analytics /
 * operation / customer / notification / common。</p>
 *
 * <p>Requirements: 27.1（可编译可运行的完整源代码）、27.8（源码存放于工作区目录内）。</p>
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.rental.platform.**.mapper")
public class RentalPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(RentalPlatformApplication.class, args);
    }
}
