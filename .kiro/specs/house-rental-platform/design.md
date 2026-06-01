# 设计文档（Design Document）

## Overview

本设计文档基于已批准的《房屋租赁业务平台需求文档》（27 项需求，覆盖前端小程序、管理后台与后端接口三大交付物），给出可落地、可部署、可测试的完整技术设计。

设计目标：

- **三端交付**：微信小程序端（承租人 / 经纪人 / 轻量业务管理）、管理后台（运营 / 财务 / 超管）、后端接口服务，三者共享同一套 ApiService 与 AuthService。
- **领域驱动的服务划分**：以需求术语表中的服务（UserCenter、ListingService、ViewingService、OrderService、ContractService、PaymentService、CommissionService、AuthService、LedgerService、AnalyticsService、RevenueService、NotificationService 等）为边界，模块化、可独立测试。
- **财务级正确性**：订单状态机、佣金状态机、总账幂等与冲正、结算一致性、收入核算一致性等核心不变量必须可被自动化（属性测试）验证。
- **安全合规**：RBAC 鉴权、敏感字段加密与脱敏、防注入、账户锁定、访问审计留存 ≥ 90 天。

### 技术选型与决策（含信心评级）

需求文档未指定具体技术栈，但需求 27 要求交付"可编译/可运行的完整源代码 + 数据库初始化脚本 + 配置示例 + 部署文档"。因此必须确定一套主流、可部署、生态成熟的技术栈。本设计选择：

| 层 | 选型 | 理由 | 信心 |
|---|---|---|---|
| 后端 ApiService | Java 17 + Spring Boot 3.x + Spring Security + MyBatis-Plus | 金额计算用 `BigDecimal` 保证两位小数精度（需求大量出现 0.01 元精度约束）；生态成熟、事务与并发控制完善；RBAC/JWT 易实现 | 高 |
| 数据库 | MySQL 8.x（InnoDB，事务 + 行锁）+ Redis 7.x | 财务一致性需要 ACID 事务；Redis 用于会话、幂等键、限流、验证码、锁定计数 | 高 |
| 管理后台 AdminPortal | Vue 3 + TypeScript + Vite + Element Plus + ECharts | 中后台主流组合；ECharts 满足数据可视化（需求 17） | 高 |
| 小程序端 MiniProgram | uni-app（Vue3 语法）编译为微信小程序 | 承租人 / 经纪人 / 业务管理三套界面可共用工程，降低交付成本 | 中 |
| 对象存储 | S3 兼容（MinIO / 阿里云 OSS），凭证占位符化 | 房源图片、头像、合同文件存储 | 中 |
| 属性测试库 | jqwik（JUnit5 集成） | Java 生态标准 PBT 库，支持 `@Property`、自定义生成器、可配置迭代次数 | 高 |

> 说明：技术栈为可替换的工程决策；本设计的领域模型、状态机、接口契约与正确性属性与具体语言无关，可在 Node.js/NestJS 等等价栈上落地。下文实现示例以 Java/Spring 表述。

### 关键设计决策与需求一致性校正

设计阶段发现需求文档中两处**术语不一致**，本设计予以显式统一（而非掩盖）：

1. **订单状态词表不一致**：需求 21.1 定义租赁订单生命周期为 `待带看 → 已带看 → 待签约 → 已签约 → 待支付 → 已支付 → 已完成`；而需求 11.1 的后台筛选状态集为 `待支付/已支付/签约中/已完成/已取消/签约超时`。后者出现了前者没有的 `签约中`、`已取消`、`签约超时`。
   - **统一方案**：以需求 21.1 的有序序列为**内部规范状态机**；额外定义两个**异常/分支状态** `已取消(CANCELLED)` 与 `签约超时(CONTRACT_TIMEOUT)`；并提供"内部状态 → 后台筛选标签"的映射表（见"订单状态机"小节），其中后台 `签约中` 标签映射到内部 `待签约 + 已签约` 两个阶段。
2. **带看与订单的衔接不一致**：需求 8.1 以带看状态变为 `"成交"` 触发建单，但需求 7.1 的带看状态集为 `待确认/已确认/已完成/待跟进`，无 `成交`。
   - **统一方案**：在已完成带看（`已完成`）上引入布尔结果标记 `dealResult=成交/未成交`；当经纪人将一条 `已确认` 带看以"成交"方式录入反馈时，带看转 `已完成` 且 `dealResult=成交`，由此触发 OrderService 建单（需求 8.1）。"成交"是带看的**结果属性**而非独立状态。

以上校正不削减任何需求验收标准，仅消除歧义以保证可测试性。

---

## Architecture

### 总体分层架构

平台采用"客户端 — 接口网关 — 应用服务 — 领域服务 — 数据/集成"的分层架构。后端为单体可拆分式（modular monolith）：各服务以独立 Java 模块/包组织，通过应用层接口交互，便于后续按需拆分为微服务，同时降低初期交付与部署复杂度（满足需求 27 的 5 分钟内启动）。

```mermaid
graph TB
    subgraph Clients[客户端]
        MP[MiniProgram 小程序端<br/>承租人/经纪人/业务管理]
        AP[AdminPortal 管理后台<br/>运营/财务/超管]
    end

    subgraph Gateway[接口网关层 ApiService]
        GW[API Gateway / Controller<br/>限流·幂等·参数校验·访问日志]
        AUTH[AuthService<br/>JWT校验·RBAC·账户锁定]
    end

    subgraph App[应用服务层 Application Services]
        UC[UserCenter]
        LS[ListingService]
        VS[ViewingService]
        OS[OrderService]
        CTS[ContractService]
        PS[PaymentService]
        CS[CommissionService]
        AGS[AgentService]
        UAS[UserAdminService]
        OPS[OperationService]
        CUS[CustomerService]
    end

    subgraph Fin[财务域服务]
        LG[LedgerService 总账]
        AN[AnalyticsService 统计]
        RV[RevenueService 收益核算]
        VZ[VisualizationService 可视化]
        FS[FinanceService 财务汇总]
    end

    subgraph Common[公共/集成]
        NS[NotificationService<br/>站内信/短信/订阅消息]
        EC[EContractService<br/>第三方电子签章]
        PAY[支付渠道适配器]
    end

    subgraph Data[数据与存储]
        DB[(MySQL 8.x)]
        RD[(Redis)]
        OSS[(对象存储 S3)]
    end

    MP --> GW
    AP --> GW
    GW --> AUTH
    GW --> App
    GW --> Fin
    App --> Common
    Fin --> Common
    OS --> CS
    OS --> RV
    OS --> CTS
    CS --> LG
    RV --> LG
    PS --> PAY
    CTS --> EC
    App --> DB
    Fin --> DB
    AUTH --> RD
    GW --> RD
    App --> OSS
```

