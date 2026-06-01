import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

/**
 * Vite 构建配置（AdminPortal）。
 *
 * - 别名 @ 指向 src，便于模块引用；
 * - 开发代理：将 /api 前缀转发到后端 ApiService（默认 http://localhost:8080），
 *   避免本地联调跨域。生产部署由 Nginx 等反向代理承担。
 */
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_TARGET || 'http://localhost:8080',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, '')
      }
    }
  }
});
