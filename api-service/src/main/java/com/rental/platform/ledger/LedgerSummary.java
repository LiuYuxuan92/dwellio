package com.rental.platform.ledger;

import java.math.BigDecimal;
import java.util.List;

import com.rental.platform.common.util.Money;
import com.rental.platform.ledger.entity.LedgerEntry;

/**
 * 总账区间汇总（收入合计/支出合计/净额），纯计算值对象（需求 14.3，对应 Property 22）。
 *
 * <p>净额恒等式：{@code 净额 = 收入合计 − 支出合计}。本类将聚合逻辑抽取为纯静态方法
 * {@link #of(List)}，不依赖数据库，便于属性测试（Property 22，任务 11.4）以随机分录集合直接驱动。</p>
 *
 * @param incomeTotal  收入合计（保留两位小数）
 * @param expenseTotal 支出合计（保留两位小数）
 * @param net          净额 = 收入合计 − 支出合计
 */
public record LedgerSummary(BigDecimal incomeTotal, BigDecimal expenseTotal, BigDecimal net) {

    /**
     * 由分录集合聚合收入/支出合计与净额（纯函数）。
     *
     * <p>{@link LedgerEntry#DIRECTION_INCOME} 计入收入，{@link LedgerEntry#DIRECTION_EXPENSE} 计入支出；
     * 空集合返回三者均为 {@code 0.00}（需求 14.7）。净额按 {@code 收入 − 支出} 计算并保留两位小数。</p>
     *
     * @param entries 分录集合（{@code null} 视为空）
     * @return 汇总结果（净额恒等于收入合计减支出合计）
     */
    public static LedgerSummary of(List<LedgerEntry> entries) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        if (entries != null) {
            for (LedgerEntry e : entries) {
                if (e == null || e.getAmount() == null) {
                    continue;
                }
                if (LedgerEntry.DIRECTION_INCOME.equals(e.getDirection())) {
                    income = income.add(e.getAmount());
                } else if (LedgerEntry.DIRECTION_EXPENSE.equals(e.getDirection())) {
                    expense = expense.add(e.getAmount());
                }
            }
        }
        BigDecimal incomeRounded = Money.round(income);
        BigDecimal expenseRounded = Money.round(expense);
        BigDecimal net = Money.round(incomeRounded.subtract(expenseRounded));
        return new LedgerSummary(incomeRounded, expenseRounded, net);
    }
}
