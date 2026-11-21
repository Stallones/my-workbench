package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 发票受票方枚举
 */
@RequiredArgsConstructor
@Getter
public enum FinInvoiceReceiverTypeEnum implements ArrayValuable<String> {

    OWNER("OWNER", "甲方"),
    QUAL_COMPANY("QUAL_COMPANY", "资质公司"),
    SELF("SELF", "我方个体");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(FinInvoiceReceiverTypeEnum::getReceiverType).toArray(String[]::new);

    private final String receiverType;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String receiverType) {
        return receiverType != null
                && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(receiverType));
    }

}
