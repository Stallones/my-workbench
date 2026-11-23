package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 报销单状态枚举
 *
 * 状态机：0 待报销 -> 10 已审批待付款（内部中间态） -> 20 已报销（已结清）；40 已作废
 *
 * 前端/业务口径只暴露「待报销 / 已报销 / 已作废」，10 仅用于表达审批通过但尚未完成付款的过渡态。
 */
@RequiredArgsConstructor
@Getter
public enum ReimburseStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    APPROVED(10, "已审批待付款"),
    PAID(20, "已报销"),
    VOIDED(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ReimburseStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 状态名
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isValid(Integer status) {
        return status != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(status));
    }

}
