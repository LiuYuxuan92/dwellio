-- =====================================================================
-- 房屋租赁业务平台 - 数据库幂等初始化脚本 (MySQL 8.x / InnoDB / utf8mb4)
-- House Rental Platform - Idempotent DB Initialization Script
--
-- 设计依据: .kiro/specs/house-rental-platform/design.md (Data Models)
-- 满足需求: 27.2 - 在全新且为空的目标数据库上执行后创建全部业务表结构与
--           系统运行所必需的初始数据(字典/角色/权限), 且重复执行时不产生
--           重复数据或报错。
--
-- 幂等性保障:
--   1) 全部表使用 CREATE TABLE IF NOT EXISTS, 所有唯一/普通索引内联于建表
--      语句中, 因此重复执行时表已存在即整体跳过, 不会触发"索引已存在"错误。
--   2) 全部初始数据使用 INSERT IGNORE 配合唯一键, 重复执行被忽略, 不产生
--      重复字典/角色/权限。
--   3) 种子数据使用显式主键值(固定 ID), 保证关联表(role_permission)引用稳定。
--
-- 金额列约定:
--   DECIMAL(14,2) -> 上限 999,999,999.99 (总账/支付/佣金/结算/二手订单/收入)
--   DECIMAL(12,2) -> 上限  99,999,999.99 / 9,999,999.99 (租赁订单金额 / 房源租金)
--
-- 说明: 外键采用普通索引(KEY)而非硬 FK 约束, 以避免种子数据装载顺序耦合并
--       保持运维灵活性; 应用层负责引用完整性。
-- =====================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `house_rental_platform`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `house_rental_platform`;

-- =====================================================================
-- 一、用户与权限 (User & RBAC)
-- =====================================================================

