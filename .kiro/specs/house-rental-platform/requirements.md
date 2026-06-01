# Requirements Document

## Introduction

本文档定义"房屋租赁业务平台"（以下简称"平台"）的完整需求。平台是一套面向房屋租赁与二手交易场景的多端系统，交付物包含**前端（小程序）+ 后台（管理端）+ 接口（API）**，要求代码可正常部署与运行。

平台服务三类核心角色：**承租人（租客）**、**经纪人（中介）** 与 **平台运营/管理人员**。业务覆盖房源发布与检索、在线看房预约（带看）、签约、支付、佣金结算、财务统计与平台盈利核算等完整闭环。

本需求采用 EARS 模式编写，所有验收标准均遵循 INCOSE 质量规则（可测试、无歧义、单一职责）。术语表中定义的系统/服务名称在全文中保持一致。

> 说明：为保证 EARS 结构的可识别性与可测试性，验收标准保留英文 EARS 关键字（WHEN / WHILE / IF...THEN / WHERE / THE / SHALL），业务内容使用中文表述。

## Glossary

> 术语表

### 角色（Actors）
- **承租人（Tenant）**：在平台上查找、预约、签约并租赁房屋的终端用户。
- **经纪人（Agent）**：在平台上发布房源、接待带看、促成成交并获取佣金的中介人员。
- **运营管理员（Operator）**：负责平台用户、房源审核、运营活动与权限配置的后台管理人员。
- **财务管理员（FinanceAdmin）**：负责总账、佣金结算、财务统计与对账的后台人员。
- **超级管理员（SuperAdmin）**：拥有平台全部权限、负责权限分配与系统配置的最高级别管理员。

### 系统与服务（Systems / Services）
- **平台（Platform）**：本系统的整体称谓，包含小程序端、管理后台与接口服务。
- **小程序端（MiniProgram）**：面向承租人与经纪人的移动端应用（微信小程序）。
- **管理后台（AdminPortal）**：面向运营、财务与超级管理员的 Web 管理端。
- **接口服务（ApiService）**：为各端提供数据与业务能力的后端 HTTP/RPC 接口层。
- **用户中心（UserCenter）**：负责承租人账户、资料、收藏、租约与消息的服务。
- **房源服务（ListingService）**：负责房源的录入、审核、检索、状态管理与展示的服务。
- **预约带看服务（ViewingService）**：负责看房预约、带看排期与带看记录的服务。
- **订单服务（OrderService）**：负责租赁订单、二手交易订单的创建与状态流转的服务。
- **合同服务（ContractService）**：负责电子合同生成、签署与归档的服务。
- **支付服务（PaymentService）**：负责支付下单、回调、退款与对账的服务。
- **客服服务（CustomerService）**：负责在线咨询、工单与投诉处理的服务。
- **经纪人服务（AgentService）**：负责经纪人资料、业绩、房源归属与带看任务的服务。
- **佣金服务（CommissionService）**：负责佣金计算、结算单生成与发放状态管理的服务。
- **用户管理服务（UserAdminService）**：后台对承租人与经纪人账户进行管理的服务。
- **运营管理服务（OperationService）**：负责 Banner、活动、推荐位与内容运营的服务。
- **权限服务（AuthService）**：负责账号认证、角色与权限（RBAC）控制的服务。
- **财务统计服务（FinanceService）**：负责财务数据汇总、统计与报表导出的服务。
- **总账服务（LedgerService）**：负责平台收入、支出、应收应付总账记录的服务。
- **数据统计服务（AnalyticsService）**：负责多维度业务数据聚合与计算的服务。
- **数据可视化服务（VisualizationService）**：负责将统计数据以图表形式呈现的服务。
- **消息推送服务（NotificationService）**：负责站内信、短信与小程序订阅消息推送的服务。
- **电子合同服务（EContractService）**：对接第三方电子签章能力的合同签署服务。
- **收益核算服务（RevenueService）**：负责房租收入、店面收入与二手交易佣金等盈利项核算的服务。

### 业务术语（Business Terms）
- **房源（Listing）**：可供出租或交易的房屋信息单元，含位置、户型、价格、图片与状态等。
- **带看（Viewing）**：经纪人带领承租人实地或线上查看房源的活动。
- **租赁订单（RentalOrder）**：承租人与房源/经纪人之间达成的租赁交易记录。
- **二手交易订单（ResaleOrder）**：基于平台撮合的二手房屋交易记录。
- **佣金（Commission）**：因成交而产生、由平台向经纪人结算或平台留存的费用。
- **结算单（SettlementSheet）**：在结算周期内汇总某经纪人应得佣金的单据。
- **店面收入（StorefrontIncome）**：经纪门店入驻、服务费等产生的平台收入。
- **盈利项（RevenueItem）**：平台可统计的收入类别，含房租收入、店面收入、二手交易佣金等。
- **RBAC**：基于角色的访问控制（Role-Based Access Control）。

## Requirements

> 需求

---

## A. 前端小程序 - 承租人模块（Tenant Module）

### 需求 1：承租人账户与用户中心（UserCenter）

**用户故事：** 作为承租人，我希望注册并管理我的账户与个人资料，以便使用平台的租赁服务并跟踪我的租约与收藏。

#### 验收标准

1. WHEN 承租人在 MiniProgram 提交微信授权登录请求, THE UserCenter SHALL 在 2 秒内创建或返回对应账户并签发有效期为 7 天的会话令牌。
2. IF 微信授权登录请求失败或承租人拒绝授权, THEN THE UserCenter SHALL 返回错误码与提示信息，且不创建账户、不签发会话令牌。
3. WHEN 承租人提交符合中国大陆 11 位格式的手机号与 6 位数字短信验证码, THE UserCenter SHALL 在 2 秒内校验验证码，并在校验通过后完成手机号绑定。
4. IF 短信验证码错误或已超过自发送起 5 分钟（300 秒）的有效期, THEN THE UserCenter SHALL 返回错误码与提示信息，回滚本次绑定操作，并保留承租人当前输入状态。
5. IF 同一手机号在 10 分钟内连续提交错误验证码达到 5 次, THEN THE UserCenter SHALL 锁定该手机号的验证码校验 10 分钟，并返回提示信息。
6. WHEN 承租人提交长度为 1 至 20 个字符的昵称、不超过 5 MB 的头像、符合中国大陆 11 位格式的联系方式或实名信息, THE UserCenter SHALL 保存更新后的资料并返回更新后的完整资料对象。
7. THE UserCenter SHALL 向承租人提供其房源收藏列表、历史浏览记录与当前租约列表，且每类列表支持分页、每页最多返回 20 条记录。
8. WHEN 承租人对某房源执行收藏操作, THE UserCenter SHALL 将该房源加入收藏列表，对同一房源的重复收藏不新增重复记录（幂等），且单个承租人收藏总数上限为 1000 个。
9. WHEN 承租人取消收藏某房源, THE UserCenter SHALL 从收藏列表中移除该房源；若该房源不在收藏列表中，则保持收藏列表不变（幂等）。
10. WHERE 承租人开启实名认证, WHEN 承租人提交身份证号与姓名, THE UserCenter SHALL 在校验身份证号为 18 位合法格式且与姓名一致后，将账户标记为已实名。
11. IF 身份证号格式非法或与姓名不一致, THEN THE UserCenter SHALL 返回错误码与提示信息，且不将账户标记为已实名。

