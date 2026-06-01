import { describe, it, expect } from 'vitest';
import fc from 'fast-check';
import { mask, maskPhone, maskIdCard, totalPages } from '../format';

/**
 * 前端纯逻辑属性测试（任务 20.4）。
 *
 * 复用后端 Property 5（分页计算）与 Property 39（脱敏）在前端纯逻辑层的等价断言：
 * - Property 39（脱敏，需求 26.4）：输出长度与原值一致；保留位与原值对应；中间为掩码。
 * - Property 5（分页，需求 2.2）：totalPages = ceil(total/size)，且与逐项推导一致。
 *
 * 注：本测试以 fast-check + vitest 运行（需在前端工程安装 devDependencies 后执行）。
 * Validates: Requirements 2.2, 26.4
 */
describe('Property 39: 敏感字段脱敏规则（前端等价）', () => {
  it('脱敏输出长度与原值一致且保留位正确', () => {
    fc.assert(
      fc.property(
        fc.string(),
        fc.nat(5),
        fc.nat(5),
        (value, keepPrefix, keepSuffix) => {
          const masked = mask(value, keepPrefix, keepSuffix);
          // 长度不变
          expect(masked.length).toBe(value.length);
          if (value.length > keepPrefix + keepSuffix) {
            // 前缀/后缀原样保留
            expect(masked.slice(0, keepPrefix)).toBe(value.slice(0, keepPrefix));
            expect(masked.slice(value.length - keepSuffix)).toBe(
              value.slice(value.length - keepSuffix)
            );
          }
        }
      )
    );
  });

  it('手机号脱敏保留前 3 后 4', () => {
    fc.assert(
      fc.property(
        fc.stringMatching(/^1\d{10}$/),
        (phone) => {
          const masked = maskPhone(phone);
          expect(masked.length).toBe(11);
          expect(masked.slice(0, 3)).toBe(phone.slice(0, 3));
          expect(masked.slice(7)).toBe(phone.slice(7));
          expect(masked.slice(3, 7)).toBe('****');
        }
      )
    );
  });

  it('身份证脱敏保留前 1 后 1', () => {
    const idArb = fc.stringMatching(/^\d{17}[0-9X]$/);
    fc.assert(
      fc.property(idArb, (id) => {
        const masked = maskIdCard(id);
        expect(masked.length).toBe(id.length);
        expect(masked[0]).toBe(id[0]);
        expect(masked[id.length - 1]).toBe(id[id.length - 1]);
      })
    );
  });
});

describe('Property 5: 通用分页不变量（前端等价）', () => {
  it('totalPages = ceil(total/size)', () => {
    fc.assert(
      fc.property(
        fc.nat(1_000_000),
        fc.integer({ min: 1, max: 100 }),
        (total, size) => {
          const pages = totalPages(total, size);
          if (total <= 0) {
            expect(pages).toBe(0);
          } else {
            expect(pages).toBe(Math.ceil(total / size));
            // 每页不超过 size、覆盖全部
            expect((pages - 1) * size).toBeLessThan(total);
            expect(pages * size).toBeGreaterThanOrEqual(total);
          }
        }
      )
    );
  });
});
