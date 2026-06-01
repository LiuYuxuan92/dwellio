package com.rental.platform.listing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link ListingReviewService} 行为单元测试（任务 6.8）。
 *
 * <p>在 {@link ListingMapper} 与 {@link AgentNotifier} 边界打桩，验证运营审核的真实分支（需求 10.2–10.6）：</p>
 * <ul>
 *   <li>审核通过仅作用于"待审核"，非该状态拒绝且不写库（需求 10.2/10.6）；</li>
 *   <li>强制下架仅作用于"在租"，非该状态拒绝且不写库（需求 10.5/10.6）；</li>
 *   <li>驳回/强制下架原因 1–500 字符校验（需求 10.3/10.5），且校验先于状态变更；</li>
 *   <li>驳回/强制下架成功后通知归属经纪人。</li>
 * </ul>
 */
class ListingReviewServiceTest {

    private ListingMapper listingMapper;
    private AgentNotifier agentNotifier;
    private ListingReviewService service;

    @BeforeEach
    void setUp() {
        listingMapper = mock(ListingMapper.class);
        agentNotifier = mock(AgentNotifier.class);
        service = new ListingReviewService(listingMapper, agentNotifier);
    }

    private Listing listing(long id, String status) {
        Listing l = new Listing();
        l.setId(id);
        l.setAgentId(7L);
        l.setStatus(status);
        l.setPrice(new BigDecimal("5000.00"));
        return l;
    }

    // ---- 审核通过（需求 10.2/10.6） ----

    @Test
    void approve_pending_movesToOnRent() {
        Listing l = listing(1L, ListingStatus.PENDING_AUDIT);
        when(listingMapper.selectById(1L)).thenReturn(l);
        Listing result = service.approve(1L);
        assertEquals(ListingStatus.ON_RENT, result.getStatus());
        verify(listingMapper).updateById(any(Listing.class));
    }

    @Test
    void approve_nonPending_rejectedAndUnchanged() {
        Listing l = listing(1L, ListingStatus.ON_RENT);
        when(listingMapper.selectById(1L)).thenReturn(l);
        assertThrows(IllegalTransitionException.class, () -> service.approve(1L));
        assertEquals(ListingStatus.ON_RENT, l.getStatus());
        verify(listingMapper, never()).updateById(any(Listing.class));
    }

    @Test
    void approve_nonExistent_throwsNotFound() {
        when(listingMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.approve(404L));
    }

    // ---- 驳回（需求 10.3） ----

    @Test
    void reject_pendingWithValidReason_movesToRejected_andNotifies() {
        Listing l = listing(1L, ListingStatus.PENDING_AUDIT);
        when(listingMapper.selectById(1L)).thenReturn(l);
        Listing result = service.reject(1L, "信息不完整");
        assertEquals(ListingStatus.REJECTED, result.getStatus());
        assertEquals("信息不完整", result.getRejectReason());
        verify(agentNotifier).notifyListingDecision(eq(7L), eq(1L),
                eq(ListingReviewService.ACTION_REJECT), anyString());
    }

    @Test
    void reject_emptyReason_rejectedBeforeStateChange() {
        // 原因为空：校验先于状态变更，不查库、不写库、不通知
        assertThrows(ValidationException.class, () -> service.reject(1L, "  "));
        verify(listingMapper, never()).selectById(anyLong());
        verify(listingMapper, never()).updateById(any(Listing.class));
        verify(agentNotifier, never()).notifyListingDecision(anyLong(), anyLong(), anyString(), anyString());
    }

    @Test
    void reject_tooLongReason_rejected() {
        String tooLong = "x".repeat(ListingReviewService.REASON_MAX_LENGTH + 1);
        assertThrows(ValidationException.class, () -> service.reject(1L, tooLong));
        verify(listingMapper, never()).updateById(any(Listing.class));
    }

    // ---- 强制下架（需求 10.5/10.6） ----

    @Test
    void forceOffline_onRentWithValidReason_movesToOffline_andNotifies() {
        Listing l = listing(1L, ListingStatus.ON_RENT);
        when(listingMapper.selectById(1L)).thenReturn(l);
        Listing result = service.forceOffline(1L, "违规房源");
        assertEquals(ListingStatus.OFFLINE, result.getStatus());
        verify(agentNotifier).notifyListingDecision(eq(7L), eq(1L),
                eq(ListingReviewService.ACTION_FORCE_OFFLINE), anyString());
    }

    @Test
    void forceOffline_nonOnRent_rejectedAndUnchanged() {
        Listing l = listing(1L, ListingStatus.PENDING_AUDIT);
        when(listingMapper.selectById(1L)).thenReturn(l);
        assertThrows(IllegalTransitionException.class, () -> service.forceOffline(1L, "原因"));
        assertEquals(ListingStatus.PENDING_AUDIT, l.getStatus());
        verify(listingMapper, never()).updateById(any(Listing.class));
        verify(agentNotifier, never()).notifyListingDecision(anyLong(), anyLong(), anyString(), anyString());
    }
}