### 请求处理横切关注点（贯穿所有接口）

每个进入 ApiService 的写请求按固定管线处理，集中实现需求 25、26：

```mermaid
sequenceDiagram
    participant C as 客户端
    participant GW as Gateway
    participant AUTH as AuthService
    participant IDEM as 幂等组件(Redis)
    participant SVC as 应用服务
    participant DB as MySQL
    participant LOG as 访问日志

    C->>GW: 请求(令牌, 幂等键, 参数)
    GW->>GW: 参数格式/长度校验(需求26.7/26.8)
    GW->>AUTH: 校验令牌签名与有效期(需求26.1/26.2)
    AUTH-->>GW: 通过/401
    GW->>AUTH: RBAC 权限校验(需求13.3/13.7)
    AUTH-->>GW: 放行/403
    GW->>IDEM: 检查幂等键(需求25.3)
    alt 命中已处理
        IDEM-->>GW: 返回首次结果
        GW-->>C: 一致结果(不重复执行)
    else 未命中
        GW->>SVC: 执行业务
        SVC->>DB: 事务写入
        SVC-->>GW: 结果
        GW->>IDEM: 写入幂等键(TTL 24h)
    end
    GW->>LOG: 记录访问日志(请求方/接口/时间/结果, 保留≥90天)
    GW-->>C: 响应
```

### 部署拓扑（需求 27）

```mermaid
graph LR
    subgraph Repo[工作区目录内交付物]
        SRC1[miniprogram/ 小程序源码]
        SRC2[admin-portal/ 后台源码]
        SRC3[api-service/ 后端源码]
        SQL[db/init.sql 幂等初始化脚本]
        CFG[config/application-example.yml 占位符配置]
        DOC[docs/DEPLOYMENT.md 部署文档+核验清单]
    end
    SRC3 --> RUN[运行: java -jar / docker compose]
    SQL --> RUN
    CFG --> RUN
```

- **可重复初始化脚本**：`db/init.sql` 使用 `CREATE TABLE IF NOT EXISTS` 与 `INSERT ... ON DUPLICATE KEY UPDATE`/`INSERT IGNORE` 保证重复执行不报错、不产生重复字典/角色/权限数据（需求 27.2）。
- **配置占位符**：数据库连接、支付凭证、对象存储凭证、短信网关、电子签章等以 `${PLACEHOLDER}` 形式列出并附用途与格式说明（需求 27.3）。
- **启动自检**：应用启动时校验必填配置项，缺失则终止并打印缺失项名称（需求 27.7）。

---

## Components and Interfaces

下文按服务给出职责、关键接口（REST 风格签名）与协作关系。所有接口默认经过网关横切处理（鉴权、幂等、校验、日志），返回统一响应包络：

```json
{ "code": 0, "message": "ok", "data": {}, "traceId": "..." }
```

错误响应 `code != 0`，并在 `message` 中给出可读原因；鉴权失败返回 HTTP 401，权限不足返回 HTTP 403。

### 通用约定

- **分页**：`GET ...?page=1&size=20`，`size` 默认 20，按各需求限定上下界（如列表 1–100、待审核房源 ≤ 50、坐标点 ≤ 500、Banner ≤ 10、推荐位 ≤ 20）。响应含 `total`、`totalPages`。
- **金额**：统一 `BigDecimal`，标度 2（`scale=2`），半数进位 `RoundingMode.HALF_UP`（需求 22.1"四舍五入保留到 0.01 元"）。
- **时间**：ISO-8601，精确到秒；服务端使用统一时区。
- **幂等键**：写接口接受 `Idempotency-Key` 头（需求 25.3）。

### 1. AuthService（权限服务 / 鉴权）

职责：JWT 会话校验、RBAC（角色-权限-用户角色关联）、账户锁定、权限变更审计。

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/auth/login` | 登录签发令牌；连续失败计数与锁定 | 26.5 |
| GET | `/auth/verify` | 校验令牌签名与有效期（≤1s） | 26.1/26.2 |
| POST | `/auth/roles/{roleId}/permissions` | 分配权限集合（1–500 项），校验有效性 | 13.2/13.6 |
| DELETE | `/auth/users/{userId}/roles/{roleId}` | 撤销用户角色（≤5s 生效） | 13.4 |
| GET | `/auth/check` | 校验当前用户对某权限码是否具备（≤1s） | 13.3/13.7 |

要点：
- 角色权限变更后写入版本号 + 失效缓存，保证 5 秒内对该角色全部用户生效（需求 13.2/13.4）。
- 权限变更审计写入**只追加（append-only）**审计表，禁止 UPDATE/DELETE（需求 13.5）。
- 无效权限项导致整批拒绝，原集合不变（需求 13.6，原子性）。
- 账户锁定：15 分钟滚动窗口 5 次失败锁定 15 分钟（需求 26.5）；手机号验证码 10 分钟 5 次错误锁定 10 分钟（需求 1.5）。计数器存于 Redis。

### 2. UserCenter（用户中心 - 承租人）

职责：微信登录、手机号绑定、资料、实名、收藏、浏览历史、租约。

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/user/wx-login` | 微信授权登录，签发 7 天令牌（≤2s） | 1.1/1.2 |
| POST | `/user/bind-phone` | 手机号+短信码绑定（11 位/6 位/300s 有效） | 1.3/1.4/1.5 |
| PUT | `/user/profile` | 更新昵称(1–20)/头像(≤5MB)/联系方式/实名 | 1.6 |
| POST | `/user/realname` | 实名认证（18 位身份证+姓名一致校验） | 1.10/1.11 |
| GET | `/user/favorites` `/user/history` `/user/leases` | 分页列表（每页 ≤ 20） | 1.7 |
| POST | `/user/favorites/{listingId}` | 收藏（幂等，上限 1000） | 1.8 |
| DELETE | `/user/favorites/{listingId}` | 取消收藏（幂等） | 1.9 |

要点：收藏 add/remove 幂等；收藏总数 ≤ 1000；实名要求 18 位合法格式且与姓名一致。

### 3. ListingService（房源服务）

职责：房源录入、审核、检索、状态管理、地图找房、关键字搜索、推荐展示过滤。

