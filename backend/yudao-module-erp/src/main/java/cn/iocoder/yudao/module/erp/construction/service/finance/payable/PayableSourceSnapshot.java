package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.math.BigDecimal;
import java.util.Set;

/**
 * 付款创建/更新时从应付源单读取的统一快照。
 */
public record PayableSourceSnapshot(
        BigDecimal payableAmount,
        BigDecimal paidAmount,
        Long projectId,
        String bizNo,
        Long supplierId,
        Set<Long> projectIds) {
}
