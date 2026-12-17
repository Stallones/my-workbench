package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 源单关联付款单明细只读视图（用于详情页审计展示）。
 */
public record SourcePaymentRecord(
        Long paymentId,
        String paymentNo,
        LocalDate paymentDate,
        Integer paymentStatus,
        Integer itemStatus,
        BigDecimal amount,
        String failReason
) {
}
