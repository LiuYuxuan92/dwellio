package com.rental.platform.viewing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.viewing.entity.Viewing;
import com.rental.platform.viewing.mapper.ViewingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link AgentViewingService} 行为单元测试（任务 7.3，需求 7.2–7.7）。
 */
class AgentViewingServiceTest {

    private ViewingMapper viewingMapper;
    private ViewingNotifier notifier;
    private AgentViewingService service;

    @BeforeEach
    void setUp() {
        viewingMapper = mock(ViewingMapper.class);
        notifier = mock(ViewingNotifier.class);
        service = new AgentViewingService(viewingMapper, notifier);
    }

    private Viewing viewing(long id, String status) {
        Viewing v = new Viewing();
        v.setId(id);
        v.setAgentId(7L);
        v.setTenantId(1L);
        v.setStatus(status);
        return v;
    }

    @Test
    void confirm_pending_movesToConfirmed_andNotifies() {
        when(viewingMapper.selectById(5L)).thenReturn(viewing(5L, ViewingStatus.PENDING_CONFIRM));
        Viewing result = service.confirm(7L, 5L);
        assertEquals(ViewingStatus.CONFIRMED, result.getStatus());
        verify(notifier).notifyTenantConfirmation(anyLong(), any());
    }

    @Test
    void confirm_completed_rejected() {
        when(viewingMapper.selectById(5L)).thenReturn(viewing(5L, ViewingStatus.COMPLETED));
        assertThrows(IllegalTransitionException.class, () -> service.confirm(7L, 5L));
        verify(viewingMapper, never()).updateById(any(Viewing.class));
    }

    @Test
    void confirm_notOwner_rejectedWithForbidden() {
        Viewing v = viewing(5L, ViewingStatus.PENDING_CONFIRM);
        v.setAgentId(999L);
        when(viewingMapper.selectById(5L)).thenReturn(v);
        assertThrows(ForbiddenException.class, () -> service.confirm(7L, 5L));
    }

    @Test
    void reschedule_futureTime_keepsPendingConfirm_andNotifies() {
        when(viewingMapper.selectById(5L)).thenReturn(viewing(5L, ViewingStatus.PENDING_CONFIRM));
        LocalDateTime newTime = LocalDateTime.now().plusDays(2);
        Viewing result = service.reschedule(7L, 5L, newTime);
        assertEquals(ViewingStatus.PENDING_CONFIRM, result.getStatus());
        assertEquals(newTime, result.getExpectTime());
        verify(notifier).notifyTenantReschedule(anyLong(), any());
    }

    @Test
    void reschedule_pastTime_rejected() {
        assertThrows(ValidationException.class,
                () -> service.reschedule(7L, 5L, LocalDateTime.now().minusHours(1)));
        verify(viewingMapper, never()).updateById(any(Viewing.class));
    }

    @Test
    void feedback_confirmedWithValidFeedback_movesToCompleted() {
        when(viewingMapper.selectById(5L)).thenReturn(viewing(5L, ViewingStatus.CONFIRMED));
        Viewing result = service.feedback(7L, 5L, "客户满意，有意向", true);
        assertEquals(ViewingStatus.COMPLETED, result.getStatus());
        assertEquals(AgentViewingService.DEAL, result.getDealResult());
        assertEquals("客户满意，有意向", result.getFeedback());
    }

    @Test
    void feedback_emptyFeedback_rejectedBeforeStateChange() {
        assertThrows(ValidationException.class, () -> service.feedback(7L, 5L, "", false));
        verify(viewingMapper, never()).selectById(anyLong());
        verify(viewingMapper, never()).updateById(any(Viewing.class));
    }

    @Test
    void feedback_notConfirmed_rejected() {
        when(viewingMapper.selectById(5L)).thenReturn(viewing(5L, ViewingStatus.PENDING_CONFIRM));
        assertThrows(IllegalTransitionException.class,
                () -> service.feedback(7L, 5L, "反馈内容", false));
        verify(viewingMapper, never()).updateById(any(Viewing.class));
    }
}
