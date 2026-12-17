package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * 注册参数化直接成本与直通型 {@link PayableSource} 实例，确保 {@link PaymentItemBizTypeEnum} 全枚举覆盖。
 */
@Configuration
public class PayableSourceConfiguration {

    @Bean
    @Order(90)
    public PayableSource taxPayableSource(ErpProjectCostService projectCostService,
                                          PaymentAllocationWriter allocationWriter) {
        return new DirectCostPayableSource(
                PaymentItemBizTypeEnum.TAX.getBizType(),
                CostTypeEnum.TAX.getCostType(),
                projectCostService,
                allocationWriter);
    }

    @Bean
    @Order(100)
    public PayableSource otherExpensePayableSource(ErpProjectCostService projectCostService,
                                                   PaymentAllocationWriter allocationWriter) {
        return new DirectCostPayableSource(
                PaymentItemBizTypeEnum.OTHER.getBizType(),
                CostTypeEnum.EXPENSE.getCostType(),
                projectCostService,
                allocationWriter);
    }

    @Bean
    @Order(110)
    public PayableSource subcontractSettlementPayableSource() {
        return new PassthroughPayableSource(PaymentItemBizTypeEnum.SUBCONTRACT_SETTLEMENT.getBizType());
    }

    @Bean
    @Order(120)
    public PayableSource prepayPayableSource() {
        return new PassthroughPayableSource(PaymentItemBizTypeEnum.PREPAY.getBizType());
    }

}
