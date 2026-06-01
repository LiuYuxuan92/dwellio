package com.rental.platform.listing.web;

/**
 * 房源审核处置请求体（驳回/强制下架，需求 10.3/10.5）。
 *
 * <p>承载处置原因；长度 1–500 字符的权威校验由 {@link com.rental.platform.listing.ListingReviewService}
 * 完成（空或超长拒绝）。</p>
 */
public class ListingDecisionBody {

    /** 处置原因（1–500 字符）。 */
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