### 需求 2：房屋租赁检索与浏览（ListingService - 承租人视角）

**用户故事：** 作为承租人，我希望按条件检索与查看房源，以便快速找到符合需求的房屋。

#### 验收标准

1. WHEN 承租人提交检索条件（区域、价格区间、户型、租赁类型）, THE ListingService SHALL 返回同时满足全部已填写条件且状态为"在租"的房源列表，未填写的条件视为不限。
2. THE ListingService SHALL 对房源列表结果按分页返回，每页默认 20 条、可配置范围为 1 至 100 条，并返回结果总条数与总页数。
3. WHEN 承租人按价格、距离或更新时间排序, THE ListingService SHALL 按所选单一字段及指定的升序或降序（未指定时默认降序）返回有序列表，且排序前后房源集合内容保持一致（不增不减）。
4. WHEN 承租人打开某房源详情, THE ListingService SHALL 返回该房源的完整信息，包括图片、价格、户型、地理位置、配套设施与归属经纪人。
5. IF 承租人请求的房源已下架或不存在, THEN THE ListingService SHALL 返回"房源不可用"提示且不返回任何房源详情字段。
6. WHERE 承租人启用地图找房, THE ListingService SHALL 返回当前地图视野范围内状态为"在租"的房源坐标点集合，单次返回坐标点数量上限为 500 个。
7. WHEN 承租人提交长度为 1 至 50 个字符的关键字模糊搜索, THE ListingService SHALL 返回小区名、地址或标题中包含该关键字的房源列表。
8. IF 检索或搜索条件无任何匹配房源, THEN THE ListingService SHALL 返回空列表，且总条数为 0，并返回"无匹配房源"提示。
9. IF 承租人提交的价格区间下限大于上限或包含负值, THEN THE ListingService SHALL 拒绝该检索请求，返回指明价格区间无效的错误提示，且不返回房源列表。
10. IF 承租人提交的模糊搜索关键字为空或超过 50 个字符, THEN THE ListingService SHALL 拒绝该搜索请求，返回指明关键字长度无效的错误提示，且不返回房源列表。

### 需求 3：看房预约（ViewingService - 承租人视角）

**用户故事：** 作为承租人，我希望预约看房，以便在合适的时间由经纪人带我实地或线上看房。

#### 验收标准

1. WHEN 承租人对一个状态为"在租"的房源提交看房预约（期望看房时间须晚于当前时间且不超过当前时间起 30 个自然日内）, THE ViewingService SHALL 创建一条状态为"待确认"的带看记录。
2. IF 承租人提交的期望看房时间早于或等于当前时间，或晚于当前时间起 30 个自然日, THEN THE ViewingService SHALL 拒绝该预约并向承租人返回提示其预约时间无效的错误信息，且不创建带看记录。
3. WHEN 承租人取消一条状态为"待确认"或"已确认"的带看记录, THE ViewingService SHALL 将该记录状态更新为"已取消"并在 5 秒内通过 NotificationService 通知归属经纪人。
4. WHEN 承租人请求查看其带看记录, THE ViewingService SHALL 返回该承租人的全部带看记录列表，且列表中每条记录均包含其当前状态。
5. WHILE 一条带看记录处于"已确认"状态, THE ViewingService SHALL 在带看时间前 60 分钟（误差不超过 ±5 分钟）通过 NotificationService 向承租人发送带看提醒。
6. WHEN 一条带看记录被创建为"待确认"状态, THE ViewingService SHALL 在 5 秒内通过 NotificationService 向归属经纪人发送新预约待确认通知。
7. IF 承租人提交看房预约时目标房源不存在或其状态不为"在租", THEN THE ViewingService SHALL 拒绝该预约并向承租人返回提示该房源不可预约的错误信息，且不创建带看记录。
8. IF 承租人尝试取消一条状态既不为"待确认"也不为"已确认"的带看记录, THEN THE ViewingService SHALL 拒绝该取消操作并向承租人返回提示该记录当前状态不允许取消的错误信息，且保持该记录原状态不变。

### 需求 4：支付与客服（PaymentService 与 CustomerService - 承租人视角）

**用户故事：** 作为承租人，我希望在线支付租金与押金并能联系客服，以便顺利完成交易并在遇到问题时获得帮助。

#### 验收标准

1. WHEN 承租人对一笔状态为"待支付"的订单发起支付, THE PaymentService SHALL 在 5 秒内调用支付渠道生成预支付参数并返回给 MiniProgram。
2. WHEN PaymentService 收到支付渠道的成功回调且对应订单当前状态不为"已支付", THE PaymentService SHALL 将该订单状态更新为"已支付"并触发 NotificationService 通知承租人。
3. IF 支付渠道回调签名校验失败, THEN THE PaymentService SHALL 拒绝该回调、记录异常日志并保持订单原状态不变。
4. WHEN 承租人对一笔状态为"已支付"且尚未存在关联退款单的订单发起退款申请, THE PaymentService SHALL 创建退款单并将其状态置为"退款处理中"。
5. WHEN 承租人查询其支付记录, THE PaymentService SHALL 返回该承租人的支付记录列表，每条记录含金额、时间、订单号与支付状态，且每页最多返回 20 条并支持翻页。
6. WHEN 承租人发起在线咨询, THE CustomerService SHALL 创建咨询会话并将消息转发至对应经纪人或平台客服。
7. WHEN 承租人提交内容长度为 1 至 500 个字符的投诉工单, THE CustomerService SHALL 创建工单、生成唯一工单编号并将工单状态置为"待处理"。
8. IF 支付渠道在 5 秒内未返回预支付参数或返回生成失败, THEN THE PaymentService SHALL 中止本次支付、保持订单状态为"待支付"并向 MiniProgram 返回指示支付发起失败的错误信息。
9. IF PaymentService 收到的成功回调对应订单状态已为"已支付", THEN THE PaymentService SHALL 忽略该回调、不重复更新订单状态且不重复触发通知。
10. IF 承租人发起退款申请的订单状态不为"已支付"或该订单已存在关联退款单, THEN THE PaymentService SHALL 拒绝该退款申请、不创建退款单并向承租人返回指示不符合退款条件的提示信息。

