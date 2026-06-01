<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { viewingApi } from '@/common/api';

/**
 * 经纪人带看管理（需求 7）：名下带看列表 + 确认/反馈（成交/未成交）。
 */
const agentId = ref<number>(uni.getStorageSync('agent_id') || 0);

interface Viewing {
  id: number;
  listingId: number;
  expectTime: string;
  status: string;
}

const list = ref<Viewing[]>([]);

const statusText: Record<string, string> = {
  PENDING_CONFIRM: '待确认',
  CONFIRMED: '已确认',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  FOLLOW_UP: '待跟进'
};

async function load(): Promise<void> {
  if (!agentId.value) {
    return;
  }
  const result = await viewingApi.agentList(agentId.value, 1, 50);
  list.value = result.records as Viewing[];
}

async function confirm(id: number): Promise<void> {
  await viewingApi.confirm(id, agentId.value);
  uni.showToast({ title: '已确认', icon: 'success' });
  load();
}

function feedback(id: number, dealt: boolean): void {
  uni.showModal({
    title: dealt ? '成交反馈' : '未成交反馈',
    editable: true,
    placeholderText: '请输入带看反馈（1-1000 字）',
    success: async (res) => {
      if (res.confirm && res.content) {
        await viewingApi.feedback(id, agentId.value, res.content, dealt);
        uni.showToast({ title: '已提交', icon: 'success' });
        load();
      }
    }
  });
}

onShow(() => load());
</script>

<template>
  <view class="page">
    <view v-for="v in list" :key="v.id" class="card">
      <view class="row">房源 #{{ v.listingId }} · {{ statusText[v.status] || v.status }}</view>
      <view class="row">期望时间：{{ v.expectTime }}</view>
      <view class="actions">
        <button v-if="v.status === 'PENDING_CONFIRM'" size="mini" type="primary" @click="confirm(v.id)">确认</button>
        <button v-if="v.status === 'CONFIRMED'" size="mini" type="primary" @click="feedback(v.id, true)">成交</button>
        <button v-if="v.status === 'CONFIRMED'" size="mini" @click="feedback(v.id, false)">未成交</button>
      </view>
    </view>
    <view v-if="list.length === 0" class="tip">暂无带看</view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.row { color: #606266; font-size: 26rpx; margin: 6rpx 0; }
.actions { display: flex; gap: 12rpx; margin-top: 12rpx; }
.tip { text-align: center; color: #909399; padding: 40rpx; }
</style>
