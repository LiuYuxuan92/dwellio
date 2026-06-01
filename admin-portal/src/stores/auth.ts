import { defineStore } from 'pinia';
import { post, get } from '@/api/client';
import { clearToken, getToken, setToken } from '@/api/client';

/**
 * 登录响应（后端 AuthService 签发的后台用户令牌 + 权限码集）。
 */
interface LoginResult {
  token: string;
  userId: number;
  username: string;
  permissions: string[];
}

/**
 * 鉴权状态仓库（AuthService 客户端）。
 *
 * <p>持有当前后台用户的令牌、身份与权限码集合，供路由守卫与权限指令使用（需求 13.7/26.2）。
 * 令牌持久化到 localStorage，刷新后从存储恢复。</p>
 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: getToken() || '',
    userId: 0 as number,
    username: '' as string,
    permissions: [] as string[]
  }),
  getters: {
    isAuthenticated: (state) => !!state.token,
    has: (state) => (perm: string) => state.permissions.includes(perm)
  },
  actions: {
    /**
     * 后台用户登录：调用后端鉴权接口，保存令牌与权限。
     *
     * @param username 用户名
     * @param password 密码
     */
    async login(username: string, password: string): Promise<void> {
      const result = await post<LoginResult>('/admin/auth/login', { username, password });
      this.token = result.token;
      this.userId = result.userId;
      this.username = result.username;
      this.permissions = result.permissions || [];
      setToken(result.token);
    },

    /**
     * 拉取当前用户权限（刷新后恢复会话用）。
     */
    async fetchProfile(): Promise<void> {
      if (!this.token) {
        return;
      }
      try {
        const result = await get<LoginResult>('/admin/auth/profile');
        this.userId = result.userId;
        this.username = result.username;
        this.permissions = result.permissions || [];
      } catch {
        this.logout();
      }
    },

    /** 退出登录。 */
    logout(): void {
      this.token = '';
      this.userId = 0;
      this.username = '';
      this.permissions = [];
      clearToken();
    }
  }
});