承租人视角：

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/listings/search` | 多条件检索（仅返回"在租"，未填条件视为不限），分页、排序、价格区间校验 | 2.1/2.2/2.3/2.9 |
| GET | `/listings/{id}` | 详情（下架/不存在返回不可用，且不返回字段） | 2.4/2.5 |
| GET | `/listings/map` | 地图视野"在租"坐标点（≤500） | 2.6 |
| GET | `/listings/keyword` | 关键字模糊搜索（1–50 字符，小区/地址/标题） | 2.7/2.8/2.10 |

经纪人视角：

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/agent/listings` | 创建房源（图片 1–20 张、价格 0.01–9,999,999.99、描述 ≤2000）→ "待审核"，归属本人 | 6.1/6.2 |
| PUT | `/agent/listings/{id}` | 编辑→重置"待审核"；越权拒绝 | 6.3/6.6 |
| POST | `/agent/listings/{id}/offline` | 下架→"已下架"，从检索移除 | 6.4 |
| GET | `/agent/listings` | 本人房源列表+状态 | 6.5 |

运营视角：

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| GET | `/admin/listings/pending` | 待审核列表（提交时间升序，每页 ≤50） | 10.1 |
| POST | `/admin/listings/{id}/approve` | 审核通过→"在租"，检索可见（≤3s） | 10.2 |
| POST | `/admin/listings/{id}/reject` | 驳回→"已驳回"，原因 1–500，通知经纪人 | 10.3/10.4 |
| POST | `/admin/listings/{id}/force-offline` | 强制下架→"已下架"，原因 1–500，通知 | 10.5 |

状态约束：非"在租"房源执行审核通过/强制下架被拒（需求 10.6）。

### 4. ViewingService（预约带看服务）

承租人视角：预约（时间须 > now 且 ≤ now+30 自然日）、取消、查询；经纪人视角：确认、改约、录反馈完成、待跟进标记。

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/viewings` | 创建带看→"待确认"，5s 内通知经纪人 | 3.1/3.2/3.6/3.7 |
| POST | `/viewings/{id}/cancel` | 取消（仅待确认/已确认），5s 通知经纪人 | 3.3/3.8 |
| GET | `/viewings/mine` | 承租人带看列表（含状态） | 3.4 |
| GET | `/agent/viewings` | 经纪人名下带看（按时间近→远） | 7.1 |
| POST | `/agent/viewings/{id}/confirm` | 确认（仅待确认→已确认），5s 通知承租人 | 7.2/7.5 |
| POST | `/agent/viewings/{id}/reschedule` | 改约（新时间 > now）→待确认，5s 通知 | 7.3/7.6 |
| POST | `/agent/viewings/{id}/feedback` | 录反馈(1–1000)→已完成，可标记成交 | 7.4/7.7 |

定时任务：已确认带看前 60min（±5min）提醒承租人（需求 3.5）；带看时间过去 >24h 且未录结果→"待跟进"（需求 7.8）。

### 5. OrderService（订单服务）

职责：租赁订单与二手交易订单的创建、状态机推进、签约超时、完成时触发下游。

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/orders/from-viewing/{viewingId}` | 带看成交→建单（金额 0.01–99,999,999.99），5s 内 | 8.1/8.2 |
| POST | `/orders/{id}/transition` | 状态流转（仅允许直接后继） | 21.2/21.3/21.4 |
| GET | `/agent/orders` | 经纪人订单列表（状态/金额/房源） | 8.3 |
| GET | `/admin/orders` | 后台订单分页（状态/时间区间≤365天/经纪人筛选） | 11.1 |
| GET | `/admin/orders/{id}` | 订单详情（≤2s），不存在/无权返回错误 | 11.2/11.3 |
| POST | `/orders/resale` | 创建二手交易订单（开关开启时） | 24.1/24.3 |

完成时（→已完成）触发 CommissionService 计佣 + RevenueService 记房租收入；下游失败不回退订单状态，保留触发记录供重试（需求 21.5/21.6）。

### 6. ContractService / EContractService（合同服务）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/contracts/draft` | 订单进入签约阶段→5s 生成草稿并关联订单 | 11.4 |
| GET | `/admin/contracts` | 合同分页（签署状态：待签署/已签署/已归档） | 11.5 |
| POST | `/contracts/{id}/sign` | 在线签署→记录签署人/时间/签章 | 20.3 |
| GET | `/contracts/{id}/download` | 已归档合同查看/下载（5s，权限校验） | 20.6/20.7 |

EContractService 对接第三方签章：生成（≤10s，模板+订单数据，失败不建记录）、各方签署完成→已生效并归档、7 自然日未签署→已失效（需求 20.1–20.5）。

### 7. PaymentService（支付服务 / 集成）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/pay/prepay` | 对"待支付"订单生成预支付参数（≤5s，超时不改状态） | 4.1/4.8 |
| POST | `/pay/callback` | 渠道回调：5s 内验签→更新"已支付"并通知；重复回调幂等 | 4.2/4.3/4.9/19.2/19.3/19.5 |
| POST | `/pay/refund` | 退款（仅"已支付"且无关联退款单）→退款单"退款处理中"；超额拒绝 | 4.4/4.10/19.6 |
| GET | `/pay/records` | 支付记录分页（≤20/页） | 4.5 |

要点：平台支付流水号与外部渠道交易号一对一（需求 19.4）；流水/订单不存在拒绝（需求 19.7）；统一下单/查询/退款/回调接口供 OrderService 与 CommissionService 复用（需求 19.1）。

### 8. CommissionService（佣金服务）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| （内部）| `calculateOnOrderCompleted(order)` | 成交金额×佣金比例(0–100%)，HALF_UP 到 0.01，→"待结算" | 8.4/8.5/22.1 |
| GET | `/agent/commissions` | 经纪人佣金明细（金额/来源订单/结算状态） | 8.6 |
| GET | `/agent/commissions/summary` | 周期内待结算总额+累计已结算总额 | 8.7 |
| POST | `/admin/settlements` | 按周期结算：汇总"待结算"按经纪人生成结算单（每单唯一经纪人，≤5s） | 16.1/16.6/22.2 |
| POST | `/admin/settlements/{id}/payout` | 确认发放→佣金"已结算"、结算单"已发放"，触发记账；失败回滚 | 16.3/16.4/22.3/22.4 |
| GET | `/admin/settlements` | 结算单列表+状态（待发放/已发放，≤3s） | 16.7 |

要点：佣金状态单向流转 待结算→已结算 / 待结算→已冲销 / 已结算→已冲销（需求 22.7）；订单退款/取消→佣金"已冲销"（需求 22.6）；一笔佣金不可被纳入多张结算单（需求 16.5）。

### 9. LedgerService（总账服务）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| （内部）| `record(sourceDoc, amount, direction)` | 交易完成自动生成分录（5s），与来源单据一对一，幂等记账 | 14.1/14.2/14.4 |
| GET | `/admin/ledger` | 时间区间查询（每页≤100，时间升序）+收入合计/支出合计/净额 | 14.3/14.6/14.7 |
| POST | `/admin/ledger/{id}/reverse` | 冲正：生成金额相反并关联原分录的冲正分录（不删不改） | 14.5/14.8 |

