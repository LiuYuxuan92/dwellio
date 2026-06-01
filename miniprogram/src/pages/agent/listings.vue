<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { agentApi, type Listing } from '@/common/api';

/**
 * 经纪人房源管理（需求 6）：本人房源列表 + 下架。
 */
const agentId = ref<number>(uni.getStorageSync('agent_id') || 0);
const list = ref<Listing[]>([]);

const statusText: Record<string, string> = {
  PENDING_AUDIT: '待审核',
  ON_RENT: '在租',
  REJECTED: '已驳回',
  OFFLINE: '已下架'
};

async function load(): Promise<void> {
  if (!agentId.value) {
    return;
  }
  const result = await agentApi.myListings(agentId.value, 1, 50);
  list.value = result.records;
}

async function offline(id: number): Promise<void> {
  await agentApi.offlineListing(id, agentId.value);
  uni.showToast({ title: '已下架', icon: 'success' });
  load();
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view v-for="l in list" :key="l.id" class="card">
      <view class="title">{{ l.title || '房源 #' + l.id }}</view>
      <view class="row">¥{{ l.price }}/月 · {{ statusText[l.status] || l.status }}</view>
      <button v-if="l.status === 'ON_RENT'" size="mini" type="warn" @click="offline(l.id)">下架</button>
    </view>
    <view v-if="list.length === 0" class="tip">暂无房源</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.title { font-size: 30rpx; font-weight: 600; }
.row { color: #606266; font-size: 26rpx; margin: 8rpx 0; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
