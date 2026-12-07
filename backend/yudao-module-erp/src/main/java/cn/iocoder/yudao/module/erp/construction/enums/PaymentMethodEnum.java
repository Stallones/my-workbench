package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款方式枚举
 */
@RequiredArgsConstructor
@Getter
public enum PaymentMethodEnum implements ArrayValuable<String> {

    BANK("BANK", "银行"),
    CASH("CASH", "现金"),
    WECHAT("WECHAT", "微信"),
    ALIPAY("ALIPAY", "支付宝"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(PaymentMethodEnum::getMethod).toArray(String[]::new);

    /**
     * 付款方式
     */
    private final String method;
    /**
     * 方式名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String method) {
        return method != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(method));
    }

}
