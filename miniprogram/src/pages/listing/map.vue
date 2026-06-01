<script setup lang="ts">
import { ref } from 'vue';
import { onShow } from '@dcloudio/uni-app';
import { listingApi } from '@/common/api';

/**
 * 地图找房页（承租人，需求 2.6）：拉取当前视野范围内在租房源坐标点（≤500），用 map 组件标注。
 */
interface MapPoint {
  id: number;
  lng: number;
  lat: number;
  title?: string;
  price?: number;
}

const markers = ref<Array<{ id: number; longitude: number; latitude: number; title: string }>>([]);
const center = ref({ longitude: 116.4, latitude: 39.9 });

async function loadViewport(): Promise<void> {
  // 简化：以当前中心 ±0.1 度为视野范围
  const points = (await listingApi.map({
    minLng: center.value.longitude - 0.1,
    maxLng: center.value.longitude + 0.1,
    minLat: center.value.latitude - 0.1,
    maxLat: center.value.latitude + 0.1
  })) as MapPoint[];
  markers.value = points.map((p) => ({
    id: p.id,
    longitude: p.lng,
    latitude: p.lat,
    title: `${p.title || ''} ¥${p.price ?? ''}`
  }));
}

function onMarkerTap(e: { detail: { markerId: number } }): void {
  uni.navigateTo({ url: `/pages/listing/detail?id=${e.detail.markerId}` });
}

onShow(() => loadViewport());
</script>

<template>
  <view class="page">
    <map
      class="map"
      :longitude="center.longitude"
      :latitude="center.latitude"
      :markers="markers"
      :scale="13"
      @markertap="onMarkerTap"
    />
  </view>
</template>

<style scoped>
.page { height: 100vh; }
.map { width: 100%; height: 100%; }
</style>