要点：分录金额/方向/来源写入后不可改，无物理删除（需求 14.2）；已冲正分录或冲正分录本身不可再冲正（需求 14.8）。

### 10. RevenueService（收益核算服务）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| （内部）| `recordRentalIncome(order)` | 成交金额×平台分成比例(0–100%)，5s 内记房租收入 | 23.2/23.3 |
| （内部）| `recordResaleCommission(order)` | 二手交易佣金记账（5s） | 23.4 |
| （内部）| `recordStorefrontIncome(fee)` | 店面收入+来源门店标识 | 23.5 |
| GET | `/admin/revenue/summary` | 按盈利项分类汇总；各项之和=周期总收入（误差 0） | 23.6 |
| POST | `/admin/revenue/categories` | 新增盈利项类别，历史数据与汇总不变 | 23.7 |

### 11. AnalyticsService / VisualizationService（统计与可视化）

| 方法 | 接口 | 说明 | 需求 |
|---|---|---|---|
| POST | `/admin/analytics/time` | 日/周/月统计（成交量/金额/佣金，金额 2 位小数，≤5s）；区间校验≤366天 | 15.1/15.2 |
| POST | `/admin/analytics/region` | 区域维度（按成交金额降序） | 15.3 |
| POST | `/admin/analytics/agent` | 经纪人维度（带看/成交/佣金） | 15.4 |
| POST | `/admin/analytics/export` | 导出 Excel（与查询一致，≤1,000,000 行） | 15.7/15.8 |
| GET | `/admin/dashboard` | 经营概览看板（成交金额趋势/佣金趋势/盈利项占比） | 17.1/17.2 |

一致性：各分组指标之和=总计（累计舍入误差 ≤0.01，需求 15.6）；可视化数值与统计数值完全相等（需求 17.3）；空区间返回空结果集且合计为 0（需求 15.5）。

### 12. UserAdminService / OperationService / CustomerService / NotificationService

- **UserAdminService**：账户分页筛选（手机号精确/昵称模糊 1–50/状态）、禁用↔启用（2s，联动 AuthService 拒绝/受理登录）、经纪人资质审核（驳回原因 1–500 必填）、状态变更审计（需求 9.1–9.8）。
- **OperationService**：Banner 发布（图片/链接/起止时间校验，结束>开始）、生效窗口内返回（≤10）、推荐位（≤20，下架/不存在不可推荐）、活动下线（2s 内停展）（需求 12.1–12.7）。
- **CustomerService**：在线咨询会话、投诉工单（内容 1–500，唯一工单号，状态"待处理"）（需求 4.6/4.7）。
- **NotificationService**：站内信/短信/订阅消息三渠道；事件 30s 内送达；失败递增重试（30s–5min）最多 3 次；3 次后标记失败并留档；订阅关闭则不推订阅消息；短信内容空或 >500 拒发（需求 18.1–18.7）。

---

## Data Models

下表给出核心实体（MySQL 表）。金额列用 `DECIMAL(14,2)`（满足 999,999,999.99 上限）或 `DECIMAL(12,2)`（满足 99,999,999.99）；敏感字段加密存储并附脱敏视图。

### 用户与权限

```mermaid
erDiagram
    TENANT ||--o{ FAVORITE : has
    TENANT ||--o{ VIEWING : books
    TENANT ||--o{ ORDER : places
    AGENT ||--o{ LISTING : owns
    AGENT ||--o{ VIEWING : serves
    AGENT ||--o{ ORDER : closes
    ADMIN_USER }o--o{ ROLE : assigned
    ROLE }o--o{ PERMISSION : grants
    LISTING ||--o{ VIEWING : target
    VIEWING ||--o| ORDER : results_in
    ORDER ||--o| CONTRACT : has
    ORDER ||--o{ PAYMENT : pays
    ORDER ||--o| COMMISSION : earns
    COMMISSION }o--|| SETTLEMENT_SHEET : groupedInto
    PAYMENT ||--o{ LEDGER_ENTRY : posts
    COMMISSION ||--o{ LEDGER_ENTRY : posts
    REVENUE_ITEM ||--o{ LEDGER_ENTRY : posts
```

- **tenant（承租人）**：`id, openid, phone(加密), nickname(1–20), avatar_url, realname(加密), id_card(加密), realname_verified, status(正常/已禁用), created_at`。
- **agent（经纪人）**：`id, name(1–50), staff_no(唯一,1–50), store(≤100), cert_no(唯一,1–50), phone(加密), bio(≤500), avatar_url, qualify_status(待审核/已认证/审核未通过), reject_reason, status, created_at`。
- **admin_user（后台用户）**：`id, username, password_hash, status, created_at`。
- **role / permission / user_role**：RBAC 三表；`permission(code 唯一, name)`；`role_permission` 关联（角色权限集合 1–500）。
- **favorite（收藏）**：`id, tenant_id, listing_id, created_at`，唯一索引 `(tenant_id, listing_id)` 保证幂等；每承租人 ≤1000。
- **audit_log（审计，append-only）**：`id, operator_id, action, target, before_state, after_state, op_time`；账户状态变更、权限变更、订单流转复用此机制（或各自审计表），写入后不可改删（需求 9.8/13.5/26.6）。

### 房源与带看

- **listing（房源）**：`id, agent_id, title, community, address, district(区域), lng, lat, layout(户型), rent_type(租赁类型), price DECIMAL(12,2)(0.01–9,999,999.99/月), description(≤2000), images(1–20, JSON 数组), status(待审核/在租/已驳回/已下架), reject_reason, featured(推荐标记), featured_order, submitted_at, updated_at`。
- **viewing（带看）**：`id, listing_id, agent_id, tenant_id, expect_time, status(待确认/已确认/已完成/已取消/待跟进), deal_result(成交/未成交/未定), feedback(≤1000), created_at, updated_at`。

### 订单与合同

- **rental_order（租赁订单）**：`id, viewing_id, agent_id, tenant_id, listing_id, amount DECIMAL(12,2)(0.01–99,999,999.99), status(见状态机), deal_time, contract_enter_time(签约阶段进入时刻,用于72h超时), created_at`。
- **resale_order（二手交易订单）**：`id, buyer_id, seller_id, listing_id, amount DECIMAL(14,2)(0.01–999,999,999.99), status, created_at`。
- **order_transition_log**：`id, order_id, operator_id, from_state, to_state, ts`（需求 21.7，append-only）。
- **contract（合同）**：`id, order_id, template_id, status(待签署/已签署/已生效/已归档/已失效), file_url, gen_time, sign_deadline(gen+7d), archived_at`。
- **contract_sign（签署记录）**：`id, contract_id, signer_id, sign_time, seal_info`。

