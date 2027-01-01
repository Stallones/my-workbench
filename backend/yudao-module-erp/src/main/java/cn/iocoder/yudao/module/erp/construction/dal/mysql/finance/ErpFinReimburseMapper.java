package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.util.StrUtil;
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
        return selectPage(reqVO, ClaimantSearch.empty());
    }

    default PageResult<ErpFinReimburseDO> selectPage(ReimbursePageReqVO reqVO,
                                                     ClaimantSearch claimantSearch) {
        return selectPage(reqVO, buildPageQuery(reqVO, claimantSearch));
    }

    static LambdaQueryWrapperX<ErpFinReimburseDO> buildPageQuery(
            ReimbursePageReqVO reqVO, ClaimantSearch claimantSearch) {
        String claimantType = StrUtil.blankToDefault(reqVO.getClaimantType(), reqVO.getApplicantType());
        Long claimantId = reqVO.getClaimantId() != null
                ? reqVO.getClaimantId() : reqVO.getApplicantId();
        LambdaQueryWrapperX<ErpFinReimburseDO> query = new LambdaQueryWrapperX<ErpFinReimburseDO>()
                // 按明细费用类型筛选：EXISTS 子查询对单头分页无重复行
                .exists(reqVO.getExpenseCategory() != null,
                        "SELECT 1 FROM erp_fin_reimburse_item i "
                                + "WHERE i.reimburse_id = erp_fin_reimburse.id "
                                + "AND i.expense_category = {0} AND i.deleted = 0",
                        reqVO.getExpenseCategory())
                .likeIfPresent(ErpFinReimburseDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpFinReimburseDO::getClaimantType, claimantType)
                .eqIfPresent(ErpFinReimburseDO::getClaimantId, claimantId)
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
        query
                .eqIfPresent(ErpFinReimburseDO::getPayWithSalary, reqVO.getPayWithSalary())
                .betweenIfPresent(ErpFinReimburseDO::getReimburseDate, reqVO.getReimburseDate())
                .betweenIfPresent(ErpFinReimburseDO::getReimburseDate, reqVO.getExpenseDate())
                .orderByDesc(ErpFinReimburseDO::getReimburseDate)
                .orderByDesc(ErpFinReimburseDO::getId);
        applyClaimantNameFilters(query, reqVO, claimantSearch);
        return query;
    }

    private static void applyClaimantNameFilters(LambdaQueryWrapperX<ErpFinReimburseDO> query,
                                                 ReimbursePageReqVO reqVO,
                                                 ClaimantSearch claimantSearch) {
        String exactName = StrUtil.trimToNull(reqVO.getClaimantNameExact());
        if (exactName != null) {
            query.and(wrapper -> wrapper
                    .isNull(ErpFinReimburseDO::getClaimantId)
                    .eq(ErpFinReimburseDO::getClaimantName, exactName));
        }
        String keyword = StrUtil.trimToNull(reqVO.getClaimantName());
        if (keyword == null) {
            return;
        }
        ClaimantSearch search = claimantSearch != null ? claimantSearch : ClaimantSearch.empty();
        if (search.overflow()) {
            query.apply(
                    "((claimant_type = {0} AND EXISTS ("
                            + "SELECT 1 FROM erp_worker w "
                            + "WHERE w.id = erp_fin_reimburse.claimant_id "
                            + "AND LOWER(w.name) LIKE CONCAT('%', LOWER({3}), '%'))) "
                            + "OR (claimant_type = {1} AND EXISTS ("
                            + "SELECT 1 FROM erp_team t "
                            + "WHERE t.id = erp_fin_reimburse.claimant_id "
                            + "AND LOWER(t.name) LIKE CONCAT('%', LOWER({3}), '%'))) "
                            + "OR (claimant_type = {2} AND EXISTS ("
                            + "SELECT 1 FROM system_users u "
                            + "WHERE u.id = erp_fin_reimburse.claimant_id "
                            + "AND LOWER(u.nickname) LIKE CONCAT('%', LOWER({3}), '%'))) "
                            + "OR (claimant_id IS NULL "
                            + "AND LOWER(claimant_name) LIKE CONCAT('%', LOWER({3}), '%')))",
                    "WORKER", "TEAM", "EMPLOYEE", keyword);
            return;
        }
        query.and(wrapper -> {
            wrapper.nested(branch -> branch
                    .isNull(ErpFinReimburseDO::getClaimantId)
                    .like(ErpFinReimburseDO::getClaimantName, keyword));
            if (search.workerIds() != null && !search.workerIds().isEmpty()) {
                wrapper.or(branch -> branch
                        .eq(ErpFinReimburseDO::getClaimantType, "WORKER")
                        .in(ErpFinReimburseDO::getClaimantId, search.workerIds()));
            }
            if (search.teamIds() != null && !search.teamIds().isEmpty()) {
                wrapper.or(branch -> branch
                        .eq(ErpFinReimburseDO::getClaimantType, "TEAM")
                        .in(ErpFinReimburseDO::getClaimantId, search.teamIds()));
            }
            if (search.employeeIds() != null && !search.employeeIds().isEmpty()) {
                wrapper.or(branch -> branch
                        .eq(ErpFinReimburseDO::getClaimantType, "EMPLOYEE")
                        .in(ErpFinReimburseDO::getClaimantId, search.employeeIds()));
            }
        });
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
                .betweenIfPresent(ErpFinReimburseDO::getReimburseDate, filter.getExpenseDate())
                .select(ErpFinReimburseDO::getId,
                        ErpFinReimburseDO::getProjectId,
                        ErpFinReimburseDO::getClaimantType,
                        ErpFinReimburseDO::getClaimantId,
                        ErpFinReimburseDO::getClaimantName,
                        ErpFinReimburseDO::getTotalAmount)
                .orderByAsc(ErpFinReimburseDO::getId));
    }

    record ClaimantSearch(List<Long> workerIds, List<Long> teamIds,
                          List<Long> employeeIds, boolean overflow) {

        public static ClaimantSearch empty() {
            return new ClaimantSearch(List.of(), List.of(), List.of(), false);
        }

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

    default List<ErpFinReimburseDO> selectListByPayrollIds(java.util.Collection<Long> payrollIds) {
        if (cn.hutool.core.collection.CollUtil.isEmpty(payrollIds)) {
            return java.util.Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseDO>()
                .in(ErpFinReimburseDO::getPayrollId, payrollIds)
                .orderByAsc(ErpFinReimburseDO::getId));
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
                .setSql("paid_amount = GREATEST(approved_amount, 0)"));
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
