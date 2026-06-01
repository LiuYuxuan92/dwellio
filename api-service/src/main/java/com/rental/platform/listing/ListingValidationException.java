package com.rental.platform.listing;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import com.rental.platform.common.exception.BusinessException;
import com.rental.platform.common.exception.ErrorCode;

/**
 * 房源创建/编辑校验异常：承载<b>全部</b>不合规字段清单（需求 6.2）。
 *
 * <p>与通用 {@link com.rental.platform.common.exception.ValidationException} 的区别在于：本异常不止于
 * 给出一条错误信息，而是携带一份完整的 {@link ListingField} 不合规清单——需求 6.2 明确要求"返回全部
 * 不合规字段"而非首个失败字段，便于前端一次性提示经纪人修正所有问题，并保留其已输入的数据。</p>
 *
 * <p>映射为参数校验失败（HTTP 400，业务码段 1xxx）。</p>
 */
public class ListingValidationException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /** 不合规字段清单（不可修改，按 {@link ListingField} 声明顺序）。 */
    private final transient List<ListingField> violations;

    /**
     * @param violations 不合规字段清单（不能为空）
     */
    public ListingValidationException(List<ListingField> violations) {
        super(ErrorCode.VALIDATION_FAILED, buildMessage(violations));
        this.violations = Collections.unmodifiableList(violations);
    }

    /** @return 不合规字段清单（不可修改）。 */
    public List<ListingField> getViolations() {
        return violations;
    }

    /**
     * 构造可读错误信息，逐一列出全部不合规字段（需求 6.2）。
     *
     * @param violations 不合规字段清单
     * @return 形如"以下字段不合规：位置、价格、图片"的提示
     */
    private static String buildMessage(List<ListingField> violations) {
        String fields = violations.stream()
                .map(ListingField::label)
                .collect(Collectors.joining("、"));
        return "以下字段不合规：" + fields;
    }
}
