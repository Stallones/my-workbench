package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_SOURCE_TYPE_INVALID;

/**
 * erp 统一应付台账查询 Service 实现类
 *
 * 不建物理应付表，实时聚合采购入库、采购退货、工资单、报销单、机械台班与历史机械月结；
 * 跨项目工资/报销/机械月结按源单明细项目净额占比估算，并在 VO 标注 projectAllocationEstimated=true。
 */
@Service
@Validated
public class ErpPayableQueryServiceImpl implements ErpPayableQueryService {

    private static final int AMOUNT_SCALE = 6;
    private static final Integer PAYABLE_STATUS_UNPAID = 0;
    private static final Integer PAYABLE_STATUS_PARTIAL = 10;
    private static final Integer PAYABLE_STATUS_PAID = 20;
    private static final String MULTI_PROJECT_NAME = "多项目/全公司";
    private static final String UNASSIGNED_PROJECT_NAME = "未归属项目";

    private static final String SOURCE_GROUP_PURCHASE = "PURCHASE";
    private static final String SOURCE_GROUP_MACHINE = "MACHINE";
    private static final String STAGE_PENDING_PUSH = "PENDING_PUSH";
    private static final String STAGE_IN_TRANSIT = "IN_TRANSIT";
    private static final String STAGE_PAID = "PAID";
    private static final String STAGE_ALL = "ALL";
    private static final String SOURCE_GROUP_MEAL = "MEAL";

    private static final Set<String> SOURCE_TYPES = Set.of(
            PaymentItemBizTypeEnum.PURCHASE_IN.getBizType(),
            PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType(),
            PaymentItemBizTypeEnum.PAYROLL.getBizType(),
            PaymentItemBizTypeEnum.REIMBURSE.getBizType(),
            PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType(),
            PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType(),
            PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(),
            SOURCE_GROUP_PURCHASE,
            SOURCE_GROUP_MACHINE,
            SOURCE_GROUP_MEAL);

    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpPayrollMapper payrollMapper;
    @Resource
    private ErpPayrollItemMapper payrollItemMapper;
    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Resource
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Resource
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Resource
    private ErpMachineSettlementItemMapper machineSettlementItemMapper;
    @Resource
    private ErpMachineShiftMapper machineShiftMapper;
    @Resource
    private ErpMealRecordMapper mealRecordMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;

