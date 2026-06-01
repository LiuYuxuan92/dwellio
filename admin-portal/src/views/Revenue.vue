<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { revenueApi, type RevenueSummary } from '@/api';

/**
 * 收益核算页（需求 23）：按盈利项分类汇总展示（各项之和=总收入）、新增盈利项类别。
 */
const loading = ref(false);
const summary = ref<RevenueSummary>({ byCategory: {}, total: 0 });
const query = reactive({ start: '', end: '' });
const newCategory = ref('');

const categoryRows = computed(() =>
  Object.entries(summary.value.byCategory).map(([category, amount]) => ({ category, amount }))
);

async function load(): Promise<void> {
  loading.value = true;
  try {
    summary.value = await revenueApi.summary({
      start: query.start || undefined,
      end: query.end || undefined
    });
  } finally {
    loading.value = false;
  }
}

async function addCategory(): Promise<void> {
  if (!newCategory.value.trim()) {
    ElMessage.warning('请输入类别名称');
    return;
  }
  await revenueApi.addCategory(newCategory.value.trim());
  ElMessage.success('已新增盈利项类别');
  newCategory.value = '';
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="query">
      <el-form-item label="起">
        <el-date-picker v-model="query.start" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
      </el-form-item>
      <el-form-item label="止">
        <el-date-picker v-model="query.end" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
      </el-form-item>
    </el-form>

    <el-statistic title="周期总收入(元)" :value="summary.total" style="margin-bottom: 16px" />

    <el-table v-loading="loading" :data="categoryRows" border>
      <el-table-column prop="category" label="盈利项类别" />
      <el-table-column prop="amount" label="金额(元)" width="200" />
    </el-table>

    <el-divider />

    <el-form :inline="true">
      <el-form-item label="新增类别">
        <el-input v-model="newCategory" placeholder="如 广告收入" style="width: 200px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="addCategory">新增盈利项类别</el-button>
      </el-form-item>
    </el-form>
  </el-card>
</template>
