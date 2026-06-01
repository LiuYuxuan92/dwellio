<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { operationApi, type Banner } from '@/api';

/**
 * 运营管理页（需求 12）：Banner 发布/下线、当前生效 Banner 列表、推荐位设置。
 */
const loading = ref(false);
const banners = ref<Banner[]>([]);
const form = reactive({ imageUrl: '', link: '', startTime: '', endTime: '' });
const featured = reactive({ listingId: undefined as number | undefined, order: 1 });

async function loadBanners(): Promise<void> {
  loading.value = true;
  try {
    banners.value = await operationApi.activeBanners();
  } finally {
    loading.value = false;
  }
}

async function publish(): Promise<void> {
  if (!form.imageUrl || !form.link || !form.startTime || !form.endTime) {
    ElMessage.warning('请完整填写 Banner 信息');
    return;
  }
  await operationApi.publishBanner({ ...form });
  ElMessage.success('已发布 Banner');
  loadBanners();
}

async function offline(row: Banner): Promise<void> {
  await operationApi.offlineBanner(row.id);
  ElMessage.success('已下线');
  loadBanners();
}

async function setFeatured(): Promise<void> {
  if (!featured.listingId) {
    ElMessage.warning('请输入房源ID');
    return;
  }
  await operationApi.setFeatured(featured.listingId, featured.order);
  ElMessage.success('已设为推荐');
}

onMounted(loadBanners);
</script>

<template>
  <div>
    <el-card style="margin-bottom: 16px">
      <template #header>发布 Banner</template>
      <el-form :inline="true" :model="form">
        <el-form-item label="图片URL">
          <el-input v-model="form.imageUrl" style="width: 200px" />
        </el-form-item>
        <el-form-item label="链接">
          <el-input v-model="form.link" style="width: 200px" />
        </el-form-item>
        <el-form-item label="开始">
          <el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="结束">
          <el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" v-permission="'operation:manage'" @click="publish">发布</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card style="margin-bottom: 16px">
      <template #header>当前生效 Banner</template>
      <el-table v-loading="loading" :data="banners" border>
        <el-table-column prop="id" label="ID" width="100" />
        <el-table-column prop="imageUrl" label="图片" />
        <el-table-column prop="status" label="状态" width="120" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="danger" @click="offline(row)">下线</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card>
      <template #header>推荐位设置</template>
      <el-form :inline="true" :model="featured">
        <el-form-item label="房源ID">
          <el-input v-model.number="featured.listingId" style="width: 160px" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="featured.order" :min="1" :max="20" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" v-permission="'operation:manage'" @click="setFeatured">
            设为推荐
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>
