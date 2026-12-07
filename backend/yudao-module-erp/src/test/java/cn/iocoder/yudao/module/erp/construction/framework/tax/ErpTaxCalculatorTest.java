package cn.iocoder.yudao.module.erp.construction.framework.tax;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ErpTaxCalculator} 的单元测试
 *
 * 覆盖 SALARY 各档边界、LABOR 800/4000 边界、NONE 与负税额保护。
 */
class ErpTaxCalculatorTest {

    @Test
    void compute_salary_belowThreshold_isZero() {
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("5000")))
                .isEqualByComparingTo("0.00");
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("3000")))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void compute_salary_firstBand_boundary() {
        // 应纳税所得额 3000：3000 × 3% = 90
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("8000")))
                .isEqualByComparingTo("90.00");
        // 3000.01 进入 10% 档：3000.01 × 10% - 210 = 90.001 -> 90.00
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("8000.01")))
                .isEqualByComparingTo("90.00");
    }

    @Test
    void compute_salary_secondBand_boundary() {
        // 应纳税所得额 12000：12000 × 10% - 210 = 990
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("17000")))
                .isEqualByComparingTo("990.00");
        // 12000.01 进入 20% 档：12000.01 × 20% - 1410 = 990.002 -> 990.00
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("17000.01")))
                .isEqualByComparingTo("990.00");
    }

    @Test
    void compute_salary_topBand() {
        // 应纳税所得额 90000：90000 × 45% - 15160 = 25340
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("95000")))
                .isEqualByComparingTo("25340.00");
    }

    @Test
    void compute_labor_threshold800() {
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("800")))
                .isEqualByComparingTo("0.00");
        // 800.01：应纳税所得额 0.01，×20% = 0.002 -> 0.00
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("800.01")))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void compute_labor_threshold4000() {
        // 4000：应纳税所得额 3200，×20% = 640
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("4000")))
                .isEqualByComparingTo("640.00");
        // 4000.01：应纳税所得额 3200.008，×20% = 640.0016 -> 640.00
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("4000.01")))
                .isEqualByComparingTo("640.00");
    }

    @Test
    void compute_labor_highBands() {
        // 25000：应纳税所得额 20000，×20% = 4000
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("25000")))
                .isEqualByComparingTo("4000.00");
        // 62500：应纳税所得额 50000，×30% - 2000 = 13000
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("62500")))
                .isEqualByComparingTo("13000.00");
        // 100000：应纳税所得额 80000，×40% - 7000 = 25000
        assertThat(ErpTaxCalculator.compute("LABOR", new BigDecimal("100000")))
                .isEqualByComparingTo("25000.00");
    }

    @Test
    void compute_none_orUnknown_isZero() {
        assertThat(ErpTaxCalculator.compute("NONE", new BigDecimal("10000")))
                .isEqualByComparingTo("0.00");
        assertThat(ErpTaxCalculator.compute(null, new BigDecimal("10000")))
                .isEqualByComparingTo("0.00");
        assertThat(ErpTaxCalculator.compute("UNKNOWN", new BigDecimal("10000")))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void compute_negativeOrNullGross_isZero() {
        assertThat(ErpTaxCalculator.compute("SALARY", new BigDecimal("-100")))
                .isEqualByComparingTo("0.00");
        assertThat(ErpTaxCalculator.compute("SALARY", null))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void compute_scaleIsTwoHalfUp() {
        // 应纳税所得额 3000.01：3000.01 × 10% - 210 = 90.001 -> 90.00
        BigDecimal tax = ErpTaxCalculator.compute("SALARY", new BigDecimal("8000.01"));
        assertThat(tax.scale()).isEqualTo(2);
    }

}
