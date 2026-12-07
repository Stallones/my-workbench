package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 合同相对方类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum ContractPartyTypeEnum implements ArrayValuable<String> {

    CUSTOMER("CUSTOMER", "业主"),
    SUPPLIER("SUPPLIER", "供应商"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ContractPartyTypeEnum::getPartyType).toArray(String[]::new);

    /**
     * 相对方类型
     */
    private final String partyType;
    /**
     * 相对方类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String partyType) {
        return partyType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(partyType));
    }

}
