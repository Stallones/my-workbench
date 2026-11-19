package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 报销申请人类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum ReimburseApplicantTypeEnum implements ArrayValuable<String> {

    WORKER("WORKER", "工人"),
    TEAM("TEAM", "班组"),
    EMPLOYEE("EMPLOYEE", "员工"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ReimburseApplicantTypeEnum::getType).toArray(String[]::new);

    /**
     * 申请人类型
     */
    private final String type;
    /**
     * 类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

}
