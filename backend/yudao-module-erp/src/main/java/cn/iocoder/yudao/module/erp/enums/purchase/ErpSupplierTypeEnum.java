package cn.iocoder.yudao.module.erp.enums.purchase;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * ERP 供应商类型
 */
@Getter
@AllArgsConstructor
public enum ErpSupplierTypeEnum {

    MATERIAL("MATERIAL", "材料商"),
    MACHINE("MACHINE", "机械租赁商"),
    BOTH("BOTH", "综合");

    private final String type;
    private final String name;

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(e -> e.type.equals(type));
    }

    public static String defaultType(String type) {
        return type == null || type.isBlank() ? BOTH.type : type;
    }

}
