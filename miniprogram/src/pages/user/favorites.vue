<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { userApi } from '@/common/api';

/**
 * 我的收藏页（承租人，需求 1.7/1.8）：分页展示收藏房源，支持取消收藏。
 */
interface Fav {
  id: number;
  listingId: number;
}

const list = ref<Fav[]>([]);
const tenantId = ref<number>(uni.getStorageSync('tenant_id') || 0);

async function load(): Promise<void> {
  const result = await userApi.favorites(tenantId.value, 1, 50);
  list.value = result.records as Fav[];
}

async function remove(listingId: number): Promise<void> {
  await userApi.removeFavorite(listingId);
  uni.showToast({ title: '已取消收藏', icon: 'success' });
  load();
}

function openDetail(listingId: number): void {
  uni.navigateTo({ url: `/pages/listing/detail?id=${listingId}` });
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view v-for="f in list" :key="f.id" class="card">
      <view @click="openDetail(f.listingId)">房源 #{{ f.listingId }}</view>
      <button size="mini" type="warn" @click="remove(f.listingId)">取消收藏</button>
    </view>
    <view v-if="list.length === 0" class="tip">暂无收藏</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; display: flex; justify-content: space-between; align-items: center; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
