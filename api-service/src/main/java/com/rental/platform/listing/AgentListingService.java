package com.rental.platform.listing;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rental.platform.common.exception.ForbiddenException;
import com.rental.platform.common.exception.ResourceNotFoundException;
import com.rental.platform.common.pagination.PageCaps;
import com.rental.platform.common.pagination.PageRequest;
import com.rental.platform.common.pagination.PageResult;
import com.rental.platform.listing.entity.Listing;
import com.rental.platform.listing.mapper.ListingMapper;

/**
 * 经纪人房源写服务（ListingService 的经纪人视角写路径，需求 6.1–6.6）。
 *
 * <p>承载经纪人对自有房源的创建、编辑、下架与列表查询，并强制执行两条核心不变量：</p>
 * <ol>
 *   <li><b>全量字段校验 + 全部不合规清单</b>（需求 6.1/6.2）：创建/编辑前以纯校验器
 *       {@link ListingCreateValidator#collectViolations} 收集<b>所有</b>不合规字段，任一不合规即整体拒绝
 *       并抛 {@link ListingValidationException}（携带完整清单），不改动持久态、保留经纪人输入；</li>
 *   <li><b>归属校验</b>（需求 6.6）：编辑/下架前显式断言房源归属当前经纪人，非归属人操作抛
 *       {@link ForbiddenException} 且房源数据保持不变。</li>
 * </ol>
 *
 * <p>状态机（需求 6.3/6.4）：创建 → "待审核"并归属本人；编辑成功 → 重置"待审核"（无论原状态）；
 * 下架 → "已下架"并移出承租人检索（检索仅返回 {@link ListingStatus#ON_RENT}）。</p>
 *
 * <p>所有数据库访问经 MyBatis-Plus 参数化语句执行，杜绝字符串拼接（需求 26.7）。</p>
 */
@Service
public class AgentListingService {

    private final ListingMapper listingMapper;

    public AgentListingService(ListingMapper listingMapper) {
        this.listingMapper = Objects.requireNonNull(listingMapper, "listingMapper 不能为空");
    }

    // ------------------------------------------------------------------
    // 创建（需求 6.1/6.2）
    // ------------------------------------------------------------------

    /**
     * 创建房源：全量校验通过后置"待审核"并归属提交经纪人（需求 6.1）。
     *
     * <p>校验不通过时抛 {@link ListingValidationException}，其中携带<b>全部</b>不合规字段清单（需求 6.2），
     * 不创建任何记录、保留经纪人输入（{@link ListingDraft} 不可变）。</p>
     *
     * @param draft 房源创建草稿（含归属经纪人 ID）
     * @return 已创建的房源（状态为"待审核"，归属提交经纪人）
     */
    @Transactional
    public Listing create(ListingDraft draft) {
        Objects.requireNonNull(draft, "房源草稿不能为空");
        // 需求 6.2：收集全部不合规字段，任一不合规即整体拒绝（保留输入，不落库）
        List<ListingField> violations = ListingCreateValidator.collectViolations(draft);
        if (!violations.isEmpty()) {
            throw new ListingValidationException(violations);
        }

        Listing listing = new Listing();
        listing.setAgentId(draft.getAgentId());
        listing.setTitle(draft.getTitle());
        listing.setDistrict(draft.getDistrict());
        listing.setAddress(draft.getLocation());
        listing.setLayout(draft.getLayout());
        listing.setRentType(draft.getRentType());
        listing.setPrice(draft.getPrice());
        listing.setDescription(draft.getDescription());
        listing.setImages(serializeImages(draft.getImages()));
        // 需求 6.1：新建房源进入"待审核"并归属提交经纪人
        listing.setStatus(ListingStatus.PENDING_AUDIT);
        LocalDateTime now = LocalDateTime.now();
        listing.setSubmittedAt(now);
        listing.setUpdatedAt(now);
        listingMapper.insert(listing);
        return listing;
    }

    // ------------------------------------------------------------------
    // 编辑（需求 6.3/6.6）
    // ------------------------------------------------------------------

