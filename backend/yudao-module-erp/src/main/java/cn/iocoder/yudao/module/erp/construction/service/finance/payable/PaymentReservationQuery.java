package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 应付反向查询端口：统一源单在途付款占用（DRAFT / APPROVED）、生效付款检查与付款明细只读记录。
 */
public interface PaymentReservationQuery {

    /**
     * 是否存在待出纳确认的付款单（DRAFT 或 APPROVED）。
     */
    boolean hasPendingPayment(String bizType, Long bizId);

    /**
     * 是否存在有效付款单（DRAFT、APPROVED 或 POSTED）。
     */
    boolean hasActivePayment(String bizType, Long bizId);

    /**
     * 批量查询指定业务类型与主键集合的待确认付款占用。
     */
    Map<Long, PendingPaymentReservation> getPendingReservations(String bizType, Collection<Long> bizIds);

    /**
     * 查询全库待确认付款占用，键格式为 {@code bizType + ":" + bizId}。
     */
    Map<String, PendingPaymentReservation> getAllPendingReservations();

    /**
     * 查询指定源单的付款明细记录（含失败/作废单，按付款明细编号升序）。
     */
    List<SourcePaymentRecord> getPaymentRecords(String bizType, Long bizId);

}
