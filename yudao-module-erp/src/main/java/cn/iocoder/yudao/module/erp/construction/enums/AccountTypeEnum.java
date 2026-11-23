package cn.iocoder.yudao.module.erp.construction.enums;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 资金账户类型枚举
 *
 * PUBLIC 银行公户：对外收付主体，余额不足必须阻断；
 * PRIVATE 私户/借支户：老板个人微信、财务备用金、工人借支户，允许负余额（累计垫付待公户补回）。
 */
@RequiredArgsConstructor
@Getter
public enum AccountTypeEnum implements ArrayValuable<String> {

    PUBLIC("PUBLIC", "银行公户"),
    PRIVATE("PRIVATE", "私户/借支户");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(AccountTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

    /**
     * 空值按 PUBLIC 处理，兼容 V52 之前的历史账户。
     */
    public static String normalize(String type) {
        return StrUtil.isBlank(type) ? PUBLIC.getType() : type.trim().toUpperCase();
    }

    public static boolean isPrivate(String type) {
        return PRIVATE.getType().equals(normalize(type));
    }

}
