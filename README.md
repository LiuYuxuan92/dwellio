# dwellio

> A full-stack house rental & resale platform — Spring Boot API, Vue 3 admin portal, and a uni-app mini-program, with a property-based-tested financial core.

/ 面向租赁与二手交易的多端业务平台：Spring Boot 后端 + Vue 3 管理后台 + uni-app 小程序，财务核心由属性测试保障。

---

## English

### Overview

**dwellio** is a multi-client platform for house rental and second-hand (resale) transactions. It covers the full business loop: listing publish & search, online viewing appointments, contract signing, payment, commission settlement, financial statistics, and platform revenue accounting.

It serves three roles: **Tenant**, **Agent**, and **Operator / Finance / Super Admin**.

### Deliverables

| Module | Stack | Description |
|--------|-------|-------------|
| **api-service/** | Java 17 · Spring Boot 3 · MyBatis-Plus · MySQL 8 · Redis 7 | Backend API service (14 domain services, ~60 REST endpoints) |
| **admin-portal/** | Vue 3 · TypeScript · Vite · Element Plus · ECharts | Admin portal (operations / finance / super admin) |
| **miniprogram/** | uni-app (Vue 3) → WeChat Mini Program | Mini-program client (tenant / agent / light operations) |
| **db/init.sql** | SQL | Idempotent database init script |
| **config/** | YAML | Backend config example (required-keys checklist) |
| **docs/** | Markdown | Deployment guide |

### Core capabilities

- **Domain services**: UserCenter, ListingService, ViewingService, OrderService, ContractService, PaymentService, CommissionService, LedgerService, RevenueService, AnalyticsService, OperationService, CustomerService, NotificationService, UserAdminService.
- **Financial-grade correctness**: four state machines (order / commission / contract / viewing) guarded by a centralized `transition(current, target)` function; ledger idempotent posting & reversal, atomic settlement payout, and revenue reconciliation are all verified by property-based tests (jqwik).
- **Security & compliance**: RBAC, JWT, AES field encryption & masking, anti-injection, account lockout, append-only audit, idempotency keys for write APIs.

### Testing

Backend ships **490+ tests** (including 42 correctness properties plus end-to-end / integration / smoke tests):

```bash
cd api-service
mvn test
```

Frontend pure-logic property tests (masking / pagination):

```bash
cd admin-portal
npm install && npm run test
```

### Deployment

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md). The minimal runnable stack is **api-service + MySQL + Redis**; the admin portal and mini-program require `npm install` then a build.

> The backend performs a startup self-check: if required environment variables (database / Redis / secrets) are missing, it aborts startup and prints the missing keys.

### Project status

- **Backend (api-service)**: feature-complete, all tests passing.
- **AdminPortal / MiniProgram**: full source provided; run `npm install` then build (frontend dependencies are not committed).
- Specs live under `.kiro/specs/house-rental-platform/` (requirements / design / tasks).

---

## 中文

### 概述

**dwellio** 是面向房屋租赁与二手交易场景的多端业务平台，覆盖房源发布与检索、在线看房预约（带看）、签约、支付、佣金结算、财务统计与平台盈利核算的完整闭环。

平台服务三类角色：**承租人（租客）**、**经纪人（中介）** 与 **运营 / 财务 / 超管**。

### 交付物

| 模块 | 技术栈 | 说明 |
|------|--------|------|
| **api-service/** | Java 17 · Spring Boot 3 · MyBatis-Plus · MySQL 8 · Redis 7 | 后端接口服务（14 个领域服务，约 60 个 REST 端点） |
| **admin-portal/** | Vue 3 · TypeScript · Vite · Element Plus · ECharts | 管理后台（运营 / 财务 / 超管） |
| **miniprogram/** | uni-app（Vue 3）→ 微信小程序 | 小程序端（承租人 / 经纪人 / 业务管理） |
| **db/init.sql** | SQL | 数据库初始化脚本（幂等） |
| **config/** | YAML | 后端配置示例（必填项清单） |
| **docs/** | Markdown | 部署文档 |

### 核心能力

- **领域服务**：UserCenter、ListingService、ViewingService、OrderService、ContractService、PaymentService、CommissionService、LedgerService、RevenueService、AnalyticsService、OperationService、CustomerService、NotificationService、UserAdminService。
- **财务级正确性**：订单 / 佣金 / 合同 / 带看四个状态机由集中守卫函数 `transition(current, target)` 把关；总账幂等记账与冲正、结算原子发放、收入分类对账等核心不变量均由属性测试（jqwik）验证。
- **安全合规**：RBAC 鉴权、JWT、敏感字段 AES 加密与脱敏、防注入、账户锁定、append-only 审计、写接口幂等键。

### 测试

后端共 **490+ 个测试**（含 42 条正确性属性测试 + 端到端 / 集成 / 冒烟测试）：

```bash
cd api-service
mvn test
```

前端纯逻辑属性测试（脱敏 / 分页）：

```bash
cd admin-portal
npm install && npm run test
```

### 部署

详见 [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)。最小可运行栈为「api-service + MySQL + Redis」；管理后台与小程序需 `npm install` 后构建。

> 后端启动具备配置自检：缺少必填环境变量（数据库 / Redis / 密钥）时会终止启动并打印缺失项。

### 项目状态

- 后端 ApiService：功能完整，测试通过。
- AdminPortal / MiniProgram：源码完整提供；需 `npm install` 后构建运行（前端依赖未随仓库提交）。
- 规格文档见 `.kiro/specs/house-rental-platform/`（需求 / 设计 / 任务）。

---

## License

Proprietary — all rights reserved unless stated otherwise.
