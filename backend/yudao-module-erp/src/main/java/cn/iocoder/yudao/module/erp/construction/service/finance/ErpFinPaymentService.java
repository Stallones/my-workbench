package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import jakarta.validation.Valid;

/**
 * erp 付款 Service 接口
 */
public interface ErpFinPaymentService {

    /**
     * 创建付款单（草稿）
     *
     * @param createReqVO 创建信息
     * @return 付款单编号
     */
    Long createPayment(@Valid PaymentSaveReqVO createReqVO);

    /**
     * 创建并过账付款单（一步）：草稿 -> 已审批 -> 已过账
     *
     * 整体在同一事务内执行，任一步失败全部回滚。
     *
     * @param createReqVO 创建信息
     * @return 付款单编号
     */
    Long createAndPostPayment(@Valid PaymentSaveReqVO createReqVO);

    /**
     * 修改付款单（仅草稿）
     *
     * @param updateReqVO 修改信息
     */
    void updatePayment(@Valid PaymentSaveReqVO updateReqVO);

    /**
     * 删除付款单（仅草稿）
     *
     * @param id 付款单编号
     */
    void deletePayment(Long id);

    /**
     * 校验付款单存在
     *
     * @param id 付款单编号
     * @return 付款单
     */
    ErpFinPaymentDO validatePaymentExists(Long id);

    /**
     * 获得付款单（含明细）
     *
     * @param id 付款单编号
     * @return 付款单
     */
    PaymentRespVO getPayment(Long id);

    /**
     * 获得付款单分页
     *
     * @param pageReqVO 分页查询
     * @return 付款单分页
     */
    PageResult<PaymentRespVO> getPaymentPage(PaymentPageReqVO pageReqVO);

    /**
     * 审批付款单：草稿 -> 已审批
     *
     * @param id 付款单编号
     */
    void approvePayment(Long id);

    /**
     * 付款过账：已审批/失败 -> 已过账；事务内回写源单并写费用成本
     *
     * 重试时仅处理待处理明细，已成功明细不重复处理。
     *
     * @param id 付款单编号
     */
    void postPayment(Long id);

    /**
     * 将已过账的成功明细标记失败，并回滚源单
     *
     * @param failReqVO 失败信息
     */
    void markPaymentItemFailed(@Valid PaymentFailReqVO failReqVO);

    /**
     * 回退指定源单下所有已成功的付款明细；返回是否发生过回退。
     */
    boolean reverseSuccessItems(String bizType, Long bizId, String failReason);

    /**
     * 作废付款单：草稿/已审批 -> 已作废
     *
     * @param id 付款单编号
     */
    void voidPayment(Long id);

    /**
     * 出纳确认过账：补齐账户/日期/方式后，在同一事务内审批并过账
     *
     * @param confirmReqVO 确认信息
     */
    void confirmPostPayment(@Valid PaymentConfirmReqVO confirmReqVO);

    /**
     * 出纳退回待确认付款（草稿或历史已审批未过账）：记录退回原因并作废
     *
     * @param returnReqVO 退回信息
     */
    void returnPayment(@Valid CashSettlementReturnReqVO returnReqVO);

}
