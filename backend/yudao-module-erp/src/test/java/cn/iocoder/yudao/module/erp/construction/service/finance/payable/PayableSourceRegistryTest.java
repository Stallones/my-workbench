package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_SOURCE_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_BIZ_TYPE_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link PayableSourceRegistry} 单元测试
 */
class PayableSourceRegistryTest {

    @Test
    void constructor_rejectsDuplicateBizType() {
        PayableSource s1 = new PassthroughPayableSource("TAX");
        PayableSource s2 = new PassthroughPayableSource("TAX");

        assertThatThrownBy(() -> new PayableSourceRegistry(List.of(s1, s2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TAX");
    }

    @Test
    void require_unknownBizType_throwsPaymentItemBizTypeInvalid() {
        PayableSourceRegistry registry = new PayableSourceRegistry(
                List.of(new PassthroughPayableSource("PREPAY")));

        assertThatThrownBy(() -> registry.require("NO_SUCH_TYPE"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_BIZ_TYPE_INVALID.getCode());
    }

    @Test
    void resolveLedgerSources_supportsNullSingleTypeGroupsAndRejectsUnknown() {
        PayableSource purchaseIn = ledgerStub("PURCHASE_IN", "PURCHASE");
        PayableSource purchaseReturn = ledgerStub("PURCHASE_RETURN", "PURCHASE");
        PayableSource machineShift = ledgerStub("MACHINE_SHIFT", "MACHINE");
        PayableSource prepay = new PassthroughPayableSource("PREPAY");

        PayableSourceRegistry registry = new PayableSourceRegistry(
                List.of(purchaseIn, purchaseReturn, machineShift, prepay));

        assertThat(registry.allLedgerSources()).containsExactly(purchaseIn, purchaseReturn, machineShift);
        assertThat(registry.resolveLedgerSources(null)).containsExactly(purchaseIn, purchaseReturn, machineShift);
        assertThat(registry.resolveLedgerSources("PURCHASE")).containsExactly(purchaseIn, purchaseReturn);
        assertThat(registry.resolveLedgerSources("MACHINE")).containsExactly(machineShift);
        assertThat(registry.resolveLedgerSources("PURCHASE_IN")).containsExactly(purchaseIn);
        assertThatThrownBy(() -> registry.resolveLedgerSources("PREPAY"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYABLE_SOURCE_TYPE_INVALID.getCode());
    }

    @Test
    void productionConfiguration_coversEveryPaymentItemBizType() {
        PayableSourceConfiguration config = new PayableSourceConfiguration();
        List<PayableSource> all = List.of(
                ledgerStub(PaymentItemBizTypeEnum.PURCHASE_IN.getBizType(), "PURCHASE"),
                ledgerStub(PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType(), "PURCHASE"),
                ledgerStub(PaymentItemBizTypeEnum.PAYROLL.getBizType(), null),
                ledgerStub(PaymentItemBizTypeEnum.REIMBURSE.getBizType(), null),
                ledgerStub(PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType(), "MACHINE"),
                ledgerStub(PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType(), "MACHINE"),
                ledgerStub(PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), "MEAL"),
                ledgerStub(PaymentItemBizTypeEnum.MEAL_SETTLEMENT.getBizType(), "MEAL"),
                new PassthroughPayableSource(PaymentItemBizTypeEnum.LOAN.getBizType()),
                new DirectCostPayableSource(PaymentItemBizTypeEnum.TAX.getBizType(),
                        CostTypeEnum.TAX.getCostType(), null, null),
                new DirectCostPayableSource(PaymentItemBizTypeEnum.OTHER.getBizType(),
                        CostTypeEnum.EXPENSE.getCostType(), null, null),
                config.subcontractSettlementPayableSource(),
                config.prepayPayableSource());

        PayableSourceRegistry registry = new PayableSourceRegistry(all);
        for (PaymentItemBizTypeEnum bizType : PaymentItemBizTypeEnum.values()) {
            assertThat(registry.require(bizType.getBizType())).isNotNull();
        }
    }

    private static PayableSource ledgerStub(String bizType, String group) {
        return new PayableSource() {
            @Override
            public String bizType() {
                return bizType;
            }

            @Override
            public String sourceGroup() {
                return group;
            }

            @Override
            public boolean isPayableLedgerSource() {
                return true;
            }

            @Override
            public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
                return null;
            }

            @Override
            public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
            }

            @Override
            public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
            }
        };
    }

}
