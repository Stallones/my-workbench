package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 报销费用类型枚举
 *
 * 与 plan §3.3 的 erp_expense_category 字典保持一致。
 */
@RequiredArgsConstructor
@Getter
public enum ExpenseCategoryEnum implements ArrayValuable<String> {

    WORKER_TRAVEL("WORKER_TRAVEL", "工人往返/调遣车船费"),
    TRAVEL("TRAVEL", "差旅"),
    MEAL("MEAL", "餐费"),
    HOTEL("HOTEL", "住宿"),
    MATERIAL_MISC("MATERIAL_MISC", "材料杂费"),
    MACHINE_FUEL("MACHINE_FUEL", "机械油料"),
    MACHINE_REPAIR("MACHINE_REPAIR", "机械维修"),
    MISC("MISC", "其他"),
    // V52 快捷报销类别（接地气口径）
    FUEL("FUEL", "加油/车辆"),
    PURCHASE_ADVANCE("PURCHASE_ADVANCE", "采购垫付"),
    REPAIR("REPAIR", "机械维修/耗材"),
    OFFICE("OFFICE", "办公/通讯"),
    OTHER("OTHER", "其他杂费");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ExpenseCategoryEnum::getCategory).toArray(String[]::new);

    /**
     * 费用类型
     */
    private final String category;
    /**
     * 费用类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String category) {
        return category != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(category));
    }

}
