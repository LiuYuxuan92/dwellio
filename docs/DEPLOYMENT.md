# 房屋租赁业务平台 - 部署文档

本文档说明如何部署房屋租赁业务平台的三个交付物：后端接口服务（ApiService）、管理后台（AdminPortal）、小程序端（MiniProgram）。

> 目标：按本文档操作，可在具备依赖环境的机器上完成后端启动与前端构建。

---

## 1. 环境依赖与版本范围

| 组件 | 版本要求 | 用途 |
|------|---------|------|
| JDK | 17（17.x） | 后端编译与运行 |
| Maven | 3.8+ | 后端构建 |
| MySQL | 8.0.x | 业务数据库（InnoDB 事务） |
| Redis | 7.x（6.x 亦可） | 会话/幂等键/限流/验证码/锁定计数 |
| Node.js | 18+ / 20+ | 前端构建 |
| npm | 9+ | 前端依赖管理 |
| 微信开发者工具 | 最新稳定版 | 小程序预览/上传（可选） |

---

## 2. 目录结构

```
租赁业务平台/
├── api-service/      # 后端 Spring Boot 工程
├── admin-portal/     # 管理后台 Vue3 工程
├── miniprogram/      # 小程序 uni-app 工程
├── config/
│   └── application-example.yml   # 后端配置示例（必填项清单）
├── db/
│   └── init.sql      # 数据库初始化脚本（幂等）
└── docs/
    └── DEPLOYMENT.md # 本文档
```

---

## 3. 数据库初始化

1. 创建数据库：

   ```sql
   CREATE DATABASE house_rental_platform
     DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

2. 执行初始化脚本（幂等，可重复执行）：

   ```bash
   mysql -u<user> -p house_rental_platform < db/init.sql
   ```

   脚本使用 `CREATE TABLE IF NOT EXISTS` 与 `INSERT IGNORE`，重复执行不会破坏已有数据，也不会产生重复字典/角色/权限。

---

## 4. 后端 ApiService 部署

### 4.1 必填配置（通过环境变量注入）

参见 `config/application-example.yml`。**生产环境必须提供以下环境变量**，否则启动自检会终止启动并打印缺失项（需求 27.7）：

| 环境变量 | 说明 |
|----------|------|
| `DB_URL` | 数据库 JDBC 连接串 |
| `DB_USERNAME` | 数据库用户名 |
| `DB_PASSWORD` | 数据库密码 |
| `REDIS_HOST` | Redis 主机 |
| `PLATFORM_FIELD_KEY` | 敏感字段 AES 加密密钥（强随机值） |
| `PLATFORM_JWT_SECRET` | JWT 签名密钥（强随机值） |

外部集成凭证（微信登录/支付、对象存储、短信、电子签章）按实际启用的渠道在 `application-example.yml`
对应项填写；未配置时相应功能不可用，但不影响应用启动。

### 4.2 构建与启动

```bash
cd api-service
mvn clean package            # 构建可运行 jar（target/api-service-*.jar）
# 注入必填环境变量后启动：
export DB_URL="jdbc:mysql://localhost:3306/house_rental_platform?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
export DB_USERNAME=root
export DB_PASSWORD=yourpassword
export REDIS_HOST=localhost
export PLATFORM_FIELD_KEY="$(openssl rand -base64 32)"
export PLATFORM_JWT_SECRET="$(openssl rand -base64 32)"
java -jar target/api-service-1.0.0-SNAPSHOT.jar
```

启动成功后日志应出现「启动自检通过：全部必填配置项已就绪。」，服务监听 `:8080`。

### 4.3 验证后端

```bash
# 健康检查（任意公开端点或 actuator，如已开启）
curl http://localhost:8080/listings/search -X POST -H "Content-Type: application/json" -d '{}'
```

应返回统一响应包络 `{"code":0,"message":"ok","data":{...},"traceId":"..."}`。

---

## 5. 管理后台 AdminPortal 部署

```bash
cd admin-portal
npm install
# 开发态（代理转发后端）
npm run dev
# 生产构建（产物在 dist/，交由 Nginx 等静态服务器托管）
npm run build
```

生产部署时由反向代理将 `/api/**` 转发到后端 ApiService。

---

## 6. 小程序端 MiniProgram 部署

1. 在 `miniprogram/manifest.json` 填入微信小程序 `appid`；
2. 在 `miniprogram/src/common/request.ts` 将 `BASE_URL` 改为正式后端域名，并在微信公众平台
   「开发设置 - 服务器域名」中加入该域名为 request 合法域名；
3. 构建并用微信开发者工具打开：

   ```bash
   cd miniprogram
   npm install
   npm run build:mp-weixin   # 产物在 dist/build/mp-weixin
   ```

---

## 7. 部署后核心业务流程检查清单

按以下顺序验证五大核心流程端到端可走通（需求 27.6）：

1. **检索房源**：小程序首页检索 → 返回在租房源列表（仅在租、满足筛选条件）。
2. **预约带看**：进入房源详情 → 预约看房（时间 > 现在且 ≤30 天）→ 生成「待确认」带看，经纪人收到通知。
3. **下单**：经纪人确认带看并以「成交」录入反馈 → 触发建单（金额校验）→ 订单进入状态机。
4. **支付**：订单进入「待支付」→ 预支付参数生成 → 支付回调将订单置「已支付」（重复回调幂等）。
5. **结算**：订单「已完成」触发计佣与记房租收入 → 财务按周期生成结算单 → 确认发放（佣金置「已结算」+ 总账记账，失败整体回滚）。

附加核对项：

- [ ] 后端启动自检通过，无缺失配置告警（生产无 `dev-only-*` 默认密钥）。
- [ ] 管理后台可登录，菜单按权限展示，经营概览看板图表数值与统计接口一致。
- [ ] 总账区间合计满足「净额 = 收入合计 − 支出合计」。
- [ ] 多维统计「各分组之和 = 总计」。
- [ ] 敏感字段（手机号/身份证）在接口返回中已脱敏。

---

## 8. 常见问题

- **启动即退出并打印缺失项**：说明必填环境变量未注入，按第 4.1 节补齐。
- **前端请求 401**：令牌过期或未登录，前端会自动跳转登录页；检查后端 JWT 密钥配置一致性。
- **小程序请求失败**：检查 `BASE_URL` 与微信后台 request 合法域名配置。
