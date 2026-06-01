<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { listingApi, type Listing } from '@/api';

/**
 * 房源审核页（需求 10）：待审核列表、审核通过/驳回/强制下架。
 */
const loading = ref(false);
const rows = ref<Listing[]>([]);
const total = ref(0);
const query = reactive({ page: 1, size: 20 });

async function load(): Promise<void> {
  loading.value = true;
  try {
    const result = await listingApi.pending({ page: query.page, size: query.size });
    rows.value = result.records;
    total.value = result.total;
  } finally {
    loading.value = false;
  }
}

async function approve(row: Listing): Promise<void> {
  await listingApi.approve(row.id);
  ElMessage.success('已通过');
  load();
}

async function reject(row: Listing): Promise<void> {
  const { value } = await ElMessageBox.prompt('请输入驳回原因（1-500 字）', '驳回房源', {
    inputPattern: /^.{1,500}$/,
    inputErrorMessage: '原因须为 1-500 字符'
  });
  await listingApi.reject(row.id, value);
  ElMessage.success('已驳回');
  load();
}

async function forceOffline(row: Listing): Promise<void> {
  const { value } = await ElMessageBox.prompt('请输入强制下架原因（1-500 字）', '强制下架', {
    inputPattern: /^.{1,500}$/,
    inputErrorMessage: '原因须为 1-500 字符'
  });
  await listingApi.forceOffline(row.id, value);
  ElMessage.success('已强制下架');
  load();
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="ID" width="100" />
      <el-table-column prop="title" label="标题" />
      <el-table-column prop="district" label="区域" width="120" />
      <el-table-column prop="price" label="月租(元)" width="120" />
      <el-table-column prop="status" label="状态" width="120" />
      <el-table-column label="操作" width="240">
        <template #default="{ row }">
          <el-button link type="primary" @click="approve(row)">通过</el-button>
          <el-button link type="warning" @click="reject(row)">驳回</el-button>
          <el-button link type="danger" @click="forceOffline(row)">强制下架</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="query.size"
      :current-page="query.page"
      @current-change="(p: number) => { query.page = p; load(); }"
    />
  </el-card>
</template>
