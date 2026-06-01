<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { contractApi, type Contract } from '@/api';

/**
 * 合同管理页（需求 11.5/20.6）：按签署状态分页列表，已归档合同查看/下载。
 */
const loading = ref(false);
const rows = ref<Contract[]>([]);
const total = ref(0);
const query = reactive({ status: '', page: 1, size: 20 });

const statusOptions = [
  { label: '待签署', value: 'PENDING_SIGN' },
  { label: '已签署', value: 'SIGNED' },
  { label: '已生效', value: 'EFFECTIVE' },
  { label: '已归档', value: 'ARCHIVED' },
  { label: '已失效', value: 'EXPIRED' }
];

async function load(): Promise<void> {
  loading.value = true;
  try {
    const result = await contractApi.list({
      status: query.status || undefined,
      page: query.page,
      size: query.size
    });
    rows.value = result.records;
    total.value = result.total;
  } finally {
    loading.value = false;
  }
}

async function download(row: Contract): Promise<void> {
  const url = await contractApi.download(row.id);
  window.open(url, '_blank');
  ElMessage.success('已打开合同文件');
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="query">
      <el-form-item label="签署状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 160px">
          <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="query.page = 1; load()">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="合同ID" width="120" />
      <el-table-column prop="orderId" label="订单ID" width="120" />
      <el-table-column prop="status" label="状态" width="140" />
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <el-button v-if="row.status === 'ARCHIVED'" link type="primary" @click="download(row)">
            查看/下载
          </el-button>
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
