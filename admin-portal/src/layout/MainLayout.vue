<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

/**
 * 主布局：左侧菜单 + 顶栏 + 内容区。菜单项按当前用户权限过滤展示。
 */
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

interface MenuItem {
  index: string;
  title: string;
  perm?: string;
}

const allMenus: MenuItem[] = [
  { index: '/dashboard', title: '经营概览' },
  { index: '/users', title: '用户管理', perm: 'user:list' },
  { index: '/listings', title: '房源审核', perm: 'listing:audit' },
  { index: '/orders', title: '订单管理', perm: 'order:list' },
  { index: '/contracts', title: '合同管理', perm: 'order:list' },
  { index: '/ledger', title: '总账管理', perm: 'ledger:view' },
  { index: '/settlements', title: '佣金结算', perm: 'settlement:manage' },
  { index: '/analytics', title: '数据统计', perm: 'analytics:view' },
  { index: '/revenue', title: '收益核算', perm: 'revenue:view' },
  { index: '/operation', title: '运营管理', perm: 'operation:manage' }
];

const menus = computed(() => allMenus.filter((m) => !m.perm || auth.has(m.perm)));
const activeIndex = computed(() => route.path);

function onSelect(index: string): void {
  router.push(index);
}

function logout(): void {
  auth.logout();
  router.push('/login');
}
</script>

<template>
  <el-container style="height: 100vh">
    <el-aside width="220px" style="background: #001529">
      <div style="height: 56px; color: #fff; display: flex; align-items: center; justify-content: center; font-size: 16px; font-weight: 600">
        租赁业务平台
      </div>
      <el-menu
        :default-active="activeIndex"
        background-color="#001529"
        text-color="#c0c4cc"
        active-text-color="#409eff"
        @select="onSelect"
      >
        <el-menu-item v-for="m in menus" :key="m.index" :index="m.index">
          {{ m.title }}
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header style="display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #eee">
        <span>房屋租赁业务平台 - 管理后台</span>
        <span>
          <span style="margin-right: 12px">{{ auth.username || '管理员' }}</span>
          <el-button link type="primary" @click="logout">退出</el-button>
        </span>
      </el-header>
      <el-main style="background: #f5f7fa">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>
