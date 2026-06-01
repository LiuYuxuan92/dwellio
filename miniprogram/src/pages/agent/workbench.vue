<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { agentApi } from '@/common/api';

/**
 * 经纪人工作台（需求 5/8）：业绩汇总（待结算/累计已结算佣金）+ 各功能入口。
 */
const agentId = ref<number>(uni.getStorageSync('agent_id') || 0);
const summary = ref<{ pendingTotal: number; settledTotal: number }>({ pendingTotal: 0, settledTotal: 0 });

async function load(): Promise<void> {
  if (!agentId.value) {
    return;
  }
  try {
    summary.value = await agentApi.commissionSummary(agentId.value);
  } catch {
    // 忽略
  }
}

function go(url: string): void {
  uni.navigateTo({ url });
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view class="stat">
      <view class="box">
        <view class="num">¥{{ summary.pendingTotal }}</view>
        <view class="lbl">待结算佣金</view>
      </view>
      <view class="box">
        <view class="num">¥{{ summary.settledTotal }}</view>
        <view class="lbl">累计已结算</view>
      </view>
    </view>
    <view class="menu">
      <view class="item" @click="go('/pages/agent/listings')">我的房源</view>
      <view class="item" @click="go('/pages/agent/viewings')">带看管理</view>
      <view class="item" @click="go('/pages/agent/commissions')">我的佣金</view>
    </view>
  </view>
</template>

<style scoped>
.page { padding: 24rpx; }
.stat { display: flex; gap: 16rpx; }
.box { flex: 1; background: #fff; border-radius: 12rpx; padding: 32rpx; text-align: center; }
.num { font-size: 36rpx; color: #f56c6c; font-weight: 700; }
.lbl { color: #909399; font-size: 24rpx; margin-top: 8rpx; }
.menu { margin-top: 24rpx; background: #fff; border-radius: 12rpx; }
.item { padding: 28rpx; border-bottom: 1rpx solid #f0f0f0; }
</style>
