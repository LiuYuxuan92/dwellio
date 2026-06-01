import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import App from './App.vue';
import router from './router';
import { permission } from './directives/permission';

/**
 * AdminPortal 应用入口：装配 Pinia、Vue Router、Element Plus（中文语言包）与权限指令。
 */
const app = createApp(App);
app.use(createPinia());
app.use(router);
app.use(ElementPlus, { locale: zhCn });
app.directive('permission', permission);
app.mount('#app');