    @Override
    public PageResult<PayableRespVO> getPayablePage(PayablePageReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), null, null);
        rows = filterByStatus(rows, reqVO.getStatus());
        rows = filterByStage(rows, reqVO.getStage());
        return page(reqVO, rows);
    }

    @Override
    public List<PayableRespVO> getUnpaidList(PayableUnpaidListReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), reqVO.getPayeeType(), reqVO.getPayeeId());
        return rows.stream()
                // 私户垫付由报销侧形成实际应付，采购入库侧不能再次进入付款选源
                .filter(row -> !isPrivateAdvancePurchaseIn(row))
                .filter(row -> nullToZero(row.getAvailableAmount()).signum() != 0)
                .toList();
    }

    @Override
    public List<PayableSummaryRespVO> getSummary(PayableSummaryReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), null, null);
        rows = filterByStatus(rows, reqVO.getStatus());
        rows = filterByStage(rows, reqVO.getStage());
        Map<String, PayableSummaryRespVO> summaryMap = new LinkedHashMap<>();
        for (PayableRespVO row : rows) {
            // 私户垫付仅在明细保留“待私户报销”提示，金额不进入应付汇总
            if (isPrivateAdvancePurchaseIn(row)) {
                continue;
            }
            String key = (row.getProjectId() == null ? "null" : row.getProjectId()) + ":" + row.getSourceType();
            PayableSummaryRespVO summary = summaryMap.computeIfAbsent(key, ignored -> {
                PayableSummaryRespVO vo = new PayableSummaryRespVO();
                vo.setProjectId(row.getProjectId());
                vo.setProjectName(row.getProjectName());
                vo.setSourceType(row.getSourceType());
                vo.setSourceTypeName(row.getSourceTypeName());
                vo.setTotalAmount(zero());
                vo.setPaidAmount(zero());
                vo.setUnpaidAmount(zero());
                vo.setPendingPaymentAmount(zero());
                vo.setAvailableAmount(zero());
                vo.setCount(0L);
                return vo;
            });
            summary.setTotalAmount(scale(summary.getTotalAmount().add(nullToZero(row.getTotalAmount()))));
            summary.setPaidAmount(scale(summary.getPaidAmount().add(nullToZero(row.getPaidAmount()))));
            summary.setUnpaidAmount(scale(summary.getUnpaidAmount().add(nullToZero(row.getUnpaidAmount()))));
            summary.setPendingPaymentAmount(scale(summary.getPendingPaymentAmount()
                    .add(nullToZero(row.getPendingPaymentAmount()))));
            summary.setAvailableAmount(scale(summary.getAvailableAmount()
                    .add(nullToZero(row.getAvailableAmount()))));
            summary.setCount(summary.getCount() + 1);
        }
        return new ArrayList<>(summaryMap.values());
    }

    @Override
    public UnpaidByProjectResult sumUnpaidDetailByProject(Collection<Long> projectIds) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        Set<Long> estimatedProjectIds = new LinkedHashSet<>();
        if (CollUtil.isEmpty(projectIds)) {
            return new UnpaidByProjectResult(result, estimatedProjectIds);
        }
        projectIds.forEach(projectId -> result.put(projectId, zero()));
        // 1. 采购入库正应付 + 采购退货负应付
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectList(
                new LambdaQueryWrapper<ErpPurchaseInDO>()
                        .eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .in(ErpPurchaseInDO::getProjectId, projectIds));
        Map<Long, BigDecimal> pendingPurchaseTransfers = resolvePendingReimbursePurchaseTransfers();
        for (ErpPurchaseInDO purchaseIn : purchaseIns) {
            // 与 getSummary 同口径：私户垫付的实际应付由报销行承担，采购入库侧不再计入
            if (isPrivateAdvancePurchaseIn(purchaseIn)) {
                continue;
            }
            BigDecimal unpaid = scale(purchaseIn.getTotalPrice())
                    .subtract(scale(purchaseIn.getPaymentPrice()))
                    .subtract(pendingPurchaseTransfers.getOrDefault(purchaseIn.getId(), zero()))
                    .max(BigDecimal.ZERO);
            addAmount(result, purchaseIn.getProjectId(), unpaid);
        }
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectList(
                new LambdaQueryWrapper<ErpPurchaseReturnDO>()
                        .eq(ErpPurchaseReturnDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .in(ErpPurchaseReturnDO::getProjectId, projectIds));
        for (ErpPurchaseReturnDO purchaseReturn : purchaseReturns) {
            addAmount(result, purchaseReturn.getProjectId(),
                    scale(purchaseReturn.getRefundPrice()).subtract(scale(purchaseReturn.getTotalPrice())));
        }
        // 2. 工资：按明细项目净额占比估算；无明细时按项目范围单头兜底
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus()));
        if (CollUtil.isNotEmpty(payrolls)) {
            Map<Long, List<ErpPayrollItemDO>> payrollItemMap = loadPayrollItems(payrolls);
            for (ErpPayrollDO payroll : payrolls) {
                BigDecimal unpaidAmount = scale(payroll.getTotalNetAmount())
                        .subtract(scale(payroll.getPaidAmount()));
                if (unpaidAmount.signum() == 0) {
                    continue;
                }
                ProjectWeights weights = buildPayrollWeights(payroll,
                        payrollItemMap.getOrDefault(payroll.getId(), Collections.emptyList()));
                if (weights.totalWeight().signum() > 0) {
                    distributeAmount(result, unpaidAmount, weights, estimatedProjectIds);
                } else if (PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())) {
                    addAmount(result, payroll.getScopeId(), unpaidAmount);
                }
            }
        }
        // 3. 报销：按明细金额占比估算；无明细时按单头项目兜底
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseDO>()
                        .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                                ReimburseStatusEnum.PAID.getStatus())
                        .eq(ErpFinReimburseDO::getPayWithSalary, false));
        if (CollUtil.isNotEmpty(reimburses)) {
            Map<Long, List<ErpFinReimburseItemDO>> reimburseItemMap = loadReimburseItems(reimburses);
            for (ErpFinReimburseDO reimburse : reimburses) {
                BigDecimal unpaidAmount = ErpReimburseAllocator.calculatePayableAmount(
                                reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount())
                        .subtract(scale(reimburse.getPaidAmount()));
                if (unpaidAmount.signum() == 0) {
                    continue;
                }
                ProjectWeights weights = buildReimburseWeights(
                        reimburseItemMap.getOrDefault(reimburse.getId(), Collections.emptyList()),
                        reimburse.getProjectId());
                if (weights.totalWeight().signum() > 0) {
                    distributeAmount(result, unpaidAmount, weights, estimatedProjectIds);
                } else {
                    addAmount(result, reimburse.getProjectId(), unpaidAmount);
                }
            }
        }
        // 4. 机械月结：按有效结算明细正权重占比估算；负数调整不生成负应付行
        List<ErpMachineSettlementDO> settlements = machineSettlementMapper.selectListByStatuses(
                List.of(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        MachineSettlementStatusEnum.PAID.getStatus()));
        if (CollUtil.isNotEmpty(settlements)) {
            Map<Long, List<ErpMachineSettlementItemDO>> settlementItemMap =
                    loadMachineSettlementItems(settlements);
            for (ErpMachineSettlementDO settlement : settlements) {
                BigDecimal unpaidAmount = scale(settlement.getPayableAmount())
                        .subtract(scale(settlement.getPaidAmount()));
                if (unpaidAmount.signum() == 0) {
                    continue;
                }
                ProjectWeights weights = buildMachineSettlementWeights(
                        settlementItemMap.getOrDefault(settlement.getId(), Collections.emptyList()),
                        settlement.getProjectId());
                if (weights.totalWeight().signum() > 0) {
                    distributeAmount(result, unpaidAmount, weights, estimatedProjectIds);
                } else {
                    addAmount(result, settlement.getProjectId(), unpaidAmount);
                }
            }
        }
        // 5. 机械台班：确认即进应付，不经过月结；按台班项目直接归集
        List<ErpMachineShiftDO> shifts = machineShiftMapper.selectList(
                new LambdaQueryWrapper<ErpMachineShiftDO>()
                        .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                        .isNull(ErpMachineShiftDO::getSettlementId)
                        .in(ErpMachineShiftDO::getProjectId, projectIds));
        for (ErpMachineShiftDO shift : shifts) {
            addAmount(result, shift.getProjectId(),
                    scale(shift.getAmount()).subtract(scale(shift.getPaidAmount())));
        }
        // 6. 餐费统计：确认即进应付；按项目直接归集
        if (mealRecordMapper != null) {
            List<ErpMealRecordDO> mealRecords = mealRecordMapper.selectListConfirmedByProjectIds(projectIds);
            for (ErpMealRecordDO mealRecord : mealRecords) {
                addAmount(result, mealRecord.getProjectId(),
                        scale(mealRecord.getTotalAmount()).subtract(scale(mealRecord.getPaidAmount())));
            }
        }
        return new UnpaidByProjectResult(result, estimatedProjectIds);
    }

    // ========== 行构建 ==========

    private List<PayableRespVO> buildPayableRows(Long projectId, String sourceType, Long supplierId,
                                                 String payeeType, Long payeeId) {
        if (sourceType != null && !SOURCE_TYPES.contains(sourceType)) {
            throw exception(PAYABLE_SOURCE_TYPE_INVALID, sourceType);
        }
        List<PayableRespVO> rows = new ArrayList<>();
        Map<Long, BigDecimal> pendingPurchaseTransfers = resolvePendingReimbursePurchaseTransfers();
        if (sourceType == null
                || SOURCE_GROUP_PURCHASE.equals(sourceType)
                || PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(sourceType)) {
            rows.addAll(buildPurchaseInRows(projectId, pendingPurchaseTransfers));
        }
        if (sourceType == null
                || SOURCE_GROUP_PURCHASE.equals(sourceType)
                || PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(sourceType)) {
            rows.addAll(buildPurchaseReturnRows(projectId));
        }
        if (sourceType == null || PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(sourceType)) {
            rows.addAll(buildPayrollRows(projectId));
        }
        if (sourceType == null || PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(sourceType)) {
            rows.addAll(buildReimburseRows(projectId));
        }
        if (sourceType == null
                || SOURCE_GROUP_MACHINE.equals(sourceType)
                || PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(sourceType)) {
            rows.addAll(buildMachineSettlementRows(projectId));
        }
        if (sourceType == null
                || SOURCE_GROUP_MACHINE.equals(sourceType)
                || PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(sourceType)) {
            rows.addAll(buildMachineShiftRows(projectId));
        }
        if (sourceType == null
                || SOURCE_GROUP_MEAL.equals(sourceType)
                || PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(sourceType)) {
            rows.addAll(buildMealRecordRows(projectId));
        }
        // 1. 供应商/收款方筛选
        if (supplierId != null) {
            rows.removeIf(row -> !(PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType())
                    && Objects.equals(row.getPayeeId(), supplierId)));
        }
        if (payeeType != null) {
            rows.removeIf(row -> !payeeType.equals(row.getPayeeType()));
        }
        if (payeeId != null) {
            rows.removeIf(row -> !Objects.equals(row.getPayeeId(), payeeId));
        }
        // 2. 批量补充项目、收款方名称与在途待确认占用
        fillProjectNames(rows);
        fillPayeeNames(rows);
        fillPendingPaymentReservations(rows);
        // 3. 按基准日、来源单据倒序
        rows.sort(Comparator.comparing(PayableRespVO::getSourceDate,
                        Comparator.<LocalDate>nullsLast(Comparator.<LocalDate>reverseOrder()))
                .thenComparing(PayableRespVO::getSourceId,
                        Comparator.<Long>nullsLast(Comparator.<Long>reverseOrder())));
        return rows;
    }

    private List<PayableRespVO> buildPurchaseInRows(Long projectId,
                                                    Map<Long, BigDecimal> pendingPurchaseTransfers) {
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectList(
                new LambdaQueryWrapperX<ErpPurchaseInDO>()
                        .eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .eqIfPresent(ErpPurchaseInDO::getProjectId, projectId)
                        .orderByDesc(ErpPurchaseInDO::getId));
        return purchaseIns.stream()
                .map(purchaseIn -> {
            // 已审批未结清的报销会转移部分供应商应付；已结清部分已体现在 payment_price 中。
            BigDecimal pendingTransfer = pendingPurchaseTransfers.getOrDefault(
                    purchaseIn.getId(), zero());
            PayableRespVO row = buildRow(
                    PaymentItemBizTypeEnum.PURCHASE_IN.getBizType(), purchaseIn.getId(), purchaseIn.getNo(),
                    purchaseIn.getArrivalDate() != null ? purchaseIn.getArrivalDate()
                            : (purchaseIn.getInTime() != null ? purchaseIn.getInTime().toLocalDate() : null),
                    purchaseIn.getProjectId(), UNASSIGNED_PROJECT_NAME,
                    PayeeTypeEnum.SUPPLIER.getType(), purchaseIn.getSupplierId(),
                    scale(purchaseIn.getTotalPrice()),
                    scale(purchaseIn.getPaymentPrice()).add(pendingTransfer), false);
            row.setSettlementMode(purchaseIn.getSettlementMode());
            row.setAdvancePayerName(purchaseIn.getAdvancePayerName());
            // 私户垫付：供应商已由个人垫付，未结清部分由报销管理核销，应付台账单独标注
            if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
                row.setSourceTypeName("采购入库（私户垫付）");
                if (row.getUnpaidAmount() != null && row.getUnpaidAmount().signum() > 0) {
                    row.setStatusName("待私户报销");
                }
            }
            return row;
                }).toList();
    }

    private List<PayableRespVO> buildPurchaseReturnRows(Long projectId) {
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectList(
                new LambdaQueryWrapperX<ErpPurchaseReturnDO>()
                        .eq(ErpPurchaseReturnDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .eqIfPresent(ErpPurchaseReturnDO::getProjectId, projectId)
                        .orderByDesc(ErpPurchaseReturnDO::getId));
        return purchaseReturns.stream().map(purchaseReturn -> buildRow(
                PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType(), purchaseReturn.getId(),
                purchaseReturn.getNo(),
                purchaseReturn.getReturnTime() != null ? purchaseReturn.getReturnTime().toLocalDate() : null,
                purchaseReturn.getProjectId(), UNASSIGNED_PROJECT_NAME,
                PayeeTypeEnum.SUPPLIER.getType(), purchaseReturn.getSupplierId(),
                scale(purchaseReturn.getTotalPrice()).negate(),
                scale(purchaseReturn.getRefundPrice()).negate(), false)).toList();
    }

    private List<PayableRespVO> buildPayrollRows(Long projectId) {
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus())
                        .orderByDesc(ErpPayrollDO::getId));
        if (CollUtil.isEmpty(payrolls)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpPayrollItemDO>> payrollItemMap = loadPayrollItems(payrolls);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpPayrollDO payroll : payrolls) {
            ProjectWeights weights = buildPayrollWeights(payroll,
                    payrollItemMap.getOrDefault(payroll.getId(), Collections.emptyList()));
            Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                    ? payroll.getScopeId() : null;
            BigDecimal totalAmount = scale(payroll.getTotalNetAmount());
            BigDecimal paidAmount = scale(payroll.getPaidAmount());
            String payeeType;
            Long payeeHeaderId;
            String payeeName;
            if (PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType()) && payroll.getScopeId() != null) {
                payeeType = PayeeTypeEnum.TEAM.getType();
                payeeHeaderId = payroll.getScopeId();
                payeeName = null;
            } else {
                payeeType = PayeeTypeEnum.OTHER.getType();
                payeeHeaderId = null;
                payeeName = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                        ? "项目工资单" : "全公司工资单";
            }
            Long singleProjectId = resolveSingleProject(fallbackProjectId, weights);
            LocalDate sourceDate = payrollPeriodEnd(payroll.getPeriodYm());
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    PayableRespVO row = buildRow(PaymentItemBizTypeEnum.PAYROLL.getBizType(), payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, totalAmount, paidAmount, false);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    // 先乘后除，避免 ratio 四舍五入后再乘金额造成分摊尾差/超付
                    BigDecimal projectTotal = proportionalShare(totalAmount, weight, weights.totalWeight());
                    BigDecimal projectPaid = proportionalShare(paidAmount, weight, weights.totalWeight());
                    PayableRespVO row = buildRow(PaymentItemBizTypeEnum.PAYROLL.getBizType(), payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, projectTotal, projectPaid, true);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                }
                continue;
            }
            PayableRespVO row = buildRow(PaymentItemBizTypeEnum.PAYROLL.getBizType(), payroll.getId(),
                    payroll.getNo(), sourceDate, singleProjectId, MULTI_PROJECT_NAME, payeeType,
                    payeeHeaderId, totalAmount, paidAmount, singleProjectId == null);
            row.setPayeeName(payeeName);
            rows.add(row);
        }
        return rows;
    }

    private List<PayableRespVO> buildReimburseRows(Long projectId) {
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseDO>()
                        .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                                ReimburseStatusEnum.PAID.getStatus())
                        .eq(ErpFinReimburseDO::getPayWithSalary, false)
                        .orderByDesc(ErpFinReimburseDO::getId));
        if (CollUtil.isEmpty(reimburses)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpFinReimburseItemDO>> reimburseItemMap = loadReimburseItems(reimburses);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpFinReimburseDO reimburse : reimburses) {
            BigDecimal totalAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            BigDecimal paidAmount = scale(reimburse.getPaidAmount());
            String payeeType = StrUtil.blankToDefault(
                    reimburse.getClaimantType(), reimburse.getApplicantType());
            Long rawPayeeId = reimburse.getClaimantId() != null
                    ? reimburse.getClaimantId() : reimburse.getApplicantId();
            Long payeeId = (PayeeTypeEnum.OTHER.getType().equals(payeeType)
                    || rawPayeeId == null || rawPayeeId <= 0) ? null : rawPayeeId;
            String claimantName = StrUtil.trimToNull(reimburse.getClaimantName());
            ProjectWeights weights = buildReimburseWeights(
                    reimburseItemMap.getOrDefault(reimburse.getId(), Collections.emptyList()),
                    reimburse.getProjectId());
            Long singleProjectId = resolveSingleProject(reimburse.getProjectId(), weights);
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    PayableRespVO row = buildRow(PaymentItemBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                            reimburse.getNo(), reimburse.getReimburseDate(), projectId,
                            UNASSIGNED_PROJECT_NAME, payeeType, payeeId, totalAmount, paidAmount, false);
                    row.setPayeeName(claimantName);
                    rows.add(row);
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    // 先乘后除，避免 ratio 四舍五入后再乘金额造成分摊尾差/超付
                    PayableRespVO row = buildRow(PaymentItemBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                            reimburse.getNo(), reimburse.getReimburseDate(), projectId,
                            UNASSIGNED_PROJECT_NAME, payeeType, payeeId,
                            proportionalShare(totalAmount, weight, weights.totalWeight()),
                            proportionalShare(paidAmount, weight, weights.totalWeight()), true);
                    row.setPayeeName(claimantName);
                    rows.add(row);
                }
                continue;
            }
            PayableRespVO row = buildRow(PaymentItemBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                    reimburse.getNo(), reimburse.getReimburseDate(), singleProjectId,
                    UNASSIGNED_PROJECT_NAME, payeeType, payeeId,
                    totalAmount, paidAmount, singleProjectId == null);
            row.setPayeeName(claimantName);
            rows.add(row);
        }
        return rows;
    }

    private List<PayableRespVO> buildMachineSettlementRows(Long projectId) {
        List<ErpMachineSettlementDO> settlements = machineSettlementMapper.selectListByStatuses(
                List.of(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        MachineSettlementStatusEnum.PAID.getStatus()));
        if (CollUtil.isEmpty(settlements)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpMachineSettlementItemDO>> settlementItemMap =
                loadMachineSettlementItems(settlements);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpMachineSettlementDO settlement : settlements) {
            BigDecimal totalAmount = scale(settlement.getPayableAmount());
            BigDecimal paidAmount = scale(settlement.getPaidAmount());
            ProjectWeights weights = buildMachineSettlementWeights(
                    settlementItemMap.getOrDefault(settlement.getId(), Collections.emptyList()),
                    settlement.getProjectId());
            Long singleProjectId = resolveSingleProject(settlement.getProjectId(), weights);
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    rows.add(buildRow(PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType(),
                            settlement.getId(), settlement.getNo(), settlement.getSettleDate(), projectId,
                            MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                            totalAmount, paidAmount, false));
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    // 先乘后除，避免 ratio 四舍五入后再乘金额造成分摊尾差/超付
                    rows.add(buildRow(PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType(),
                            settlement.getId(), settlement.getNo(), settlement.getSettleDate(), projectId,
                            MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                            proportionalShare(totalAmount, weight, weights.totalWeight()),
                            proportionalShare(paidAmount, weight, weights.totalWeight()), true));
                }
                continue;
            }
            rows.add(buildRow(PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType(),
                    settlement.getId(), settlement.getNo(), settlement.getSettleDate(), singleProjectId,
                    MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                    totalAmount, paidAmount, singleProjectId == null));
        }
        return rows;
    }

    private List<PayableRespVO> buildMachineShiftRows(Long projectId) {
        return machineShiftMapper.selectPayableList(projectId).stream()
                .map(shift -> buildRow(
                        PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType(), shift.getId(), shift.getNo(),
                        shift.getWorkDate(), shift.getProjectId(), UNASSIGNED_PROJECT_NAME,
                        PayeeTypeEnum.SUPPLIER.getType(), shift.getSupplierId(),
                        scale(shift.getAmount()), scale(shift.getPaidAmount()), false))
                .toList();
    }

    private List<PayableRespVO> buildMealRecordRows(Long projectId) {
        if (mealRecordMapper == null) {
            return Collections.emptyList();
        }
        return mealRecordMapper.selectPayableList(projectId).stream()
                .map(record -> {
                    PayableRespVO row = buildRow(
                            PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), record.getId(), record.getNo(),
                            record.getMealDate(), record.getProjectId(), UNASSIGNED_PROJECT_NAME,
                            PayeeTypeEnum.OTHER.getType(), null,
                            scale(record.getTotalAmount()), scale(record.getPaidAmount()), false);
                    row.setSourceTypeName("餐费统计（" + MealTypeEnum.getNameByType(record.getMealType()) + "）");
                    row.setPayeeName(StrUtil.blankToDefault(StrUtil.trimToNull(record.getPayeeName()), "餐费"));
                    return row;
                })
                .toList();
    }

    private PayableRespVO buildRow(String sourceType, Long sourceId, String sourceNo, LocalDate sourceDate,
                                   Long projectId, String emptyProjectName, String payeeType, Long payeeId,
                                   BigDecimal totalAmount, BigDecimal paidAmount,
                                   boolean projectAllocationEstimated) {
        BigDecimal total = scale(totalAmount);
        BigDecimal paid = scale(paidAmount);
        // 正向应付不得出现已付超过应付（跨项目比例分摊/并发付款尾差），否则应付池会出现负未付行
        if (total.signum() > 0 && paid.compareTo(total) > 0) {
            paid = total;
        }
        BigDecimal unpaid = total.subtract(paid).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        Integer status = resolveStatus(total, paid);
        PayableRespVO row = new PayableRespVO();
        row.setSourceType(sourceType);
        row.setSourceTypeName(sourceTypeName(sourceType));
        row.setSourceId(sourceId);
        row.setSourceNo(sourceNo);
        row.setSourceDate(sourceDate);
        row.setProjectId(projectId);
        row.setProjectName(projectId != null ? null : emptyProjectName);
        row.setPayeeType(payeeType);
        row.setPayeeId(payeeId);
        row.setTotalAmount(total);
        row.setPaidAmount(paid);
        row.setUnpaidAmount(unpaid);
        row.setStatus(status);
        row.setStatusName(statusName(status));
        row.setProjectAllocationEstimated(projectAllocationEstimated);
        return row;
    }

    /**
     * 应付状态：按绝对值比较，兼容采购退货的负应付/负已退
     */
    private static Integer resolveStatus(BigDecimal totalAmount, BigDecimal paidAmount) {
        BigDecimal absTotal = totalAmount.abs();
        BigDecimal absPaid = paidAmount.abs();
        if (absTotal.signum() == 0 || absPaid.compareTo(absTotal) >= 0) {
            return PAYABLE_STATUS_PAID;
        }
        return absPaid.signum() > 0 ? PAYABLE_STATUS_PARTIAL : PAYABLE_STATUS_UNPAID;
    }

    private static List<PayableRespVO> filterByStatus(List<PayableRespVO> rows, Integer status) {
        if (status == null) {
            return rows;
        }
        return rows.stream().filter(row -> status.equals(row.getStatus())).toList();
    }

    private static List<PayableRespVO> filterByStage(List<PayableRespVO> rows, String stage) {
        if (StrUtil.isBlank(stage) || STAGE_ALL.equalsIgnoreCase(stage)) {
            return rows;
        }
        if (STAGE_PENDING_PUSH.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> !isPrivateAdvancePurchaseIn(row))
                    .filter(row -> nullToZero(row.getAvailableAmount()).signum() != 0)
                    .toList();
        }
        if (STAGE_IN_TRANSIT.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> nullToZero(row.getPendingPaymentAmount()).signum() != 0)
                    .toList();
        }
        if (STAGE_PAID.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> PAYABLE_STATUS_PAID.equals(row.getStatus()))
                    .toList();
        }
        return rows;
    }

    private void fillPendingPaymentReservations(List<PayableRespVO> rows) {
        if (CollUtil.isEmpty(rows)) {
            return;
        }
        if (paymentMapper == null || paymentItemMapper == null) {
            rows.forEach(row -> {
                row.setPendingPaymentAmount(zero());
                row.setAvailableAmount(isPrivateAdvancePurchaseIn(row) ? zero() : scale(row.getUnpaidAmount()));
                row.setPendingPaymentNos(Collections.emptyList());
            });
            return;
        }
        List<ErpFinPaymentDO> pendingPayments = paymentMapper.selectListPendingConfirm();
        Map<String, BigDecimal> reservedAmountMap = new LinkedHashMap<>();
        Map<String, Set<String>> reservedNosMap = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(pendingPayments)) {
            Map<Long, ErpFinPaymentDO> paymentMap = convertMap(pendingPayments, ErpFinPaymentDO::getId);
            List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentIds(paymentMap.keySet());
            for (ErpFinPaymentItemDO item : items) {
                if (StrUtil.isBlank(item.getBizType()) || item.getBizId() == null) {
                    continue;
                }
                ErpFinPaymentDO payment = paymentMap.get(item.getPaymentId());
                if (payment == null) {
                    continue;
                }
                String key = item.getBizType() + ":" + item.getBizId();
                reservedAmountMap.merge(key, scale(item.getAmount()), BigDecimal::add);
                String docNo = StrUtil.isNotBlank(payment.getNo()) ? payment.getNo() : "#" + payment.getId();
                reservedNosMap.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(docNo);
            }
        }
        for (PayableRespVO row : rows) {
            BigDecimal unpaid = scale(row.getUnpaidAmount());
            if (unpaid.signum() == 0 || isPrivateAdvancePurchaseIn(row)) {
                row.setPendingPaymentAmount(zero());
                row.setAvailableAmount(isPrivateAdvancePurchaseIn(row) ? zero() : unpaid);
                row.setPendingPaymentNos(Collections.emptyList());
                continue;
            }
            String key = row.getSourceType() + ":" + row.getSourceId();
            BigDecimal rawPending = scale(reservedAmountMap.get(key));
            Set<String> rawNos = reservedNosMap.getOrDefault(key, Collections.emptySet());
            BigDecimal pending;
            if (unpaid.signum() > 0) {
                pending = rawPending.max(BigDecimal.ZERO).min(unpaid);
            } else {
                pending = rawPending.min(BigDecimal.ZERO).max(unpaid);
            }
            BigDecimal available = scale(unpaid.subtract(pending));
            row.setPendingPaymentAmount(pending);
            row.setAvailableAmount(available);
            row.setPendingPaymentNos(pending.signum() != 0 && !rawNos.isEmpty()
                    ? new ArrayList<>(rawNos) : Collections.emptyList());
            if (available.signum() == 0 && pending.signum() != 0) {
                row.setStatusName("待出纳确认");
            }
        }
    }

    private static <T> PageResult<T> page(PageParam pageParam, List<T> rows) {
        int total = rows.size();
        if (PageParam.PAGE_SIZE_NONE.equals(pageParam.getPageSize())) {
            return new PageResult<>(rows, (long) total);
        }
        int fromIndex = Math.min((pageParam.getPageNo() - 1) * pageParam.getPageSize(), total);
        int toIndex = Math.min(fromIndex + pageParam.getPageSize(), total);
        return new PageResult<>(rows.subList(fromIndex, toIndex), (long) total);
    }

    // ========== 源单明细与占比 ==========

    private Map<Long, List<ErpPayrollItemDO>> loadPayrollItems(List<ErpPayrollDO> payrolls) {
        Set<Long> payrollIds = new LinkedHashSet<>();
        payrolls.forEach(payroll -> payrollIds.add(payroll.getId()));
        List<ErpPayrollItemDO> items = payrollItemMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollItemDO>().in(ErpPayrollItemDO::getPayrollId, payrollIds));
        Map<Long, List<ErpPayrollItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getPayrollId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private Map<Long, List<ErpFinReimburseItemDO>> loadReimburseItems(List<ErpFinReimburseDO> reimburses) {
        Set<Long> reimburseIds = new LinkedHashSet<>();
        reimburses.forEach(reimburse -> reimburseIds.add(reimburse.getId()));
        List<ErpFinReimburseItemDO> items = reimburseItemMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseItemDO>()
                        .in(ErpFinReimburseItemDO::getReimburseId, reimburseIds));
        Map<Long, List<ErpFinReimburseItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getReimburseId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private Map<Long, List<ErpMachineSettlementItemDO>> loadMachineSettlementItems(
            List<ErpMachineSettlementDO> settlements) {
        Set<Long> settlementIds = new LinkedHashSet<>();
        settlements.forEach(settlement -> settlementIds.add(settlement.getId()));
        List<ErpMachineSettlementItemDO> items = machineSettlementItemMapper.selectList(
                new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                        .in(ErpMachineSettlementItemDO::getSettlementId, settlementIds)
                        .eq(ErpMachineSettlementItemDO::getIsActive, 1));
        Map<Long, List<ErpMachineSettlementItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getSettlementId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private ProjectWeights buildMachineSettlementWeights(List<ErpMachineSettlementItemDO> items,
                                                         Long fallbackProjectId) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpMachineSettlementItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getAmount());
            // 应付池按正权重归集：负数调整不生成负应付行，其抵扣由正数项目共同吸收
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

    private ProjectWeights buildPayrollWeights(ErpPayrollDO payroll, List<ErpPayrollItemDO> items) {
        Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getNetAmount());
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

    private ProjectWeights buildReimburseWeights(List<ErpFinReimburseItemDO> items,
                                                 Long fallbackProjectId) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpFinReimburseItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getAmount());
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

    /**
     * 按权重分摊金额：先乘后除，避免 ratio 先四舍五入放大尾差。
     */
    private static BigDecimal proportionalShare(BigDecimal amount, BigDecimal weight, BigDecimal totalWeight) {
        if (totalWeight.signum() == 0) {
            return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        }
        return scale(amount.multiply(weight)
                .divide(totalWeight, AMOUNT_SCALE, RoundingMode.HALF_UP));
    }

    private static BigDecimal sumWeights(Map<Long, BigDecimal> weights) {
        return weights.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 项目归属唯一时返回该项目；明细包含多个项目或无法归属返回 null
     *
     * 有明细项目权重时以明细为准，权重为空时才回退到单头项目。
     */
    private static Long resolveSingleProject(Long fallbackProjectId, ProjectWeights weights) {
        if (!weights.weights().isEmpty()) {
            return weights.weights().size() == 1
                    ? weights.weights().keySet().iterator().next() : null;
        }
        return fallbackProjectId;
    }

    /**
     * 按明细项目占比把未付余额估算分摊到指定项目；无法归属的部分不落任何项目。
     * 多项目权重分摊时标记为估算项目；分摊额为 0 的项目不标记，避免误报。
     */
    private static void distributeAmount(Map<Long, BigDecimal> result, BigDecimal amount,
                                         ProjectWeights weights, Set<Long> estimatedProjectIds) {
        if (weights.totalWeight().signum() <= 0) {
            return;
        }
        boolean proportional = weights.weights().size() > 1;
        weights.weights().forEach((projectId, weight) -> {
            if (!result.containsKey(projectId)) {
                return;
            }
            BigDecimal share = amount.multiply(weight)
                    .divide(weights.totalWeight(), AMOUNT_SCALE, RoundingMode.HALF_UP);
            addAmount(result, projectId, share);
            if (proportional && share.signum() != 0) {
                estimatedProjectIds.add(projectId);
            }
        });
    }

    private static void addAmount(Map<Long, BigDecimal> amounts, Long projectId, BigDecimal amount) {
        if (projectId == null || !amounts.containsKey(projectId)) {
            return;
        }
        amounts.put(projectId, scale(amounts.get(projectId).add(scale(amount))));
    }

    // ========== 名称补充 ==========

    private void fillProjectNames(List<PayableRespVO> rows) {
        Set<Long> projectIds = new LinkedHashSet<>();
        rows.forEach(row -> {
            if (row.getProjectId() != null) {
                projectIds.add(row.getProjectId());
            }
        });
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(projectIds), ErpProjectDO::getId);
        rows.forEach(row -> {
            if (row.getProjectId() != null) {
                ErpProjectDO project = projectMap.get(row.getProjectId());
                row.setProjectName(project != null ? project.getName() : null);
            }
        });
    }

    private void fillPayeeNames(List<PayableRespVO> rows) {
        Set<Long> workerIds = new LinkedHashSet<>();
        Set<Long> teamIds = new LinkedHashSet<>();
        Set<Long> employeeIds = new LinkedHashSet<>();
        Set<Long> supplierIds = new LinkedHashSet<>();
        rows.forEach(row -> {
            if (row.getPayeeId() == null || row.getPayeeType() == null) {
                return;
            }
            if (PayeeTypeEnum.WORKER.getType().equals(row.getPayeeType())) {
                workerIds.add(row.getPayeeId());
            } else if (PayeeTypeEnum.TEAM.getType().equals(row.getPayeeType())) {
                teamIds.add(row.getPayeeId());
            } else if (PayeeTypeEnum.EMPLOYEE.getType().equals(row.getPayeeType())) {
                employeeIds.add(row.getPayeeId());
            } else if (PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType())) {
                supplierIds.add(row.getPayeeId());
            }
        });
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Map<Long, AdminUserDO> employeeMap = employeeIds.isEmpty() ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        rows.forEach(row -> {
            if (row.getPayeeId() == null || row.getPayeeType() == null) {
                return;
            }
            if (PayeeTypeEnum.WORKER.getType().equals(row.getPayeeType())) {
                ErpWorkerDO worker = workerMap.get(row.getPayeeId());
                if (worker != null && StrUtil.isNotBlank(worker.getName())) {
                    row.setPayeeName(worker.getName());
                }
            } else if (PayeeTypeEnum.TEAM.getType().equals(row.getPayeeType())) {
                ErpTeamDO team = teamMap.get(row.getPayeeId());
                if (team != null && StrUtil.isNotBlank(team.getName())) {
                    row.setPayeeName(team.getName());
                }
            } else if (PayeeTypeEnum.EMPLOYEE.getType().equals(row.getPayeeType())) {
                AdminUserDO employee = employeeMap.get(row.getPayeeId());
                if (employee != null && StrUtil.isNotBlank(employee.getNickname())) {
                    row.setPayeeName(employee.getNickname());
                }
            } else if (PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType())) {
                ErpSupplierDO supplier = supplierMap.get(row.getPayeeId());
                if (supplier != null && StrUtil.isNotBlank(supplier.getName())) {
                    row.setPayeeName(supplier.getName());
                }
            }
        });
    }

    // ========== 工具 ==========

    private static String sourceTypeName(String sourceType) {
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(sourceType)) {
            return "采购入库";
        }
        if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(sourceType)) {
            return "采购退货";
        }
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(sourceType)) {
            return "工资单";
        }
        if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(sourceType)) {
            return "报销单";
        }
        if (PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(sourceType)) {
            return "机械月结";
        }
        if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(sourceType)) {
            return "机械台班";
        }
        if (PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(sourceType)) {
            return "餐费统计";
        }
        return sourceType;
    }

    private static boolean isPrivateAdvancePurchaseIn(PayableRespVO row) {
        return PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(row.getSourceType())
                && PurchaseSettlementModeEnum.isPrivateAdvance(row.getSettlementMode());
    }

    private static boolean isPrivateAdvancePurchaseIn(ErpPurchaseInDO purchaseIn) {
        return PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode());
    }

    /**
     * 已审批但尚未结清的关联采购，会把对应的供应商应付转移到报销人。
     *
     * 已结清（PAID）的金额已经回写为采购入库 payment_price，不能再重复扣减；
     * 这里只计算 APPROVED 状态的待结清转移额，并按审批金额重分配，避免部分审批多扣。
     */
    private Map<Long, BigDecimal> resolvePendingReimbursePurchaseTransfers() {
        List<ErpFinReimbursePurchaseInDO> links = reimbursePurchaseInMapper.selectListAll();
        if (CollUtil.isEmpty(links)) {
            return Collections.emptyMap();
        }
        Map<Long, List<ErpFinReimbursePurchaseInDO>> linksByReimburse = new LinkedHashMap<>();
        links.forEach(link -> linksByReimburse.computeIfAbsent(link.getReimburseId(),
                key -> new ArrayList<>()).add(link));
        Set<Long> reimburseIds = linksByReimburse.keySet();
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(
                reimburseMapper.selectBatchIds(reimburseIds), ErpFinReimburseDO::getId);
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        linksByReimburse.forEach((reimburseId, reimburseLinks) -> {
            ErpFinReimburseDO reimburse = reimburseMap.get(reimburseId);
            if (reimburse == null
                    || !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
                return;
            }
            ErpReimburseAllocator.allocatePurchaseIns(reimburseLinks, reimburse.getApprovedAmount())
                    .forEach((purchaseInId, amount) -> {
                        if (amount.signum() > 0) {
                            result.merge(purchaseInId, amount, BigDecimal::add);
                        }
                    });
        });
        return result;
    }

    private static String statusName(Integer status) {
        if (PAYABLE_STATUS_UNPAID.equals(status)) {
            return "未付";
        }
        if (PAYABLE_STATUS_PARTIAL.equals(status)) {
            return "部分付款";
        }
        return "已付清";
    }

    private static LocalDate payrollPeriodEnd(String periodYm) {
        if (periodYm == null) {
            return null;
        }
        try {
            return YearMonth.parse(periodYm).atEndOfMonth();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static BigDecimal scale(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private record ProjectWeights(Map<Long, BigDecimal> weights, BigDecimal totalWeight) {
    }

}