---

## B. 前端小程序 - 经纪人模块（Agent Module）

### 需求 5：经纪人个人中心（AgentService）

**用户故事：** 作为经纪人，我希望管理我的个人资料与查看业绩数据，以便维护职业形象并跟踪我的工作成果。

#### 验收标准

1. WHEN 经纪人提交执业资质资料且各字段均通过校验（姓名为1至50个字符、工号为1至50个字符且在系统内唯一、门店为非空且不超过100个字符、资格证号为1至50个字符且在系统内唯一）, THE AgentService SHALL 保存资料、将经纪人状态置为"待审核"并返回保存后的资料对象。
2. IF 经纪人提交的执业资质资料存在空缺必填字段、任一字段超出长度限制，或工号、资格证号已被其他经纪人占用, THEN THE AgentService SHALL 拒绝保存、保持该经纪人原有状态不变，并返回指明具体校验失败字段及原因的错误提示。
3. WHILE 经纪人状态为"待审核", THE AgentService SHALL 禁止该经纪人发布房源并返回"资质审核中"提示。
4. WHEN 运营管理员审核通过某经纪人资质, THE AgentService SHALL 将该经纪人状态更新为"已认证"并开放房源发布权限。
5. IF 运营管理员驳回某经纪人资质审核, THEN THE AgentService SHALL 将该经纪人状态更新为"审核未通过"、保持其房源发布权限处于关闭状态，并返回包含驳回原因的提示。
6. WHEN 经纪人请求查看业绩汇总, THE AgentService SHALL 在3秒内返回该经纪人的在管房源数、本周期（当前自然月1日00:00:00至请求时刻）带看数、成交订单数与累计佣金（金额范围0.00至999,999,999.99且保留两位小数）。
7. WHEN 经纪人编辑个人简介（不超过500个字符）、头像（不超过5MB）或联系电话（符合11位手机号格式）且各字段通过校验, THE AgentService SHALL 保存更新并返回更新后的资料对象。
8. IF 经纪人提交的个人简介超过500个字符、头像大小超过5MB，或联系电话不符合11位手机号格式, THEN THE AgentService SHALL 拒绝保存本次更新、保留原有资料不变，并返回指明具体校验失败字段的错误提示。

### 需求 6：房源管理（ListingService - 经纪人视角）

**用户故事：** 作为经纪人，我希望发布与维护我的房源，以便向承租人展示可租赁的房屋。

#### 验收标准

1. WHEN 已认证经纪人提交新房源（含位置、户型、价格、描述及1至20张图片，价格在每月0.01至9,999,999.99元之间、描述不超过2000个字符）, THE ListingService SHALL 创建状态为"待审核"的房源并将归属设为该经纪人。
2. IF 经纪人提交的房源缺少必填字段（位置、价格或至少1张图片），或价格不在每月0.01至9,999,999.99元区间，或图片数量超过20张，或描述超过2000个字符, THEN THE ListingService SHALL 拒绝创建、保留经纪人已输入的数据并返回包含全部不合规字段的清单。
3. WHEN 经纪人编辑其归属的房源信息, THE ListingService SHALL 保存修改并将房源状态重置为"待审核"。
4. WHEN 经纪人对其归属的在租房源执行下架操作, THE ListingService SHALL 将该房源状态更新为"已下架"，并在更新完成后使该房源不再出现在承租人的检索结果中。
5. WHEN 经纪人请求查看其房源, THE ListingService SHALL 返回其全部归属房源列表及各房源的当前状态。
6. IF 经纪人尝试编辑非其归属的房源, THEN THE ListingService SHALL 拒绝该操作、保持房源数据不变并返回表明无权限操作该房源的错误提示。

### 需求 7：带看管理（ViewingService - 经纪人视角）

**用户故事：** 作为经纪人，我希望管理收到的看房预约，以便安排带看并记录带看结果。

#### 验收标准

1. WHEN 经纪人请求查看其名下房源的带看记录列表, THE ViewingService SHALL 返回该经纪人名下全部房源的带看记录，每条记录包含带看时间、承租人标识、房源标识及当前状态（取值为"待确认"、"已确认"、"已完成"或"待跟进"之一），并按带看时间由近及远排序。
2. WHEN 经纪人确认一条当前状态为"待确认"的带看记录, THE ViewingService SHALL 将该记录状态更新为"已确认"，并在5秒内向对应承租人发送状态变更通知。
3. WHEN 经纪人将一条带看记录改约至晚于当前时间的新带看时间, THE ViewingService SHALL 更新该记录的带看时间、将状态置为"待确认"，并在5秒内向对应承租人发送改约通知。
4. WHEN 经纪人在带看完成后为一条当前状态为"已确认"的带看记录录入长度为1至1000个字符的带看反馈内容, THE ViewingService SHALL 将该记录状态更新为"已完成"并持久化保存该反馈内容。
5. IF 经纪人对一条当前状态不是"待确认"的带看记录执行确认操作, THEN THE ViewingService SHALL 拒绝该操作、保持原记录状态不变，并向经纪人返回指示状态不允许确认的错误提示。
6. IF 经纪人提交的改约时间早于或等于当前时间, THEN THE ViewingService SHALL 拒绝该改约操作、保持原带看时间与状态不变，并向经纪人返回指示改约时间无效的错误提示。
7. IF 经纪人录入的带看反馈内容为空或超过1000个字符, THEN THE ViewingService SHALL 拒绝该录入操作、保持原记录状态不变，并向经纪人返回指示反馈内容长度无效的错误提示。
8. WHILE 一条带看记录的带看时间已过去超过24小时且经纪人尚未录入带看结果, THE ViewingService SHALL 将该记录状态标记为"待跟进"。

### 需求 8：订单与佣金管理（OrderService 与 CommissionService - 经纪人视角）

**用户故事：** 作为经纪人，我希望查看我促成的订单与对应佣金，以便跟踪成交与收入。

#### 验收标准

