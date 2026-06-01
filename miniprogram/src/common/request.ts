/**
 * 小程序端共享 ApiService 客户端（封装 uni.request）。
 *
 * <p>与管理后台共享同一套后端契约：统一响应包络 {code,message,data,traceId}、Bearer 令牌注入、
 * 写操作幂等键（需求 25.3）。令牌存于 uni storage。</p>
 */

/** 后端基址（生产部署时替换为实际域名；微信小程序需在后台配置 request 合法域名）。 */
const BASE_URL = 'https://api.rental-platform.example.com';

const TOKEN_KEY = 'rental_mp_token';

interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
  traceId: string;
}

/** 读取令牌。 */
export function getToken(): string {
  return uni.getStorageSync(TOKEN_KEY) || '';
}

/** 写入令牌。 */
export function setToken(token: string): void {
  uni.setStorageSync(TOKEN_KEY, token);
}

/** 清除令牌。 */
export function clearToken(): void {
  uni.removeStorageSync(TOKEN_KEY);
}

/** 生成幂等键。 */
function genIdempotencyKey(): string {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

interface RequestOptions {
  url: string;
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  data?: Record<string, unknown> | unknown;
  params?: Record<string, unknown>;
}

/** 拼接 query 参数。 */
function buildUrl(url: string, params?: Record<string, unknown>): string {
  if (!params) {
    return BASE_URL + url;
  }
  const qs = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null)
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`)
    .join('&');
  return BASE_URL + url + (qs ? `?${qs}` : '');
}

/**
 * 发起请求并解包统一响应包络。
 *
 * @param options 请求选项
 * @returns 业务数据 data
 */
export function request<T>(options: RequestOptions): Promise<T> {
  const method = options.method || 'GET';
  const header: Record<string, string> = { 'Content-Type': 'application/json' };
  const token = getToken();
  if (token) {
    header.Authorization = `Bearer ${token}`;
  }
  if (['POST', 'PUT', 'DELETE'].includes(method)) {
    header['Idempotency-Key'] = genIdempotencyKey();
  }

  return new Promise<T>((resolve, reject) => {
    uni.request({
      url: buildUrl(options.url, options.params),
      method,
      data: options.data as Record<string, unknown>,
      header,
      success: (res) => {
        const status = res.statusCode;
        if (status === 401) {
          clearToken();
          uni.reLaunch({ url: '/pages/user/profile' });
          reject(new Error('登录已过期'));
          return;
        }
        const body = res.data as ApiResponse<T>;
        if (body && body.code === 0) {
          resolve(body.data);
        } else {
          const msg = (body && body.message) || '请求失败';
          uni.showToast({ title: msg, icon: 'none' });
          reject(new Error(msg));
        }
      },
      fail: (err) => {
        uni.showToast({ title: '网络异常', icon: 'none' });
        reject(err);
      }
    });
  });
}

export const http = {
  get: <T>(url: string, params?: Record<string, unknown>) => request<T>({ url, method: 'GET', params }),
  post: <T>(url: string, data?: unknown, params?: Record<string, unknown>) =>
    request<T>({ url, method: 'POST', data, params }),
  put: <T>(url: string, data?: unknown) => request<T>({ url, method: 'PUT', data })
};