-- 承租人(租客)
CREATE TABLE IF NOT EXISTS `tenant` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `openid`           VARCHAR(64)  NOT NULL COMMENT '微信 openid',
  `phone`            VARBINARY(256)        DEFAULT NULL COMMENT '手机号(加密存储)',
  `nickname`         VARCHAR(20)           DEFAULT NULL COMMENT '昵称(1-20字符)',
  `avatar_url`       VARCHAR(512)          DEFAULT NULL COMMENT '头像URL',
  `realname`         VARBINARY(256)        DEFAULT NULL COMMENT '真实姓名(加密)',
  `id_card`          VARBINARY(256)        DEFAULT NULL COMMENT '身份证号(加密)',
  `realname_verified` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否已实名 0/1',
  `status`           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '账户状态 ACTIVE/DISABLED',
  `created_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_openid` (`openid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='承租人';

-- 经纪人(中介)
CREATE TABLE IF NOT EXISTS `agent` (
  `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`           VARCHAR(50)  NOT NULL COMMENT '姓名(1-50字符)',
  `staff_no`       VARCHAR(50)  NOT NULL COMMENT '工号(系统内唯一,1-50)',
  `store`          VARCHAR(100)          DEFAULT NULL COMMENT '门店(<=100字符)',
  `cert_no`        VARCHAR(50)  NOT NULL COMMENT '资格证号(系统内唯一,1-50)',
  `phone`          VARBINARY(256)        DEFAULT NULL COMMENT '联系电话(加密)',
  `bio`            VARCHAR(500)          DEFAULT NULL COMMENT '个人简介(<=500字符)',
  `avatar_url`     VARCHAR(512)          DEFAULT NULL COMMENT '头像URL',
  `qualify_status` VARCHAR(20)  NOT NULL DEFAULT 'PENDING_AUDIT' COMMENT '资质状态 PENDING_AUDIT/CERTIFIED/AUDIT_FAILED',
  `reject_reason`  VARCHAR(500)          DEFAULT NULL COMMENT '驳回原因',
  `status`         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '账户状态 ACTIVE/DISABLED',
  `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_staff_no` (`staff_no`),
  UNIQUE KEY `uk_agent_cert_no` (`cert_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='经纪人';

-- 后台用户(运营/财务/超管)
CREATE TABLE IF NOT EXISTS `admin_user` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`      VARCHAR(64)  NOT NULL COMMENT '登录名',
  `password_hash` VARCHAR(128) NOT NULL COMMENT '密码哈希',
  `status`        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '账户状态 ACTIVE/DISABLED',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admin_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='后台用户';

-- 角色
CREATE TABLE IF NOT EXISTS `role` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code`       VARCHAR(64) NOT NULL COMMENT '角色编码(唯一)',
  `name`       VARCHAR(64) NOT NULL COMMENT '角色名称',
  `created_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色';

-- 权限
CREATE TABLE IF NOT EXISTS `permission` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code`       VARCHAR(128) NOT NULL COMMENT '权限码(唯一)',
  `name`       VARCHAR(128) NOT NULL COMMENT '权限名称',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_permission_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='权限';

-- 用户-角色关联
CREATE TABLE IF NOT EXISTS `user_role` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`    BIGINT      NOT NULL COMMENT '用户ID(admin_user/agent/tenant)',
  `user_type`  VARCHAR(20) NOT NULL DEFAULT 'ADMIN' COMMENT '用户类型 ADMIN/AGENT/TENANT',
  `role_id`    BIGINT      NOT NULL COMMENT '角色ID',
  `created_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_type`, `user_id`, `role_id`),
  KEY `idx_user_role_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-角色关联';

-- 角色-权限关联(角色权限集合 1-500 项)
CREATE TABLE IF NOT EXISTS `role_permission` (
  `id`            BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id`       BIGINT   NOT NULL COMMENT '角色ID',
  `permission_id` BIGINT   NOT NULL COMMENT '权限ID',
  `created_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`role_id`, `permission_id`),
  KEY `idx_rp_permission` (`permission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='角色-权限关联';

-- 收藏(幂等唯一索引 tenant_id+listing_id; 每承租人<=1000)
CREATE TABLE IF NOT EXISTS `favorite` (
  `id`         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id`  BIGINT   NOT NULL COMMENT '承租人ID',
  `listing_id` BIGINT   NOT NULL COMMENT '房源ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_favorite_tenant_listing` (`tenant_id`, `listing_id`),
  KEY `idx_favorite_listing` (`listing_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='承租人收藏';

-- 历史浏览记录(唯一索引 tenant_id+listing_id; 同一房源重复浏览只更新浏览时间, 不重复堆积)
CREATE TABLE IF NOT EXISTS `browse_history` (
  `id`         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id`  BIGINT   NOT NULL COMMENT '承租人ID',
  `listing_id` BIGINT   NOT NULL COMMENT '房源ID',
  `viewed_at`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次浏览时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_browse_history_tenant_listing` (`tenant_id`, `listing_id`),
  KEY `idx_browse_history_tenant_viewed` (`tenant_id`, `viewed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='历史浏览记录';

-- 审计日志(append-only: 应用层禁止 UPDATE/DELETE)
CREATE TABLE IF NOT EXISTS `audit_log` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `operator_id`  BIGINT                DEFAULT NULL COMMENT '操作人标识',
  `action`       VARCHAR(64)  NOT NULL COMMENT '操作类型',
  `target`       VARCHAR(128)          DEFAULT NULL COMMENT '操作对象标识',
  `before_state` TEXT                  COMMENT '变更前状态',
  `after_state`  TEXT                  COMMENT '变更后状态',
  `op_time`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间(精确到秒)',
  PRIMARY KEY (`id`),
  KEY `idx_audit_operator` (`operator_id`),
  KEY `idx_audit_action` (`action`),
  KEY `idx_audit_op_time` (`op_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计日志(只追加)';

-- =====================================================================
-- 二、房源与带看 (Listing & Viewing)
-- =====================================================================

-- 房源
CREATE TABLE IF NOT EXISTS `listing` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `agent_id`       BIGINT        NOT NULL COMMENT '归属经纪人ID',
  `title`          VARCHAR(128)           DEFAULT NULL COMMENT '标题',
  `community`      VARCHAR(128)           DEFAULT NULL COMMENT '小区名',
  `address`        VARCHAR(256)           DEFAULT NULL COMMENT '地址',
  `district`       VARCHAR(64)            DEFAULT NULL COMMENT '区域',
  `lng`            DECIMAL(10,6)          DEFAULT NULL COMMENT '经度',
  `lat`            DECIMAL(10,6)          DEFAULT NULL COMMENT '纬度',
  `layout`         VARCHAR(32)            DEFAULT NULL COMMENT '户型',
  `rent_type`      VARCHAR(32)            DEFAULT NULL COMMENT '租赁类型',
  `price`          DECIMAL(12,2) NOT NULL COMMENT '月租金(0.01-9,999,999.99)',
  `description`    VARCHAR(2000)          DEFAULT NULL COMMENT '描述(<=2000字符)',
  `images`         JSON                   COMMENT '图片URL数组(1-20张)',
  `status`         VARCHAR(20)   NOT NULL DEFAULT 'PENDING_AUDIT' COMMENT '状态 PENDING_AUDIT/ON_RENT/REJECTED/OFFLINE',
  `reject_reason`  VARCHAR(500)           DEFAULT NULL COMMENT '驳回/下架原因',
  `featured`       TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否推荐 0/1',
  `featured_order` INT                    DEFAULT NULL COMMENT '推荐位排序',
  `submitted_at`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `updated_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_listing_agent` (`agent_id`),
  KEY `idx_listing_status` (`status`),
  KEY `idx_listing_district` (`district`),
  KEY `idx_listing_price` (`price`),
  KEY `idx_listing_featured` (`featured`, `featured_order`),
  KEY `idx_listing_submitted` (`submitted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='房源';

-- 带看
CREATE TABLE IF NOT EXISTS `viewing` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `listing_id`  BIGINT      NOT NULL COMMENT '房源ID',
  `agent_id`    BIGINT      NOT NULL COMMENT '归属经纪人ID',
  `tenant_id`   BIGINT      NOT NULL COMMENT '承租人ID',
  `expect_time` DATETIME    NOT NULL COMMENT '期望看房时间',
  `status`      VARCHAR(20) NOT NULL DEFAULT 'PENDING_CONFIRM' COMMENT '状态 PENDING_CONFIRM/CONFIRMED/COMPLETED/CANCELLED/FOLLOW_UP',
  `deal_result` VARCHAR(20) NOT NULL DEFAULT 'UNDECIDED' COMMENT '带看结果 DEAL/NO_DEAL/UNDECIDED',
  `feedback`    VARCHAR(1000)        DEFAULT NULL COMMENT '带看反馈(1-1000字符)',
  `created_at`  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_viewing_listing` (`listing_id`),
  KEY `idx_viewing_agent` (`agent_id`),
  KEY `idx_viewing_tenant` (`tenant_id`),
  KEY `idx_viewing_status` (`status`),
  KEY `idx_viewing_expect_time` (`expect_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='带看记录';

-- =====================================================================
-- 三、订单与合同 (Order & Contract)
-- =====================================================================

-- 租赁订单
CREATE TABLE IF NOT EXISTS `rental_order` (
  `id`                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `viewing_id`          BIGINT                 DEFAULT NULL COMMENT '来源带看ID',
  `agent_id`            BIGINT        NOT NULL COMMENT '归属经纪人ID',
  `tenant_id`           BIGINT        NOT NULL COMMENT '承租人ID',
  `listing_id`          BIGINT        NOT NULL COMMENT '房源ID',
  `amount`              DECIMAL(12,2) NOT NULL COMMENT '成交金额(0.01-99,999,999.99)',
  `status`              VARCHAR(24)   NOT NULL DEFAULT 'PENDING_VIEWING' COMMENT '状态(订单状态机)',
  `deal_time`           DATETIME               DEFAULT NULL COMMENT '成交时间(精确到秒)',
  `contract_enter_time` DATETIME               DEFAULT NULL COMMENT '进入签约阶段时刻(用于72h超时)',
  `created_at`          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_rental_agent` (`agent_id`),
  KEY `idx_rental_tenant` (`tenant_id`),
  KEY `idx_rental_listing` (`listing_id`),
  KEY `idx_rental_status` (`status`),
  KEY `idx_rental_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='租赁订单';

-- 二手交易订单
CREATE TABLE IF NOT EXISTS `resale_order` (
  `id`         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `buyer_id`   BIGINT        NOT NULL COMMENT '买方标识',
  `seller_id`  BIGINT        NOT NULL COMMENT '卖方标识',
  `listing_id` BIGINT        NOT NULL COMMENT '标的房源ID',
  `agent_id`   BIGINT                 DEFAULT NULL COMMENT '撮合经纪人ID',
  `amount`     DECIMAL(14,2) NOT NULL COMMENT '成交金额(0.01-999,999,999.99)',
  `status`     VARCHAR(24)   NOT NULL DEFAULT 'PENDING_VIEWING' COMMENT '状态(复用订单状态机)',
  `created_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_resale_buyer` (`buyer_id`),
  KEY `idx_resale_seller` (`seller_id`),
  KEY `idx_resale_listing` (`listing_id`),
  KEY `idx_resale_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='二手交易订单';

-- 订单状态流转日志(append-only)
CREATE TABLE IF NOT EXISTS `order_transition_log` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_id`    BIGINT      NOT NULL COMMENT '订单ID',
  `order_type`  VARCHAR(20) NOT NULL DEFAULT 'RENTAL' COMMENT '订单类型 RENTAL/RESALE',
  `operator_id` BIGINT               DEFAULT NULL COMMENT '操作人标识',
  `from_state`  VARCHAR(24)          DEFAULT NULL COMMENT '流转前状态',
  `to_state`    VARCHAR(24) NOT NULL COMMENT '流转后状态',
  `ts`          DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '流转时间戳(精确到秒)',
  PRIMARY KEY (`id`),
  KEY `idx_otl_order` (`order_type`, `order_id`),
  KEY `idx_otl_ts` (`ts`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单状态流转日志(只追加)';

-- 合同
CREATE TABLE IF NOT EXISTS `contract` (
  `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_id`      BIGINT       NOT NULL COMMENT '关联订单ID',
  `template_id`   VARCHAR(64)           DEFAULT NULL COMMENT '合同模板ID',
  `status`        VARCHAR(20)  NOT NULL DEFAULT 'PENDING_SIGN' COMMENT '状态 PENDING_SIGN/SIGNED/EFFECTIVE/ARCHIVED/EXPIRED',
  `file_url`      VARCHAR(512)          DEFAULT NULL COMMENT '合同文件URL',
  `gen_time`      DATETIME              DEFAULT NULL COMMENT '生成时间',
  `sign_deadline` DATETIME              DEFAULT NULL COMMENT '签署有效期(gen+7自然日)',
  `archived_at`   DATETIME              DEFAULT NULL COMMENT '归档时间',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_contract_order` (`order_id`),
  KEY `idx_contract_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='合同';

-- 合同签署记录
CREATE TABLE IF NOT EXISTS `contract_sign` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `contract_id` BIGINT       NOT NULL COMMENT '合同ID',
  `signer_id`   BIGINT       NOT NULL COMMENT '签署人标识',
  `sign_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签署时间',
  `seal_info`   VARCHAR(512)          DEFAULT NULL COMMENT '签章信息',
  PRIMARY KEY (`id`),
  KEY `idx_contract_sign_contract` (`contract_id`),
  KEY `idx_contract_sign_signer` (`signer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='合同签署记录';

-- =====================================================================
-- 四、支付、佣金、结算 (Payment / Commission / Settlement)
-- =====================================================================

-- 支付流水(platform_no 与 channel_no 各自唯一, 一对一映射)
CREATE TABLE IF NOT EXISTS `payment_txn` (
  `id`                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `platform_no`        VARCHAR(64)   NOT NULL COMMENT '平台支付流水号(唯一)',
  `channel_no`         VARCHAR(64)            DEFAULT NULL COMMENT '外部渠道交易号(唯一,与platform_no一对一)',
  `order_id`           BIGINT        NOT NULL COMMENT '订单ID',
  `amount`             DECIMAL(14,2) NOT NULL COMMENT '支付金额',
  `status`             VARCHAR(20)   NOT NULL DEFAULT 'PENDING_PAY' COMMENT '状态 PENDING_PAY/PAID',
  `callback_processed` TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '回调是否已处理(幂等标记) 0/1',
  `created_at`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_platform_no` (`platform_no`),
  UNIQUE KEY `uk_payment_channel_no` (`channel_no`),
  KEY `idx_payment_order` (`order_id`),
  KEY `idx_payment_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='支付流水';

-- 退款单(order_id 唯一, 防止同一订单重复退款)
CREATE TABLE IF NOT EXISTS `refund_order` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `payment_txn_id` BIGINT        NOT NULL COMMENT '关联支付流水ID',
  `order_id`       BIGINT        NOT NULL COMMENT '订单ID(唯一,防重复退款)',
  `amount`         DECIMAL(14,2) NOT NULL COMMENT '退款金额',
  `status`         VARCHAR(20)   NOT NULL DEFAULT 'REFUNDING' COMMENT '状态 REFUNDING/REFUNDED/REFUND_FAILED',
  `created_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_order_id` (`order_id`),
  KEY `idx_refund_payment_txn` (`payment_txn_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='退款单';

-- 佣金(order_id 唯一; 一笔订单至多一条佣金)
CREATE TABLE IF NOT EXISTS `commission` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_id`      BIGINT        NOT NULL COMMENT '来源订单ID(唯一)',
  `agent_id`      BIGINT        NOT NULL COMMENT '归属经纪人ID',
  `base_amount`   DECIMAL(14,2) NOT NULL COMMENT '成交金额(计算基数)',
  `rate`          DECIMAL(5,4)  NOT NULL COMMENT '佣金比例(0-1)',
  `amount`        DECIMAL(14,2) NOT NULL COMMENT '佣金金额(HALF_UP,2位)',
  `status`        VARCHAR(20)   NOT NULL DEFAULT 'PENDING_SETTLE' COMMENT '状态 PENDING_SETTLE/SETTLED/REVERSED',
  `settlement_id` BIGINT                 DEFAULT NULL COMMENT '所属结算单ID(NULL或唯一归属)',
  `created_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_commission_order_id` (`order_id`),
  KEY `idx_commission_agent` (`agent_id`),
  KEY `idx_commission_status` (`status`),
  KEY `idx_commission_settlement` (`settlement_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='佣金';

-- 结算单(一单对应唯一一名经纪人)
CREATE TABLE IF NOT EXISTS `settlement_sheet` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `agent_id`     BIGINT        NOT NULL COMMENT '经纪人ID',
  `period`       VARCHAR(20)   NOT NULL COMMENT '结算周期(如 2024-01)',
  `total_amount` DECIMAL(14,2) NOT NULL DEFAULT 0.00 COMMENT '应结金额(=明细金额之和)',
  `status`       VARCHAR(20)   NOT NULL DEFAULT 'PENDING_PAYOUT' COMMENT '状态 PENDING_PAYOUT/PAID_OUT',
  `created_at`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `paid_at`      DATETIME               DEFAULT NULL COMMENT '发放时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_agent_period` (`agent_id`, `period`),
  KEY `idx_settlement_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='结算单';

-- =====================================================================
-- 五、财务总账与收益 (Ledger & Revenue)
-- =====================================================================

-- 总账分录(唯一索引 source_type+source_id+entry_kind 保证幂等记账)
CREATE TABLE IF NOT EXISTS `ledger_entry` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `source_type` VARCHAR(32)   NOT NULL COMMENT '来源单据类型(PAYMENT/REFUND/COMMISSION/REVENUE...)',
  `source_id`   BIGINT        NOT NULL COMMENT '来源单据标识',
  `entry_kind`  VARCHAR(32)   NOT NULL DEFAULT 'NORMAL' COMMENT '分录类型(NORMAL/REVERSAL)',
  `amount`      DECIMAL(14,2) NOT NULL COMMENT '金额(0.01-999,999,999.99)',
  `direction`   VARCHAR(10)   NOT NULL COMMENT '方向 INCOME(收入)/EXPENSE(支出)',
  `occurred_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间(精确到秒)',
  `reversed`    TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否已被冲正 0/1',
  `reversal_of` BIGINT                 DEFAULT NULL COMMENT '冲正源分录ID(NULL表示正常分录)',
  `created_at`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ledger_source` (`source_type`, `source_id`, `entry_kind`),
  KEY `idx_ledger_occurred` (`occurred_at`),
  KEY `idx_ledger_direction` (`direction`),
  KEY `idx_ledger_reversal_of` (`reversal_of`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='总账分录';

-- 盈利项类别(支持新增类别, 历史不变)
CREATE TABLE IF NOT EXISTS `revenue_category` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`       VARCHAR(64) NOT NULL COMMENT '盈利项类别名称(唯一)',
  `enabled`    TINYINT(1)  NOT NULL DEFAULT 1 COMMENT '是否启用 0/1',
  `created_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_revenue_category_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='盈利项类别';

-- 收入记录
CREATE TABLE IF NOT EXISTS `revenue_item` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `category`    VARCHAR(64)   NOT NULL COMMENT '盈利项类别(房租收入/店面收入/二手交易佣金/自定义)',
  `source_id`   BIGINT                 DEFAULT NULL COMMENT '来源单据标识',
  `amount`      DECIMAL(14,2) NOT NULL COMMENT '金额(0.01-999,999,999.99)',
  `occurred_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  `store_id`    BIGINT                 DEFAULT NULL COMMENT '来源门店标识(店面收入用)',
  `created_at`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_revenue_category` (`category`),
  KEY `idx_revenue_occurred` (`occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='收入记录';

-- =====================================================================
-- 六、运营与消息 (Operation & Notification)
-- =====================================================================

-- Banner
CREATE TABLE IF NOT EXISTS `banner` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `image_url`  VARCHAR(512) NOT NULL COMMENT '图片URL',
  `link`       VARCHAR(512) NOT NULL COMMENT '跳转链接',
  `start_time` DATETIME     NOT NULL COMMENT '生效开始时间',
  `end_time`   DATETIME     NOT NULL COMMENT '生效结束时间',
  `status`     VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态 PENDING(待生效)/ACTIVE(生效中)/OFFLINE(已下线)',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_banner_status` (`status`),
  KEY `idx_banner_window` (`start_time`, `end_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Banner';

-- 消息
CREATE TABLE IF NOT EXISTS `notification` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `receiver_id` BIGINT       NOT NULL COMMENT '接收人标识',
  `channel`     VARCHAR(20)  NOT NULL COMMENT '渠道 IN_APP(站内信)/SMS(短信)/SUBSCRIBE(订阅消息)',
  `content`     VARCHAR(500)          DEFAULT NULL COMMENT '内容(短信<=500)',
  `event_type`  VARCHAR(64)           DEFAULT NULL COMMENT '事件类型',
  `status`      VARCHAR(20)  NOT NULL DEFAULT 'RETRYING' COMMENT '状态 SUCCESS/FAILED/RETRYING',
  `retry_count` INT          NOT NULL DEFAULT 0 COMMENT '已重试次数',
  `fail_reason` VARCHAR(512)          DEFAULT NULL COMMENT '失败原因',
  `send_time`   DATETIME              DEFAULT NULL COMMENT '发送时间',
  `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_notification_receiver` (`receiver_id`),
  KEY `idx_notification_status` (`status`),
  KEY `idx_notification_channel` (`channel`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='消息';

-- 消息订阅偏好
CREATE TABLE IF NOT EXISTS `subscription_pref` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`    BIGINT      NOT NULL COMMENT '用户标识',
  `msg_type`   VARCHAR(64) NOT NULL COMMENT '消息类型',
  `subscribed` TINYINT(1)  NOT NULL DEFAULT 1 COMMENT '是否订阅 0/1',
  `updated_at` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subscription_user_type` (`user_id`, `msg_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='消息订阅偏好';

-- 工单
CREATE TABLE IF NOT EXISTS `ticket` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `tenant_id`  BIGINT       NOT NULL COMMENT '承租人ID',
  `ticket_no`  VARCHAR(32)  NOT NULL COMMENT '工单编号(唯一)',
  `content`    VARCHAR(500) NOT NULL COMMENT '工单内容(1-500字符)',
  `status`     VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态 PENDING(待处理)/PROCESSING(处理中)/DONE(已处理)',
  `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_no` (`ticket_no`),
  KEY `idx_ticket_tenant` (`tenant_id`),
  KEY `idx_ticket_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工单';

-- =====================================================================
-- 七、初始数据 (Seed Data) - 全部使用 INSERT IGNORE 保证幂等
-- =====================================================================

-- ---------- 7.1 角色 (Role) ----------
-- 使用固定 ID 以便 role_permission 稳定引用
INSERT IGNORE INTO `role` (`id`, `code`, `name`) VALUES
  (1, 'SUPER_ADMIN',   '超级管理员'),
  (2, 'OPERATOR',      '运营管理员'),
  (3, 'FINANCE_ADMIN', '财务管理员'),
  (4, 'AGENT',         '经纪人'),
  (5, 'TENANT',        '承租人');

-- ---------- 7.2 权限 (Permission) ----------
-- 使用固定 ID 以便 role_permission 稳定引用
INSERT IGNORE INTO `permission` (`id`, `code`, `name`) VALUES
  -- 用户与账户管理
  (1,  'user:list',            '查看用户列表'),
  (2,  'user:disable',         '禁用账户'),
  (3,  'user:enable',          '启用账户'),
  (4,  'agent:audit',          '经纪人资质审核'),
  -- 房源管理
  (10, 'listing:create',       '发布房源'),
  (11, 'listing:edit',         '编辑房源'),
  (12, 'listing:offline',      '下架房源'),
  (13, 'listing:audit',        '审核房源'),
  (14, 'listing:force_offline','强制下架房源'),
  (15, 'listing:search',       '检索房源'),
  -- 带看与订单
  (20, 'viewing:manage',       '管理带看'),
  (21, 'order:list',           '查看订单列表'),
  (22, 'order:detail',         '查看订单详情'),
  (23, 'order:transition',     '订单状态流转'),
  -- 合同
  (30, 'contract:list',        '查看合同列表'),
  (31, 'contract:manage',      '管理合同'),
  -- 支付与退款
  (40, 'payment:refund',       '发起退款'),
  (41, 'payment:records',      '查看支付记录'),
  -- 佣金与结算
  (50, 'commission:list',      '查看佣金明细'),
  (51, 'settlement:create',    '发起结算'),
  (52, 'settlement:payout',    '确认结算发放'),
  (53, 'settlement:list',      '查看结算单'),
  -- 财务总账与统计
  (60, 'ledger:query',         '查询总账'),
  (61, 'ledger:reverse',       '总账冲正'),
  (62, 'analytics:query',      '数据统计查询'),
  (63, 'analytics:export',     '统计结果导出'),
  (64, 'revenue:query',        '收益核算查询'),
  (65, 'dashboard:view',       '查看经营看板'),
  -- 运营
  (70, 'banner:manage',        '管理Banner'),
  (71, 'featured:manage',      '管理推荐位'),
  (72, 'campaign:manage',      '管理营销活动'),
  -- 权限管理
  (80, 'role:assign_perm',     '分配角色权限'),
  (81, 'user:assign_role',     '分配用户角色'),
  -- 客服
  (90, 'ticket:manage',        '管理工单');

-- ---------- 7.3 角色-权限关联 (Role-Permission) ----------
-- 超级管理员: 拥有全部权限
INSERT IGNORE INTO `role_permission` (`role_id`, `permission_id`)
  SELECT 1, `id` FROM `permission`;

-- 运营管理员: 用户/房源/订单/合同/运营/客服
INSERT IGNORE INTO `role_permission` (`role_id`, `permission_id`) VALUES
  (2, 1), (2, 2), (2, 3), (2, 4),
  (2, 13), (2, 14),
  (2, 21), (2, 22),
  (2, 30),
  (2, 70), (2, 71), (2, 72),
  (2, 90);

-- 财务管理员: 支付记录/佣金/结算/总账/统计/收益/看板
INSERT IGNORE INTO `role_permission` (`role_id`, `permission_id`) VALUES
  (3, 41),
  (3, 50), (3, 51), (3, 52), (3, 53),
  (3, 60), (3, 61), (3, 62), (3, 63), (3, 64), (3, 65);

-- 经纪人: 房源发布/编辑/下架/检索, 带看管理, 订单查看, 佣金明细
INSERT IGNORE INTO `role_permission` (`role_id`, `permission_id`) VALUES
  (4, 10), (4, 11), (4, 12), (4, 15),
  (4, 20),
  (4, 21), (4, 22),
  (4, 50);

-- 承租人: 房源检索, 支付记录
INSERT IGNORE INTO `role_permission` (`role_id`, `permission_id`) VALUES
  (5, 15),
  (5, 41);

-- ---------- 7.4 盈利项类别字典 (Revenue Category) ----------
INSERT IGNORE INTO `revenue_category` (`id`, `name`, `enabled`) VALUES
  (1, '房租收入',     1),
  (2, '店面收入',     1),
  (3, '二手交易佣金', 1);

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
-- 脚本结束。重复执行本脚本不会报错, 也不会产生重复的表、索引或初始数据。
-- =====================================================================
