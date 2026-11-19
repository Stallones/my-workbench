package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 合同状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum ContractStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    EFFECTIVE(10, "生效"),
    TERMINATED(20, "已终止");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ContractStatusEnum::getStatus).toArray(Integer[]::new);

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
