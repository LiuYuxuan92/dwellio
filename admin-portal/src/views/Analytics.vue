<script setup lang="ts">
import { reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { analyticsApi, type StatResult, type StatRow } from '@/api';

/**
 * 数据统计页（需求 15）：时间/区域/经纪人维度查询 + Excel 导出。
 */
const loading = ref(false);
const result = ref<StatResult | null>(null);
const query = reactive({
  dimension: 'time' as 'time' | 'region' | 'agent',
  granularity: 'day',
  start: '',
  end: ''
});

async function run(): Promise<void> {
  if (!query.start || !query.end) {
    ElMessage.warning('请选择起止日期');
    return;
  }
  loading.value = true;
  try {
    if (query.dimension === 'region') {
      result.value = await analyticsApi.byRegion(query.start, query.end);
    } else if (query.dimension === 'agent') {
      result.value = await analyticsApi.byAgent(query.start, query.end);
    } else {
      result.value = await analyticsApi.byTime(query.start, query.end, query.granularity);
    }
  } finally {
    loading.value = false;
  }
}

async function exportExcel(): Promise<void> {
  if (!query.start || !query.end) {
    ElMessage.warning('请先查询');
    return;
  }
  const rows = await analyticsApi.export(query.start, query.end, query.dimension, query.granularity);
  downloadCsv(rows);
  ElMessage.success(`已导出 ${rows.length} 行`);
}

/** 将统计行导出为 CSV（前端简易实现，与查询结果一致）。 */
function downloadCsv(rows: StatRow[]): void {
  const header = '分组,成交量,成交金额,佣金,带看数\n';
  const body = rows
    .map((r) => `${r.groupKey},${r.dealCount},${r.dealAmount},${r.commission},${r.viewings}`)
    .join('\n');
  const blob = new Blob(['\uFEFF' + header + body], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `统计_${query.dimension}_${query.start}_${query.end}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="query">
      <el-form-item label="维度">
        <el-select v-model="query.dimension" style="width: 130px">
          <el-option label="时间" value="time" />
          <el-option label="区域" value="region" />
          <el-option label="经纪人" value="agent" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="query.dimension === 'time'" label="粒度">
        <el-select v-model="query.granularity" style="width: 110px">
          <el-option label="日" value="day" />
          <el-option label="周" value="week" />
          <el-option label="月" value="month" />
        </el-select>
      </el-form-item>
      <el-form-item label="起">
        <el-date-picker v-model="query.start" type="date" value-format="YYYY-MM-DD" />
      </el-form-item>
      <el-form-item label="止">
        <el-date-picker v-model="query.end" type="date" value-format="YYYY-MM-DD" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="run">查询</el-button>
        <el-button @click="exportExcel">导出</el-button>
      </el-form-item>
    </el-form>

    <template v-if="result">
      <el-row :gutter="16" style="margin-bottom: 16px">
        <el-col :span="8"><el-statistic title="总成交量" :value="result.totalDealCount" /></el-col>
        <el-col :span="8"><el-statistic title="总成交金额(元)" :value="result.totalDealAmount" /></el-col>
        <el-col :span="8"><el-statistic title="总佣金(元)" :value="result.totalCommission" /></el-col>
      </el-row>

      <el-table v-loading="loading" :data="result.rows" border>
        <el-table-column prop="groupKey" label="分组" />
        <el-table-column prop="dealCount" label="成交量" width="120" />
        <el-table-column prop="dealAmount" label="成交金额(元)" width="160" />
        <el-table-column prop="commission" label="佣金(元)" width="140" />
        <el-table-column prop="viewings" label="带看数" width="120" />
      </el-table>
    </template>
  </el-card>
</template>
