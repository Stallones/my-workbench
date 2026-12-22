package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * erp 报销 Service 接口
 */
public interface ErpFinReimburseService {

    /**
     * 创建报销单（草稿）
     *
     * @param createReqVO 创建信息
     * @return 报销单编号
     */
    Long createReimburse(@Valid ReimburseSaveReqVO createReqVO);

    /**
     * 修改报销单（仅草稿）
     *
     * @param updateReqVO 修改信息
     */
    void updateReimburse(@Valid ReimburseSaveReqVO updateReqVO);

    /**
     * 删除报销单（仅草稿）
     *
     * @param id 报销单编号
     */
    void deleteReimburse(Long id);

    /**
     * 校验报销单存在
     *
     * @param id 报销单编号
     * @return 报销单
     */
    ErpFinReimburseDO validateReimburseExists(Long id);

    /**
     * 加行锁获得报销单，必须在事务中调用
     *
     * @param id 报销单编号
     * @return 报销单
     */
    ErpFinReimburseDO getReimburseForUpdate(Long id);

    /**
     * 获得报销单（含明细）
     *
     * @param id 报销单编号
     * @return 报销单
     */
    ReimburseRespVO getReimburse(Long id);

    /**
     * 获得报销单分页
     *
     * @param pageReqVO 分页查询
     * @return 报销单分页
     */
    PageResult<ReimburseRespVO> getReimbursePage(ReimbursePageReqVO pageReqVO);

    /**
     * 获得报销左侧树结构（一级项目、二级报销人及单据汇总）
     *
     * @return 树节点列表
     */
    default List<ReimburseTreeRespVO> getReimburseTree() {
        return getReimburseTree(new ReimburseTreeReqVO());
    }

    /**
     * 获得报销左侧树结构（按状态、费用类型、消费日期筛选）
     *
     * @param reqVO 筛选条件
     * @return 树节点列表
     */
    List<ReimburseTreeRespVO> getReimburseTree(ReimburseTreeReqVO reqVO);

    /**
     * 审批报销单：草稿 -> 已审批；按明细分摊审批金额写成本，可冲借支
     *
     * @param approveReqVO 审批信息
     */
    void approveReimburse(@Valid ReimburseApproveReqVO approveReqVO);

    /**
     * 批量审批报销单：逐条按报销总额全额审批，任一条失败整体回滚
     *
     * @param batchApproveReqVO 批量审批信息
     */
    void batchApproveReimburse(@Valid ReimburseBatchApproveReqVO batchApproveReqVO);

    /**
     * 退回已审批报销单回草稿：校验未进入工资单/未付款/无待确认付款后反冲借支并返回草稿修改
     *
     * @param id 报销单编号
     */
    void returnReimburse(Long id);

    /**
     * 退回已审批报销单回草稿（附带退回原因，记入单据事件）
     *
     * @param id           报销单编号
     * @param returnReason 退回原因
     */
    void returnReimburse(Long id, String returnReason);

    /**
     * 从报销上游页面退回已审批报销单：仅允许未进工资单的「随工资发放」报销；普通报销须在应付台账退回
     *
     * @param id 报销单编号
     */
    void returnReimburseFromUpstream(Long id);

    /**
     * 作废报销单：反冲成本/借支/采购应付回写并置为已作废
     *
     * @param id 报销单编号
     */
    void voidReimburse(Long id);

    /**
     * 批量核销：同一报销人的多条报销，账户打款（私户优先）或冲抵个人借支后补付
     *
     * @param settleReqVO 核销信息
     */
    void batchSettleReimburse(@Valid ReimburseBatchSettleReqVO settleReqVO);

    /**
     * 取消核销：回退付款、借支、采购应付与项目成本，退回待报销草稿
     *
     * @param id 报销单编号
     */
    void unsettleReimburse(Long id);

    /**
     * 获得可关联的采购垫付入库单（已审核、私户垫付、未结清）
     *
     * @param projectId 项目编号，可空
     * @param keyword   入库单号关键字，可空
     * @return 可关联入库单列表
     */
    List<ReimbursePurchaseInRespVO> getEligiblePurchaseInList(Long projectId, String keyword);

    /**
     * 新增报销附件
     *
     * @param createReqVO 附件信息
     * @return 附件编号
     */
    Long createReimburseAttachment(@Valid ReimburseAttachmentSaveReqVO createReqVO);

    /**
     * 删除报销附件
     *
     * @param id 附件编号
     */
    void deleteReimburseAttachment(Long id);

    /**
     * 获得报销附件列表
     *
     * @param reimburseId 报销单编号
     * @return 附件列表
     */
    List<ReimburseAttachmentRespVO> getReimburseAttachmentList(Long reimburseId);

    /**
     * 获得截至指定日期已审批、随工资发放、尚未进入工资单的报销。
     *
     * 不限制起始日期，上一期确认后才审批的报销会自动进入下一期工资。
     *
     * @param endDate   结束日期（含）
     * @param projectId 项目编号，为空时不过滤
     * @param teamId    班组编号，为空时不过滤
     * @return 报销列表
     */
    List<ErpFinReimburseDO> getApprovedSalaryReimburseList(LocalDate endDate,
                                                                 Long projectId, Long teamId);

    /**
     * 串行化工资确认/归集与随工资报销审批
     */
    void lockPayWithSalary();

    /**
     * 获得报销明细
     *
     * @param reimburseIds 报销单编号数组
     * @return 明细列表
     */
    List<ErpFinReimburseItemDO> getReimburseItemList(Collection<Long> reimburseIds);

    /**
     * 将报销单回写工资单编号；已审批且未被占用的报销才更新，否则抛业务异常
     *
     * @param reimburseIds 报销单编号数组
     * @param payrollId    工资单编号
     */
    void linkPayroll(Collection<Long> reimburseIds, Long payrollId);

    /**
     * 工资作废时释放报销单关联，报销状态保持已审批
     *
     * @param payrollId 工资单编号
     */
    void releasePayroll(Long payrollId);

    /**
     * 付款过账：更新已付金额、付款单编号；全额时状态 -> 已付款
     *
     * @param id        报销单编号
     * @param amount    本次付款金额
     * @param paymentId 付款单编号
     */
    void applyPayment(Long id, BigDecimal amount, Long paymentId);

    /**
     * 付款明细回滚：回退已付金额；未付清时状态保持已审批
     *
     * @param id        报销单编号
     * @param amount    本次回滚金额
     * @param paymentId 付款单编号
     */
    void reversePayment(Long id, BigDecimal amount, Long paymentId);

    /**
     * 工资发放后，将随工资发放的报销回写为已付款
     *
     * @param payrollId 工资单编号
     */
    void markPaidByPayroll(Long payrollId);

    /**
     * 工资付款回滚后，恢复随工资发放的报销为已审批、未付款
     *
     * @param payrollId 工资单编号
     */
    void revertPaidByPayroll(Long payrollId);

}