### 支付、佣金、结算

- **payment_txn（支付流水）**：`id, platform_no(唯一), channel_no(唯一,与platform_no一对一), order_id, amount DECIMAL(14,2), status(待支付/已支付), callback_processed(幂等标记), created_at`。
- **refund_order（退款单）**：`id, payment_txn_id, order_id(唯一,防重复退款), amount, status(退款处理中/已退款/退款失败), created_at`。
- **commission（佣金）**：`id, order_id(唯一), agent_id, base_amount(成交金额), rate(0–1), amount DECIMAL(14,2)(HALF_UP,2位), status(待结算/已结算/已冲销), settlement_id(NULL或唯一归属), created_at`。
- **settlement_sheet（结算单）**：`id, agent_id, period(结算周期), total_amount DECIMAL(14,2)(=明细金额之和), status(待发放/已发放), created_at, paid_at`，约束：一单一经纪人。

### 财务总账与收益

- **ledger_entry（总账分录）**：`id, source_type, source_id, amount DECIMAL(14,2)(0.01–999,999,999.99), direction(收入/支出), occurred_at, reversed(是否已被冲正), reversal_of(冲正源分录id,NULL表示正常分录), created_at`，唯一索引 `(source_type, source_id, entry_kind)` 保证幂等记账。金额/方向/来源写入后不可改（应用层 + 触发器双重保护）。
- **revenue_item（收入记录）**：`id, category(房租收入/店面收入/二手交易佣金/自定义), source_id, amount DECIMAL(14,2), occurred_at, store_id(店面收入用)`。
- **revenue_category（盈利项类别）**：`id, name, enabled`（支持新增类别，历史不变，需求 23.7）。

### 运营与消息

- **banner**：`id, image_url, link, start_time, end_time, status(待生效/生效中/已下线)`。
- **notification（消息）**：`id, receiver_id, channel(站内信/短信/订阅消息), content(短信≤500), event_type, status(成功/失败/重试中), retry_count, fail_reason, send_time`。
- **subscription_pref**：`id, user_id, msg_type, subscribed`（需求 18.6）。
- **ticket（工单）**：`id, tenant_id, ticket_no(唯一), content(1–500), status(待处理/处理中/已处理), created_at`。

### 状态机定义

#### 订单状态机（租赁订单，需求 21）

```mermaid
stateDiagram-v2
    [*] --> 待带看
    待带看 --> 已带看
    已带看 --> 待签约
    待签约 --> 已签约
    已签约 --> 待支付
    待支付 --> 已支付
    已支付 --> 已完成
    已完成 --> [*]

    待带看 --> 已取消
    已带看 --> 已取消
    待签约 --> 已取消
    已签约 --> 已取消
    待支付 --> 已取消
    待签约 --> 签约超时 : 进入签约阶段后72h未完成签约
    已签约 --> 签约超时 : 进入签约阶段后72h未完成签约
```

规范主序列（唯一初始"待带看"、唯一终止"已完成"）只允许推进到**直接后继**；跳级、回退、自流转、终止态再流转一律拒绝并保持原状（需求 21.2/21.3/21.4）。异常分支：`已取消`、`签约超时`为分支终止态，仅由取消操作或 72h 超时任务触发。

**内部状态 → 后台筛选标签映射（解决需求 11 与 21 词表不一致）**：

| 后台筛选标签（需求 11.1） | 内部规范状态 |
|---|---|
| 待支付 | 待支付 |
| 已支付 | 已支付 |
| 签约中 | 待签约 + 已签约 |
| 已完成 | 已完成 |
| 已取消 | 已取消 |
| 签约超时 | 签约超时 |

#### 佣金状态机（需求 22.7）

```mermaid
stateDiagram-v2
    [*] --> 待结算
    待结算 --> 已结算
    待结算 --> 已冲销
    已结算 --> 已冲销
    已结算 --> [*]
    已冲销 --> [*]
```

单向流转，任一时刻有且仅有一种状态。

#### 合同状态机（需求 20）

```mermaid
stateDiagram-v2
    [*] --> 待签署
    待签署 --> 已签署
    已签署 --> 已生效
    已生效 --> 已归档
    待签署 --> 已失效 : 生成后7自然日未签署
    已签署 --> 已失效 : 生成后7自然日未签署
```

#### 带看状态机（需求 3/7）

```mermaid
stateDiagram-v2
    [*] --> 待确认
    待确认 --> 已确认
    待确认 --> 已取消
    已确认 --> 已取消
    已确认 --> 已完成 : 录入反馈(可标记成交)
    待确认 --> 待跟进 : 时间过去>24h未录结果
    已确认 --> 待跟进 : 时间过去>24h未录结果
    待确认 --> 待确认 : 改约(更新时间)
```

---

## Correctness Properties

*属性（Property）是指在系统所有合法执行路径上都应成立的特征或行为——本质上是关于系统应当做什么的形式化陈述。属性是连接人类可读规格与机器可验证正确性保证之间的桥梁。*

下列属性由"验收标准测试预分析（prework）"推导而来。每条属性均为全称量化（"对任意…"）陈述，将以单个基于属性的测试（property-based test，最少 100 次迭代）实现。经过属性反思（去冗余），同型属性已按状态机/接口参数化合并，确保每条属性提供独特验证价值。不可属性化的验收标准（INTEGRATION / SMOKE / EXAMPLE / EDGE_CASE）将由集成测试、冒烟测试或示例/边界单元测试覆盖（见 Testing Strategy）。

### Property 1: 手机号绑定校验

*对任意* 字符串形式的手机号与短信验证码，UserCenter 当且仅当手机号符合中国大陆 11 位格式、验证码为 6 位数字且距其发送时刻未超过 300 秒时，才完成手机号绑定；否则拒绝并保持未绑定状态。

**Validates: Requirements 1.3**

### Property 2: 收藏与取消收藏的幂等性与上限

*对任意* 承租人收藏列表与任意房源 ID 序列，重复执行收藏操作不产生重复记录、重复执行取消收藏等价于执行一次，且收藏总数在任何时刻不超过 1000。

**Validates: Requirements 1.8, 1.9**

### Property 3: 实名认证校验

*对任意* 身份证号与姓名输入，UserCenter 当且仅当身份证号为 18 位合法格式且与姓名一致时将账户标记为已实名；否则不标记。

**Validates: Requirements 1.10, 1.11**

### Property 4: 检索结果满足全部已填条件且仅含在租房源