1. WHEN 一笔带看的状态变更为"成交", THE OrderService SHALL 在5秒内创建归属该经纪人的订单，并记录成交金额（取值范围0.01至99,999,999.99元，保留两位小数）与成交时间（精确到秒）。
2. IF 成交金额缺失或不在0.01至99,999,999.99元范围内, THEN THE OrderService SHALL 拒绝创建该订单，返回指示成交金额无效的错误，且不生成任何订单记录。
3. WHEN 经纪人请求查看订单列表, THE OrderService SHALL 返回归属该经纪人的全部订单，每条记录含订单状态、成交金额与对应房源标识。
4. WHEN 一笔订单的状态变更为"已完成", THE CommissionService SHALL 按系统配置的佣金费率计算该订单佣金并生成对应佣金明细，佣金金额取值范围为0.01至99,999,999.99元（保留两位小数）。
5. IF 佣金计算所需的成交金额或佣金费率缺失, THEN THE CommissionService SHALL 不生成佣金明细，返回指示佣金计算条件不满足的错误，并保留原订单记录不变。
6. WHEN 经纪人请求查看佣金明细列表, THE CommissionService SHALL 返回归属该经纪人的全部佣金明细，每条记录含佣金金额、来源订单标识与结算状态（待结算/已结算）。
7. WHEN 经纪人请求查看佣金汇总, THE CommissionService SHALL 展示当前结算周期（自然月，自每月1日00:00:00至当月最后一日23:59:59）内的待结算佣金总额与累计已结算佣金总额。

---

## C. 前端小程序 - 业务管理模块（Business Management Module）

> 说明：业务管理模块面向运营管理员，提供轻量化的移动端管理能力，与后台管理端（AdminPortal）共享 ApiService 与 AuthService。

### 需求 9：用户管理（UserAdminService）

**用户故事：** 作为运营管理员，我希望管理平台上的承租人与经纪人账户，以便维护用户秩序与处理异常账户。

#### 验收标准

1. THE UserAdminService SHALL 向运营管理员提供承租人与经纪人账户的分页列表，每页默认 20 条、最大 100 条，并支持按手机号（精确匹配）、昵称（模糊匹配，1 至 50 个字符）与账户状态（正常/已禁用）组合筛选。
2. WHEN 运营管理员对某"正常"状态账户执行禁用操作, THE UserAdminService SHALL 在 2 秒内将该账户状态更新为"已禁用"，并使该账户的后续登录请求被 AuthService 拒绝。
3. IF 运营管理员对非"正常"状态（已禁用或不存在）的账户执行禁用操作, THEN THE UserAdminService SHALL 拒绝该操作、保持账户原状态不变，并返回指示账户状态不符合禁用条件的错误提示。
4. WHEN 运营管理员对某"已禁用"账户执行启用操作, THE UserAdminService SHALL 在 2 秒内将该账户状态恢复为"正常"，并使该账户的后续登录请求可被 AuthService 受理。
5. WHEN 运营管理员审核某经纪人资质且审核结果为通过, THE UserAdminService SHALL 将该经纪人资质状态更新为"审核通过"。
6. WHEN 运营管理员审核某经纪人资质且审核结果为驳回, THE UserAdminService SHALL 将该经纪人资质状态更新为"已驳回"，并保存运营管理员填写的驳回原因（1 至 500 个字符，不可为空）。
7. IF 经纪人资质审核提交时驳回原因为空或超过 500 个字符, THEN THE UserAdminService SHALL 拒绝该审核提交、不更新资质状态，并返回指示驳回原因不符合长度要求的错误提示。
8. WHEN 任一账户状态发生变更, THE UserAdminService SHALL 记录该次变更的操作人标识、操作时间（精确到秒）、变更前状态与变更后状态。

### 需求 10：房源管理与审核（ListingService - 运营视角）

**用户故事：** 作为运营管理员，我希望审核与管理平台房源，以便保证房源信息合规且真实。

#### 验收标准

1. WHEN 运营管理员请求待审核房源列表, THE ListingService SHALL 返回所有状态为"待审核"的房源，按提交时间升序排列，每页最多返回 50 条记录。
2. WHEN 运营管理员审核通过某房源, THE ListingService SHALL 在 3 秒内将该房源状态更新为"在租"并使其在承租人检索结果中可见。
3. WHEN 运营管理员驳回某房源, THE ListingService SHALL 将该房源状态更新为"已驳回"、保存长度为 1 至 500 个字符的驳回原因，并通知归属经纪人。
4. IF 运营管理员驳回房源时未提供驳回原因或驳回原因超过 500 个字符, THEN THE ListingService SHALL 拒绝该驳回操作、保持房源状态为"待审核"，并返回指明原因为必填且长度限制的错误提示。
5. WHEN 运营管理员对违规房源执行强制下架, THE ListingService SHALL 将该房源状态更新为"已下架"、记录长度为 1 至 500 个字符的操作原因，并通知归属经纪人。
6. IF 运营管理员对当前状态不为"在租"的房源执行审核通过或强制下架操作, THEN THE ListingService SHALL 拒绝该操作、保持房源原状态不变，并返回指明状态不允许此操作的错误提示。

### 需求 11：订单与合同管理（OrderService 与 ContractService - 运营视角）

**用户故事：** 作为运营管理员，我希望查看与管理订单及合同，以便监控成交流程与处理异常订单。

#### 验收标准

1. WHEN 运营管理员请求订单列表, THE OrderService SHALL 返回分页结果，每页默认 20 条、最大 100 条，并支持按订单状态（待支付/已支付/签约中/已完成/已取消/签约超时）、时间区间（起止日期，最大跨度 365 天）与经纪人 ID 进行筛选。
2. WHEN 运营管理员查看某订单详情, THE OrderService SHALL 在 2 秒内返回该订单的完整信息，含承租人、经纪人、房源、金额（0.01 至 9,999,999.99 元）、支付状态与合同状态。
3. IF 运营管理员查看的订单 ID 不存在或无权访问, THEN THE OrderService SHALL 拒绝该请求并返回指示订单不存在或无访问权限的错误提示。
4. WHEN 一笔订单进入签约阶段, THE ContractService SHALL 在 5 秒内基于订单信息生成电子合同草稿并关联至该订单。
5. WHEN 运营管理员请求合同列表, THE ContractService SHALL 返回分页结果，每页默认 20 条、最大 100 条，并标注各合同的签署状态（待签署/已签署/已归档）。
6. IF 一笔订单自进入签约阶段起 72 小时内未完成签约, THEN THE OrderService SHALL 将该订单标记为"签约超时"，保留订单原有数据不删除，并通知相关经纪人。

