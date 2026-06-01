<script setup lang="ts">
import { ref } from 'vue';
import { onLoad } from '@dcloudio/uni-app';
import { payApi } from '@/common/api';

/**
 * 支付页（承租人，需求 4.1）：对待支付订单生成预支付参数并调起微信支付。
 */
const orderId = ref(0);
const amount = ref(0);

onLoad((options) => {
  orderId.value = Number(options?.orderId || 0);
  amount.value = Number(options?.amount || 0);
});

async function pay(): Promise<void> {
  try {
    const prepay = (await payApi.prepay(orderId.value, amount.value)) as {
      platformNo: string;
      prepayParams: string;
    };
    // 真实环境：解析 prepayParams 调起 uni.requestPayment。此处为对接占位。
    uni.showModal({
      title: '调起支付',
      content: `平台流水号：${prepay.platformNo}`,
      showCancel: false
    });
  } catch {
    // 错误已提示
  }
}
</script>

<template>
  <view class="page">
    <view class="amount">应付金额：¥{{ amount }}</view>
    <view class="row">订单号：{{ orderId }}</view>
    <button type="primary" class="pay" @click="pay">立即支付</button>
  </view>
</template>

<style scoped>
.page { padding: 40rpx; }
.amount { font-size: 40rpx; color: #f56c6c; font-weight: 700; }
.row { color: #606266; margin: 16rpx 0; }
.pay { margin-top: 60rpx; }
</style>
