import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios';
import { ElMessage } from 'element-plus';

/**
 * 统一响应包络 {code,message,data,traceId}（与后端 ApiResponse 对应，需求 25.2）。
 */
export interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
  traceId: string;
}

/** 成功业务码。 */
const SUCCESS_CODE = 0;

/** 令牌本地存储键。 */
const TOKEN_KEY = 'rental_admin_token';

/**
 * 生成幂等键（UUID v4 风格），用于写操作请求头 Idempotency-Key（需求 25.3）。
 */
function genIdempotencyKey(): string {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

/** 读取本地令牌。 */
export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

/** 写入本地令牌。 */
export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
}

/** 清除本地令牌。 */
export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
}

/**
 * 共享 ApiService HTTP 客户端。
 *
 * - 基址取环境变量 VITE_API_BASE（默认 /api，由 Vite 代理/反向代理转发后端）；
 * - 请求拦截：注入 Bearer 令牌；对写操作（POST/PUT/DELETE/PATCH）注入 Idempotency-Key；
 * - 响应拦截：解析统一包络，code≠0 抛错并提示；401 清除令牌并跳转登录。
 */
const instance: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000
});

instance.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers = config.headers || {};
    config.headers.Authorization = `Bearer ${token}`;
  }
  const method = (config.method || 'get').toLowerCase();
  if (['post', 'put', 'delete', 'patch'].includes(method)) {
    config.headers = config.headers || {};
    if (!config.headers['Idempotency-Key']) {
      config.headers['Idempotency-Key'] = genIdempotencyKey();
    }
  }
  return config;
});

instance.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    if (status === 401) {
      clearToken();
      if (location.hash !== '#/login') {
        location.hash = '#/login';
      }
      ElMessage.error('登录已过期，请重新登录');
    } else {
      const msg = error?.response?.data?.message || error.message || '请求失败';
      ElMessage.error(msg);
    }
    return Promise.reject(error);
  }
);

/**
 * 发起请求并解包统一响应包络。
 *
 * @param config Axios 请求配置
 * @returns 业务数据 data
 * @throws 当 code≠0 时抛出携带 message 的错误
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const resp = await instance.request<ApiResponse<T>>(config);
  const body = resp.data;
  if (body.code !== SUCCESS_CODE) {
    ElMessage.error(body.message || '业务处理失败');
    throw new Error(body.message || `业务错误码 ${body.code}`);
  }
  return body.data;
}

/** GET 便捷方法。 */
export function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  return request<T>({ url, method: 'get', params });
}

/** POST 便捷方法。 */
export function post<T>(url: string, data?: unknown, params?: Record<string, unknown>): Promise<T> {
  return request<T>({ url, method: 'post', data, params });
}

/** PUT 便捷方法。 */
export function put<T>(url: string, data?: unknown): Promise<T> {
  return request<T>({ url, method: 'put', data });
}

export default instance;
