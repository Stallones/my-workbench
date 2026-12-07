package cn.iocoder.yudao.module.erp.enums.purchase;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * ERP 发票类型
 */
@Getter
@AllArgsConstructor
public enum ErpInvoiceTypeEnum {

    NONE("NONE", "无票/收据"),
    NORMAL("NORMAL", "增值税普票"),
    SPECIAL("SPECIAL", "增值税专票");

    private final String type;
    private final String name;

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(e -> e.type.equals(type));
    }

    public static String defaultType(String type) {
        return type == null || type.isBlank() ? NONE.type : type;
    }

    public static boolean isInvoice(String type) {
        return NORMAL.type.equals(type) || SPECIAL.type.equals(type);
    }

}
