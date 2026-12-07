package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import jakarta.validation.Valid;

/**
 * erp 付款计划 Service 接口
 *
 * 计划未执行（status=0）时可编辑/删除/生成应收；生成后回写 receivable_id。
 * 应收作废时由应收/收款服务调用 {@link #resetPlanByReceivableId(Long)} 回置计划。
 */
public interface ErpFinPaymentPlanService {

    /**
     * 创建付款计划
     *
     * @param createReqVO 创建信息
     * @return 计划编号
     */
    Long createPaymentPlan(@Valid PaymentPlanSaveReqVO createReqVO);

    /**
     * 更新付款计划（仅未执行且未关联应收）
     *
     * @param updateReqVO 更新信息
     */
    void updatePaymentPlan(@Valid PaymentPlanSaveReqVO updateReqVO);

    /**
     * 删除付款计划（仅未执行且未关联应收）
     *
     * @param id 计划编号
     */
    void deletePaymentPlan(Long id);

    /**
     * 获得付款计划
     *
     * @param id 计划编号
     * @return 付款计划
     */
    PaymentPlanRespVO getPaymentPlan(Long id);

    /**
     * 获得付款计划分页
     *
     * @param pageReqVO 分页查询
     * @return 付款计划分页
     */
    PageResult<PaymentPlanRespVO> getPaymentPlanPage(PaymentPlanPageReqVO pageReqVO);

    /**
     * 生成应收（仅未执行且未关联应收）：金额取计划金额、到期日取计划到期日
     *
     * @param id 计划编号
     * @return 生成的应收
     */
    ErpFinReceivableDO generateReceivable(Long id);

    /**
     * 按应收回置付款计划：status=10 -> 0，清空 receivable_id；无关联计划时幂等返回
     *
     * @param receivableId 应收编号
     */
    void resetPlanByReceivableId(Long receivableId);

}
