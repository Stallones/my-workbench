package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.util.Collection;
import java.util.Map;

/**
 * 统一往来方名称解析器：收敛工人、班组、员工、供应商、分包商、客户与账户的批量名称解析，
 * 以及报销/餐费自由收款方付款单的兜底回填。
 */
public interface CounterpartyResolver {

    /**
     * 批量解析往来方名称。
     *
     * @param keys 往来方键集合
     * @return 以入参原 {@link CounterpartyKey} 为键的名称映射（跳过空名称与未知类型）
     */
    Map<CounterpartyKey, String> resolveNames(Collection<CounterpartyKey> keys);

    /**
     * 回填收款方名称为空的报销/餐费付款单（如 payeeType=OTHER）往来方名称。
     *
     * @param missingPaymentTypesById paymentId -> paymentType 映射
     * @return paymentId -> 回填名称（餐费无明细 payeeName 时默认返回"餐费"）
     */
    Map<Long, String> resolveFallbackPaymentPayeeNames(Map<Long, String> missingPaymentTypesById);

}
