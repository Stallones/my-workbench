package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款计划阶段枚举
 *
 * ADVANCE 预付款 / PROGRESS 进度款 / SETTLEMENT 结算款 / RETENTION 质保金 / OTHER 其他
 */
@RequiredArgsConstructor
@Getter
public enum PaymentPlanStageEnum implements ArrayValuable<String> {

    ADVANCE("ADVANCE", "预付款"),
    PROGRESS("PROGRESS", "进度款"),
    SETTLEMENT("SETTLEMENT", "结算款"),
    RETENTION("RETENTION", "质保金"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PaymentPlanStageEnum::getPlanStage).toArray(String[]::new);

    /**
     * 计划阶段
     */
    private final String planStage;
    /**
     * 阶段名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String planStage) {
        return planStage != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(planStage));
    }

}
