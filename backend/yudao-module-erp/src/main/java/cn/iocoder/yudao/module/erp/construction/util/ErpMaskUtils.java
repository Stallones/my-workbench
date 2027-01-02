package cn.iocoder.yudao.module.erp.construction.util;

import cn.hutool.core.util.StrUtil;

/**
 * erp 敏感字段脱敏工具
 */
public final class ErpMaskUtils {

    private ErpMaskUtils() {
    }

    /**
     * 判断敏感字段是否为空或为前端回传的脱敏占位值（包含 *）
     */
    public static boolean isBlankOrMasked(String value) {
        return StrUtil.isBlank(value) || value.contains("*");
    }

    /**
     * 身份证号脱敏：保留前 3 位、后 4 位
     *
     * @param idCard 身份证号
     * @return 脱敏后的身份证号
     */
    public static String maskIdCard(String idCard) {
        if (StrUtil.isEmpty(idCard) || idCard.contains("*")) {
            return idCard;
        }
        int length = idCard.length();
        if (length <= 7) {
            return "*".repeat(length);
        }
        return idCard.substring(0, 3) + "*".repeat(length - 7) + idCard.substring(length - 4);
    }

    /**
     * 手机号/联系电话脱敏：保留前 3 位、后 4 位
     *
     * @param mobile 手机号或联系电话
     * @return 脱敏后的号码
     */
    public static String maskMobile(String mobile) {
        if (StrUtil.isEmpty(mobile) || mobile.contains("*")) {
            return mobile;
        }
        String cleaned = StrUtil.cleanBlank(mobile);
        if (StrUtil.isEmpty(cleaned)) {
            return mobile;
        }
        int length = cleaned.length();
        if (length <= 7) {
            return "*".repeat(length);
        }
        return cleaned.substring(0, 3) + "*".repeat(length - 7) + cleaned.substring(length - 4);
    }

    /**
     * 银行卡号/账号脱敏：只保留后 4 位
     *
     * @param bankAccount 银行卡号/账号
     * @return 脱敏后的银行卡号/账号
     */
    public static String maskBankAccount(String bankAccount) {
        if (StrUtil.isEmpty(bankAccount) || bankAccount.contains("*")) {
            return bankAccount;
        }
        int length = bankAccount.length();
        if (length <= 4) {
            return "*".repeat(length);
        }
        return "*".repeat(length - 4) + bankAccount.substring(length - 4);
    }

}