### 需求 12：运营管理（OperationService）

**用户故事：** 作为运营管理员，我希望管理首页推荐位与营销内容，以便提升平台活跃度与房源曝光。

#### 验收标准

1. WHEN 运营管理员发布一个 Banner（含图片、跳转链接、生效开始时间、生效结束时间）且所有字段均通过校验, THE OperationService SHALL 在 2 秒内保存该 Banner 并将其状态标记为"生效中"或"待生效"。
2. WHILE 当前时间处于某 Banner 的生效开始时间与生效结束时间之间, THE OperationService SHALL 向 MiniProgram 返回该 Banner，且单次请求最多返回 10 个生效中的 Banner（超出部分按生效开始时间由近及远截断）。
3. WHILE 当前时间早于某 Banner 的生效开始时间或晚于其生效结束时间, THE OperationService SHALL 不向 MiniProgram 返回该 Banner。
4. IF 运营管理员发布 Banner 时图片为空、跳转链接为空、或生效结束时间早于或等于生效开始时间, THEN THE OperationService SHALL 拒绝保存该 Banner，保持原有数据不变，并向运营管理员返回指示具体校验失败原因的错误提示。
5. WHEN 运营管理员将某房源设置为推荐位, THE OperationService SHALL 将该房源标记为"推荐"并在承租人首页推荐区按设置顺序展示，且推荐区最多同时展示 20 个房源。
6. IF 运营管理员设置的推荐房源处于"已下架"状态或不存在, THEN THE OperationService SHALL 拒绝该推荐设置，不改变该房源的推荐标记，并向运营管理员返回指示房源不可推荐的错误提示。
7. WHEN 运营管理员下线某营销活动, THE OperationService SHALL 将该活动状态更新为"已下线"，并在 2 秒内停止向所有终端展示该活动。

### 需求 13：权限管理（AuthService）

**用户故事：** 作为超级管理员，我希望配置角色与权限，以便不同管理人员仅能访问其职责范围内的功能。

#### 验收标准

1. THE AuthService SHALL 基于 RBAC 模型管理角色、权限与用户-角色关联。
2. WHEN 超级管理员为某角色分配一组权限（包含 1 到 500 项权限）, THE AuthService SHALL 保存该角色的权限集合，并使该变更在 5 秒内对该角色下所有用户的后续请求生效。
3. WHEN 任一管理用户请求某受保护接口, THE AuthService SHALL 在 1 秒内校验该用户所属角色是否具备对应权限。
4. WHEN 超级管理员撤销某用户的某角色, THE AuthService SHALL 移除该用户因该角色获得的权限，并使该用户在 5 秒内发起的后续受限请求被拒绝。
5. WHEN 发生任一权限变更（含角色权限分配、用户-角色关联的新增或撤销）, THE AuthService SHALL 记录操作人标识、操作时间（精确到秒）与变更前后的内容，且记录写入后不可被修改或删除。
6. IF 超级管理员分配的权限集合包含系统中不存在或无效的权限项, THEN THE AuthService SHALL 拒绝本次分配、保持该角色原有权限集合不变，并返回指明无效权限项的错误响应。
7. IF 请求用户所属角色不具备所请求受保护接口对应的权限, THEN THE AuthService SHALL 拒绝该请求、不执行该接口的任何操作，并返回表示权限不足的错误响应（HTTP 403）。

---

## D. 后台 - 财务统计管理（Financial Statistics Management）

### 需求 14：总账管理（LedgerService）

**用户故事：** 作为财务管理员，我希望维护平台收入与支出的总账，以便准确掌握平台资金往来。

#### 验收标准

1. WHEN 一笔交易完成（支付成功、退款成功或佣金发放）, THE LedgerService SHALL 在 5 秒内自动生成对应的总账分录，记录金额（取值范围 0.01 至 999,999,999.99 元、精确到 0.01 元）、方向（收入/支出）、来源单据标识与发生时间（精确到秒）。
2. THE LedgerService SHALL 保证任一总账分录与其来源业务单据保持一对一对应关系，不提供分录的物理删除接口，且分录的金额、方向与来源单据字段写入后不可被修改。
3. WHEN 财务管理员按时间区间查询总账, THE LedgerService SHALL 返回该区间内全部分录（每页最多 100 条、按发生时间升序），及收入合计、支出合计与净额（净额 = 收入合计 − 支出合计）。
4. IF 同一来源单据被重复触发记账, THEN THE LedgerService SHALL 拒绝生成重复分录、保留已存在分录不变（幂等记账），并返回指示该来源单据已记账的提示。
5. WHEN 财务管理员对某笔分录发起冲正, THE LedgerService SHALL 生成一笔金额相反并关联原分录唯一标识的冲正分录，而非删除或修改原分录。
6. IF 财务管理员查询的时间区间起始时间晚于结束时间, THEN THE LedgerService SHALL 拒绝该查询并返回指示时间区间无效的错误提示。
7. IF 查询的时间区间内不存在任何分录, THEN THE LedgerService SHALL 返回空列表，且收入合计、支出合计与净额均为 0.00 元。
8. IF 财务管理员对一笔已被冲正的分录或一笔冲正分录本身再次发起冲正, THEN THE LedgerService SHALL 拒绝该操作并返回指示该分录不可重复冲正的错误提示。

### 需求 15：多维度数据统计（AnalyticsService）

**用户故事：** 作为财务管理员，我希望从多个维度统计业务数据，以便分析平台经营状况。

#### 验收标准

1. WHEN 财务管理员按时间维度（日/周/月）请求统计且指定起止日期, THE AnalyticsService SHALL 在 5 秒内返回对应时间粒度的成交量、成交金额与佣金合计，其中成交金额与佣金合计精确到小数点后 2 位。
2. IF 财务管理员请求统计时未指定起止日期、起始日期晚于结束日期、或查询时间跨度超过 366 天, THEN THE AnalyticsService SHALL 拒绝该请求并返回指示具体校验失败原因的错误提示，且不返回任何统计数据。
3. WHEN 财务管理员按区域维度请求统计, THE AnalyticsService SHALL 返回各区域的房源数、成交量与成交金额，并按成交金额降序排列。
4. WHEN 财务管理员按经纪人维度请求统计, THE AnalyticsService SHALL 返回各经纪人的带看数、成交数与佣金合计。
5. WHEN 任一维度的统计区间内不存在匹配数据, THE AnalyticsService SHALL 返回空结果集，并将各项数值指标的合计值置为 0，而非返回错误。
6. THE AnalyticsService SHALL 保证任一维度下各分组指标之和等于该指标的总计值（统计一致性），允许的累计舍入误差不超过 0.01。
7. WHERE 财务管理员选择导出, THE AnalyticsService SHALL 将当前统计结果导出为 Excel 文件，导出内容与当前查询条件及屏幕展示的统计结果完全一致，且单文件导出行数上限为 1,000,000 行。
8. IF 导出时统计结果行数超过 1,000,000 行, THEN THE AnalyticsService SHALL 终止导出并返回指示超出导出行数上限的错误提示，且不生成部分导出文件。

