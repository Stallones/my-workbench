package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * erp 统一应付台账查询 Service 接口
 *
 * 应付台账不建物理表，统一聚合采购入库、采购退货、工资单、报销单；
 * 机械月结（MACHINE_SETTLEMENT）为阶段二预留，暂不返回数据。
 */
public interface ErpPayableQueryService {

    /**
     * 统一应付台账分页
     *
     * @param reqVO 分页查询
     * @return 应付分页
     */
    PageResult<PayableRespVO> getPayablePage(PayablePageReqVO reqVO);

    /**
     * 可付明细列表（给付款单选源单）
     *
     * 采购入库返回未付余额为正的明细；采购退货返回可退余额（负向未付）；
     * 工资/报销返回未付余额为正的明细。
     *
     * @param reqVO 查询条件
     * @return 可付明细
     */
    List<PayableRespVO> getUnpaidList(PayableUnpaidListReqVO reqVO);

    /**
     * 按项目 + 来源汇总应付
     *
     * @param reqVO 查询条件
     * @return 汇总列表
     */
    List<PayableSummaryRespVO> getSummary(PayableSummaryReqVO reqVO);

    /**
     * 按项目汇总统一应付净未付余额（项目毛利报表使用）
     *
     * 口径：PURCHASE_IN 正应付 + PURCHASE_RETURN 负应付；PAYROLL/REIMBURSE 按源单明细项目占比估算。
     * 无法归属项目的应付（项目为空的工资/报销）不计入任何项目，避免虚增项目负债。
     * 指定项目无应付时返回 0。
     *
     * @param projectIds 项目编号集合
     * @return 项目编号 -> 净未付余额
     */
    default Map<Long, BigDecimal> sumUnpaidByProject(Collection<Long> projectIds) {
        return sumUnpaidDetailByProject(projectIds).amountsByProject();
    }

    /**
     * 按项目汇总统一应付净未付余额，并标记哪些项目的余额含跨项目比例估算。
     *
     * 与 {@link #sumUnpaidByProject(Collection)} 同一口径；额外返回 estimatedProjectIds，
     * 用于毛利报表「应付含跨项目估算」标签。
     *
     * @param projectIds 项目编号集合
     * @return 金额与估算标记
     */
    UnpaidByProjectResult sumUnpaidDetailByProject(Collection<Long> projectIds);

    /**
     * 按项目汇总未付余额 + 估算项目集合
     */
    record UnpaidByProjectResult(Map<Long, BigDecimal> amountsByProject,
                                 Set<Long> estimatedProjectIds) {
    }

}
