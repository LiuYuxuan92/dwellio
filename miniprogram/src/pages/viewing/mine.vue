<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { viewingApi } from '@/common/api';

/**
 * 我的带看页（承租人，需求 3.6）：分页展示带看记录及状态，支持取消。
 */
interface Viewing {
  id: number;
  listingId: number;
  expectTime: string;
  status: string;
}

const list = ref<Viewing[]>([]);
const tenantId = ref<number>(uni.getStorageSync('tenant_id') || 0);

const statusText: Record<string, string> = {
  PENDING_CONFIRM: '待确认',
  CONFIRMED: '已确认',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  FOLLOW_UP: '待跟进'
};

async function load(): Promise<void> {
  const result = await viewingApi.mine(tenantId.value, 1, 50);
  list.value = result.records as Viewing[];
}

async function cancel(id: number): Promise<void> {
  await viewingApi.cancel(id, tenantId.value);
  uni.showToast({ title: '已取消', icon: 'success' });
  load();
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view v-for="v in list" :key="v.id" class="card">
      <view class="row">房源 #{{ v.listingId }}</view>
      <view class="row">期望时间：{{ v.expectTime }}</view>
      <view class="row">状态：{{ statusText[v.status] || v.status }}</view>
      <button
        v-if="v.status === 'PENDING_CONFIRM' || v.status === 'CONFIRMED'"
        size="mini"
        type="warn"
        @click="cancel(v.id)"
      >
        取消
      </button>
    </view>
    <view v-if="list.length === 0" class="tip">暂无带看记录</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.row { color: #606266; font-size: 28rpx; margin: 6rpx 0; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