### 需求 16：佣金结算管理（CommissionService - 财务视角）

**用户故事：** 作为财务管理员，我希望按周期结算经纪人佣金，以便准确、可追溯地完成佣金发放。

#### 验收标准

1. WHEN 财务管理员对某结算周期发起结算, THE CommissionService SHALL 在5秒内汇总该周期内全部状态为"待结算"的佣金，并按经纪人生成结算单，且每张结算单仅对应唯一一名经纪人。
2. THE CommissionService SHALL 保证每张结算单的应结金额等于其包含的各笔佣金金额（每笔金额取值范围为 0.01 至 999,999,999.99 元、保留两位小数）之和，且结算单应结金额保留两位小数。
3. WHEN 财务管理员确认某结算单发放完成, THE CommissionService SHALL 将该结算单包含的全部佣金状态更新为"已结算"、将该结算单状态更新为"已发放"，并触发 LedgerService 记账。
4. IF 触发 LedgerService 记账失败, THEN THE CommissionService SHALL 将该结算单及其包含佣金的状态回滚至确认发放前的状态，保留原有数据不变，并向财务管理员返回提示记账失败的错误信息。
5. IF 某笔佣金已属于一张结算单, THEN THE CommissionService SHALL 禁止将该佣金重复纳入其他结算单，并向财务管理员返回提示该佣金已被占用的错误信息。
6. IF 财务管理员发起结算的结算周期内不存在任何状态为"待结算"的佣金, THEN THE CommissionService SHALL 不创建任何结算单，并向财务管理员返回提示该周期无可结算佣金的信息。
7. WHEN 财务管理员请求查看结算单, THE CommissionService SHALL 在3秒内向财务管理员提供结算单列表及各结算单状态（待发放/已发放）。

### 需求 17：数据可视化（VisualizationService）

**用户故事：** 作为财务管理员，我希望以图表形式查看关键经营指标，以便直观掌握平台趋势。

#### 验收标准

1. THE VisualizationService SHALL 在 AdminPortal 提供经营概览看板，至少包含成交金额趋势、佣金趋势与各盈利项占比三类图表，每类图表均显示对应的汇总数值与时间区间标签。
2. WHEN 财务管理员调整看板时间区间, THE VisualizationService SHALL 在 3 秒内基于 AnalyticsService 返回的结果重新加载并刷新全部图表。
3. THE VisualizationService SHALL 保证图表展示的每一项汇总数值与 AnalyticsService 返回的对应统计数值完全相等（金额保留 2 位小数，占比保留 1 位小数）。
4. WHILE AnalyticsService 数据尚未返回, THE VisualizationService SHALL 在各图表区域显示加载中状态指示。
5. IF 所选时间区间内无业务数据, THEN THE VisualizationService SHALL 在对应图表区域展示空状态提示文案而不触发错误。
6. IF VisualizationService 在 10 秒内未能从 AnalyticsService 获取到结果, THEN THE VisualizationService SHALL 展示加载失败提示并提供重新加载操作，且保留上一次成功展示的图表数据。

---

## E. 后台 - 公共基础模块（Common Base Modules）

### 需求 18：消息推送（NotificationService）

**用户故事：** 作为平台，我希望在关键业务事件发生时通知相关用户，以便用户及时获知进展。

#### 验收标准

1. WHEN 一个可通知业务事件（带看确认、订单状态变更、支付成功、合同待签、佣金结算）发生, THE NotificationService SHALL 在事件发生后 30 秒内向对应接收人发送消息。
2. THE NotificationService SHALL 支持站内信、短信与小程序订阅消息三种渠道。
3. IF 某渠道发送失败, THEN THE NotificationService SHALL 记录失败原因，并在每次失败后以 30 秒至 5 分钟的递增间隔最多重试 3 次。
4. IF 某条消息经 3 次重试后在该渠道仍发送失败, THEN THE NotificationService SHALL 将该消息标记为发送失败状态、保留完整失败记录供后续查询，且不再对该消息自动重试。
5. THE NotificationService SHALL 为每条消息记录接收人、渠道、内容、发送时间与发送结果（成功、失败或重试中）。
6. WHERE 用户关闭某类消息订阅, THE NotificationService SHALL 不通过小程序订阅消息渠道向该用户推送该类消息。
7. IF 待发送的短信内容为空或超过 500 个字符, THEN THE NotificationService SHALL 拒绝发送该消息并将其记录为内容校验失败。

### 需求 19：支付对接（PaymentService - 集成视角）

**用户故事：** 作为平台，我希望对接统一支付能力，以便各业务模块可复用支付、回调与退款流程。

#### 验收标准

1. THE PaymentService SHALL 提供统一的下单、查询、退款与回调接收接口供 OrderService 与 CommissionService 调用，且每个接口需返回包含处理结果状态（成功/失败）与平台支付流水号的响应。
2. WHEN PaymentService 接收支付渠道回调, THE PaymentService SHALL 在 5 秒内完成回调签名校验，校验通过后再处理业务逻辑。
3. IF 回调签名校验失败, THEN THE PaymentService SHALL 拒绝处理该回调业务逻辑、不变更支付流水状态，并返回校验失败的错误响应。
4. THE PaymentService SHALL 为每笔支付维护唯一的平台支付流水号，并与外部渠道交易号保持一对一映射关系。
5. WHEN 同一支付流水的回调被重复接收, THE PaymentService SHALL 仅处理一次业务逻辑，对后续重复回调不再变更支付流水状态并返回成功响应（幂等）。
6. IF 退款金额大于对应订单实付金额, THEN THE PaymentService SHALL 拒绝该退款请求、保留原支付流水状态不变，并返回指示"退款金额超限"的错误响应。
7. IF 下单或退款请求对应的支付流水号不存在或所属订单不存在, THEN THE PaymentService SHALL 拒绝该请求并返回指示流水不存在的错误响应。

