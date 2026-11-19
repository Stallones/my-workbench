package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * erp 报销单 Mapper
 */
@Mapper
public interface ErpFinReimburseMapper extends BaseMapperX<ErpFinReimburseDO> {

    default PageResult<ErpFinReimburseDO> selectPage(ReimbursePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinReimburseDO>()
                // 按明细费用类型筛选：EXISTS 子查询对单头分页无重复行
                .exists(reqVO.getExpenseCategory() != null,
                        "SELECT 1 FROM erp_fin_reimburse_item i "
                                + "WHERE i.reimburse_id = erp_fin_reimburse.id "
                                + "AND i.expense_category = {0} AND i.deleted = 0",
                        reqVO.getExpenseCategory())
                .likeIfPresent(ErpFinReimburseDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinReimburseDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinReimburseDO::getApplicantType, reqVO.getApplicantType())
                .eqIfPresent(ErpFinReimburseDO::getApplicantId, reqVO.getApplicantId())
                .eqIfPresent(ErpFinReimburseDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpFinReimburseDO::getPayWithSalary, reqVO.getPayWithSalary())
                .betweenIfPresent(ErpFinReimburseDO::getReimburseDate, reqVO.getReimburseDate())
                .orderByDesc(ErpFinReimburseDO::getReimburseDate)
                .orderByDesc(ErpFinReimburseDO::getId));
    }

    default ErpFinReimburseDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReimburseDO::getId, id);
    }

    /**
     * 查询期间内已审批、随工资发放、尚未进入工资单的报销
     *
     * @param beginDate 开始日期（含）
     * @param endDate   结束日期（含）
     * @param projectId 项目编号，为空时不过滤
     * @return 报销列表
     */
    default List<ErpFinReimburseDO> selectListApprovedPayWithSalary(LocalDate beginDate, LocalDate endDate,
                                                                         Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseDO>()
                .eqIfPresent(ErpFinReimburseDO::getProjectId, projectId)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .eq(ErpFinReimburseDO::getPayWithSalary, true)
                .isNull(ErpFinReimburseDO::getPayrollId)
                .ge(ErpFinReimburseDO::getReimburseDate, beginDate)
                .le(ErpFinReimburseDO::getReimburseDate, endDate)
                .orderByAsc(ErpFinReimburseDO::getId));
    }

    default List<ErpFinReimburseDO> selectListByPayrollId(Long payrollId) {
        return selectList(ErpFinReimburseDO::getPayrollId, payrollId);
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
