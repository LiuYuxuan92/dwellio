<script setup lang="ts">
import { onLaunch } from '@dcloudio/uni-app';

/**
 * 小程序应用入口。启动时可在此触发静默登录等初始化逻辑。
 */
onLaunch(() => {
  // 可在此调用 uni.login 获取 code 后静默换取后端令牌（见 pages/user/profile）。
});
</script>

<template>
  <!-- uni-app 应用根组件，页面由 pages.json 路由驱动 -->
</template>

<style>
page {
  background-color: #f5f7fa;
}
</style>
