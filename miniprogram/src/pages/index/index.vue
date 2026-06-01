<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { listingApi, type Listing } from '@/common/api';

/**
 * 找房首页（承租人，需求 2）：多条件检索 + 关键字搜索 + 分页，点击进入详情。
 */
const keyword = ref('');
const district = ref('');
const minPrice = ref<number | undefined>(undefined);
const maxPrice = ref<number | undefined>(undefined);
const list = ref<Listing[]>([]);
const page = ref(1);
const total = ref(0);
const loading = ref(false);

async function search(reset = true): Promise<void> {
  if (reset) {
    page.value = 1;
  }
  loading.value = true;
  try {
    const result = await listingApi.search({
      district: district.value || undefined,
      minPrice: minPrice.value,
      maxPrice: maxPrice.value,
      page: page.value,
      size: 20
    });
    list.value = reset ? result.records : [...list.value, ...result.records];
    total.value = result.total;
  } finally {
    loading.value = false;
  }
}

async function searchByKeyword(): Promise<void> {
  if (!keyword.value) {
    search();
    return;
  }
  loading.value = true;
  try {
    const result = await listingApi.keyword(keyword.value, 1, 20);
    list.value = result.records;
    total.value = result.total;
  } finally {
    loading.value = false;
  }
}

function openDetail(id: number): void {
  uni.navigateTo({ url: `/pages/listing/detail?id=${id}` });
}

function openMap(): void {
  uni.navigateTo({ url: '/pages/listing/map' });
}

function loadMore(): void {
  if (list.value.length < total.value) {
    page.value += 1;
    search(false);
  }
}

onShow(() => search());
</script>

<template>
  <view class="page">
    <view class="search-bar">
      <input v-model="keyword" class="kw" placeholder="搜索小区/地址/标题" confirm-type="search" @confirm="searchByKeyword" />
      <button size="mini" type="primary" @click="searchByKeyword">搜索</button>
      <button size="mini" @click="openMap">地图</button>
    </view>

    <view class="filters">
      <input v-model="district" class="f" placeholder="区域" />
      <input v-model.number="minPrice" class="f" type="number" placeholder="最低价" />
      <input v-model.number="maxPrice" class="f" type="number" placeholder="最高价" />
      <button size="mini" type="primary" @click="search()">筛选</button>
    </view>

    <scroll-view scroll-y class="list" @scrolltolower="loadMore">
      <view v-for="item in list" :key="item.id" class="card" @click="openDetail(item.id)">
        <view class="title">{{ item.title || '房源 #' + item.id }}</view>
        <view class="meta">{{ item.district }} · {{ item.layout }} · {{ item.rentType }}</view>
        <view class="price">¥{{ item.price }}/月</view>
      </view>
      <view v-if="loading" class="tip">加载中...</view>
      <view v-else-if="list.length === 0" class="tip">无匹配房源</view>
    </scroll-view>
  </view>
</template>

<style scoped>
.page { padding: 16rpx; }
.search-bar { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.kw { flex: 1; background: #fff; padding: 12rpx; border-radius: 8rpx; }
.filters { display: flex; gap: 8rpx; margin-bottom: 12rpx; }
.filters .f { flex: 1; background: #fff; padding: 10rpx; border-radius: 8rpx; }
.list { height: calc(100vh - 220rpx); }
.card { background: #fff; border-radius: 12rpx; padding: 20rpx; margin-bottom: 12rpx; }
.title { font-size: 30rpx; font-weight: 600; }
.meta { color: #909399; font-size: 24rpx; margin: 8rpx 0; }
.price { color: #f56c6c; font-size: 30rpx; }
.tip { text-align: center; color: #909399; padding: 24rpx; }
</style>
