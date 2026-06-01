import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

/**
 * 路由表。除登录页外均需登录；带 meta.perm 的路由需对应权限码（需求 13.7）。
 */
const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/Login.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('@/layout/MainLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '经营概览' }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('@/views/UserManage.vue'),
        meta: { title: '用户管理', perm: 'user:list' }
      },
      {
        path: 'listings',
        name: 'listings',
        component: () => import('@/views/ListingReview.vue'),
        meta: { title: '房源审核', perm: 'listing:audit' }
      },
      {
        path: 'orders',
        name: 'orders',
        component: () => import('@/views/OrderManage.vue'),
        meta: { title: '订单管理', perm: 'order:list' }
      },
      {
        path: 'contracts',
        name: 'contracts',
        component: () => import('@/views/ContractManage.vue'),
        meta: { title: '合同管理', perm: 'order:list' }
      },
      {
        path: 'ledger',
        name: 'ledger',
        component: () => import('@/views/LedgerManage.vue'),
        meta: { title: '总账管理', perm: 'ledger:view' }
      },
      {
        path: 'settlements',
        name: 'settlements',
        component: () => import('@/views/SettlementManage.vue'),
        meta: { title: '佣金结算', perm: 'settlement:manage' }
      },
      {
        path: 'analytics',
        name: 'analytics',
        component: () => import('@/views/Analytics.vue'),
        meta: { title: '数据统计', perm: 'analytics:view' }
      },
      {
        path: 'revenue',
        name: 'revenue',
        component: () => import('@/views/Revenue.vue'),
        meta: { title: '收益核算', perm: 'revenue:view' }
      },
      {
        path: 'operation',
        name: 'operation',
        component: () => import('@/views/Operation.vue'),
        meta: { title: '运营管理', perm: 'operation:manage' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
];

const router = createRouter({
  history: createWebHashHistory(),
  routes
});

/**
 * 全局前置守卫：未登录跳登录页；已登录但缺少所需权限码时拦截（需求 13.7）。
 */
router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public) {
    return true;
  }
  if (!auth.isAuthenticated) {
    return { name: 'login' };
  }
  if (auth.permissions.length === 0) {
    await auth.fetchProfile();
  }
  const perm = to.meta.perm as string | undefined;
  if (perm && !auth.has(perm)) {
    return { name: 'dashboard' };
  }
  return true;
});

export default router;
