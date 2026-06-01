<script setup lang="ts">
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { listingApi, userApi, type Listing } from '@/common/api';

/**
 * 房源详情页（承租人，需求 2.4/2.5）：展示在租房源详情，提供收藏与预约入口。
 */
const listing = ref<Listing | null>(null);
const listingId = ref(0);

onLoad((options) => {
  listingId.value = Number(options?.id || 0);
  load();
});

async function load(): Promise<void> {
  try {
    listing.value = await listingApi.detail(listingId.value);
  } catch {
    uni.showToast({ title: '房源不可用', icon: 'none' });
  }
}

async function favorite(): Promise<void> {
  await userApi.addFavorite(listingId.value);
  uni.showToast({ title: '已收藏', icon: 'success' });
}

function book(): void {
  uni.navigateTo({ url: `/pages/viewing/book?listingId=${listingId.value}` });
}
</script>

<template>
  <view class="page" v-if="listing">
    <view class="title">{{ listing.title || '房源 #' + listing.id }}</view>
    <view class="price">¥{{ listing.price }}/月</view>
    <view class="row">区域：{{ listing.district }}</view>
    <view class="row">地址：{{ listing.address }}</view>
    <view class="row">户型：{{ listing.layout }}</view>
    <view class="row">租赁类型：{{ listing.rentType }}</view>

    <view class="actions">
      <button @click="favorite">收藏</button>
      <button type="primary" @click="book">预约看房</button>
    </view>
  </view>
  <view v-else class="page tip">房源不可用</view>
</template>

<style scoped>
.page { padding: 24rpx; }
.title { font-size: 36rpx; font-weight: 700; }
.price { color: #f56c6c; font-size: 34rpx; margin: 12rpx 0; }
.row { color: #606266; font-size: 28rpx; margin: 8rpx 0; }
.actions { display: flex; gap: 16rpx; margin-top: 32rpx; }
.actions button { flex: 1; }
.tip { text-align: center; color: #909399; }
</style>
