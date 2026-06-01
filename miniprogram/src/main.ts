import { createSSRApp } from 'vue';
import App from './App.vue';

/**
 * uni-app（Vue3）入口工厂。微信小程序端由该工厂创建应用实例。
 */
export function createApp() {
  const app = createSSRApp(App);
  return { app };
}
