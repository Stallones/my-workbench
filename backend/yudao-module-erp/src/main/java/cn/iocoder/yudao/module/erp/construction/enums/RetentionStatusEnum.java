package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 质保金台账状态枚举
 *
 * 0 计提中 / 10 已结算 / 20 已释放完毕；释放作废可回退。
 */
@RequiredArgsConstructor
@Getter
public enum RetentionStatusEnum implements ArrayValuable<Integer> {

    ACCRUING(0, "计提中"),
    SETTLED(10, "已结算"),
    RELEASED(20, "已释放完毕");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(RetentionStatusEnum::getStatus).toArray(Integer[]::new);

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
