package com.rental.platform.operation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.listing.ListingStatus;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.operation.entity.Banner;
import com.rental.platform.operation.mapper.BannerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link OperationService} 行为单元测试（任务 17.3，需求 12）。
 */
class OperationServiceTest {

    private BannerMapper bannerMapper;
    private ListingMapper listingMapper;
    private OperationService service;

    @BeforeEach
    void setUp() {
        bannerMapper = mock(BannerMapper.class);
        listingMapper = mock(ListingMapper.class);
        service = new OperationService(bannerMapper, listingMapper);
    }

    @Test
    void publishBanner_validWindow_activeWhenInWindow() {
        LocalDateTime start = LocalDateTime.now().minusHours(1);
        LocalDateTime end = LocalDateTime.now().plusDays(2);
        Banner b = service.publishBanner("img.jpg", "https://x", start, end);
        assertEquals(OperationService.BANNER_ACTIVE, b.getStatus());
        verify(bannerMapper).insert(any(Banner.class));
    }

    @Test
    void publishBanner_endBeforeStart_rejected() {
        LocalDateTime start = LocalDateTime.now().plusDays(2);
        LocalDateTime end = LocalDateTime.now().plusDays(1);
        assertThrows(ValidationException.class,
                () -> service.publishBanner("img.jpg", "https://x", start, end));
        verify(bannerMapper, never()).insert(any(Banner.class));
    }

    @Test
    void publishBanner_blankImage_rejected() {
        assertThrows(ValidationException.class,
                () -> service.publishBanner("  ", "https://x",
                        LocalDateTime.now(), LocalDateTime.now().plusDays(1)));
    }

    @Test
    void setFeatured_onRentListing_succeeds() {
        Listing l = new Listing();
        l.setId(10L);
        l.setStatus(ListingStatus.ON_RENT);
        when(listingMapper.selectById(10L)).thenReturn(l);
        Listing result = service.setFeatured(10L, 1);
        assertEquals(Boolean.TRUE, result.getFeatured());
    }

    @Test
    void setFeatured_offlineListing_rejected() {
        Listing l = new Listing();
        l.setId(10L);
        l.setStatus(ListingStatus.OFFLINE);
        when(listingMapper.selectById(10L)).thenReturn(l);
        assertThrows(ValidationException.class, () -> service.setFeatured(10L, 1));
    }

    @Test
    void offlineBanner_nonExistent_throwsNotFound() {
        when(bannerMapper.selectById(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.offlineBanner(404L));
    }
}
