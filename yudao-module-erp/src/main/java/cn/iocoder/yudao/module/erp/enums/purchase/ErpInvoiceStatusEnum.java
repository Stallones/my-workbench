package cn.iocoder.yudao.module.erp.enums.purchase;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * ERP 收票状态
 */
@Getter
@AllArgsConstructor
public enum ErpInvoiceStatusEnum {

    NOT_REQUIRED("NOT_REQUIRED", "无需开票"),
    UNRECEIVED("UNRECEIVED", "待收票"),
    RECEIVED("RECEIVED", "已收票");

    private final String status;
    private final String name;

    public static boolean isValid(String status) {
        return Arrays.stream(values()).anyMatch(e -> e.status.equals(status));
    }

}
