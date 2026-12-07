package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 发票方向枚举
 *
 * QUAL_TO_OWNER 资质公司开给甲方（对外销项）；
 * SELF_TO_QUAL 我方个体开给资质公司（对内补票）；
 * SUPPLIER_IN 供应商开来的进项票。
 */
@RequiredArgsConstructor
@Getter
public enum FinInvoiceDirectionEnum implements ArrayValuable<String> {

    QUAL_TO_OWNER("QUAL_TO_OWNER", "资质开给甲方", FinInvoiceReceiverTypeEnum.OWNER),
    SELF_TO_QUAL("SELF_TO_QUAL", "个体开给资质", FinInvoiceReceiverTypeEnum.QUAL_COMPANY),
    SUPPLIER_IN("SUPPLIER_IN", "供应商进项票", FinInvoiceReceiverTypeEnum.QUAL_COMPANY);

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(FinInvoiceDirectionEnum::getDirection).toArray(String[]::new);

    private final String direction;
    private final String name;
    /**
     * 默认受票方
     */
    private final FinInvoiceReceiverTypeEnum defaultReceiverType;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static FinInvoiceDirectionEnum find(String direction) {
        return Arrays.stream(values())
                .filter(item -> item.getDirection().equals(direction))
                .findFirst().orElse(null);
    }

    public static boolean isValid(String direction) {
        return find(direction) != null;
    }

}