### 需求 20：电子合同（EContractService）

**用户故事：** 作为平台，我希望提供电子合同签署能力，以便租赁与交易双方在线完成具备法律效力的签约。

#### 验收标准

1. WHEN ContractService 请求生成合同, THE EContractService SHALL 基于合同模板与订单数据在 10 秒内生成可签署的合同文件并将合同状态置为"待签署"。
2. IF 合同模板缺失或订单数据校验失败, THEN THE EContractService SHALL 拒绝生成合同、不创建任何合同记录并返回指明失败原因的错误响应。
3. WHEN 签约方完成在线签署, THE EContractService SHALL 记录签署人、签署时间与签章信息并将合同状态更新为"已签署"。
4. WHEN 合同各方均完成签署, THE EContractService SHALL 将合同状态更新为"已生效"并归档存储。
5. IF 任一签约方在合同生成后 7 个自然日的签署有效期内未完成签署, THEN THE EContractService SHALL 将合同状态更新为"已失效"并停止接受该合同的后续签署。
6. WHEN 具备该合同访问权限的用户请求查看或下载已归档合同, THE EContractService SHALL 在 5 秒内提供该合同的查看与下载。
7. IF 不具备该合同访问权限的用户请求查看或下载已归档合同, THEN THE EContractService SHALL 拒绝该请求并返回指明无访问权限的错误响应。

---

## F. 后台 - 平台盈利流程与盈利模块（Profit Process & Revenue Modules）

### 需求 21：房屋租赁流程（端到端业务流程）

**用户故事：** 作为平台，我希望规范房屋租赁的端到端流程，以便从看房到成交的每一步状态清晰、可追溯。

#### 验收标准

1. THE OrderService SHALL 将租赁订单的生命周期定义为以下有序且唯一的状态序列：待带看 → 已带看 → 待签约 → 已签约 → 待支付 → 已支付 → 已完成，其中"待带看"为唯一初始状态，"已完成"为唯一终止状态。
2. WHEN 一笔处于状态序列中非终止状态的租赁订单收到状态流转请求且目标状态为当前状态在序列中的直接后继状态, THE OrderService SHALL 在 2 秒内将订单推进到该直接后继状态。
3. IF 收到的状态流转请求的目标状态不是当前状态的直接后继状态（包括跳级、回退、流向自身或处于"已完成"终止状态时再次流转）, THEN THE OrderService SHALL 拒绝该请求、返回指示"非法状态流转"的错误响应，并保持订单当前状态不变。
4. IF 收到的状态流转请求所引用的订单不存在或目标状态不属于第 1 条定义的状态集合, THEN THE OrderService SHALL 拒绝该请求、返回指示请求无效的错误响应，并保持系统中所有订单状态不变。
5. WHEN 一笔租赁订单进入"已完成"状态, THE OrderService SHALL 触发 CommissionService 进行佣金计算并触发 RevenueService 记录房租收入。
6. IF 在"已完成"状态触发的佣金计算或房租收入记录中任一操作失败, THEN THE OrderService SHALL 返回指示下游处理失败的错误响应，保持订单为"已完成"状态，并保留该次触发记录以供重试。
7. WHEN 任一状态流转成功完成, THE OrderService SHALL 持久化记录该次流转的操作人标识、流转时间戳（精确到秒）、流转前状态与流转后状态。

### 需求 22：经纪人佣金结算流程（端到端业务流程）

**用户故事：** 作为平台，我希望规范佣金从产生到结算的流程，以便佣金计算与发放准确无误且可对账。

#### 验收标准

1. WHEN 一笔订单状态变为"已完成"且该订单未发生退款或取消, THE CommissionService SHALL 按"成交金额 × 佣金比例"计算佣金，其中佣金比例由佣金规则配置决定且取值范围为 0% 至 100%，计算结果四舍五入保留到 0.01 元，并将该笔佣金状态置为"待结算"。
2. WHEN 配置的结算周期结束, THE CommissionService SHALL 将该周期内全部状态为"待结算"的佣金按经纪人分组汇总，且每个有"待结算"佣金的经纪人在该周期内生成且仅生成一张结算单。
3. WHEN 结算单经财务确认并发放, THE PaymentService SHALL 执行该结算单的佣金支付。
4. WHEN 佣金支付成功, THE CommissionService SHALL 将该结算单内全部佣金状态由"待结算"置为"已结算"。
5. IF 佣金支付失败, THEN THE CommissionService SHALL 保持该结算单内全部佣金状态为"待结算"，不修改任何佣金为"已结算"，并向财务返回指示支付失败的错误提示。
6. WHEN 一笔已计算佣金对应的订单在计算后发生退款或取消, THE CommissionService SHALL 将该笔佣金状态置为"已冲销"。
7. THE CommissionService SHALL 保证任一笔佣金在任一时刻有且仅有一种状态（待结算/已结算/已冲销），且状态仅允许按"待结算→已结算""待结算→已冲销""已结算→已冲销"单向流转。
8. THE LedgerService SHALL 保证全部状态为"已结算"佣金对应的支出分录金额之和等于其对应结算单发放金额之和。

### 需求 23：平台盈利项核算（RevenueService）

**用户故事：** 作为财务管理员，我希望按盈利项核算平台收入，以便清晰掌握各类收入来源与贡献。

#### 验收标准

1. THE RevenueService SHALL 支持至少三类盈利项的核算：房租收入、店面收入与二手交易佣金，且每条收入记录至少包含盈利项类别、来源单据标识、金额（取值范围 0.01 至 999,999,999.99 元、精确到 0.01 元）与发生时间。
2. WHEN 一笔租赁订单完成, THE RevenueService SHALL 在 5 秒内按"成交金额 × 平台分成比例"（比例取值范围 0% 至 100%）记录该订单产生的房租收入。
3. IF 一笔已完成租赁订单缺少平台分成比例或成交金额, THEN THE RevenueService SHALL 拒绝记录该笔房租收入、保留已有收入数据不变，并返回指明缺失项的错误提示。
4. WHEN 一笔二手交易订单完成, THE RevenueService SHALL 在 5 秒内按二手交易佣金规则记录平台留存的二手交易佣金。
5. WHEN 一笔店面服务费产生, THE RevenueService SHALL 记录对应的店面收入及其来源门店标识。
6. WHEN AnalyticsService 请求收入汇总, THE RevenueService SHALL 提供同一统计周期内按盈利项分类的收入汇总，且各盈利项收入之和等于该周期平台总收入（允许累计舍入误差不超过 0.00 元）。
7. WHERE 财务管理员配置新的盈利项类别, THE RevenueService SHALL 将该新类别纳入核算，且既有盈利项的历史数据与汇总结果保持不变。