*对任意* 房源集合与检索条件（区域、价格区间、户型、租赁类型，其中未填字段视为不限），ListingService 返回的每个房源都同时满足所有已填条件且状态为"在租"，且不遗漏任何满足条件的在租房源。

**Validates: Requirements 2.1, 2.6, 2.7**

### Property 5: 通用分页不变量

*对任意* 结果集合与分页参数（页号、每页大小），返回的每页记录数不超过该接口规定的上限（列表 ≤20/≤100、待审核房源 ≤50、坐标点 ≤500、Banner ≤10、推荐位 ≤20、总账 ≤100），且 `total` 等于实际匹配总数、`totalPages = ceil(total/size)`。

**Validates: Requirements 1.7, 2.2, 4.5, 9.1, 11.1, 14.3, 16.7**

### Property 6: 排序保持集合守恒且有序

*对任意* 房源/带看/分组结果集合与排序字段及方向，排序后的结果与排序前构成相同的多重集合（不增不减），且按所选单一字段及指定方向（未指定时默认降序）严格有序。

**Validates: Requirements 2.3, 7.1, 10.1, 15.3**

### Property 7: 价格区间校验

*对任意* 价格区间输入，当下限大于上限或包含负值时，ListingService 拒绝该检索请求且不返回房源列表。

**Validates: Requirements 2.9**

### Property 8: 预约时间窗校验

*对任意* 期望看房时间，ViewingService 当且仅当该时间晚于当前时间且不晚于当前时间起 30 个自然日，且目标房源状态为"在租"时，才创建状态为"待确认"的带看记录；否则拒绝且不创建记录。

**Validates: Requirements 3.1, 3.2, 3.7**

### Property 9: 带看状态机仅允许合法转移

*对任意* 带看记录的当前状态与请求的目标转移，ViewingService 仅接受合法转移（待确认→已确认、待确认/已确认→已取消、已确认→已完成、改约保持待确认），对任何非法转移予以拒绝并保持当前状态不变。

**Validates: Requirements 3.3, 3.8, 7.2, 7.5**

### Property 10: 支付回调状态转移与幂等

*对任意* 支付流水与成功回调序列，PaymentService 在首个成功回调时将状态由"待支付"更新为"已支付"并触发一次通知；对后续重复回调不再变更状态、不再重复通知，且仅处理一次业务逻辑。

**Validates: Requirements 4.2, 4.9, 19.5**

### Property 11: 退款单创建前置条件

*对任意* 订单，PaymentService 当且仅当订单状态为"已支付"且尚不存在关联退款单时创建退款单并置"退款处理中"；否则拒绝且不创建退款单。

**Validates: Requirements 4.4, 4.10**

### Property 12: 工单编号唯一

*对任意* 投诉工单创建序列，CustomerService 为每个工单生成的工单编号互不相同，且新建工单初始状态为"待处理"。

**Validates: Requirements 4.7**

### Property 13: 房源创建校验与归属

*对任意* 已认证经纪人提交的房源数据，ListingService 当且仅当图片数量在 1–20 张、价格在每月 0.01–9,999,999.99 元、描述不超过 2000 字符且必填字段齐全时创建状态为"待审核"且归属该经纪人的房源；任一不合规则拒绝并返回包含全部不合规字段的清单。

**Validates: Requirements 6.1, 6.2**

### Property 14: 编辑重置审核与下架可见性

*对任意* 房源，经纪人编辑其归属房源后状态被重置为"待审核"；房源被下架后不再出现在承租人的检索结果中。

**Validates: Requirements 6.3, 6.4**

### Property 15: 房源操作授权不变量

*对任意* 经纪人与房源，当经纪人并非该房源归属人时，编辑操作被拒绝且房源数据保持不变。

**Validates: Requirements 6.6**

### Property 16: 带看反馈录入校验

*对任意* 处于"已确认"状态的带看记录与反馈内容，ViewingService 当且仅当反馈长度在 1–1000 字符时将状态更新为"已完成"并持久化反馈；否则拒绝且状态不变。

**Validates: Requirements 7.4, 7.7**

### Property 17: 账户状态禁用/启用往返

*对任意* 处于"正常"状态的账户，先禁用再启用后账户恢复为"正常"且其登录请求可被受理；处于"已禁用"或不存在状态的账户执行禁用被拒绝且状态不变。

**Validates: Requirements 9.2, 9.3, 9.4**

### Property 18: 审计记录完整且不可篡改（append-only）

*对任意* 账户状态变更、权限变更或订单状态流转事件，系统生成的审计记录包含操作人标识、操作时间（精确到秒）、变更前状态与变更后状态四要素且取值正确，记录一经写入即不可被修改或删除。

**Validates: Requirements 9.8, 13.5, 21.7**

### Property 19: 非"在租"房源审核操作被拒

*对任意* 房源，当其当前状态不为"在租"时，运营管理员执行审核通过或强制下架操作被拒绝且房源状态保持不变。

**Validates: Requirements 10.6**

### Property 20: RBAC 权限判定一致性

*对任意* 用户-角色-权限配置矩阵与受保护接口请求，AuthService 放行该请求当且仅当该用户所属角色集合具备该接口对应权限；权限被分配或撤销后，后续请求的放行结果与最新权限集合一致。

**Validates: Requirements 13.2, 13.3, 13.4**

### Property 21: 总账记账幂等与一对一

*对任意* 来源业务单据，LedgerService 对同一来源单据重复触发记账仅产生一条分录（幂等），分录与来源单据保持一对一对应，且分录的金额、方向、来源字段写入后不可被修改、无物理删除接口。

**Validates: Requirements 14.1, 14.2, 14.4**

### Property 22: 净额等于收入合计减支出合计

*对任意* 时间区间内的总账分录集合，区间查询返回的净额恒等于收入合计减去支出合计。

**Validates: Requirements 14.3**

### Property 23: 冲正生成相反分录且不改原分录

*对任意* 一笔正常分录，对其发起冲正会生成一笔金额与之相反并关联其唯一标识的冲正分录，原分录保持不变。

**Validates: Requirements 14.5**

### Property 24: 统计分组之和等于总计

*对任意* 维度统计请求与底层业务数据，AnalyticsService 返回的各分组指标之和等于对应指标的总计值，允许的累计舍入误差不超过 0.01。

**Validates: Requirements 15.1, 15.4, 15.6**

### Property 25: 导出内容与查询结果一致

*对任意* 不超过 1,000,000 行的统计查询，导出的 Excel 行集合与当前查询条件下的统计结果集合完全一致。

**Validates: Requirements 15.7**

### Property 26: 结算单按经纪人唯一且金额等于明细之和

