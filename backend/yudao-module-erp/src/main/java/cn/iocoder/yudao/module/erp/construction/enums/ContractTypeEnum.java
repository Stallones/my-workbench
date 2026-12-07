package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 合同类型枚举
 *
 * 业主/补充/采购/分包统一使用 erp_contract 承载
 */
@RequiredArgsConstructor
@Getter
public enum ContractTypeEnum implements ArrayValuable<String> {

    OWNER("OWNER", "业主"),
    SUPPLEMENT("SUPPLEMENT", "补充"),
    SUPPLIER("SUPPLIER", "采购"),
    SUBCONTRACT("SUBCONTRACT", "分包"),
    LEASE("LEASE", "机械租赁");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ContractTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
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