    /**
     * 编辑房源：归属校验 + 全量校验通过后更新并<b>重置为"待审核"</b>（需求 6.3）。
     *
     * <p>处理顺序保证"非归属人编辑被拒且数据不变"（需求 6.6）：先确认房源存在并归属当前经纪人，
     * 非归属即抛 {@link ForbiddenException}（此前未做任何写操作）；随后全量校验，不合规抛
     * {@link ListingValidationException}（携带全部不合规字段，保留输入）；全部通过才落库并重置审核态。</p>
     *
     * @param listingId 待编辑房源 ID
     * @param agentId   当前经纪人 ID（归属校验依据）
     * @param draft     编辑后的房源数据
     * @return 编辑后的房源（状态重置为"待审核"）
     */
    @Transactional
    public Listing edit(Long listingId, Long agentId, ListingDraft draft) {
        Objects.requireNonNull(draft, "房源草稿不能为空");
        Listing existing = requireOwnedListing(listingId, agentId);

        // 需求 6.2：全量校验，不合规整体拒绝且保留输入（此处尚未写库）
        List<ListingField> violations = ListingCreateValidator.collectViolations(draft);
        if (!violations.isEmpty()) {
            throw new ListingValidationException(violations);
        }

        existing.setTitle(draft.getTitle());
        existing.setDistrict(draft.getDistrict());
        existing.setAddress(draft.getLocation());
        existing.setLayout(draft.getLayout());
        existing.setRentType(draft.getRentType());
        existing.setPrice(draft.getPrice());
        existing.setDescription(draft.getDescription());
        existing.setImages(serializeImages(draft.getImages()));
        // 需求 6.3：编辑后重置为"待审核"，需重新经运营审核方可上架
        existing.setStatus(ListingStatus.PENDING_AUDIT);
        existing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(existing);
        return existing;
    }

    // ------------------------------------------------------------------
    // 下架（需求 6.4/6.6）
    // ------------------------------------------------------------------

    /**
     * 下架房源：归属校验后置"已下架"，移出承租人检索（需求 6.4）。
     *
     * <p>非归属经纪人下架被拒（{@link ForbiddenException}）且房源数据保持不变（需求 6.6）。
     * 下架后房源状态为 {@link ListingStatus#OFFLINE}，承租人检索（仅返回在租）不再包含它。</p>
     *
     * @param listingId 待下架房源 ID
     * @param agentId   当前经纪人 ID（归属校验依据）
     * @return 下架后的房源（状态为"已下架"）
     */
    @Transactional
    public Listing offline(Long listingId, Long agentId) {
        Listing existing = requireOwnedListing(listingId, agentId);
        existing.setStatus(ListingStatus.OFFLINE);
        existing.setUpdatedAt(LocalDateTime.now());
        listingMapper.updateById(existing);
        return existing;
    }

    // ------------------------------------------------------------------
    // 本人房源列表（需求 6.5）
    // ------------------------------------------------------------------

    /**
     * 分页查询经纪人本人名下房源（按更新时间倒序）。
     *
     * @param agentId 经纪人 ID
     * @param rawPage 外部输入页号（裁剪）
     * @param rawSize 外部输入每页条数（裁剪至 1–100）
     * @return 本人房源分页结果
     */
    public PageResult<Listing> listOwn(Long agentId, Integer rawPage, Integer rawSize) {
        PageRequest pageRequest = PageRequest.of(rawPage, rawSize, PageCaps.LIST_MAX);
        Page<Listing> page = Page.of(pageRequest.page(), pageRequest.size());
        IPage<Listing> result = listingMapper.selectPage(page,
                new LambdaQueryWrapper<Listing>()
                        .eq(Listing::getAgentId, agentId)
                        .orderByDesc(Listing::getUpdatedAt)
                        .orderByDesc(Listing::getId));
        return PageResult.of(result.getRecords(), result.getTotal(), pageRequest);
    }

    // ------------------------------------------------------------------
    // 内部辅助
    // ------------------------------------------------------------------

    /**
     * 取出房源并断言其归属当前经纪人；不存在抛 404，非归属抛 403（需求 6.6）。
     *
     * <p>在任何写操作<b>之前</b>调用，确保非归属人操作被拒时房源数据不被改动。</p>
     *
     * @param listingId 房源 ID
     * @param agentId   当前经纪人 ID
     * @return 归属该经纪人的房源实体
     */
    private Listing requireOwnedListing(Long listingId, Long agentId) {
        if (listingId == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null) {
            throw new ResourceNotFoundException("房源不存在");
        }
        if (!Objects.equals(listing.getAgentId(), agentId)) {
            // 需求 6.6：非归属经纪人操作被拒，且不改动房源数据
            throw new ForbiddenException("无权操作非本人发布的房源");
        }
        return listing;
    }

    /**
     * 将图片 URL 列表序列化为 JSON 数组字符串（存入 {@code listing.images} JSON 列）。
     *
     * <p>使用简单 JSON 数组拼装，元素经转义；避免引入额外依赖。</p>
     *
     * @param images 图片 URL 列表（已通过 1–20 张校验）
     * @return JSON 数组字符串，如 {@code ["a","b"]}
     */
    private static String serializeImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < images.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(escapeJson(images.get(i))).append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    /** 转义 JSON 字符串中的反斜杠与双引号，避免破坏数组结构。 */
    private static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
