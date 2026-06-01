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

import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.exception.IllegalTransitionException;
import com.rental.platform.listing.ListingStatus;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.viewing.entity.Viewing;
import com.rental.platform.viewing.mapper.ViewingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link ViewingService} 行为单元测试（任务 7.1，需求 3.1–3.8）。
 */
class ViewingServiceTest {

    private ViewingMapper viewingMapper;
    private ListingMapper listingMapper;
    private ViewingNotifier notifier;
    private ViewingService service;

    @BeforeEach
    void setUp() {
        viewingMapper = mock(ViewingMapper.class);
        listingMapper = mock(ListingMapper.class);
        notifier = mock(ViewingNotifier.class);
        service = new ViewingService(viewingMapper, listingMapper, notifier);
    }

    private Listing onRentListing() {
        Listing l = new Listing();
        l.setId(10L);
        l.setAgentId(7L);
        l.setStatus(ListingStatus.ON_RENT);
        return l;
    }

    @Test
    void reserve_validTimeAndOnRent_createsPendingConfirm_andNotifies() {
        when(listingMapper.selectById(10L)).thenReturn(onRentListing());
        Viewing v = service.reserve(1L, 10L, LocalDateTime.now().plusDays(3));
        assertEquals(ViewingStatus.PENDING_CONFIRM, v.getStatus());
        assertEquals(7L, v.getAgentId());
        verify(viewingMapper).insert(any(Viewing.class));
        verify(notifier).notifyAgentReservation(anyLong(), any());
    }

    @Test
    void reserve_pastTime_rejected_noRecord() {
        assertThrows(ValidationException.class,
                () -> service.reserve(1L, 10L, LocalDateTime.now().minusHours(1)));
        verify(viewingMapper, never()).insert(any(Viewing.class));
    }

    @Test
    void reserve_beyond30Days_rejected_noRecord() {
        assertThrows(ValidationException.class,
                () -> service.reserve(1L, 10L, LocalDateTime.now().plusDays(31)));
        verify(viewingMapper, never()).insert(any(Viewing.class));
    }

    @Test
    void reserve_listingNotOnRent_rejected_noRecord() {
        Listing offline = onRentListing();
        offline.setStatus(ListingStatus.OFFLINE);
        when(listingMapper.selectById(10L)).thenReturn(offline);
        assertThrows(ValidationException.class,
                () -> service.reserve(1L, 10L, LocalDateTime.now().plusDays(2)));
        verify(viewingMapper, never()).insert(any(Viewing.class));
    }

    @Test
    void cancel_pendingConfirm_movesToCancelled_andNotifies() {
        Viewing v = new Viewing();
        v.setId(5L);
        v.setTenantId(1L);
        v.setAgentId(7L);
        v.setStatus(ViewingStatus.PENDING_CONFIRM);
        when(viewingMapper.selectById(5L)).thenReturn(v);
        Viewing result = service.cancel(1L, 5L);
        assertEquals(ViewingStatus.CANCELLED, result.getStatus());
        verify(notifier).notifyAgentCancellation(anyLong(), any());
    }

    @Test
    void cancel_completed_rejected_andUnchanged() {
        Viewing v = new Viewing();
        v.setId(5L);
        v.setTenantId(1L);
        v.setStatus(ViewingStatus.COMPLETED);
        when(viewingMapper.selectById(5L)).thenReturn(v);
        assertThrows(IllegalTransitionException.class, () -> service.cancel(1L, 5L));
        assertEquals(ViewingStatus.COMPLETED, v.getStatus());
        verify(viewingMapper, never()).updateById(any(Viewing.class));
    }

    @Test
    void cancel_notOwner_throwsNotFound() {
        Viewing v = new Viewing();
        v.setId(5L);
        v.setTenantId(999L);
        v.setStatus(ViewingStatus.PENDING_CONFIRM);
        when(viewingMapper.selectById(5L)).thenReturn(v);
        assertThrows(ResourceNotFoundException.class, () -> service.cancel(1L, 5L));
    }
}
