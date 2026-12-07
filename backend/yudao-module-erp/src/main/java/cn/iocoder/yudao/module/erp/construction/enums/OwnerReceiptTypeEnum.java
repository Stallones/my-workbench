package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 甲方收款类型枚举
 *
 * ADVANCE 预收 / PROGRESS 进度款 / SETTLEMENT 结算款 / RETENTION 质保金 / OTHER 其他
 */
@RequiredArgsConstructor
@Getter
public enum OwnerReceiptTypeEnum implements ArrayValuable<String> {

    ADVANCE("ADVANCE", "预收"),
    PROGRESS("PROGRESS", "进度款"),
    SETTLEMENT("SETTLEMENT", "结算款"),
    RETENTION("RETENTION", "质保金"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(OwnerReceiptTypeEnum::getReceiptType).toArray(String[]::new);

    /**
     * 收款类型
     */
    private final String receiptType;
    /**
     * 收款类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String receiptType) {
        return receiptType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(receiptType));
    }

}
