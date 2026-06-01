<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { userAdminApi, type Tenant } from '@/api';
import { useAuthStore } from '@/stores/auth';

/**
 * 用户管理页（需求 9）：承租人账户分页、禁用/启用、经纪人资质审核入口。
 */
const auth = useAuthStore();
const loading = ref(false);
const rows = ref<Tenant[]>([]);
const total = ref(0);
const query = reactive({ nickname: '', status: '', page: 1, size: 20 });

async function load(): Promise<void> {
  loading.value = true;
  try {
    const result = await userAdminApi.pageTenants({
      nickname: query.nickname || undefined,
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

async function disable(row: Tenant): Promise<void> {
  await ElMessageBox.confirm(`确认禁用账户「${row.nickname || row.id}」？`, '提示', { type: 'warning' });
  await userAdminApi.disableTenant(row.id, auth.userId);
  ElMessage.success('已禁用');
  load();
}

async function enable(row: Tenant): Promise<void> {
  await userAdminApi.enableTenant(row.id, auth.userId);
  ElMessage.success('已启用');
  load();
}

onMounted(load);
</script>

<template>
  <el-card>
    <el-form :inline="true" :model="query">
      <el-form-item label="昵称">
        <el-input v-model="query.nickname" placeholder="昵称模糊" clearable />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 140px">
          <el-option label="正常" value="ACTIVE" />
          <el-option label="已禁用" value="DISABLED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="query.page = 1; load()">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="ID" width="100" />
      <el-table-column prop="nickname" label="昵称" />
      <el-table-column prop="realnameVerified" label="已实名" width="100">
        <template #default="{ row }">{{ row.realnameVerified ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120" />
      <el-table-column label="操作" width="180">
        <template #default="{ row }">
          <el-button v-if="row.status === 'ACTIVE'" link type="danger" @click="disable(row)">禁用</el-button>
          <el-button v-else link type="primary" @click="enable(row)">启用</el-button>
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
