<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ledgerApi, type LedgerEntry, type LedgerSummary } from '@/api';

/**
 * 总账管理页（需求 14）：区间分页查询分录、收入/支出/净额合计、冲正操作。
 */
const loading = ref(false);
const rows = ref<LedgerEntry[]>([]);
const total = ref(0);
const summary = ref<LedgerSummary>({ incomeTotal: 0, expenseTotal: 0, net: 0 });
const query = reactive({ start: '', end: '', page: 1, size: 20 });

async function load(): Promise<void> {
  loading.value = true;
  try {
    const params = {
      start: query.start || undefined,
      end: query.end || undefined,
      page: query.page,
      size: query.size
    };
    const [pageResult, sum] = await Promise.all([
      ledgerApi.query(params),
      ledgerApi.summary({ start: params.start, end: params.end })
    ]);
    rows.value = pageResult.records;
    total.value = pageResult.total;
    summary.value = sum;
  } finally {
    loading.value = false;
  }
}

async function reverse(row: LedgerEntry): Promise<void> {
  await ElMessageBox.confirm(`确认冲正分录 #${row.id}？将生成一条金额相反的冲正分录。`, '冲正', {
    type: 'warning'
  });
  await ledgerApi.reverse(row.id);
  ElMessage.success('已冲正');
  load();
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
        <el-button type="primary" @click="query.page = 1; load()">查询</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="16" style="margin-bottom: 16px">
      <el-col :span="8"><el-statistic title="收入合计(元)" :value="summary.incomeTotal" /></el-col>
      <el-col :span="8"><el-statistic title="支出合计(元)" :value="summary.expenseTotal" /></el-col>
      <el-col :span="8"><el-statistic title="净额(元)" :value="summary.net" /></el-col>
    </el-row>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="分录ID" width="100" />
      <el-table-column prop="sourceType" label="来源类型" width="120" />
      <el-table-column prop="sourceId" label="来源单据" width="120" />
      <el-table-column prop="direction" label="方向" width="100" />
      <el-table-column prop="amount" label="金额(元)" width="140" />
      <el-table-column prop="occurredAt" label="发生时间" />
      <el-table-column prop="reversed" label="已冲正" width="90">
        <template #default="{ row }">{{ row.reversed ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button
            v-if="!row.reversed && !row.reversalOf"
            link
            type="warning"
            @click="reverse(row)"
          >
            冲正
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
