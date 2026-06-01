import type { Directive } from 'vue';
import { useAuthStore } from '@/stores/auth';

/**
 * 权限指令 v-permission="'perm:code'"：当前用户无对应权限码时移除该元素（需求 13.7）。
 *
 * <p>用于按钮级权限控制，例如仅财务管理员可见「确认发放」按钮。</p>
 */
export const permission: Directive<HTMLElement, string> = {
  mounted(el, binding) {
    const auth = useAuthStore();
    const required = binding.value;
    if (required && !auth.has(required)) {
      el.parentNode?.removeChild(el);
    }
  }
};
