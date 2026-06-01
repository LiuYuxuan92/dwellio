package com.rental.platform.viewing;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rental.platform.viewing.entity.Viewing;
import com.rental.platform.viewing.mapper.ViewingMapper;

/**
 * 带看定时任务（需求 3.5/7.8）。
 *
 * <p>周期扫描"已确认"带看，依据纯判定 {@link ViewingSchedule}：</p>
 * <ul>
 *   <li><b>看房前提醒</b>（需求 3.5）：落入看房前 60min（±5min）窗口的带看，提醒承租人；</li>
 *   <li><b>逾期转待跟进</b>（需求 7.8）：看房时间过去 &gt;24h 仍未录结果（仍为"已确认"）的带看，
 *       经状态机 {@link ViewingStateMachine} 转为"待跟进"。</li>
 * </ul>
 *
 * <p>判定逻辑下沉到纯函数 {@link ViewingSchedule}（已被属性/单元测试覆盖），本组件仅负责按固定频率
 * 拉取候选、调用判定并执行副作用（通知/状态流转），保持可调度层的薄封装。</p>
 */
@Component
public class ViewingScheduledTasks {

    private static final Logger log = LoggerFactory.getLogger(ViewingScheduledTasks.class);

    private final ViewingMapper viewingMapper;
    private final ViewingNotifier viewingNotifier;

    public ViewingScheduledTasks(ViewingMapper viewingMapper, ViewingNotifier viewingNotifier) {
        this.viewingMapper = Objects.requireNonNull(viewingMapper, "viewingMapper 不能为空");
        this.viewingNotifier = Objects.requireNonNull(viewingNotifier, "viewingNotifier 不能为空");
    }

    /**
     * 看房前提醒扫描（需求 3.5）：每 5 分钟执行一次，提醒进入提醒窗口的承租人。
     *
     * <p>以 5 分钟频率配合 ±5 分钟容差窗口，确保每个已确认带看在看房前约 60 分钟被提醒且不重复遗漏。</p>
     */
    @Scheduled(fixedDelayString = "${platform.viewing.remind-scan-ms:300000}")
    @Transactional
    public void remindUpcoming() {
        LocalDateTime now = LocalDateTime.now();
        List<Viewing> confirmed = viewingMapper.selectList(
                new LambdaQueryWrapper<Viewing>().eq(Viewing::getStatus, ViewingStatus.CONFIRMED));
        for (Viewing v : confirmed) {
            if (ViewingSchedule.shouldRemind(v.getStatus(), v.getExpectTime(), now)) {
                viewingNotifier.notifyTenantConfirmation(v.getTenantId(), v.getId());
                log.debug("已发送看房前提醒：带看={}, 承租人={}", v.getId(), v.getTenantId());
            }
        }
    }

    /**
     * 逾期转待跟进扫描（需求 7.8）：每小时执行一次，将逾期未录结果的已确认带看转"待跟进"。
     */
    @Scheduled(fixedDelayString = "${platform.viewing.followup-scan-ms:3600000}")
    @Transactional
    public void markFollowUp() {
        LocalDateTime now = LocalDateTime.now();
        List<Viewing> confirmed = viewingMapper.selectList(
                new LambdaQueryWrapper<Viewing>().eq(Viewing::getStatus, ViewingStatus.CONFIRMED));
        for (Viewing v : confirmed) {
            if (ViewingSchedule.shouldFollowUp(v.getStatus(), v.getExpectTime(), now)) {
                // 经状态机守卫：CONFIRMED → FOLLOW_UP 为合法转移
                ViewingStateMachine.requireTransit(v.getStatus(), ViewingStatus.FOLLOW_UP);
                v.setStatus(ViewingStatus.FOLLOW_UP);
                v.setUpdatedAt(now);
                viewingMapper.updateById(v);
                log.debug("带看逾期转待跟进：带看={}", v.getId());
            }
        }
    }
}
