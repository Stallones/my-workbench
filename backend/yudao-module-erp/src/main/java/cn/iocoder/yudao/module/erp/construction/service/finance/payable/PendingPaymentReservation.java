package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 源单待出纳确认付款单（DRAFT / APPROVED）的在途占用汇总。
 */
public record PendingPaymentReservation(
        BigDecimal signedAmount,
        BigDecimal absAmount,
        List<String> paymentNos
) {

    public static final PendingPaymentReservation EMPTY =
            new PendingPaymentReservation(zero(), zero(), Collections.emptyList());

    public boolean hasPending() {
        return absAmount.signum() > 0 && !paymentNos.isEmpty();
    }

}