*对任意* 某结算周期内状态为"待结算"的佣金集合，CommissionService 为每个拥有待结算佣金的经纪人生成且仅生成一张结算单，每张结算单仅含同一经纪人的佣金，且其应结金额（保留两位小数）等于所含各笔佣金金额之和；任一佣金不可被纳入多张结算单。

**Validates: Requirements 16.1, 16.2, 16.5, 22.2**

### Property 27: 发放成功批量结算与失败原子回滚

*对任意* 结算单，当确认发放且下游记账/支付成功时，该单内全部佣金状态由"待结算"置为"已结算"且结算单置"已发放"；当记账或支付失败时，结算单及其全部佣金回滚至确认发放前状态，无任何佣金被置为"已结算"。

**Validates: Requirements 16.3, 16.4, 22.4, 22.5**

### Property 28: 订单状态机仅允许直接后继转移

*对任意* 租赁订单（及开启时的二手交易订单）的当前状态与请求的目标状态，OrderService 接受该转移当且仅当目标状态是当前状态在规范序列中的直接后继（或合法的取消/超时分支）；对跳级、回退、流向自身、终止态再流转及非法目标一律拒绝并保持订单当前状态不变。

**Validates: Requirements 21.2, 21.3, 24.4**

### Property 29: 订单完成触发下游且失败不回退

*对任意* 进入"已完成"状态的租赁订单，OrderService 触发 CommissionService 计佣与 RevenueService 记房租收入；当任一下游操作失败时返回错误，但订单保持"已完成"状态且保留该次触发记录以供重试。

**Validates: Requirements 21.5, 21.6**

### Property 30: 佣金状态机单向流转

*对任意* 佣金，其在任一时刻有且仅有一种状态（待结算/已结算/已冲销），且仅允许"待结算→已结算""待结算→已冲销""已结算→已冲销"三种单向转移；对应订单事后退款或取消时该佣金被置为"已冲销"。

**Validates: Requirements 22.6, 22.7**

### Property 31: 佣金/收入计算正确（金额×比例）

*对任意* 成交金额与比例（佣金比例或平台分成比例，取值 0%–100%），计算结果等于 `round(金额 × 比例, 2, HALF_UP)`，且结果落在 0.01–999,999,999.99 元的金额域内。

**Validates: Requirements 22.1, 23.2, 24.2**

### Property 32: 已结算佣金分录之和等于结算单发放额之和

*对任意* 已完成结算与记账，全部状态为"已结算"的佣金对应的支出分录金额之和等于其对应结算单发放金额之和。

**Validates: Requirements 22.8**

### Property 33: 盈利项分类汇总之和等于平台总收入

*对任意* 统计周期内的收入记录集合，RevenueService 按盈利项分类的收入汇总之和等于该周期平台总收入（累计舍入误差为 0）；新增盈利项类别后既有历史数据与历史汇总结果保持不变。

**Validates: Requirements 23.6, 23.7**

### Property 34: 合同签署状态推进

*对任意* 合同，记录签署后状态变为"已签署"；当所有签约方均完成签署时状态变为"已生效"并归档；自生成起 7 个自然日内未完成签署则状态变为"已失效"并拒绝后续签署。

**Validates: Requirements 20.3, 20.4, 20.5**

### Property 35: 消息重试上限与记录完整

*对任意* 发送失败序列，NotificationService 对单条消息以递增间隔（30 秒至 5 分钟）最多重试 3 次，超过后标记为发送失败且不再自动重试；每条消息均记录接收人、渠道、内容、发送时间与发送结果五要素；用户关闭某类订阅时不通过订阅消息渠道推送该类消息。

**Validates: Requirements 18.3, 18.5, 18.6**

### Property 36: 支付流水号与渠道交易号一对一

*对任意* 一批支付交易，平台支付流水号与外部渠道交易号之间保持一对一映射（双射），不存在一对多或多对一。

**Validates: Requirements 19.4**

### Property 37: 写接口幂等键保障

*对任意* 携带相同有效幂等键的重复写请求，ApiService 在幂等键有效期内仅产生一条业务记录，并对重复请求返回与首次成功请求一致的结果。

**Validates: Requirements 25.3**

### Property 38: 敏感字段加密往返

*对任意* 敏感字段明文值，持久化存储的密文不等于明文，且对密文解密可还原得到原始明文（`decrypt(encrypt(x)) == x`）。

**Validates: Requirements 26.3**

### Property 39: 敏感字段脱敏规则

*对任意* 手机号或身份证号，脱敏后的输出对手机号仅保留前 3 位与后 4 位、对身份证号仅保留前 1 位与后 1 位，其余字符以掩码字符替代，且输出长度与原值长度一致。

**Validates: Requirements 26.4**

### Property 40: 令牌校验与账户锁定

*对任意* 会话令牌，AuthService 放行请求当且仅当令牌签名有效且未过期；*对任意* 同一账户在 15 分钟滚动窗口内的登录失败序列，当连续失败达到 5 次时锁定登录 15 分钟，并在锁定期内拒绝全部登录请求。

**Validates: Requirements 26.1, 26.5**

### Property 41: 输入校验防注入

*对任意* 外部输入（包含超长字符串、SQL/XSS 注入特征字符串），ApiService 对未通过格式或长度校验的输入予以拒绝、不执行后续业务处理，且数据库查询始终采用参数化方式（注入特征不改变查询语义）。

**Validates: Requirements 26.7, 26.8**

### Property 42: 初始化脚本幂等

*对任意* 次数 N ≥ 1，在同一目标数据库上连续执行初始化脚本 N 次后的库结构与初始数据，与执行 1 次的结果一致，且执行过程不报错、不产生重复字典/角色/权限数据。

**Validates: Requirements 27.2**

---

## Error Handling

### 统一错误模型

所有服务返回统一错误包络 `{ "code": <非0业务码>, "message": <可读原因>, "data": null, "traceId": <链路追踪ID> }`。HTTP 层语义：

| 场景 | HTTP | 业务码段 | 处理策略 |
|---|---|---|---|
| 参数格式/长度校验失败 | 400 | 1xxx | 拒绝并指明失败字段（需求 2.9/2.10/6.2/26.8） |
| 未认证（令牌缺失/无效/过期） | 401 | 2xxx | 不返回任何受保护资源（需求 26.2） |
| 权限不足 | 403 | 2xxx | 不执行接口任何操作（需求 13.7） |
| 资源不存在/无权访问 | 404 | 3xxx | 不返回资源字段（需求 2.5/11.3） |
| 非法状态流转 | 409 | 4xxx | 保持当前状态不变（需求 21.3/22.7/3.8/7.5/10.6） |
| 幂等冲突/重复触发 | 200(幂等返回) | — | 返回首次结果，不重复执行（需求 4.9/14.4/19.5/25.3） |
| 业务前置条件不满足 | 422 | 5xxx | 拒绝并说明原因（需求 4.10/16.5/19.6） |
| 下游依赖超时/不可用 | 503 | 6xxx | 降级提示+保留已提交数据（需求 25.4） |
| 接口处理超时(>5s) | 504 | 6xxx | 中止+超时提示+慢日志（需求 25.2） |
| 服务器内部错误 | 500 | 9xxx | 记录异常日志+traceId |

