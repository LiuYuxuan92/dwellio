<script setup lang="ts">
import { ref } from 'vue';
import { customerApi } from '@/common/api';

/**
 * 投诉/咨询页（承租人，需求 4.7）：提交投诉工单（内容 1–500 字）。
 */
const content = ref('');
const tenantId = ref<number>(uni.getStorageSync('tenant_id') || 0);

async function submit(): Promise<void> {
  const text = content.value.trim();
  if (!text) {
    uni.showToast({ title: '请输入内容', icon: 'none' });
    return;
  }
  if (text.length > 500) {
    uni.showToast({ title: '内容不得超过 500 字', icon: 'none' });
    return;
  }
  try {
    await customerApi.createTicket(tenantId.value, text);
    uni.showToast({ title: '已提交工单', icon: 'success' });
    content.value = '';
  } catch {
    // 错误已提示
  }
}
</script>

<template>
  <view class="page">
    <textarea v-model="content" class="ta" placeholder="请描述您的问题（1-500 字）" maxlength="500" />
    <view class="count">{{ content.length }}/500</view>
    <button type="primary" @click="submit">提交</button>
  </view>
</template>

<style scoped>
.page { padding: 24rpx; }
.ta { width: 100%; height: 300rpx; background: #fff; border-radius: 12rpx; padding: 20rpx; box-sizing: border-box; }
.count { text-align: right; color: #909399; font-size: 24rpx; margin: 8rpx 0 24rpx; }
</style>
