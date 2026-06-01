# AdminPortal 管理后台

房屋租赁业务平台管理后台（运营 / 财务 / 超管），基于 Vue 3 + TypeScript + Vite + Element Plus + ECharts。

## 技术栈

- Vue 3 (`<script setup>`) + TypeScript
- Vite 5 构建
- Element Plus UI（中文语言包）
- Pinia 状态管理（鉴权/权限）
- Vue Router（hash 模式，RBAC 路由守卫）
- ECharts 数据可视化
- 测试：Vitest + fast-check（前端纯逻辑属性测试）

## 目录结构

```
admin-portal/
├── src/
│   ├── api/            # 共享 ApiService 客户端（统一响应包络、令牌注入、幂等键）与各域接口
│   ├── stores/         # Pinia（auth 鉴权/权限）
│   ├── router/         # 路由 + RBAC 守卫
│   ├── directives/     # v-permission 按钮级权限指令
│   ├── layout/         # 主布局（菜单按权限过滤）
│   ├── views/          # 各业务页面
│   └── utils/          # 纯逻辑工具（脱敏/分页）+ 属性测试
├── vite.config.ts      # 含 /api → 后端的开发代理
└── package.json
```

## 本地运行

```bash
cd admin-portal
npm install
npm run dev          # 启动开发服务器（默认 http://localhost:5173）
```

开发态通过 Vite 代理把 `/api/**` 转发到后端 ApiService（默认 `http://localhost:8080`，
可用环境变量 `VITE_API_TARGET` 覆盖）。

## 构建与测试

```bash
npm run build        # 类型检查 + 生产构建（输出 dist/）
npm run test         # 运行前端属性测试（脱敏/分页）
```

## 与后端对接

- 所有请求经 `src/api/client.ts` 统一处理：注入 `Authorization: Bearer <token>`、为写操作注入
  `Idempotency-Key`、解包 `{code,message,data,traceId}` 响应包络、401 自动跳登录。
- 接口路径与后端控制器一一对应（见 `src/api/index.ts`）。

> 说明：本前端工程的源码已完整提供；`node_modules` 与构建产物不纳入版本库，需 `npm install` 后运行。
