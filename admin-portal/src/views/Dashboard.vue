<script setup lang="ts">
import { onMounted, onBeforeUnmount, reactive, ref, nextTick } from 'vue';
import * as echarts from 'echarts';
import { analyticsApi, revenueApi } from '@/api';

/**
 * 经营概览看板（VisualizationService，需求 17）。
 *
 * <p>包含成交金额趋势、佣金趋势与盈利项占比三类图表；调整时间区间后基于 AnalyticsService 重新加载刷新；
 * 加载中显示 loading，空区间显示空状态，加载失败显示重试并保留上次数据（需求 17.1–17.6）。
 * 图表数值直接来自 AnalyticsService/RevenueService 返回值，确保与统计数值完全相等（需求 17.3）。</p>
 */
const range = reactive({ start: '', end: '' });
const loading = ref(false);
const failed = ref(false);
const empty = ref(false);

let trendChart: echarts.ECharts | null = null;
let commissionChart: echarts.ECharts | null = null;
let revenuePieChart: echarts.ECharts | null = null;
const trendRef = ref<HTMLDivElement>();
const commissionRef = ref<HTMLDivElement>();
const revenuePieRef = ref<HTMLDivElement>();

function defaultRange(): void {
  const end = new Date();
  const start = new Date();
  start.setDate(start.getDate() - 30);
  range.start = start.toISOString().slice(0, 10);
  range.end = end.toISOString().slice(0, 10);
}

async function load(): Promise<void> {
  if (!range.start || !range.end) {
    return;
  }
  loading.value = true;
  failed.value = false;
  try {
    const [timeStat, revenue] = await Promise.all([
      analyticsApi.byTime(range.start, range.end, 'day'),
      revenueApi.summary({ start: range.start + 'T00:00:00', end: range.end + 'T23:59:59' })
    ]);
    empty.value = timeStat.rows.length === 0 && timeStat.totalDealCount === 0;
    await nextTick();
    renderTrend(timeStat.rows.map((r) => r.groupKey), timeStat.rows.map((r) => r.dealAmount));
    renderCommission(timeStat.rows.map((r) => r.groupKey), timeStat.rows.map((r) => r.commission));
    renderRevenuePie(revenue.byCategory);
  } catch {
    // 需求 17.6：加载失败保留上次数据并提供重试
    failed.value = true;
  } finally {
    loading.value = false;
  }
}

function renderTrend(labels: string[], values: number[]): void {
  if (!trendRef.value) return;
  trendChart = trendChart || echarts.init(trendRef.value);
  trendChart.setOption({
    title: { text: '成交金额趋势(元)' },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: labels },
    yAxis: { type: 'value' },
    series: [{ type: 'line', smooth: true, data: values, areaStyle: {} }]
  });
}

function renderCommission(labels: string[], values: number[]): void {
  if (!commissionRef.value) return;
  commissionChart = commissionChart || echarts.init(commissionRef.value);
  commissionChart.setOption({
    title: { text: '佣金趋势(元)' },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: labels },
    yAxis: { type: 'value' },
    series: [{ type: 'bar', data: values }]
  });
}

function renderRevenuePie(byCategory: Record<string, number>): void {
  if (!revenuePieRef.value) return;
  revenuePieChart = revenuePieChart || echarts.init(revenuePieRef.value);
  const data = Object.entries(byCategory).map(([name, value]) => ({ name, value }));
  revenuePieChart.setOption({
    title: { text: '盈利项占比' },
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    series: [{ type: 'pie', radius: '60%', data }]
  });
}

function onResize(): void {
  trendChart?.resize();
  commissionChart?.resize();
  revenuePieChart?.resize();
}

onMounted(() => {
  defaultRange();
  load();
  window.addEventListener('resize', onResize);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize);
  trendChart?.dispose();
  commissionChart?.dispose();
  revenuePieChart?.dispose();
});
</script>

<template>
  <div>
    <el-card style="margin-bottom: 16px">
      <el-form :inline="true">
        <el-form-item label="起">
          <el-date-picker v-model="range.start" type="date" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="止">
          <el-date-picker v-model="range.end" type="date" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">刷新</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="failed" type="error" title="加载失败，已保留上次数据" show-icon>
        <el-button link type="primary" @click="load">重试</el-button>
      </el-alert>
      <el-empty v-if="empty" description="所选区间内无业务数据" />
    </el-card>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-card v-loading="loading">
          <div ref="trendRef" style="height: 320px"></div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card v-loading="loading">
          <div ref="commissionRef" style="height: 320px"></div>
        </el-card>
      </el-col>
    </el-row>
    <el-row style="margin-top: 16px">
      <el-col :span="12">
        <el-card v-loading="loading">
          <div ref="revenuePieRef" style="height: 320px"></div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>
