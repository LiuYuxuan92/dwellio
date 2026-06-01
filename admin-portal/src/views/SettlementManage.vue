<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { settlementApi, type SettlementSheet } from '@/api';

/**
 * 佣金结算页（需求 16）：按周期生成结算单、列表+状态、确认发放（含触发记账）。
 */
const loading = ref(false);
const rows = ref<SettlementSheet[]>([]);
const form = reactive({ period: '', status: '' });

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await settlementApi.list({ status: form.status || undefined });
  } finally {
    loading.value = false;
  }
}

async function generate(): Promise<void> {
  if (!form.period) {
    ElMessage.warning('请输入结算周期，如 2026-01');
    return;
  }
  const sheets = await settlementApi.generate(form.period);
  ElMessage.success(`已生成 ${sheets.length} 张结算单`);
  load();
}

async function payout(row: SettlementSheet): Promise<void> {
  await ElMessageBox.confirm(
    `确认发放结算单 #${row.id}（应结 ${row.totalAmount} 元）？发放将批量结算佣金并记账。`,
    '确认发放',
    { type: 'warning' }
  );
  await settlementApi.payout(row.id);
  ElMessage.success('已发放');
  load();
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="form">
      <el-form-item label="结算周期">
        <el-input v-model="form.period" placeholder="如 2026-01" style="width: 160px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" v-permission="'settlement:manage'" @click="generate">
          按周期生成结算单
        </el-button>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="form.status" placeholder="全部" clearable style="width: 140px">
          <el-option label="待发放" value="PENDING_PAYOUT" />
          <el-option label="已发放" value="PAID_OUT" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="load">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="结算单ID" width="120" />
      <el-table-column prop="agentId" label="经纪人" width="120" />
      <el-table-column prop="period" label="周期" width="140" />
      <el-table-column prop="totalAmount" label="应结金额(元)" width="160" />
      <el-table-column prop="status" label="状态" width="140" />
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING_PAYOUT'"
            link
            type="primary"
            v-permission="'settlement:manage'"
            @click="payout(row)"
          >
            确认发放
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>
