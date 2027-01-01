package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 工资明细项目拆解来源类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum PayrollAllocSourceKindEnum implements ArrayValuable<String> {

    WORK_LOG("WORK_LOG", "记工"),
    MONTHLY_SALARY("MONTHLY_SALARY", "固定月薪");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(PayrollAllocSourceKindEnum::getKind).toArray(String[]::new);

    /**
     * 来源类型编码
     */
    private final String kind;
    /**
     * 来源类型名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String kind) {
        return kind != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(kind));
    }

}
