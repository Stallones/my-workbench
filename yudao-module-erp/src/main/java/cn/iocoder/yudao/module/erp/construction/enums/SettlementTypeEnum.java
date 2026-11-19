package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 甲方收款结算方式枚举
 *
 * 仅 CASH 现金/银行到账需指定资金账户并计入资金台账，其余方式不计台账。
 */
@RequiredArgsConstructor
@Getter
public enum SettlementTypeEnum implements ArrayValuable<String> {

    CASH("CASH", "现金/银行到账"),
    OWNER_DIRECT_PAY("OWNER_DIRECT_PAY", "甲方直付"),
    ACCEPTANCE_BILL("ACCEPTANCE_BILL", "承兑汇票"),
    MATERIAL_OFFSET("MATERIAL_OFFSET", "材料抵扣"),
    OTHER("OTHER", "其他非现金");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SettlementTypeEnum::getSettlementType).toArray(String[]::new);

    /**
     * 结算方式
     */
    private final String settlementType;
    /**
     * 结算方式名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String settlementType) {
        return settlementType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(settlementType));
    }

}
