package cn.iocoder.yudao.module.erp.construction.util;

import cn.hutool.core.util.StrUtil;

/**
 * erp 敏感字段脱敏工具
 */
public final class ErpMaskUtils {

    private ErpMaskUtils() {
    }

    /**
     * 身份证号脱敏：保留前 3 位、后 4 位
     *
     * @param idCard 身份证号
     * @return 脱敏后的身份证号
     */
    public static String maskIdCard(String idCard) {
        if (StrUtil.isEmpty(idCard)) {
            return idCard;
        }
        int length = idCard.length();
        if (length <= 7) {
            return "*".repeat(length);
        }
        return idCard.substring(0, 3) + "*".repeat(length - 7) + idCard.substring(length - 4);
    }

    /**
     * 银行卡号脱敏：只保留后 4 位
     *
     * @param bankAccount 银行卡号
     * @return 脱敏后的银行卡号
     */
    public static String maskBankAccount(String bankAccount) {
        if (StrUtil.isEmpty(bankAccount)) {
            return bankAccount;
        }
        int length = bankAccount.length();
        if (length <= 4) {
            return "*".repeat(length);
        }
        return "*".repeat(length - 4) + bankAccount.substring(length - 4);
    }

}
