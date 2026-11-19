package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.Arrays;

/**
 * erp 出勤类型枚举
 *
 * 默认正常工时：全天 9.00、半天 4.50、请假 0.00。
 */
@RequiredArgsConstructor
@Getter
public enum AttendanceTypeEnum implements ArrayValuable<String> {

    FULL("FULL", "全天", new BigDecimal("9.00")),
    HALF("HALF", "半天", new BigDecimal("4.50")),
    LEAVE("LEAVE", "请假", new BigDecimal("0.00"));

    public static final String[] ARRAYS = Arrays.stream(values()).map(AttendanceTypeEnum::getType).toArray(String[]::new);

    /**
     * 出勤类型
     */
    private final String type;
    /**
     * 出勤类型名
     */
    private final String name;
    /**
     * 默认正常工时
     */
    private final BigDecimal defaultNormalHours;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

    public static AttendanceTypeEnum getByType(String type) {
        return Arrays.stream(values()).filter(item -> item.getType().equals(type))
                .findFirst().orElse(null);
    }

}
