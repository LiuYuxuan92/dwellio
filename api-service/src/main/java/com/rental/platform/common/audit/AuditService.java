package com.rental.platform.common.audit;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rental.platform.common.config.PlatformTimeConfig;
import com.rental.platform.common.entity.AuditLog;
import com.rental.platform.common.mapper.AuditLogMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * 只追加（append-only）审计组件。
 *
 * <p>为账户状态变更（需求 9.8）、权限变更（需求 13.5）与订单状态流转（需求 21.7）等事件提供
 * 统一、可复用的审计写入与查询能力。每条审计记录包含<b>四要素</b>：操作人标识、操作时间
 * （精确到秒）、变更前状态与变更后状态（另含 {@code action}/{@code target} 作为分类与定位元数据）。</p>
 *
 * <h2>append-only 契约（重要）</h2>
 * <p>本服务<b>仅暴露</b>追加方法 {@link #append} 与只读查询方法
 * （{@link #findByTarget}/{@link #findByOperator}/{@link #findByTimeRange}），
 * <b>不提供任何修改（UPDATE）或删除（DELETE）</b>接口。审计记录一经写入即不可被修改或删除。</p>
 * <p>由于在无数据库的单元/属性测试中无法在运行时证明"底层不存在物理删除"，该不变量在 API 层
 * 以"无修改/删除方法"强制约束（可由 {@link com.rental.platform.common.mapper.AuditLogMapper} 仅被本服务
 * 以 insert/select 方式调用保证），并约定在部署阶段通过数据库触发器或回收审计表的 UPDATE/DELETE
 * 授权进一步加固（按约定 + 部署强化）。</p>
 *
 * <h2>可测试性</h2>
 * <p>"构造一条含四要素且时间精确到秒的审计记录"这一核心逻辑被抽取为<b>纯静态工厂</b>
 * {@link #build}，不依赖任何数据库或 Spring 容器，便于属性测试（任务 3.9 / Property 18）验证
 * 四要素完整性与"精确到秒"不变量。实际落库通过 {@link AuditLogMapper#insert} 完成。</p>
 */
@Service
public class AuditService {

    private final AuditLogMapper auditLogMapper;

    /** 时间源：默认使用平台统一时区的系统时钟；测试可注入固定 {@link Clock} 以确定性断言。 */
    private final Clock clock;

    /**
     * 生产环境构造器：使用平台统一时区（{@link PlatformTimeConfig#ZONE}）的系统时钟。
     *
     * @param auditLogMapper 审计日志 Mapper
     */
    public AuditService(AuditLogMapper auditLogMapper) {
        this(auditLogMapper, Clock.system(PlatformTimeConfig.ZONE));
    }

    /**
     * 测试/可控时间源构造器（包级可见）。
     *
     * @param auditLogMapper 审计日志 Mapper
     * @param clock          时间源
     */
    AuditService(AuditLogMapper auditLogMapper, Clock clock) {
        this.auditLogMapper = Objects.requireNonNull(auditLogMapper, "auditLogMapper 不能为空");
        this.clock = Objects.requireNonNull(clock, "clock 不能为空");
    }

    /**
     * 追加一条审计记录（append-only 写入）。
     *
     * <p>操作时间取当前时刻并截断至秒（需求 9.8/13.5/21.7 要求"精确到秒"）；记录经
     * {@link AuditLogMapper#insert} 落库后返回（含生成的主键）。本方法是本组件唯一的写入入口，
     * 不存在任何更新或删除的对应方法。</p>
     *
     * @param operatorId  操作人标识，不能为 {@code null}
     * @param action      操作类型，不能为空白（推荐取 {@link AuditAction} 常量）
     * @param target      操作对象标识，不能为空白
     * @param beforeState 变更前状态，不能为 {@code null}（无前序状态时由调用方传入显式占位值）
     * @param afterState  变更后状态，不能为 {@code null}
     * @return 已写入的审计记录
     * @throws IllegalArgumentException 当任一必填要素缺失时
     */
    @Transactional
    public AuditLog append(Long operatorId, String action, String target,
                           String beforeState, String afterState) {
        AuditLog log = build(operatorId, action, target, beforeState, afterState, clock);
        auditLogMapper.insert(log);
        return log;
    }

    /**
     * 纯工厂：依据当前时钟构造一条审计记录（不落库），操作时间精确到秒。
     *
     * @param operatorId  操作人标识
     * @param action      操作类型
     * @param target      操作对象标识
     * @param beforeState 变更前状态
     * @param afterState  变更后状态
     * @param clock       时间源
     * @return 构造完成的审计记录（未持久化、无主键）
     * @throws IllegalArgumentException 当任一必填要素缺失时
     */
    public static AuditLog build(Long operatorId, String action, String target,
                                 String beforeState, String afterState, Clock clock) {
        Objects.requireNonNull(clock, "clock 不能为空");
        return build(operatorId, action, target, beforeState, afterState, LocalDateTime.now(clock));
    }

    /**
     * 纯工厂：依据给定时间构造一条审计记录（不落库），操作时间将被<b>截断至秒</b>。
     *
     * <p>此方法不依赖数据库或 Spring 容器，是审计四要素完整性与"精确到秒"不变量的唯一构造点，
     * 供属性测试（Property 18）直接验证。</p>
     *
     * @param operatorId  操作人标识，不能为 {@code null}
     * @param action      操作类型，不能为空白
     * @param target      操作对象标识，不能为空白
     * @param beforeState 变更前状态，不能为 {@code null}
     * @param afterState  变更后状态，不能为 {@code null}
     * @param opTime      操作时间，不能为 {@code null}（将截断到秒精度）
     * @return 构造完成的审计记录（未持久化、无主键）
     * @throws IllegalArgumentException 当任一必填要素缺失时
     */
    public static AuditLog build(Long operatorId, String action, String target,
                                 String beforeState, String afterState, LocalDateTime opTime) {
        if (operatorId == null) {
            throw new IllegalArgumentException("审计要素缺失：操作人标识(operatorId) 不能为空");
        }
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("审计要素缺失：操作类型(action) 不能为空");
        }
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("审计要素缺失：操作对象(target) 不能为空");
        }
        if (beforeState == null) {
            throw new IllegalArgumentException("审计要素缺失：变更前状态(beforeState) 不能为空");
        }
        if (afterState == null) {
            throw new IllegalArgumentException("审计要素缺失：变更后状态(afterState) 不能为空");
        }
        if (opTime == null) {
            throw new IllegalArgumentException("审计要素缺失：操作时间(opTime) 不能为空");
        }

        AuditLog log = new AuditLog();
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setTarget(target);
        log.setBeforeState(beforeState);
        log.setAfterState(afterState);
        // 精确到秒：去除毫秒/纳秒，满足需求 9.8/13.5/21.7 的"精确到秒"约束
        log.setOpTime(opTime.truncatedTo(ChronoUnit.SECONDS));
        return log;
    }

    /**
     * 按操作对象查询审计记录（只读），按操作时间升序返回。
     *
     * @param target 操作对象标识
     * @return 审计记录列表（不存在时为空列表）
     */
    public List<AuditLog> findByTarget(String target) {
        LambdaQueryWrapper<AuditLog> wrapper = Wrappers.<AuditLog>lambdaQuery()
                .eq(AuditLog::getTarget, target)
                .orderByAsc(AuditLog::getOpTime);
        return auditLogMapper.selectList(wrapper);
    }

    /**
     * 按操作人查询审计记录（只读），按操作时间升序返回。
     *
     * @param operatorId 操作人标识
     * @return 审计记录列表（不存在时为空列表）
     */
    public List<AuditLog> findByOperator(Long operatorId) {
        LambdaQueryWrapper<AuditLog> wrapper = Wrappers.<AuditLog>lambdaQuery()
                .eq(AuditLog::getOperatorId, operatorId)
                .orderByAsc(AuditLog::getOpTime);
        return auditLogMapper.selectList(wrapper);
    }

    /**
     * 按时间区间查询审计记录（只读，闭区间 {@code [start, end]}），按操作时间升序返回。
     *
     * @param start 起始时间（含）
     * @param end   结束时间（含）
     * @return 审计记录列表（不存在时为空列表）
     * @throws IllegalArgumentException 当区间无效（{@code start} 晚于 {@code end}）时
     */
    public List<AuditLog> findByTimeRange(LocalDateTime start, LocalDateTime end) {
        Objects.requireNonNull(start, "start 不能为空");
        Objects.requireNonNull(end, "end 不能为空");
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("时间区间无效：起始时间晚于结束时间");
        }
        LambdaQueryWrapper<AuditLog> wrapper = Wrappers.<AuditLog>lambdaQuery()
                .ge(AuditLog::getOpTime, start)
                .le(AuditLog::getOpTime, end)
                .orderByAsc(AuditLog::getOpTime);
        return auditLogMapper.selectList(wrapper);
    }
}
