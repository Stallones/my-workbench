package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 计价清单范围标签枚举
 */
@Getter
@AllArgsConstructor
public enum PricingScopeTypeEnum {

    CONTRACT_IN("CONTRACT_IN", "合同内"),
    CONTRACT_OUT("CONTRACT_OUT", "合同外");

    private final String scopeType;
    private final String name;

    public static PricingScopeTypeEnum of(String scopeType) {
        if (scopeType == null) {
            return null;
        }
        for (PricingScopeTypeEnum value : values()) {
            if (value.scopeType.equals(scopeType)) {
                return value;
            }
        }
        return null;
    }

    public static boolean isValid(String scopeType) {
        return of(scopeType) != null;
    }

    public static String resolveName(String scopeType) {
        PricingScopeTypeEnum value = of(scopeType);
        return value != null ? value.getName() : "";
    }

}
