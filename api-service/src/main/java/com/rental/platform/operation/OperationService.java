package com.rental.platform.operation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.exception.ValidationException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.listing.ListingStatus;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;
import com.rental.platform.operation.entity.Banner;
import com.rental.platform.operation.mapper.BannerMapper;

/**
 * 运营管理服务（OperationService，需求 12）。
 *
 * <p>承载 Banner、推荐位与活动管理：</p>
 * <ul>
 *   <li><b>Banner 发布</b>（需求 12.1/12.2/12.3）：图片/链接/起止时间校验（结束 &gt; 开始），保存并标记
 *       生效中/待生效；校验失败拒绝且原数据不变。生效窗口内返回（≤10，按生效开始时间近→远截断），
 *       非生效窗口不返回。</li>
 *   <li><b>推荐位</b>（需求 12.5/12.6）：设置推荐（首页按顺序展示 ≤20）；下架/不存在房源不可推荐。</li>
 *   <li><b>活动下线</b>（需求 12.4/12.7）：Banner 下线 → "已下线"，停止展示。</li>
 * </ul>
 */
@Service
public class OperationService {

    /** Banner 状态：待生效。 */
    public static final String BANNER_PENDING = "PENDING";

    /** Banner 状态：生效中。 */
    public static final String BANNER_ACTIVE = "ACTIVE";

    /** Banner 状态：已下线。 */
    public static final String BANNER_OFFLINE = "OFFLINE";

    private final BannerMapper bannerMapper;
    private final ListingMapper listingMapper;

    public OperationService(BannerMapper bannerMapper, ListingMapper listingMapper) {
        this.bannerMapper = Objects.requireNonNull(bannerMapper, "bannerMapper 不能为空");
        this.listingMapper = Objects.requireNonNull(listingMapper, "listingMapper 不能为空");
    }

    // ------------------------------------------------------------------
    // Banner 发布与查询（需求 12.1/12.2/12.3）
    // ------------------------------------------------------------------

    /**
     * 发布 Banner：校验图片/链接/起止时间（结束 &gt; 开始），保存并标记生效中/待生效（需求 12.1/12.3）。
     *
     * @param imageUrl  图片 URL
     * @param link      跳转链接
     * @param startTime 生效开始时间
     * @param endTime   生效结束时间
     * @return 已发布的 Banner
     */
    @Transactional
    public Banner publishBanner(String imageUrl, String link, LocalDateTime startTime, LocalDateTime endTime) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new ValidationException("Banner 图片不能为空");
        }
        if (link == null || link.isBlank()) {
            throw new ValidationException("Banner 链接不能为空");
        }
        if (startTime == null || endTime == null) {
            throw new ValidationException("Banner 起止时间不能为空");
        }
        if (!endTime.isAfter(startTime)) {
            throw new ValidationException("Banner 结束时间必须晚于开始时间");
        }

        Banner banner = new Banner();
        banner.setImageUrl(imageUrl);
        banner.setLink(link);
        banner.setStartTime(startTime);
        banner.setEndTime(endTime);
        LocalDateTime now = LocalDateTime.now();
        // 当前落入窗口标记生效中，否则待生效（需求 12.3）
        banner.setStatus(isWithinWindow(banner, now) ? BANNER_ACTIVE : BANNER_PENDING);
        banner.setCreatedAt(now);
        banner.setUpdatedAt(now);
        bannerMapper.insert(banner);
        return banner;
    }

    /**
     * 查询当前生效中的 Banner（需求 12.2）：当前时刻落入窗口、未下线，按生效开始时间近→远，最多 {@value PageCaps#BANNER_MAX} 个。
     *
     * @param now 当前时刻
     * @return 生效中的 Banner 列表（≤10）
     */
    public List<Banner> listActiveBanners(LocalDateTime now) {
        List<Banner> banners = bannerMapper.selectList(new LambdaQueryWrapper<Banner>()
                .ne(Banner::getStatus, BANNER_OFFLINE)
                .le(Banner::getStartTime, now)
                .ge(Banner::getEndTime, now)
                .orderByDesc(Banner::getStartTime)
                .last("LIMIT " + PageCaps.BANNER_MAX));
        return banners;
    }

    /**
     * 下线 Banner/活动（需求 12.4/12.7）：置"已下线"，停止展示。
     *
     * @param bannerId Banner ID
     * @return 已下线的 Banner
     */
    @Transactional
    public Banner offlineBanner(Long bannerId) {
        Banner banner = bannerMapper.selectById(bannerId);
        if (banner == null) {
            throw new ResourceNotFoundException("Banner 不存在");
        }
        banner.setStatus(BANNER_OFFLINE);
        banner.setUpdatedAt(LocalDateTime.now());
        bannerMapper.updateById(banner);
        return banner;
    }

    // ------------------------------------------------------------------
    // 推荐位（需求 12.5/12.6）
    // ------------------------------------------------------------------

    /**
     * 设置房源推荐位（需求 12.5/12.6）：仅"在租"房源可推荐；下架/不存在房源拒绝。
     *
     * @param listingId 房源 ID
     * @param order     推荐展示顺序
     * @return 设为推荐后的房源
     */
    @Transactional
    public Listing setFeatured(Long listingId, Integer order) {
        if (listingId == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        // 需求 12.6：下架/不存在房源不可推荐（仅在租可推荐）
        if (!ListingStatus.isOnRent(listing.getStatus())) {
            throw new ValidationException("仅在租房源可设为推荐");
        }
        listing.setFeatured(true);
        listing.setFeaturedOrder(order);
        listing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(listing);
        return listing;
    }

    /**
     * 查询首页推荐房源（需求 12.5）：按推荐顺序展示，最多 {@value PageCaps#FEATURED_MAX} 个。
     *
     * @return 推荐房源列表（≤20）
     */
    public List<Listing> listFeatured() {
        Page<Listing> page = Page.of(1, PageCaps.FEATURED_MAX);
        IPage<Listing> result = listingMapper.selectPage(page, new LambdaQueryWrapper<Listing>()
                .eq(Listing::getFeatured, true)
                .eq(Listing::getStatus, ListingStatus.ON_RENT)
                .orderByAsc(Listing::getFeaturedOrder)
                .orderByDesc(Listing::getId));
        return result.getRecords();
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    private static boolean isWithinWindow(Banner banner, LocalDateTime now) {
        return !now.isBefore(banner.getStartTime()) && !now.isAfter(banner.getEndTime());
    }
}
