package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款明细业务类型枚举
 *
 * TAX 用于税金类支出（过账写 cost_type=TAX 成本）；OTHER 为手工其他支出（过账写 EXPENSE 成本）。
 */
@RequiredArgsConstructor
@Getter
public enum PaymentItemBizTypeEnum implements ArrayValuable<String> {

    PAYROLL("PAYROLL", "工资"),
    REIMBURSE("REIMBURSE", "报销"),
    LOAN("LOAN", "借支"),
    SUBCONTRACT_SETTLEMENT("SUBCONTRACT_SETTLEMENT", "分包结算"),
    PREPAY("PREPAY", "预付"),
    TAX("TAX", "税金"),
    OTHER("OTHER", "其他"),
    PURCHASE_IN("PURCHASE_IN", "采购入库"),
    PURCHASE_RETURN("PURCHASE_RETURN", "采购退货"),
    MACHINE_SETTLEMENT("MACHINE_SETTLEMENT", "机械月结"),
    MACHINE_SHIFT("MACHINE_SHIFT", "机械台班"),
    MEAL_RECORD("MEAL_RECORD", "餐费统计"),
    MEAL_SETTLEMENT("MEAL_SETTLEMENT", "餐费汇总");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PaymentItemBizTypeEnum::getBizType).toArray(String[]::new);

    /**
     * 业务类型
     */
    private final String bizType;
    /**
     * 业务类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String bizType) {
        return bizType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(bizType));
    }

}
