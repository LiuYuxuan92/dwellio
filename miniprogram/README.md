# MiniProgram 小程序端

房屋租赁业务平台小程序端（承租人 / 经纪人 / 业务管理），基于 uni-app（Vue3 语法）编译为微信小程序。

## 技术栈

- uni-app + Vue 3 (`<script setup>`) + TypeScript
- 编译目标：微信小程序（mp-weixin）
- 共享 ApiService 客户端（`src/common/request.ts`）：统一响应包络、Bearer 令牌、写操作幂等键

## 目录结构

```
miniprogram/
├── pages.json          # 页面路由 + TabBar
├── manifest.json       # uni-app 应用配置（需填入微信 appid）
├── src/
│   ├── App.vue / main.ts
│   ├── common/         # request 客户端 + api 接口集合
│   └── pages/
│       ├── index/      # 找房首页（检索）
│       ├── listing/    # 详情、地图找房
│       ├── viewing/    # 预约、我的带看
│       ├── order/      # 支付
│       ├── user/       # 个人中心、收藏
│       ├── customer/   # 投诉/咨询工单
│       ├── agent/      # 经纪人工作台/房源/带看/佣金
│       └── manage/     # 业务管理（轻量运营）
└── package.json
```

## 角色与页面

- **承租人**：找房检索、地图找房、房源详情、预约看房、我的带看、支付、个人中心、收藏、投诉/咨询。
- **经纪人**：工作台（业绩）、房源管理、带看管理（确认/改约/反馈）、佣金明细。
- **业务管理**：轻量房源审核（通过/驳回）等移动端运营操作。

## 本地运行

需使用 HBuilderX 或 uni-app CLI：

```bash
cd miniprogram
npm install
npm run dev:mp-weixin     # 编译到 dist/dev/mp-weixin，用微信开发者工具打开
```

> 部署前需在 `manifest.json` 填入微信小程序 appid，并在微信公众平台配置后端 request 合法域名
> （`src/common/request.ts` 中的 BASE_URL）。

> 说明：本前端工程源码已完整提供；`node_modules`、`dist`、`unpackage` 不纳入版本库。
