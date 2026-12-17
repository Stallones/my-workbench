package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 应付与付款明细源单生命周期端口：统一每种 {@code PaymentItemBizTypeEnum} 的快照读取、
 * 收款方校验、过账回写（含项目分摊或直接成本）、失败/退回反冲与应付台账查询/未付汇总。
 */
public interface PayableSource {

    /**
     * @return 对应的 {@code PaymentItemBizTypeEnum.getBizType()}
     */
    String bizType();

    /**
     * @return 应付查询分组（{@code PURCHASE} / {@code MACHINE} / {@code MEAL}），无分组返回 {@code null}
     */
    default String sourceGroup() {
        return null;
    }

    /**
     * @return 若必须匹配指定付款单类型（如 {@code PURCHASE} / {@code MACHINE} / {@code MEAL}），返回对应 {@code PaymentTypeEnum.getType()}；否则 {@code null}
     */
    default String requiredPaymentType() {
        return sourceGroup();
    }

    /**
     * @return 创建/修改付款明细时是否必须传入有效的 {@code bizId}
     */
    default boolean requiresSourceBizId() {
        return false;
    }

    /**
     * @return 明细是否允许（且必须为）负数金额（目前仅 {@code PURCHASE_RETURN}）
     */
    default boolean allowsNegativeAmount() {
        return false;
    }

    /**
     * @return 是否进入统一应付台账与项目未付汇总
     */
    default boolean isPayableLedgerSource() {
        return false;
    }

    /**
     * 建单/改单阶段读取源单快照并校验源单可付状态。
     */
    PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount);

    /**
     * 建单/改单阶段校验付款单收款方与源单收款方的一致性。
     */
    default void validatePayeeOnDraft(PaymentSaveReqVO reqVO, PaymentItemSaveReqVO reqItem,
                                      PayableSourceSnapshot snapshot) {
    }

    /**
     * 过账阶段：在 {@code DB-1} 排序循环内对源单加锁复核、回写已付（或写直接成本），并写入项目分摊。
     */
    void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item);

    /**
     * 失败标记或已过账退回阶段：反向回滚源单已付或反冲直接成本。
     */
    void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item);

    /**
     * 查询进入统一应付台账的行列表。
     */
    default List<PayableRespVO> loadPayableRows(Long projectId) {
        return Collections.emptyList();
    }

    /**
     * 累计指定项目列表的未付金额，多项目比例估算时记录到 {@code estimatedProjectIds}。
     */
    default void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
    }

}
