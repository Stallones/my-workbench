package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 报销单状态枚举
 *
 * 状态机：0 草稿 -> 10 已审批 -> 20 已付款；30 已作废
 */
@RequiredArgsConstructor
@Getter
public enum ReimburseStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    APPROVED(10, "已审批"),
    PAID(20, "已付款"),
    VOIDED(30, "已作废");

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