### 需求 24：二手交易撮合（ResaleOrder - 可选业务）

**用户故事：** 作为承租人/买家，我希望在平台上进行二手房屋交易，以便平台撮合并保障交易流程。

#### 验收标准

1. WHERE 平台开启二手交易功能, WHEN 用户提交二手交易订单创建请求, THE OrderService SHALL 创建二手交易订单并记录买卖双方标识、标的房源标识与成交金额（取值范围 0.01 至 999,999,999.99 元、精确到 0.01 元）。
2. WHEN 一笔二手交易订单状态变更为"已完成", THE CommissionService SHALL 按"成交金额 × 佣金比例"（比例由二手交易佣金规则配置决定，取值范围 0% 至 100%）计算经纪人佣金与平台留存佣金。
3. IF 创建二手交易订单时缺少买卖双方、标的房源或成交金额任一必填项，或成交金额不在 0.01 至 999,999,999.99 元范围内, THEN THE OrderService SHALL 拒绝创建该订单、不生成任何订单记录，并返回指明校验失败项的错误提示。
4. IF 收到对二手交易订单的状态流转请求且目标状态不是当前状态的合法后继状态, THEN THE OrderService SHALL 拒绝该请求、返回指示"非法状态流转"的错误响应，并保持订单当前状态不变。

---

## G. 非功能性需求（Non-Functional Requirements）

### 需求 25：性能与可用性

**用户故事：** 作为平台用户，我希望系统响应迅速且稳定可用，以便流畅完成业务操作。

#### 验收标准

1. WHILE 系统并发请求数不超过正常负载阈值（建议 500 个并发请求/秒）, WHEN 承租人提交房源列表检索请求, THE ApiService SHALL 在 95% 的请求中于 1 秒内返回首屏前 20 条房源结果。
2. IF 任一接口请求处理时间超过 5 秒, THEN THE ApiService SHALL 中止该请求处理、向调用方返回超时错误提示，并在慢请求日志中记录该请求的接口标识与耗时。
3. THE ApiService SHALL 对所有写操作接口提供幂等保障，在幂等键有效期（建议 24 小时）内，重复提交相同幂等键的请求不产生重复业务记录，并返回与首次成功请求一致的结果。
4. IF 后端依赖服务（支付渠道、短信网关、电子签章）在 3 秒内未响应或明确返回不可用, THEN THE ApiService SHALL 返回包含受影响功能名称与建议重试时间的降级提示，并保留用户已提交的数据不丢失。
5. THE ApiService SHALL 在每个自然月内维持不低于 99.9% 的服务可用率（按成功响应请求数占总请求数的比例统计）。

### 需求 26：安全与鉴权

**用户故事：** 作为平台，我希望保护用户数据与接口安全，以便防止未授权访问与数据泄露。

#### 验收标准

1. WHEN 任一客户端携带会话令牌请求受保护接口, THE AuthService SHALL 在 1 秒内完成令牌签名与有效期校验，并对校验通过的请求予以放行。
2. IF 受保护接口请求的会话令牌缺失、签名无效或已过期, THEN THE AuthService SHALL 拒绝该请求、返回 401，并不返回任何受保护资源数据。
3. THE ApiService SHALL 对承租人手机号、身份证号、银行卡号等敏感字段在持久化存储时进行加密存储。
4. WHEN 敏感字段向前端展示或经接口返回, THE ApiService SHALL 对其执行脱敏处理，手机号仅保留前 3 位与后 4 位、身份证号仅保留前 1 位与后 1 位，其余字符以掩码字符替代。
5. WHEN 同一账户在 15 分钟滚动窗口内连续 5 次登录验证失败, THE AuthService SHALL 锁定该账户登录 15 分钟，并在锁定期间拒绝其全部登录请求且返回提示剩余锁定时长的错误信息。
6. THE ApiService SHALL 对全部接口请求记录访问日志，每条日志至少包含请求方标识、接口标识、请求时间戳（精确到秒）与结果状态（成功或失败），并保留访问日志不少于 90 天。
7. THE ApiService SHALL 对全部外部输入执行格式与长度校验，并对数据库查询采用参数化处理，以防止 SQL 注入与跨站脚本攻击。
8. IF 外部输入未通过格式或长度校验, THEN THE ApiService SHALL 拒绝该请求、不执行后续业务处理，并返回指明校验失败原因的错误信息。

### 需求 27：可部署性与交付物

**用户故事：** 作为客户，我希望获得可正常部署运行的完整源码，以便自主部署与二次开发。

#### 验收标准

1. THE Platform 交付物 SHALL 包含小程序端（MiniProgram）、管理后台（AdminPortal）与接口服务（ApiService）三部分可编译/可运行的完整源代码，且不得包含已编译的二进制产物替代源码、不得包含加密或混淆后无法阅读的源文件。
2. THE Platform 交付物 SHALL 包含数据库初始化脚本，该脚本在全新且为空的目标数据库上执行后，SHALL 创建全部业务表结构与系统运行所必需的初始数据（如字典、角色、权限），且重复执行时不产生重复数据或报错。
3. THE Platform 交付物 SHALL 包含示例配置文件，其中以占位符形式列出全部必填配置项（包括数据库连接、第三方支付凭证、对象存储凭证等），每个配置项 SHALL 标注用途说明与取值格式。
4. THE Platform 交付物 SHALL 包含部署文档，该文档 SHALL 列出环境依赖（含运行时及版本号范围）、全部必填配置项、逐步可执行的启动步骤，以及部署后用于验证的核心业务流程检查清单。
5. WHEN 按部署文档在满足其所列环境依赖的服务器上完成部署, THE Platform SHALL 在 5 分钟内成功启动且各服务进程处于运行状态。
6. WHEN 部署完成后执行核心业务流程, THE Platform SHALL 使检索、预约、下单、支付、结算五个流程均可端到端走通并返回成功结果。
7. IF 按部署文档执行任一启动步骤失败或必填配置项缺失, THEN THE Platform SHALL 终止启动并输出指明具体失败原因与缺失配置项名称的错误信息。
8. THE Platform 全部源码、脚本、配置示例与部署文档 SHALL 存放于当前工作区目录内，不依赖工作区目录之外的私有资源。
