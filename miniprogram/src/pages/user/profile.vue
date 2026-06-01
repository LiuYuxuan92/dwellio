<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { userApi } from '@/common/api';
import { getToken } from '@/common/request';

/**
 * 个人中心页（承租人，需求 1）：微信登录、资料/实名入口、收藏与咨询入口。
 */
const loggedIn = ref(false);

onShow(() => {
  loggedIn.value = !!getToken();
});

async function wxLogin(): Promise<void> {
  uni.login({
    provider: 'weixin',
    success: async (res) => {
      try {
        const result = await userApi.wxLogin(res.code);
        loggedIn.value = true;
        // 简化：将登录态写入本地（实际应从 profile 取 tenantId）
        uni.setStorageSync('tenant_id', (result.profile as { id?: number })?.id || 0);
        uni.showToast({ title: '登录成功', icon: 'success' });
      } catch {
        // 错误已提示
      }
    },
    fail: () => uni.showToast({ title: '微信登录失败', icon: 'none' })
  });
}

function goFavorites(): void {
  uni.navigateTo({ url: '/pages/user/favorites' });
}

function goTicket(): void {
  uni.navigateTo({ url: '/pages/customer/ticket' });
}

function goAgent(): void {
  uni.navigateTo({ url: '/pages/agent/workbench' });
}
</script>

<template>
  <view class="page">
    <view class="header">
      <button v-if="!loggedIn" type="primary" @click="wxLogin">微信登录</button>
      <view v-else class="welcome">欢迎回来</view>
    </view>

    <view class="menu">
      <view class="item" @click="goFavorites">我的收藏</view>
      <view class="item" @click="goTicket">投诉 / 咨询</view>
      <view class="item" @click="goAgent">经纪人工作台</view>
    </view>
  </view>
</template>

<style scoped>
.page { padding: 24rpx; }
.header { padding: 40rpx; background: #fff; border-radius: 12rpx; text-align: center; }
.welcome { font-size: 32rpx; font-weight: 600; }
.menu { margin-top: 24rpx; background: #fff; border-radius: 12rpx; }
.item { padding: 28rpx; border-bottom: 1rpx solid #f0f0f0; }
</style>
