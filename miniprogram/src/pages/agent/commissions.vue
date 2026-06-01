<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { agentApi } from '@/common/api';

/**
 * 经纪人佣金明细（需求 8.6）：佣金金额/来源订单/结算状态列表。
 */
const agentId = ref<number>(uni.getStorageSync('agent_id') || 0);

interface Commission {
  id: number;
  orderId: number;
  amount: number;
  status: string;
}

const list = ref<Commission[]>([]);

const statusText: Record<string, string> = {
  PENDING_SETTLE: '待结算',
  SETTLED: '已结算',
  REVERSED: '已冲销'
};

async function load(): Promise<void> {
  if (!agentId.value) {
    return;
  }
  list.value = (await agentApi.commissions(agentId.value)) as Commission[];
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view v-for="c in list" :key="c.id" class="card">
      <view class="row">订单 #{{ c.orderId }}</view>
      <view class="row amount">¥{{ c.amount }}</view>
      <view class="row">{{ statusText[c.status] || c.status }}</view>
    </view>
    <view v-if="list.length === 0" class="tip">暂无佣金记录</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.row { color: #606266; font-size: 26rpx; margin: 6rpx 0; }
.amount { color: #f56c6c; font-size: 30rpx; font-weight: 600; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
