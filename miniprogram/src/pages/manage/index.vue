<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { http } from '@/common/request';

/**
 * 业务管理（轻量移动端运营，需求 9/10/12）：账户管理、房源审核、Banner/推荐位入口。
 *
 * <p>移动端只提供轻量操作（审核通过/驳回、禁用/启用），复杂运营仍在 AdminPortal 完成。</p>
 */
interface PendingListing {
  id: number;
  title?: string;
  district?: string;
}

const pending = ref<PendingListing[]>([]);

async function loadPending(): Promise<void> {
  try {
    const result = await http.get<{ records: PendingListing[] }>('/admin/listings/pending', {
      page: 1,
      size: 50
    });
    pending.value = result.records;
  } catch {
    // 无权限或未登录
  }
}

async function approve(id: number): Promise<void> {
  await http.post(`/admin/listings/${id}/approve`);
  uni.showToast({ title: '已通过', icon: 'success' });
  loadPending();
}

function reject(id: number): void {
  uni.showModal({
    title: '驳回房源',
    editable: true,
    placeholderText: '请输入驳回原因（1-500 字）',
    success: async (res) => {
      if (res.confirm && res.content) {
        await http.post(`/admin/listings/${id}/reject`, { reason: res.content });
        uni.showToast({ title: '已驳回', icon: 'success' });
        loadPending();
      }
    }
  });
}

onShow(() => loadPending());
</script>

<template>
  <view class="page">
    <view class="section-title">待审核房源</view>
    <view v-for="l in pending" :key="l.id" class="card">
      <view class="title">{{ l.title || '房源 #' + l.id }}</view>
      <view class="row">{{ l.district }}</view>
      <view class="actions">
        <button size="mini" type="primary" @click="approve(l.id)">通过</button>
        <button size="mini" type="warn" @click="reject(l.id)">驳回</button>
      </view>
    </view>
    <view v-if="pending.length === 0" class="tip">暂无待审核房源</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.section-title { font-size: 30rpx; font-weight: 600; margin: 12rpx 0; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.title { font-size: 28rpx; font-weight: 600; }
.row { color: #909399; font-size: 24rpx; margin: 6rpx 0; }
.actions { display: flex; gap: 12rpx; margin-top: 12rpx; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
