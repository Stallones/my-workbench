package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 工人个税口径枚举
 */
@RequiredArgsConstructor
@Getter
public enum TaxTypeEnum implements ArrayValuable<String> {

    NONE("NONE", "不扣税"),
    SALARY("SALARY", "工资薪金"),
    LABOR("LABOR", "劳务报酬");

    public static final String[] ARRAYS = Arrays.stream(values()).map(TaxTypeEnum::getType).toArray(String[]::new);

    /**
     * 个税类型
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
