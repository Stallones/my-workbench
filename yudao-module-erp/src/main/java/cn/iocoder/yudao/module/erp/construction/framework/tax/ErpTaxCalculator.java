package cn.iocoder.yudao.module.erp.construction.framework.tax;

import cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * erp 个税计算器
 *
 * 支持工资薪金（SALARY，月度非累计税率表）与劳务报酬（LABOR）两种口径；
 * NONE 或未知口径返回 0。结果保留 2 位小数、HALF_UP，且不小于 0。
 */
public class ErpTaxCalculator {

    private static final BigDecimal SALARY_THRESHOLD = new BigDecimal("5000");
    private static final BigDecimal LABOR_THRESHOLD = new BigDecimal("800");
    private static final BigDecimal LABOR_80_PERCENT = new BigDecimal("0.8");
    private static final int TAX_SCALE = 2;

    private ErpTaxCalculator() {
    }

    /**
     * 计算税额
     *
     * @param taxType     个税类型：NONE/SALARY/LABOR
     * @param grossAmount 应发金额
     * @return 税额，保留 2 位小数，不小于 0
     */
    public static BigDecimal compute(String taxType, BigDecimal grossAmount) {
        if (grossAmount == null || grossAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        }
        if (TaxTypeEnum.SALARY.getType().equals(taxType)) {
            return computeSalary(grossAmount);
        }
        if (TaxTypeEnum.LABOR.getType().equals(taxType)) {
            return computeLabor(grossAmount);
        }
        // NONE 或未知口径
        return BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 工资薪金：应纳税所得额 = max(0, gross - 5000)，使用月度非累计税率表
     */
    private static BigDecimal computeSalary(BigDecimal grossAmount) {
        BigDecimal taxable = grossAmount.subtract(SALARY_THRESHOLD);
        if (taxable.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal rate;
        BigDecimal quickDeduction;
        if (taxable.compareTo(new BigDecimal("3000")) <= 0) {
            rate = new BigDecimal("0.03");
            quickDeduction = BigDecimal.ZERO;
        } else if (taxable.compareTo(new BigDecimal("12000")) <= 0) {
            rate = new BigDecimal("0.10");
            quickDeduction = new BigDecimal("210");
        } else if (taxable.compareTo(new BigDecimal("25000")) <= 0) {
            rate = new BigDecimal("0.20");
            quickDeduction = new BigDecimal("1410");
        } else if (taxable.compareTo(new BigDecimal("35000")) <= 0) {
            rate = new BigDecimal("0.25");
            quickDeduction = new BigDecimal("2660");
        } else if (taxable.compareTo(new BigDecimal("55000")) <= 0) {
            rate = new BigDecimal("0.30");
            quickDeduction = new BigDecimal("4410");
        } else if (taxable.compareTo(new BigDecimal("80000")) <= 0) {
            rate = new BigDecimal("0.35");
            quickDeduction = new BigDecimal("7160");
        } else {
            rate = new BigDecimal("0.45");
            quickDeduction = new BigDecimal("15160");
        }
        return positiveScale(taxable.multiply(rate).subtract(quickDeduction));
    }

    /**
     * 劳务报酬：gross <= 800 不缴税；<= 4000 应纳税所得额 = gross - 800；> 4000 为 gross * 80%
     */
    private static BigDecimal computeLabor(BigDecimal grossAmount) {
        if (grossAmount.compareTo(LABOR_THRESHOLD) <= 0) {
            return BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal taxable;
        if (grossAmount.compareTo(new BigDecimal("4000")) <= 0) {
            taxable = grossAmount.subtract(LABOR_THRESHOLD);
        } else {
            taxable = grossAmount.multiply(LABOR_80_PERCENT);
        }
        BigDecimal rate;
        BigDecimal quickDeduction;
        if (taxable.compareTo(new BigDecimal("20000")) <= 0) {
            rate = new BigDecimal("0.20");
            quickDeduction = BigDecimal.ZERO;
        } else if (taxable.compareTo(new BigDecimal("50000")) <= 0) {
            rate = new BigDecimal("0.30");
            quickDeduction = new BigDecimal("2000");
        } else {
            rate = new BigDecimal("0.40");
            quickDeduction = new BigDecimal("7000");
        }
        return positiveScale(taxable.multiply(rate).subtract(quickDeduction));
    }

    private static BigDecimal positiveScale(BigDecimal tax) {
        if (tax.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        }
        return tax.setScale(TAX_SCALE, RoundingMode.HALF_UP);
    }

}