### 关键错误处理策略

- **状态机非法转移**：所有状态机（订单/佣金/合同/带看）在应用层用单一 `transition(current, target)` 守卫函数集中校验，非法转移抛出 `IllegalTransitionException`，事务回滚，状态零变更（需求 21.3/21.4/22.7/24.4）。
- **财务事务原子性**：结算发放（佣金状态批量更新 + 记账）置于单一数据库事务；记账失败触发整体回滚至发放前状态（需求 16.4/22.5）。佣金计算/收入记录失败不回退订单"已完成"状态，而是落入待重试队列（需求 21.6）。
- **幂等记账**：以 `(source_type, source_id, entry_kind)` 唯一约束 + 应用层先查后写防止重复分录；重复触发返回"已记账"提示而非报错（需求 14.4）。
- **支付回调幂等**：以 `callback_processed` 标记 + 流水状态双重判断；重复回调直接返回成功不再处理（需求 4.9/19.5）。
- **外部依赖降级**：支付渠道、短信网关、电子签章调用设 3 秒超时（需求 25.4）；超时/不可用返回包含受影响功能名与建议重试时间的降级响应，已提交的业务数据先行落库（草稿/待处理态）不丢失。
- **重试与死信**：NotificationService 失败按 30s→2.5min→5min 递增最多重试 3 次，超限标记失败并留档（需求 18.3/18.4）。
- **输入校验前置**：网关层对全部外部输入执行格式与长度校验，校验失败立即拒绝，不进入业务层（需求 26.7/26.8）；DAO 层统一使用参数化查询（MyBatis `#{}` 占位）防注入。
- **启动自检**：应用启动时校验必填配置项，任一缺失则终止启动并输出缺失项名称，非零退出码（需求 27.7）。

---

## Testing Strategy

本特性是典型的**业务逻辑密集型系统**（状态机、金额计算、对账不变量、过滤/排序、幂等性），PBT 高度适用。同时存在大量外部集成（微信、支付渠道、短信、电子签章）与 UI/部署关注点，需配合集成测试、冒烟测试与示例/边界单元测试，形成互补的多层测试体系。

### 测试分层

1. **属性测试（Property-Based Tests）**——验证上述 42 条正确性属性的通用不变量。
2. **示例单元测试（Example Unit Tests）**——验证具体场景与正向路径（如 3.4/5.5/8.3/16.7/19.1 等列表完整性与单点行为）。
3. **边界单元测试（Edge-Case Tests）**——验证边界与错误条件（如 1.4 的 300s 边界、2.10 关键字长度、7.6 改约时间、14.6/15.2 区间校验、19.6 退款超额、26.2 令牌过期）。
4. **集成测试（Integration Tests，1–3 个代表性样例）**——验证外部服务行为与时延：微信登录(1.1)、预支付/回调(4.1/4.8/19.2)、合同生成/下载(11.4/20.1/20.6)、通知送达时延(3.5/3.6/18.1)、可视化重载(17.2/17.6)、降级与超时(25.2/25.4)。
5. **冒烟测试（Smoke Tests，单次执行）**——验证一次性配置/能力：RBAC 模型(13.1)、三渠道存在(18.2)、状态序列定义(21.1)、交付物完整性(27.1/27.3/27.4/27.8)、部署启动(27.5)。
6. **端到端测试（E2E）**——核心五流程：检索→预约→下单→支付→结算全链路走通（需求 27.6）。
7. **性能/负载测试**——500 QPS 下列表检索 p95 ≤ 1s（需求 25.1）、可用率统计（需求 25.5），使用专门负载工具，不纳入常规 PBT。

### 属性测试规范

- **测试库**：Java 端使用 **jqwik**（JUnit5 集成）；小程序/后台前端涉及的纯逻辑（如脱敏、分页计算）可用 **fast-check**（TypeScript）。
- **迭代次数**：每条属性测试最少运行 **100 次**迭代（jqwik `@Property(tries = 100)`，更高价值的财务对账属性建议 1000 次）。
- **自定义生成器**：为领域对象编写生成器——
  - 房源生成器（含各状态、价格域 0.01–9,999,999.99、图片 1–20 张、随机区域/户型）；
  - 订单/佣金/分录生成器（金额域、随机状态、随机经纪人归属）；
  - 状态转移对生成器（覆盖全部 (current, target) 组合以测非法转移）；
  - 金额×比例生成器（比例 0–1，金额覆盖边界）；
  - 敏感字段生成器（合法/非法手机号、18 位/非法身份证）；
  - 恶意输入生成器（SQL/XSS 注入串、超长串）用于 Property 41。
- **每条属性测试必须标注**对应设计属性，标注格式：
  `// Feature: house-rental-platform, Property {number}: {property_text}`
- **状态机属性**：采用"生成任意 (当前状态, 目标状态) 二元组"策略，断言"仅合法后继被接受、其余被拒且状态不变"，一次性覆盖全部合法/非法转移（Property 9/28/30/34）。
- **对账一致性属性**（Property 22/24/26/32/33）：生成随机业务数据后聚合，断言分组和等于总计、分录和等于发放额、盈利项和等于总收入，舍入误差按需求容差（≤0.01 或 0）。

### PBT 不适用部分的替代策略

- 微信/支付/短信/签章等外部集成：以 mock/stub 编写 1–3 个集成测试，验证调用契约与时延断言，不做百次迭代。
- 可视化看板与小程序界面：快照测试 + 交互示例测试（加载态/空态/失败态）。
- 部署与交付物：冒烟脚本检查源码完整性、配置占位符齐全、初始化脚本幂等（Property 42 以"执行 N 次 == 执行 1 次"属性化）、文档章节齐全。
- 性能与可用率：独立负载测试与监控统计，不属单元/属性测试范畴。

### 覆盖映射小结

- 42 条属性覆盖全部被判定为 PROPERTY 的验收标准；
- EDGE_CASE 标准由边界单元测试覆盖（部分边界亦由对应属性的生成器自然覆盖）；
- INTEGRATION / SMOKE / EXAMPLE 标准由对应层测试覆盖；
- 性能类（25.1/25.5）由负载测试与监控覆盖。

