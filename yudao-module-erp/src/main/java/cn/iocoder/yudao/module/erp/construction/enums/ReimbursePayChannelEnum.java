package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 报销前原私下支付方式：微信 / 支付宝 / 个人卡 / 现金。
 */
@RequiredArgsConstructor
@Getter
public enum ReimbursePayChannelEnum implements ArrayValuable<String> {

    WECHAT("WECHAT", "微信"),
    ALIPAY("ALIPAY", "支付宝"),
    PERSONAL_CARD("PERSONAL_CARD", "个人卡"),
    CASH("CASH", "现金");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ReimbursePayChannelEnum::getChannel).toArray(String[]::new);

    private final String channel;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String channel) {
        return channel != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(channel));
    }

}
