package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * erp 报销单 Mapper
 */
@Mapper
public interface ErpFinReimburseMapper extends BaseMapperX<ErpFinReimburseDO> {

    default PageResult<ErpFinReimburseDO> selectPage(ReimbursePageReqVO reqVO) {
        LambdaQueryWrapperX<ErpFinReimburseDO> query = new LambdaQueryWrapperX<ErpFinReimburseDO>()
                // 按明细费用类型筛选：EXISTS 子查询对单头分页无重复行
                .exists(reqVO.getExpenseCategory() != null,
                        "SELECT 1 FROM erp_fin_reimburse_item i "
                                + "WHERE i.reimburse_id = erp_fin_reimburse.id "
                                + "AND i.expense_category = {0} AND i.deleted = 0",
                        reqVO.getExpenseCategory())
                .likeIfPresent(ErpFinReimburseDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinReimburseDO::getClaimantType, reqVO.getApplicantType())
                .eqIfPresent(ErpFinReimburseDO::getClaimantId, reqVO.getApplicantId())
                .exists(reqVO.getPurchaseInId() != null,
                        "SELECT 1 FROM erp_fin_reimburse_purchase_in rp "
                                + "WHERE rp.reimburse_id = erp_fin_reimburse.id "
                                + "AND rp.purchase_in_id = {0} AND rp.deleted = 0",
                        reqVO.getPurchaseInId());
        if (Boolean.TRUE.equals(reqVO.getUnassignedProject())) {
            query.isNull(ErpFinReimburseDO::getProjectId);
        } else {
            query.eqIfPresent(ErpFinReimburseDO::getProjectId, reqVO.getProjectId());
        }
        query.eqIfPresent(ErpFinReimburseDO::getStatus, reqVO.getStatus());
        return selectPage(reqVO, query
                .eqIfPresent(ErpFinReimburseDO::getPayWithSalary, reqVO.getPayWithSalary())
                .eqIfPresent(ErpFinReimburseDO::getClaimantName, reqVO.getClaimantNameExact())
                .likeIfPresent(ErpFinReimburseDO::getClaimantName, reqVO.getClaimantName())
                .betweenIfPresent(ErpFinReimburseDO::getReimburseDate, reqVO.getReimburseDate())
                .betweenIfPresent(ErpFinReimburseDO::getExpenseDate, reqVO.getExpenseDate())
                .orderByDesc(ErpFinReimburseDO::getReimburseDate)
                .orderByDesc(ErpFinReimburseDO::getId));
    }

    default List<ErpFinReimburseDO> selectListForTree() {
        return selectListForTree(new ReimburseTreeReqVO());
    }

    default List<ErpFinReimburseDO> selectListForTree(ReimburseTreeReqVO reqVO) {
        ReimburseTreeReqVO filter = reqVO != null ? reqVO : new ReimburseTreeReqVO();
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseDO>()
                .eqIfPresent(ErpFinReimburseDO::getStatus, filter.getStatus())
                .exists(filter.getExpenseCategory() != null,
                        "SELECT 1 FROM erp_fin_reimburse_item i "
                                + "WHERE i.reimburse_id = erp_fin_reimburse.id "
                                + "AND i.expense_category = {0} AND i.deleted = 0",
                        filter.getExpenseCategory())
                .betweenIfPresent(ErpFinReimburseDO::getExpenseDate, filter.getExpenseDate())
                .select(ErpFinReimburseDO::getId,
                        ErpFinReimburseDO::getProjectId,
                        ErpFinReimburseDO::getApplicantType,
                        ErpFinReimburseDO::getApplicantId,
                        ErpFinReimburseDO::getClaimantType,
                        ErpFinReimburseDO::getClaimantId,
                        ErpFinReimburseDO::getClaimantName,
                        ErpFinReimburseDO::getAmount,
                        ErpFinReimburseDO::getTotalAmount)
                .orderByAsc(ErpFinReimburseDO::getId));
    }

    default ErpFinReimburseDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReimburseDO::getId, id);
    }

    /**
     * 获取 PostgreSQL 事务级咨询锁，串行化工资确认/归集与随工资报销审批。
     *
     * 工资单存在 ALL/TEAM 跨项目范围，固定同一把锁可避免多范围锁排序死锁；
     * 该链路是低并发的月度结算操作，串行化成本可接受。
     */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(hashtext('erp_pay_with_salary'))")
    Long lockPayWithSalary();

    /**
     * 查询截至指定日期已审批、随工资发放、尚未进入工资单的报销
     *
     * @param endDate   结束日期（含）
     * @param projectId 项目编号，为空时不过滤
     * @return 报销列表
     */
    default List<ErpFinReimburseDO> selectListApprovedPayWithSalary(LocalDate endDate,
                                                                         Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseDO>()
                .eqIfPresent(ErpFinReimburseDO::getProjectId, projectId)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .eq(ErpFinReimburseDO::getPayWithSalary, true)
                .isNull(ErpFinReimburseDO::getPayrollId)
                .le(ErpFinReimburseDO::getReimburseDate, endDate)
                .orderByAsc(ErpFinReimburseDO::getId));
    }

    default List<ErpFinReimburseDO> selectListByPayrollId(Long payrollId) {
        return selectList(ErpFinReimburseDO::getPayrollId, payrollId);
    }

    default List<ErpFinReimburseDO> selectListByStatus(Integer status) {
        return selectList(ErpFinReimburseDO::getStatus, status);
    }

    /**
     * 将报销单回写工资单编号；仅允许已审批且尚未关联工资单的报销被抢占
     *
     * @param id        报销单编号
     * @param payrollId 工资单编号
     * @return 更新行数
     */
    default int updatePayrollId(Long id, Long payrollId) {
        return update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .isNull(ErpFinReimburseDO::getPayrollId)
                .set(ErpFinReimburseDO::getPayrollId, payrollId));
    }

    /**
     * 工资作废时释放报销单关联；报销状态保持已审批
     *
     * @param payrollId 工资单编号
     * @return 更新行数
     */
    default int clearPayrollId(Long payrollId) {
        return update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getPayrollId, payrollId)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getPayrollId, null));
    }

    /**
     * 工资发放后，将随工资发放的报销回写为已付款
     *
     * @param payrollId 工资单编号
     * @return 更新行数
     */
    default int markPaidByPayroll(Long payrollId) {
        return update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getPayrollId, payrollId)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.PAID.getStatus())
                .setSql("paid_amount = GREATEST(approved_amount - loan_offset_amount, 0)"));
    }

    /**
     * 工资付款回滚后，恢复随工资发放的报销为已审批、未付款
     *
     * @param payrollId 工资单编号
     * @return 更新行数
     */
    default int revertPaidByPayroll(Long payrollId) {
        return update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getPayrollId, payrollId)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.PAID.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getPaidAmount, BigDecimal.ZERO));
    }

}
