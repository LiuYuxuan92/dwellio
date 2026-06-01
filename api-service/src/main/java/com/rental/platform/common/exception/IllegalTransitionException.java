package com.rental.platform.common.exception;

/**
 * 非法状态流转异常（HTTP 409，业务码段 4xxx）。
 *
 * <p>所有状态机（订单/佣金/合同/带看）的统一 {@code transition(current, target)} 守卫函数在检测到
 * 非法转移（跳级、回退、自流转、终止态再流转或非法目标）时抛出本异常。异常触发事务回滚，保证
 * 「状态零变更」（需求 21.3/21.4/22.7/24.4/3.8/7.5/10.6）。</p>
 *
 * <p>Requirements: 25.2。</p>
 */
public class IllegalTransitionException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /** 当前状态（可空，便于排错与日志）。 */
    private final String currentState;

    /** 请求的目标状态（可空）。 */
    private final String targetState;

    /**
     * 使用自定义提示信息构造（不携带状态详情）。
     *
     * @param message 可读提示信息
     */
    public IllegalTransitionException(String message) {
        super(ErrorCode.ILLEGAL_TRANSITION, message);
        this.currentState = null;
        this.targetState = null;
    }

    /**
     * 携带当前状态与目标状态构造，自动生成可读提示。
     *
     * @param currentState 当前状态
     * @param targetState  请求的目标状态
     */
    public IllegalTransitionException(String currentState, String targetState) {
        super(ErrorCode.ILLEGAL_TRANSITION,
                String.format("非法状态流转：当前状态[%s]不允许流转到目标状态[%s]", currentState, targetState));
        this.currentState = currentState;
        this.targetState = targetState;
    }

    /** @return 当前状态，可能为 {@code null}。 */
    public String getCurrentState() {
        return currentState;
    }

    /** @return 请求的目标状态，可能为 {@code null}。 */
    public String getTargetState() {
        return targetState;
    }
}
