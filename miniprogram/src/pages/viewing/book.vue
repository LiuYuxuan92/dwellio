<script setup lang="ts">
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { viewingApi } from '@/common/api';

/**
 * 预约看房页（承租人，需求 3.1/3.2）：选择期望时间（须 > 现在且 ≤30 天）提交预约。
 */
const listingId = ref(0);
const expectDate = ref('');
const expectTime = ref('');
const tenantId = ref<number>(uni.getStorageSync('tenant_id') || 0);

onLoad((options) => {
  listingId.value = Number(options?.listingId || 0);
});

async function submit(): Promise<void> {
  if (!expectDate.value || !expectTime.value) {
    uni.showToast({ title: '请选择看房时间', icon: 'none' });
    return;
  }
  const expect = `${expectDate.value}T${expectTime.value}:00`;
  try {
    await viewingApi.reserve(tenantId.value, listingId.value, expect);
    uni.showToast({ title: '预约成功', icon: 'success' });
    setTimeout(() => uni.redirectTo({ url: '/pages/viewing/mine' }), 800);
  } catch {
    // 错误已在 request 层提示
  }
}
</script>

<template>
  <view class="page">
    <view class="label">期望看房日期</view>
    <picker mode="date" :value="expectDate" @change="(e: any) => (expectDate = e.detail.value)">
      <view class="picker">{{ expectDate || '请选择日期' }}</view>
    </picker>

    <view class="label">期望看房时间</view>
    <picker mode="time" :value="expectTime" @change="(e: any) => (expectTime = e.detail.value)">
      <view class="picker">{{ expectTime || '请选择时间' }}</view>
    </picker>

    <button type="primary" class="submit" @click="submit">提交预约</button>
    <view class="tip">看房时间须晚于当前且不超过 30 天</view>
  </view>
</template>

<style scoped>
.page { padding: 24rpx; }
.label { margin: 20rpx 0 8rpx; color: #606266; }
.picker { background: #fff; padding: 20rpx; border-radius: 8rpx; }
.submit { margin-top: 40rpx; }
.tip { color: #909399; font-size: 24rpx; margin-top: 16rpx; text-align: center; }
</style>
