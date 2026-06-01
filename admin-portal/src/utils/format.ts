/**
 * 前端纯逻辑工具：脱敏与分页计算。
 *
 * <p>这些纯函数与后端对应逻辑保持语义一致（脱敏规则见需求 26.4；分页 totalPages 见需求 2.2），
 * 由 fast-check 属性测试（任务 20.4）以全量输入驱动校验。</p>
 */

const MASK_CHAR = '*';

/**
 * 通用脱敏：保留前缀 keepPrefix 位与后缀 keepSuffix 位，中间以掩码替代，输出长度与原值一致。
 *
 * <p>当长度不足以容纳前后缀时整串掩码（避免泄露）；{@code null}/{@code undefined} 返回空串。</p>
 *
 * @param value      原始值
 * @param keepPrefix 保留前缀位数（≥0）
 * @param keepSuffix 保留后缀位数（≥0）
 * @returns 脱敏后的字符串，长度与原值一致
 */
export function mask(value: string | null | undefined, keepPrefix: number, keepSuffix: number): string {
  if (value == null) {
    return '';
  }
  const len = value.length;
  if (len === 0) {
    return '';
  }
  if (len <= keepPrefix + keepSuffix) {
    return MASK_CHAR.repeat(len);
  }
  const head = value.slice(0, keepPrefix);
  const tail = value.slice(len - keepSuffix);
  return head + MASK_CHAR.repeat(len - keepPrefix - keepSuffix) + tail;
}

/** 手机号脱敏：保留前 3 后 4（需求 26.4）。 */
export function maskPhone(phone: string | null | undefined): string {
  return mask(phone, 3, 4);
}

/** 身份证号脱敏：保留前 1 后 1（需求 26.4）。 */
export function maskIdCard(idCard: string | null | undefined): string {
  return mask(idCard, 1, 1);
}

/**
 * 计算总页数 = ceil(total / size)；total≤0 返回 0，size 必须 ≥1（需求 2.2）。
 *
 * @param total 总条数
 * @param size  每页条数（≥1）
 * @returns 总页数
 */
export function totalPages(total: number, size: number): number {
  if (size < 1) {
    throw new Error('size 必须 ≥ 1');
  }
  if (total <= 0) {
    return 0;
  }
  return Math.ceil(total / size);
}
