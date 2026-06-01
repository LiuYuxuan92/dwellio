<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { orderApi, type RentalOrder } from '@/api';

/**
 * 订单管理页（需求 11）：按后台标签/经纪人/时间区间筛选分页查询订单。
 */
const loading = ref(false);
const rows = ref<RentalOrder[]>([]);
const total = ref(0);
const query = reactive({ label: '', agentId: undefined as number | undefined, page: 1, size: 20 });

const labelOptions = [
  { label: '待支付', value: 'PENDING_PAYMENT' },
  { label: '已支付', value: 'PAID' },
  { label: '签约中', value: 'SIGNING' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '签约超时', value: 'CONTRACT_TIMEOUT' }
];

async function load(): Promise<void> {
  loading.value = true;
  try {
    const result = await orderApi.adminList({
      label: query.label || undefined,
      agentId: query.agentId,
      page: query.page,
      size: query.size
    });
    rows.value = result.records;
    total.value = result.total;
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="query">
      <el-form-item label="状态">
        <el-select v-model="query.label" placeholder="全部" clearable style="width: 160px">
          <el-option v-for="o in labelOptions" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="经纪人ID">
        <el-input v-model.number="query.agentId" placeholder="经纪人ID" clearable />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="query.page = 1; load()">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="订单ID" width="120" />
      <el-table-column prop="agentId" label="经纪人" width="100" />
      <el-table-column prop="tenantId" label="承租人" width="100" />
      <el-table-column prop="amount" label="成交金额(元)" width="140" />
      <el-table-column prop="status" label="状态" width="140" />
      <el-table-column prop="dealTime" label="成交时间" />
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
