package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinLoanService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_LOAN_AMOUNT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 借支放款付款明细生命周期实现：仅支持待放款借支全额放款，不进入统一应付池。
 */
@Component
@Order(80)
public class LoanPayableSource implements PayableSource {

    private final ErpFinLoanService finLoanService;

    public LoanPayableSource(ErpFinLoanService finLoanService) {
        this.finLoanService = finLoanService;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.LOAN.getBizType();
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        ErpFinLoanDO loan = finLoanService.validateLoanExists(bizId);
        if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        if (amount.compareTo(scale(loan.getAmount())) != 0) {
            throw exception(PAYMENT_LOAN_AMOUNT_MISMATCH, bizId, scale(loan.getAmount()));
        }
        return new PayableSourceSnapshot(
                scale(loan.getAmount()),
                zero(),
                null,
                loan.getNo(),
                null,
                Collections.emptySet());
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpFinLoanDO loan = finLoanService.getLoanForUpdate(item.getBizId());
        if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, item.getBizType(), item.getBizId());
        }
        if (scale(item.getAmount()).compareTo(scale(loan.getAmount())) != 0) {
            throw exception(PAYMENT_LOAN_AMOUNT_MISMATCH, item.getBizId(), scale(loan.getAmount()));
        }
        item.setPayableAmount(scale(loan.getAmount()));
        item.setPaidAmount(zero());
        finLoanService.payLoanWithPayment(item.getBizId(), payment.getId());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        finLoanService.reverseLoanPayment(item.getBizId(), payment.getId());
    }

}
