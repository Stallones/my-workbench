package cn.iocoder.yudao.module.erp.construction.enums;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 采购入库结算方式
 *
 * PAYABLE 对公应付：走统一应付/付款；
 * PRIVATE_ADVANCE 私户垫付待报销：材料成本照常入账，但供应商应付通过报销管理核销回写，禁止重复写项目成本。
 */
@RequiredArgsConstructor
@Getter
public enum PurchaseSettlementModeEnum implements ArrayValuable<String> {

    PAYABLE("PAYABLE", "对公应付"),
    PRIVATE_ADVANCE("PRIVATE_ADVANCE", "私户垫付待报销");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(PurchaseSettlementModeEnum::getMode).toArray(String[]::new);

    private final String mode;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String mode) {
        return mode != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(mode));
    }

    public static String normalize(String mode) {
        return StrUtil.isBlank(mode) ? PAYABLE.getMode() : mode.trim().toUpperCase();
    }

    public static boolean isPrivateAdvance(String mode) {
        return PRIVATE_ADVANCE.getMode().equals(normalize(mode));
    }

}
