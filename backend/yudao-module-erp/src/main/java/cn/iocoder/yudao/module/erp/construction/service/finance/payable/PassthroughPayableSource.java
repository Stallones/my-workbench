package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 直通型手工付款明细实现（SUBCONTRACT_SETTLEMENT / PREPAY）：无源单回写与成本写入。
 */
public class PassthroughPayableSource implements PayableSource {

    private final String bizType;

    public PassthroughPayableSource(String bizType) {
        this.bizType = bizType;
    }

    @Override
    public String bizType() {
        return bizType;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        return new PayableSourceSnapshot(scale(amount), zero(), null, null, null, Collections.emptySet());
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        item.setPayableAmount(scale(item.getAmount()));
        item.setPaidAmount(zero());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        // 无源单回写
    }

}
