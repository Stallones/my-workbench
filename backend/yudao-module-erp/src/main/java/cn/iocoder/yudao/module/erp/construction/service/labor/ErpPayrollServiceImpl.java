package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemAllocRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemAllocUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemAllocDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemAllocMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollAllocSourceKindEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerPayModeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.tax.ErpTaxCalculator;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 工资 Service 实现类（公司月度统一合并工资单 + 固定月薪人员 + 项目拆解）
 */
@Service
@Validated
public class ErpPayrollServiceImpl implements ErpPayrollService {

    private static final int AMOUNT_SCALE = 6;
    private static final int HOURS_SCALE = 2;
    private static final int TAX_SCALE = 2;
    private static final String SENSITIVE_PERMISSION = "erp:worker:sensitive";
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    @Resource
    private ErpPayrollMapper payrollMapper;
    @Resource
    private ErpPayrollItemMapper payrollItemMapper;
    @Resource
    private ErpPayrollItemAllocMapper payrollItemAllocMapper;
    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private ErpWorkLogMapper workLogMapper;
    @Resource
    private ErpWorkLogItemMapper workLogItemMapper;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private ErpWorkTypeService workTypeService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpFinReimburseService reimburseService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPayroll(PayrollGenerateReqVO createReqVO) {
        // 1. 解析工资月份；新生成仅走公司月度统一合并单（scopeType 为空或 ALL）
        YearMonth period = parsePeriod(createReqVO.getPeriodYm());
        String periodYm = period.format(PERIOD_FORMATTER);
        LocalDate begin = period.atDay(1);
        LocalDate end = period.atEndOfMonth();
        String rawScopeType = StrUtil.trim(createReqVO.getScopeType());
        if (StrUtil.isNotBlank(rawScopeType)
                && !PayrollScopeTypeEnum.ALL.getType().equals(rawScopeType)) {
            throw exception(PAYROLL_SCOPE_INVALID, createReqVO.getScopeType(), createReqVO.getScopeId());
        }
        // 2. 与随工资报销审批、记工归集、草稿删除串行化
        reimburseService.lockPayWithSalary();
        payrollMapper.lockDraftScope(buildAllDraftLockKey(periodYm));
        ErpPayrollDO existingDraft = payrollMapper.selectAllDraftForUpdate(periodYm);
        if (existingDraft != null) {
            throw exception(PAYROLL_DRAFT_EXISTS, existingDraft.getNo());
        }
        // 3. 收集三类来源：未入单已确认记工、在职固定月薪人员、已审批未归集随薪报销
        List<ErpWorkLogDO> workLogs = workLogMapper.selectListConfirmedByPeriod(begin, end, null, null);
        Map<Long, ErpWorkLogDO> workLogMap = Collections.emptyMap();
        List<ErpWorkLogItemDO> workLogItems = Collections.emptyList();
        if (CollUtil.isNotEmpty(workLogs)) {
            workLogMap = convertMap(workLogs, ErpWorkLogDO::getId);
            List<ErpWorkLogDO> lockedWorkLogs = workLogMapper.selectListByIdsForUpdate(workLogMap.keySet());
            boolean workLogChanged = lockedWorkLogs.size() != workLogs.size()
                    || lockedWorkLogs.stream().anyMatch(workLog -> !Objects.equals(
                            workLog.getStatus(), WorkLogStatusEnum.CONFIRMED.getStatus()));
            if (workLogChanged) {
                throw exception(PAYROLL_WORK_LOG_CHANGED);
            }
            workLogItems = workLogItemMapper.selectListByLogIdsAndPayrollIdIsNull(workLogMap.keySet());
        }
        List<ErpWorkerDO> monthlyWorkers = safeList(workerService.getActiveMonthlyWorkerList()).stream()
                .filter(w -> nullToZero(w.getDefaultMonthlySalary()).signum() > 0)
                .toList();
        List<ErpFinReimburseDO> salaryReimburses = safeList(
                reimburseService.getApprovedSalaryReimburseList(end, null, null));
        if (CollUtil.isEmpty(workLogItems)
                && CollUtil.isEmpty(monthlyWorkers)
                && CollUtil.isEmpty(salaryReimburses)) {
            throw exception(PAYROLL_NO_WORK_LOG);
        }
        // 4. 按工人归集拆解（记工按 工人×项目×WORK_LOG，固定月薪按 工人×OVERHEAD×MONTHLY_SALARY）
        Map<Long, WorkerDraft> draftsByWorker = new LinkedHashMap<>();
        List<Long> allClaimedWorkLogItemIds = new ArrayList<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        for (ErpWorkLogItemDO workLogItem : workLogItems) {
            ErpWorkLogDO workLog = workLogMap.get(workLogItem.getLogId());
            if (workLog == null) {
                continue;
            }
            Long workerId = workLogItem.getWorkerId();
            WorkerDraft draft = draftsByWorker.computeIfAbsent(workerId,
                    id -> new WorkerDraft(id, workLogItem.getTeamId(), workLogItem.getWorkTypeId()));
            AllocKey allocKey = new AllocKey(workLog.getProjectId(),
                    PayrollAllocSourceKindEnum.WORK_LOG.getKind());
            AllocDraft alloc = draft.allocs.computeIfAbsent(allocKey,
                    k -> new AllocDraft(k.projectId(), k.sourceKind()));
            alloc.normalHours = alloc.normalHours.add(nullToZero(workLogItem.getNormalHours()));
            alloc.overtimeHours = alloc.overtimeHours.add(nullToZero(workLogItem.getOvertimeHours()));
            alloc.workAmount = alloc.workAmount.add(nullToZero(workLogItem.getAmount()));
            allClaimedWorkLogItemIds.add(workLogItem.getId());
            projectIds.add(workLog.getProjectId());
        }
        Long overheadProjectId = null;
        if (CollUtil.isNotEmpty(monthlyWorkers)) {
            ErpProjectDO overheadProject = projectService.getOverheadProject();
            overheadProjectId = overheadProject.getId();
            projectIds.add(overheadProjectId);
            for (ErpWorkerDO monthlyWorker : monthlyWorkers) {
                WorkerDraft draft = draftsByWorker.computeIfAbsent(monthlyWorker.getId(),
                        id -> new WorkerDraft(id, null, monthlyWorker.getWorkTypeId()));
                AllocKey allocKey = new AllocKey(overheadProjectId,
                        PayrollAllocSourceKindEnum.MONTHLY_SALARY.getKind());
                AllocDraft alloc = draft.allocs.computeIfAbsent(allocKey,
                        k -> new AllocDraft(k.projectId(), k.sourceKind()));
                alloc.workAmount = nullToZero(monthlyWorker.getDefaultMonthlySalary())
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            }
        }
        // 4.1 并入随工资报销（ALL 合并单按工人归集到唯一 item.reimburseAmount）
        Map<PayrollGroupKey, SalaryReimburseAllocation> reimburseByGroup =
                buildSalaryReimburseAllocations(salaryReimburses);
        for (Map.Entry<PayrollGroupKey, SalaryReimburseAllocation> entry : reimburseByGroup.entrySet()) {
            PayrollGroupKey key = entry.getKey();
            SalaryReimburseAllocation allocation = entry.getValue();
            BigDecimal amount = nullToZero(allocation.amount());
            if (amount.signum() <= 0) {
                continue;
            }
            WorkerDraft draft = draftsByWorker.computeIfAbsent(key.workerId(),
                    id -> new WorkerDraft(id, allocation.teamId(), null));
            draft.reimburseAmount = draft.reimburseAmount.add(amount);
        }
        // 5. 加载工人快照与项目类型集合，构建 item 与 alloc 列表（按工人全月总应发算一次个税）
        Set<Long> workerIds = draftsByWorker.keySet();
        Map<Long, ErpWorkerDO> workerMap = convertMap(safeList(workerService.getWorkerList(workerIds)),
                ErpWorkerDO::getId);
        Set<Long> overheadProjectIds = resolveOverheadProjectIds(projectIds, overheadProjectId);
        boolean taxEnabled = Boolean.TRUE.equals(createReqVO.getTaxEnabled());
        List<ErpPayrollItemDO> payrollItems = new ArrayList<>();
        Map<Long, List<ErpPayrollItemAllocDO>> pendingAllocsByWorker = new LinkedHashMap<>();
        for (WorkerDraft draft : draftsByWorker.values()) {
            ErpWorkerDO worker = workerMap.get(draft.workerId);
            if (worker == null) {
                throw exception(WORKER_NOT_EXISTS);
            }
            List<ErpPayrollItemAllocDO> itemAllocs = new ArrayList<>();
            for (AllocDraft allocDraft : draft.allocs.values()) {
                itemAllocs.add(ErpPayrollItemAllocDO.builder()
                        .workerId(draft.workerId)
                        .projectId(allocDraft.projectId)
                        .sourceKind(allocDraft.sourceKind)
                        .normalHours(allocDraft.normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                        .overtimeHours(allocDraft.overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                        .workAmount(allocDraft.workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                        .build());
            }
            ErpPayrollItemDO item = buildEmptyMergedItem(worker, draft.teamId, draft.workTypeId,
                    draft.reimburseAmount);
            recalculateItemFromAllocs(item, itemAllocs, overheadProjectIds, taxEnabled, false, null);
            payrollItems.add(item);
            pendingAllocsByWorker.put(draft.workerId, itemAllocs);
        }
        // 6. 插入工资单头
        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYROLL_NO_PREFIX));
        payroll.setPeriodYm(periodYm);
        payroll.setScopeType(PayrollScopeTypeEnum.ALL.getType());
        payroll.setScopeId(null);
        payroll.setStatus(PayrollStatusEnum.DRAFT.getStatus());
        payroll.setTaxEnabled(taxEnabled);
        payroll.setTotalNormalHours(sum(payrollItems, ErpPayrollItemDO::getNormalHours, HOURS_SCALE));
        payroll.setTotalOvertimeHours(sum(payrollItems, ErpPayrollItemDO::getOvertimeHours, HOURS_SCALE));
        payroll.setTotalGrossAmount(sum(payrollItems, ErpPayrollItemDO::getGrossAmount, AMOUNT_SCALE));
        payroll.setTotalTaxAmount(sum(payrollItems, ErpPayrollItemDO::getTaxAmount, AMOUNT_SCALE));
        payroll.setTotalLoanOffsetAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        payroll.setTotalDeductionAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        payroll.setTotalNetAmount(sum(payrollItems, ErpPayrollItemDO::getNetAmount, AMOUNT_SCALE));
        payroll.setPaidAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        payroll.setRemark(createReqVO.getRemark());
        payrollMapper.insert(payroll);
        // 7. 插入工资明细与拆解子表
        for (ErpPayrollItemDO payrollItem : payrollItems) {
            payrollItem.setPayrollId(payroll.getId());
            payrollItemMapper.insert(payrollItem);
            List<ErpPayrollItemAllocDO> itemAllocs = pendingAllocsByWorker.get(payrollItem.getWorkerId());
            if (CollUtil.isNotEmpty(itemAllocs)) {
                for (ErpPayrollItemAllocDO alloc : itemAllocs) {
                    alloc.setPayrollId(payroll.getId());
                    alloc.setPayrollItemId(payrollItem.getId());
                    payrollItemAllocMapper.insert(alloc);
                }
            }
        }
        // 8. 抢占本次消费的记工明细 payroll_id
        if (CollUtil.isNotEmpty(allClaimedWorkLogItemIds)) {
            int claimedCount = workLogItemMapper.updatePayrollId(allClaimedWorkLogItemIds, payroll.getId());
            if (claimedCount != allClaimedWorkLogItemIds.size()) {
                throw exception(PAYROLL_WORK_LOG_CHANGED);
            }
        }
        // 8.1 报销单回写工资单编号
        if (CollUtil.isNotEmpty(salaryReimburses)) {
            reimburseService.linkPayroll(convertSet(salaryReimburses, ErpFinReimburseDO::getId),
                    payroll.getId());
        }
        // 9. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, payroll.getId(), "CREATE",
                null, PayrollStatusEnum.DRAFT.getStatus(), null, null, null);
        return payroll.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncMonthlyWorkers(Long payrollId) {
        ErpPayrollDO payroll = getPayrollForUpdate(payrollId);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_UPDATE_FAIL_NOT_DRAFT, payrollId);
        }
        if (!PayrollScopeTypeEnum.ALL.getType().equals(payroll.getScopeType())) {
            throw exception(PAYROLL_SCOPE_INVALID, payroll.getScopeType(), payroll.getScopeId());
        }
        int addedCount = syncMissingMonthlyWorkersInternal(payroll,
                Boolean.TRUE.equals(payroll.getTaxEnabled()));
        recalculatePayrollTotals(payrollId);
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, payrollId, "SYNC_MONTHLY_WORKERS",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, "同步固定月薪人员，新增 " + addedCount + " 人", null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePayroll(PayrollUpdateReqVO updateReqVO) {
        // 1. 校验存在且为草稿
        ErpPayrollDO payroll = getPayrollForUpdate(updateReqVO.getId());
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        boolean oldTaxEnabled = Boolean.TRUE.equals(payroll.getTaxEnabled());
        boolean newTaxEnabled = updateReqVO.getTaxEnabled() != null
                ? updateReqVO.getTaxEnabled() : oldTaxEnabled;
        List<ErpPayrollItemDO> items = payrollItemMapper.selectListByPayrollId(updateReqVO.getId());
        Map<Long, PayrollItemUpdateReqVO> reqItemMap = CollUtil.isEmpty(updateReqVO.getItems())
                ? Collections.emptyMap()
                : convertMap(updateReqVO.getItems(), PayrollItemUpdateReqVO::getId);
        // 2. 校验请求明细都属于本工资单
        Set<Long> itemIds = convertSet(items, ErpPayrollItemDO::getId);
        for (Long reqItemId : reqItemMap.keySet()) {
            if (!itemIds.contains(reqItemId)) {
                throw exception(PAYROLL_NOT_EXISTS);
            }
        }
        // 3. 批量加载拆解子表与项目类型
        List<ErpPayrollItemAllocDO> allAllocs = safeList(
                payrollItemAllocMapper.selectListByPayrollId(updateReqVO.getId()));
        Map<Long, List<ErpPayrollItemAllocDO>> allocsByItemId = new LinkedHashMap<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        for (ErpPayrollItemAllocDO alloc : allAllocs) {
            allocsByItemId.computeIfAbsent(alloc.getPayrollItemId(), k -> new ArrayList<>()).add(alloc);
            if (alloc.getProjectId() != null) {
                projectIds.add(alloc.getProjectId());
            }
        }
        Set<Long> overheadProjectIds = resolveOverheadProjectIds(projectIds, null);
        // 4. 逐行校验并更新月薪拆解、扣款、税额，并从全量拆解重算 item
        List<ErpPayrollItemAllocDO> allocsToUpdate = new ArrayList<>();
        Map<Long, BigDecimal> loanOffsetByWorker = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            PayrollItemUpdateReqVO reqItem = reqItemMap.get(item.getId());
            List<ErpPayrollItemAllocDO> itemAllocs = allocsByItemId.getOrDefault(item.getId(),
                    Collections.emptyList());
            if (reqItem != null && CollUtil.isNotEmpty(reqItem.getAllocs())) {
                Map<Long, ErpPayrollItemAllocDO> allocMap = convertMap(itemAllocs, ErpPayrollItemAllocDO::getId);
                for (PayrollItemAllocUpdateReqVO reqAlloc : reqItem.getAllocs()) {
                    ErpPayrollItemAllocDO alloc = allocMap.get(reqAlloc.getId());
                    if (alloc == null) {
                        throw exception(PAYROLL_NOT_EXISTS);
                    }
                    if (!PayrollAllocSourceKindEnum.MONTHLY_SALARY.getKind().equals(alloc.getSourceKind())) {
                        throw exception(PAYROLL_ALLOC_NOT_EDITABLE);
                    }
                    if (reqAlloc.getWorkAmount() != null) {
                        if (reqAlloc.getWorkAmount().signum() < 0) {
                            throw exception(PAYROLL_ALLOC_AMOUNT_INVALID);
                        }
                        alloc.setWorkAmount(reqAlloc.getWorkAmount().setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                    }
                    if (reqAlloc.getRemark() != null) {
                        alloc.setRemark(reqAlloc.getRemark());
                    }
                    allocsToUpdate.add(alloc);
                }
            }
            BigDecimal loanOffset = reqItem != null && reqItem.getLoanOffsetAmount() != null
                    ? reqItem.getLoanOffsetAmount() : nullToZero(item.getLoanOffsetAmount());
            BigDecimal deduction = reqItem != null && reqItem.getDeductionAmount() != null
                    ? reqItem.getDeductionAmount() : nullToZero(item.getDeductionAmount());
            if (loanOffset.signum() < 0 || deduction.signum() < 0) {
                throw exception(PAYROLL_LOAN_OFFSET_INVALID);
            }
            item.setLoanOffsetAmount(loanOffset.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            item.setDeductionAmount(deduction.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            BigDecimal manualTax = (oldTaxEnabled && newTaxEnabled && reqItem != null)
                    ? reqItem.getTaxAmount() : null;
            if (manualTax != null && manualTax.signum() < 0) {
                throw exception(PAYROLL_LOAN_OFFSET_INVALID);
            }
            if (CollUtil.isNotEmpty(itemAllocs)) {
                recalculateItemFromAllocs(item, itemAllocs, overheadProjectIds, newTaxEnabled,
                        true, manualTax);
            } else {
                recalculateLegacyItemStrict(item, newTaxEnabled, manualTax);
            }
            if (reqItem != null && reqItem.getRemark() != null) {
                item.setRemark(reqItem.getRemark());
            }
            loanOffsetByWorker.merge(item.getWorkerId(), item.getLoanOffsetAmount(), BigDecimal::add);
        }
        // 5. 借支模块已退役，拒绝任何非零借支冲销
        for (Map.Entry<Long, BigDecimal> entry : loanOffsetByWorker.entrySet()) {
            if (entry.getValue().signum() != 0) {
                throw exception(PAYROLL_LOAN_OFFSET_INVALID);
            }
        }
        // 6. 先按状态条件更新单头，抢占草稿；受影响行数为 0 说明已被并发确认/删除
        ErpPayrollDO updateObj = new ErpPayrollDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setTaxEnabled(newTaxEnabled);
        updateObj.setRemark(updateReqVO.getRemark());
        updateObj.setTotalNormalHours(sum(items, ErpPayrollItemDO::getNormalHours, HOURS_SCALE));
        updateObj.setTotalOvertimeHours(sum(items, ErpPayrollItemDO::getOvertimeHours, HOURS_SCALE));
        updateObj.setTotalGrossAmount(sum(items, ErpPayrollItemDO::getGrossAmount, AMOUNT_SCALE));
        updateObj.setTotalTaxAmount(sum(items, ErpPayrollItemDO::getTaxAmount, AMOUNT_SCALE));
        updateObj.setTotalLoanOffsetAmount(sum(items, ErpPayrollItemDO::getLoanOffsetAmount, AMOUNT_SCALE));
        updateObj.setTotalDeductionAmount(sum(items, ErpPayrollItemDO::getDeductionAmount, AMOUNT_SCALE));
        updateObj.setTotalNetAmount(sum(items, ErpPayrollItemDO::getNetAmount, AMOUNT_SCALE));
        int updated = payrollMapper.update(updateObj, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, updateReqVO.getId())
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus()));
        if (updated == 0) {
            throw exception(PAYROLL_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 7. 落库拆解与明细
        for (ErpPayrollItemAllocDO alloc : allocsToUpdate) {
            payrollItemAllocMapper.updateById(alloc);
        }
        for (ErpPayrollItemDO item : items) {
            payrollItemMapper.updateById(item);
        }
        // 8. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, updateReqVO.getId(), "UPDATE",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePayroll(Long id) {
        // 与随工资报销审批的"可用草稿"判断串行化
        reimburseService.lockPayWithSalary();
        ErpPayrollDO payroll = payrollMapper.selectByIdForUpdate(id);
        if (payroll == null) {
            throw exception(PAYROLL_NOT_EXISTS);
        }
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 严格按 V74 活外键顺序删除：记工引用 -> alloc -> item -> 释放报销 -> 头
        workLogItemMapper.clearPayrollId(id);
        payrollItemAllocMapper.deleteByPayrollId(id);
        payrollItemMapper.deleteByPayrollId(id);
        reimburseService.releasePayroll(id);
        int deleted = payrollMapper.delete(new LambdaQueryWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(PAYROLL_DELETE_FAIL_NOT_DRAFT, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void mergeConfirmedWorkLog(ErpWorkLogDO workLog, List<ErpWorkLogItemDO> workLogItems) {
        if (workLog.getProjectId() == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (CollUtil.isEmpty(workLogItems)) {
            return;
        }
        // 1. 串行锁：永远归集到当月公司统一合并草稿（scope_type = ALL, scope_id = NULL）
        String periodYm = YearMonth.from(workLog.getWorkDate()).format(PERIOD_FORMATTER);
        reimburseService.lockPayWithSalary();
        payrollMapper.lockDraftScope(buildAllDraftLockKey(periodYm));
        ErpPayrollDO payroll = payrollMapper.selectAllDraftForUpdate(periodYm);
        boolean created = false;
        if (payroll == null) {
            payroll = new ErpPayrollDO();
            payroll.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYROLL_NO_PREFIX));
            payroll.setPeriodYm(periodYm);
            payroll.setScopeType(PayrollScopeTypeEnum.ALL.getType());
            payroll.setScopeId(null);
            payroll.setStatus(PayrollStatusEnum.DRAFT.getStatus());
            payroll.setTaxEnabled(false);
            payroll.setTotalNormalHours(BigDecimal.ZERO.setScale(HOURS_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalOvertimeHours(BigDecimal.ZERO.setScale(HOURS_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalGrossAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalTaxAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalLoanOffsetAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalDeductionAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setTotalNetAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setPaidAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            payroll.setRemark("记工确认自动归集");
            payrollMapper.insert(payroll);
            created = true;
            // 新建当月合并草稿时自动带入在职固定月薪人员
            syncMissingMonthlyWorkersInternal(payroll, false);
        }
        // 2. 按工人归集本次记工到唯一 item（project_id = NULL）与 WORK_LOG alloc
        boolean taxEnabled = Boolean.TRUE.equals(payroll.getTaxEnabled());
        Map<Long, PayrollGroup> groups = buildWorkLogGroups(workLog, workLogItems);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                safeList(workerService.getWorkerList(groups.keySet())),
                ErpWorkerDO::getId);
        Set<Long> projectIds = new LinkedHashSet<>();
        projectIds.add(workLog.getProjectId());
        List<ErpPayrollItemAllocDO> existingPayrollAllocs = safeList(
                payrollItemAllocMapper.selectListByPayrollId(payroll.getId()));
        for (ErpPayrollItemAllocDO existing : existingPayrollAllocs) {
            if (existing.getProjectId() != null) {
                projectIds.add(existing.getProjectId());
            }
        }
        Set<Long> overheadProjectIds = resolveOverheadProjectIds(projectIds, null);
        for (PayrollGroup group : groups.values()) {
            ErpPayrollItemDO item = payrollItemMapper.selectByPayrollIdAndWorkerId(
                    payroll.getId(), group.workerId);
            if (item == null) {
                ErpWorkerDO worker = workerMap.get(group.workerId);
                item = buildEmptyMergedItem(worker, group.teamId, group.workTypeId, BigDecimal.ZERO);
                item.setWorkerId(group.workerId);
                item.setPayrollId(payroll.getId());
                payrollItemMapper.insert(item);
            }
            ErpPayrollItemAllocDO alloc = payrollItemAllocMapper.selectOneByKey(
                    item.getId(), group.projectId, PayrollAllocSourceKindEnum.WORK_LOG.getKind());
            if (alloc != null) {
                alloc.setNormalHours(nullToZero(alloc.getNormalHours()).add(group.normalHours)
                        .setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                alloc.setOvertimeHours(nullToZero(alloc.getOvertimeHours()).add(group.overtimeHours)
                        .setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                alloc.setWorkAmount(nullToZero(alloc.getWorkAmount()).add(group.workAmount)
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                payrollItemAllocMapper.updateById(alloc);
            } else {
                alloc = ErpPayrollItemAllocDO.builder()
                        .payrollId(payroll.getId())
                        .payrollItemId(item.getId())
                        .workerId(group.workerId)
                        .projectId(group.projectId)
                        .sourceKind(PayrollAllocSourceKindEnum.WORK_LOG.getKind())
                        .normalHours(group.normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                        .overtimeHours(group.overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                        .workAmount(group.workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                        .build();
                payrollItemAllocMapper.insert(alloc);
            }
            List<ErpPayrollItemAllocDO> itemAllocs = safeList(
                    payrollItemAllocMapper.selectListByPayrollItemId(item.getId()));
            if (itemAllocs.isEmpty()) {
                itemAllocs = Collections.singletonList(alloc);
            }
            recalculateItemFromAllocs(item, itemAllocs, overheadProjectIds, taxEnabled, false, null);
            payrollItemMapper.updateById(item);
        }
        // 3. 回填记工明细 payroll_id（必须全部抢占成功）
        int claimedCount = 0;
        for (PayrollGroup group : groups.values()) {
            claimedCount += workLogItemMapper.updatePayrollId(group.workLogItemIds, payroll.getId());
        }
        if (claimedCount != workLogItems.size()) {
            throw exception(PAYROLL_WORK_LOG_CHANGED);
        }
        // 4. 并入已审批的随工资报销，并重算单头合计
        mergeApprovedSalaryReimburses(payroll, taxEnabled);
        if (created) {
            documentEventService.record(DocumentBizTypeConstants.PAYROLL, payroll.getId(), "CREATE",
                    null, PayrollStatusEnum.DRAFT.getStatus(), null,
                    "记工单 " + workLog.getNo() + " 确认自动归集", null);
        }
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, payroll.getId(), "MERGE_WORK_LOG",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, "并入记工单 " + workLog.getNo(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawConfirmedWorkLog(ErpWorkLogDO workLog, List<ErpWorkLogItemDO> workLogItems) {
        if (CollUtil.isEmpty(workLogItems)) {
            return;
        }
        Map<Long, List<ErpWorkLogItemDO>> itemsByPayroll = new LinkedHashMap<>();
        for (ErpWorkLogItemDO item : workLogItems) {
            if (item.getPayrollId() != null) {
                itemsByPayroll.computeIfAbsent(item.getPayrollId(),
                        key -> new ArrayList<>()).add(item);
            }
        }
        for (Map.Entry<Long, List<ErpWorkLogItemDO>> entry : itemsByPayroll.entrySet()) {
            Long payrollId = entry.getKey();
            List<ErpWorkLogItemDO> payrollWorkLogItems = entry.getValue();
            ErpPayrollDO payroll = payrollMapper.selectByIdForUpdate(payrollId);
            if (payroll == null) {
                clearWorkLogPayrollIds(payrollWorkLogItems, payrollId);
                continue;
            }
            if (Objects.equals(payroll.getStatus(), PayrollStatusEnum.PAID.getStatus())
                    || nullToZero(payroll.getPaidAmount()).signum() > 0) {
                throw exception(PAYROLL_WORK_LOG_PAYROLL_LOCKED, workLog.getId());
            }
            if (Objects.equals(payroll.getStatus(), PayrollStatusEnum.VOIDED.getStatus())) {
                clearWorkLogPayrollIds(payrollWorkLogItems, payrollId);
                continue;
            }
            // 已确认未付款：先退回草稿，反冲整单项目成本
            if (Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
                int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                        .eq(ErpPayrollDO::getId, payrollId)
                        .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                        .set(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                        .set(ErpPayrollDO::getConfirmUserId, null)
                        .set(ErpPayrollDO::getConfirmTime, null));
                if (updated == 0) {
                    throw exception(PAYROLL_WORK_LOG_PAYROLL_LOCKED, workLog.getId());
                }
                projectCostService.reverseCost(DocumentBizTypeConstants.PAYROLL, payrollId);
                documentEventService.record(DocumentBizTypeConstants.PAYROLL, payrollId, "WITHDRAW_WORK_LOG",
                        PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                        null, "记工单 " + workLog.getNo() + " 作废退出，工资单退回草稿", null);
                payroll.setStatus(PayrollStatusEnum.DRAFT.getStatus());
            }
            if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
                continue;
            }
            // 扣减本次记工对工人拆解明细的贡献（兼容新合并行与历史按项目行）
            boolean taxEnabled = Boolean.TRUE.equals(payroll.getTaxEnabled());
            Map<Long, PayrollGroup> groups = buildWorkLogGroups(workLog, payrollWorkLogItems);
            Set<Long> projectIds = new LinkedHashSet<>();
            projectIds.add(workLog.getProjectId());
            for (ErpPayrollItemAllocDO a : safeList(payrollItemAllocMapper.selectListByPayrollId(payrollId))) {
                if (a.getProjectId() != null) {
                    projectIds.add(a.getProjectId());
                }
            }
            Set<Long> overheadProjectIds = resolveOverheadProjectIds(projectIds, null);
            for (PayrollGroup group : groups.values()) {
                ErpPayrollItemDO item = payrollItemMapper.selectByPayrollIdAndWorkerId(
                        payrollId, group.workerId);
                if (item == null) {
                    item = payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(
                            payrollId, group.workerId, group.projectId);
                }
                if (item == null) {
                    continue;
                }
                ErpPayrollItemAllocDO alloc = payrollItemAllocMapper.selectOneByKey(
                        item.getId(), group.projectId, PayrollAllocSourceKindEnum.WORK_LOG.getKind());
                if (alloc != null) {
                    BigDecimal newNormal = nullToZero(alloc.getNormalHours()).subtract(group.normalHours)
                            .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP);
                    BigDecimal newOvertime = nullToZero(alloc.getOvertimeHours()).subtract(group.overtimeHours)
                            .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP);
                    BigDecimal newAmount = nullToZero(alloc.getWorkAmount()).subtract(group.workAmount)
                            .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
                    if (newAmount.signum() <= 0 && newNormal.signum() <= 0 && newOvertime.signum() <= 0) {
                        payrollItemAllocMapper.deleteById(alloc.getId());
                    } else {
                        alloc.setNormalHours(newNormal);
                        alloc.setOvertimeHours(newOvertime);
                        alloc.setWorkAmount(newAmount);
                        payrollItemAllocMapper.updateById(alloc);
                    }
                    List<ErpPayrollItemAllocDO> remainingAllocs = safeList(
                            payrollItemAllocMapper.selectListByPayrollItemId(item.getId()));
                    if (remainingAllocs.isEmpty() && nullToZero(item.getReimburseAmount()).signum() <= 0) {
                        payrollItemAllocMapper.deleteByPayrollItemId(item.getId());
                        payrollItemMapper.deleteById(item.getId());
                    } else {
                        recalculateItemFromAllocs(item, remainingAllocs, overheadProjectIds,
                                taxEnabled, false, null);
                        payrollItemMapper.updateById(item);
                    }
                } else {
                    // 兜底：无拆解记录的历史旧行
                    item.setNormalHours(nullToZero(item.getNormalHours()).subtract(group.normalHours)
                            .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                    item.setOvertimeHours(nullToZero(item.getOvertimeHours()).subtract(group.overtimeHours)
                            .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                    item.setWorkAmount(nullToZero(item.getWorkAmount()).subtract(group.workAmount)
                            .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                    recalculatePayrollItemWithOffsetCap(item, taxEnabled);
                    if (nullToZero(item.getWorkAmount()).signum() <= 0
                            && nullToZero(item.getReimburseAmount()).signum() <= 0) {
                        payrollItemAllocMapper.deleteByPayrollItemId(item.getId());
                        payrollItemMapper.deleteById(item.getId());
                    } else {
                        payrollItemMapper.updateById(item);
                    }
                }
            }
            clearWorkLogPayrollIds(payrollWorkLogItems, payrollId);
            // 明细清空则按 V74 活外键顺序删除草稿并释放随工资报销；否则重算合计
            if (payrollItemMapper.selectListByPayrollId(payrollId).isEmpty()) {
                payrollItemAllocMapper.deleteByPayrollId(payrollId);
                int deleted = payrollMapper.delete(new LambdaQueryWrapper<ErpPayrollDO>()
                        .eq(ErpPayrollDO::getId, payrollId)
                        .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus()));
                if (deleted > 0) {
                    reimburseService.releasePayroll(payrollId);
                }
            } else {
                recalculatePayrollTotals(payrollId);
            }
        }
    }

    /**
     * 将在职固定月薪人员幂等补入 ALL 合并草稿（已有 MONTHLY_SALARY 拆解行的不覆盖手工金额）
     */
    private int syncMissingMonthlyWorkersInternal(ErpPayrollDO payroll, boolean taxEnabled) {
        List<ErpWorkerDO> monthlyWorkers = safeList(workerService.getActiveMonthlyWorkerList()).stream()
                .filter(w -> nullToZero(w.getDefaultMonthlySalary()).signum() > 0)
                .toList();
        if (CollUtil.isEmpty(monthlyWorkers)) {
            return 0;
        }
        ErpProjectDO overheadProject = projectService.getOverheadProject();
        Long overheadProjectId = overheadProject.getId();
        List<ErpPayrollItemAllocDO> existingAllocs = safeList(
                payrollItemAllocMapper.selectListByPayrollId(payroll.getId()));
        Set<Long> workerIdsWithMonthly = new HashSet<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        projectIds.add(overheadProjectId);
        for (ErpPayrollItemAllocDO alloc : existingAllocs) {
            if (PayrollAllocSourceKindEnum.MONTHLY_SALARY.getKind().equals(alloc.getSourceKind())) {
                workerIdsWithMonthly.add(alloc.getWorkerId());
            }
            if (alloc.getProjectId() != null) {
                projectIds.add(alloc.getProjectId());
            }
        }
        Set<Long> overheadProjectIds = resolveOverheadProjectIds(projectIds, overheadProjectId);
        int added = 0;
        for (ErpWorkerDO worker : monthlyWorkers) {
            if (workerIdsWithMonthly.contains(worker.getId())) {
                continue;
            }
            ErpPayrollItemDO item = payrollItemMapper.selectByPayrollIdAndWorkerId(
                    payroll.getId(), worker.getId());
            if (item == null) {
                item = buildEmptyMergedItem(worker, null, worker.getWorkTypeId(), BigDecimal.ZERO);
                item.setWorkerId(worker.getId());
                item.setPayrollId(payroll.getId());
                payrollItemMapper.insert(item);
            }
            ErpPayrollItemAllocDO alloc = ErpPayrollItemAllocDO.builder()
                    .payrollId(payroll.getId())
                    .payrollItemId(item.getId())
                    .workerId(worker.getId())
                    .projectId(overheadProjectId)
                    .sourceKind(PayrollAllocSourceKindEnum.MONTHLY_SALARY.getKind())
                    .normalHours(BigDecimal.ZERO.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                    .overtimeHours(BigDecimal.ZERO.setScale(HOURS_SCALE, RoundingMode.HALF_UP))
                    .workAmount(nullToZero(worker.getDefaultMonthlySalary())
                            .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                    .build();
            payrollItemAllocMapper.insert(alloc);
            List<ErpPayrollItemAllocDO> itemAllocs = safeList(
                    payrollItemAllocMapper.selectListByPayrollItemId(item.getId()));
            if (itemAllocs.isEmpty()) {
                itemAllocs = Collections.singletonList(alloc);
            }
            recalculateItemFromAllocs(item, itemAllocs, overheadProjectIds, taxEnabled, false, null);
            payrollItemMapper.updateById(item);
            added++;
        }
        return added;
    }

    /**
     * 按工人汇总本次记工的工时与金额；项目取记工单头项目。
     */
    private Map<Long, PayrollGroup> buildWorkLogGroups(ErpWorkLogDO workLog,
                                                        List<ErpWorkLogItemDO> workLogItems) {
        Map<Long, PayrollGroup> groups = new LinkedHashMap<>();
        for (ErpWorkLogItemDO item : workLogItems) {
            PayrollGroup group = groups.computeIfAbsent(item.getWorkerId(),
                    key -> new PayrollGroup(item.getWorkerId(), workLog.getProjectId(),
                            item.getTeamId(), item.getWorkTypeId()));
            group.normalHours = group.normalHours.add(nullToZero(item.getNormalHours()));
            group.overtimeHours = group.overtimeHours.add(nullToZero(item.getOvertimeHours()));
            group.workAmount = group.workAmount.add(nullToZero(item.getAmount()));
            group.workLogItemIds.add(item.getId());
        }
        return groups;
    }

    private void recalculateItemFromAllocs(ErpPayrollItemDO item,
                                           List<ErpPayrollItemAllocDO> allocs,
                                           Set<Long> overheadProjectIds,
                                           boolean taxEnabled,
                                           boolean strictNet,
                                           BigDecimal manualTax) {
        BigDecimal normalHours = BigDecimal.ZERO;
        BigDecimal overtimeHours = BigDecimal.ZERO;
        BigDecimal projectWorkAmount = BigDecimal.ZERO;
        BigDecimal overheadWorkAmount = BigDecimal.ZERO;
        for (ErpPayrollItemAllocDO alloc : allocs) {
            normalHours = normalHours.add(nullToZero(alloc.getNormalHours()));
            overtimeHours = overtimeHours.add(nullToZero(alloc.getOvertimeHours()));
            BigDecimal amt = nullToZero(alloc.getWorkAmount()).max(BigDecimal.ZERO);
            if (overheadProjectIds.contains(alloc.getProjectId())) {
                overheadWorkAmount = overheadWorkAmount.add(amt);
            } else {
                projectWorkAmount = projectWorkAmount.add(amt);
            }
        }
        normalHours = normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        overtimeHours = overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        projectWorkAmount = projectWorkAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        overheadWorkAmount = overheadWorkAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal workAmount = projectWorkAmount.add(overheadWorkAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal reimburseAmount = nullToZero(item.getReimburseAmount()).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossAmount = workAmount.add(reimburseAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        String taxType = StrUtil.blankToDefault(item.getTaxType(), TaxTypeEnum.NONE.getType());
        BigDecimal taxAmount;
        if (!taxEnabled || TaxTypeEnum.NONE.getType().equals(taxType)) {
            taxAmount = BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        } else if (manualTax != null) {
            taxAmount = manualTax.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        } else {
            taxAmount = ErpTaxCalculator.compute(taxType, grossAmount);
        }
        BigDecimal loanOffsetAmount;
        BigDecimal deductionAmount;
        BigDecimal netAmount;
        if (strictNet) {
            loanOffsetAmount = nullToZero(item.getLoanOffsetAmount())
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            deductionAmount = nullToZero(item.getDeductionAmount())
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            netAmount = grossAmount.subtract(taxAmount).subtract(loanOffsetAmount).subtract(deductionAmount)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            if (netAmount.signum() < 0) {
                throw exception(PAYROLL_NET_AMOUNT_NEGATIVE, item.getWorkerId());
            }
        } else {
            BigDecimal availableAmount = grossAmount.subtract(taxAmount).max(BigDecimal.ZERO)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            loanOffsetAmount = nullToZero(item.getLoanOffsetAmount()).max(BigDecimal.ZERO)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP).min(availableAmount);
            deductionAmount = nullToZero(item.getDeductionAmount()).max(BigDecimal.ZERO)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP)
                    .min(availableAmount.subtract(loanOffsetAmount));
            netAmount = availableAmount.subtract(loanOffsetAmount).subtract(deductionAmount)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        }
        item.setNormalHours(normalHours);
        item.setOvertimeHours(overtimeHours);
        item.setProjectWorkAmount(projectWorkAmount);
        item.setOverheadWorkAmount(overheadWorkAmount);
        item.setWorkAmount(workAmount);
        item.setReimburseAmount(reimburseAmount);
        item.setGrossAmount(grossAmount);
        item.setTaxableAmount(grossAmount);
        item.setTaxType(taxType);
        item.setTaxAmount(taxAmount);
        item.setLoanOffsetAmount(loanOffsetAmount);
        item.setDeductionAmount(deductionAmount);
        item.setNetAmount(netAmount);
    }

    private void recalculateLegacyItemStrict(ErpPayrollItemDO item, boolean newTaxEnabled, BigDecimal manualTax) {
        BigDecimal gross = nullToZero(item.getGrossAmount());
        String taxType = item.getTaxType() != null ? item.getTaxType() : TaxTypeEnum.NONE.getType();
        BigDecimal tax;
        if (!newTaxEnabled || TaxTypeEnum.NONE.getType().equals(taxType)) {
            tax = BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        } else if (manualTax != null) {
            tax = manualTax.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        } else {
            tax = ErpTaxCalculator.compute(taxType, gross);
        }
        BigDecimal loanOffset = nullToZero(item.getLoanOffsetAmount())
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal deduction = nullToZero(item.getDeductionAmount())
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal netAmount = gross.subtract(tax).subtract(loanOffset).subtract(deduction)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (netAmount.signum() < 0) {
            throw exception(PAYROLL_NET_AMOUNT_NEGATIVE, item.getWorkerId());
        }
        item.setTaxType(taxType);
        item.setTaxableAmount(gross.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        item.setTaxAmount(tax);
        item.setLoanOffsetAmount(loanOffset);
        item.setDeductionAmount(deduction);
        item.setNetAmount(netAmount);
    }

    private void recalculatePayrollItemWithOffsetCap(ErpPayrollItemDO item, boolean taxEnabled) {
        BigDecimal workAmount = nullToZero(item.getWorkAmount()).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal reimburseAmount = nullToZero(item.getReimburseAmount()).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossAmount = workAmount.add(reimburseAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        String taxType = StrUtil.blankToDefault(item.getTaxType(), TaxTypeEnum.NONE.getType());
        BigDecimal taxAmount = taxEnabled
                ? ErpTaxCalculator.compute(taxType, grossAmount)
                : BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        BigDecimal availableAmount = grossAmount.subtract(taxAmount).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal loanOffsetAmount = nullToZero(item.getLoanOffsetAmount()).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP).min(availableAmount);
        BigDecimal deductionAmount = nullToZero(item.getDeductionAmount()).max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP)
                .min(availableAmount.subtract(loanOffsetAmount));
        BigDecimal netAmount = availableAmount.subtract(loanOffsetAmount).subtract(deductionAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        item.setWorkAmount(workAmount);
        item.setReimburseAmount(reimburseAmount);
        item.setGrossAmount(grossAmount);
        item.setTaxableAmount(grossAmount);
        item.setTaxType(taxType);
        item.setTaxAmount(taxAmount);
        item.setLoanOffsetAmount(loanOffsetAmount);
        item.setDeductionAmount(deductionAmount);
        item.setNetAmount(netAmount);
    }

    /**
     * 重算工资单头合计。
     */
    private void recalculatePayrollTotals(Long payrollId) {
        List<ErpPayrollItemDO> items = payrollItemMapper.selectListByPayrollId(payrollId);
        payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, payrollId)
                .set(ErpPayrollDO::getTotalNormalHours, sum(items, ErpPayrollItemDO::getNormalHours, HOURS_SCALE))
                .set(ErpPayrollDO::getTotalOvertimeHours, sum(items, ErpPayrollItemDO::getOvertimeHours, HOURS_SCALE))
                .set(ErpPayrollDO::getTotalGrossAmount, sum(items, ErpPayrollItemDO::getGrossAmount, AMOUNT_SCALE))
                .set(ErpPayrollDO::getTotalTaxAmount, sum(items, ErpPayrollItemDO::getTaxAmount, AMOUNT_SCALE))
                .set(ErpPayrollDO::getTotalLoanOffsetAmount,
                        sum(items, ErpPayrollItemDO::getLoanOffsetAmount, AMOUNT_SCALE))
                .set(ErpPayrollDO::getTotalDeductionAmount,
                        sum(items, ErpPayrollItemDO::getDeductionAmount, AMOUNT_SCALE))
                .set(ErpPayrollDO::getTotalNetAmount, sum(items, ErpPayrollItemDO::getNetAmount, AMOUNT_SCALE)));
    }

    private void clearWorkLogPayrollIds(List<ErpWorkLogItemDO> workLogItems, Long payrollId) {
        List<Long> ids = workLogItems.stream().map(ErpWorkLogItemDO::getId).toList();
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        workLogItemMapper.update(null, new LambdaUpdateWrapper<ErpWorkLogItemDO>()
                .in(ErpWorkLogItemDO::getId, ids)
                .eq(ErpWorkLogItemDO::getPayrollId, payrollId)
                .set(ErpWorkLogItemDO::getPayrollId, null));
    }

    @Override
    public ErpPayrollDO validatePayrollExists(Long id) {
        ErpPayrollDO payroll = payrollMapper.selectById(id);
        if (payroll == null) {
            throw exception(PAYROLL_NOT_EXISTS);
        }
        return payroll;
    }

    @Override
    public ErpPayrollDO getPayrollForUpdate(Long id) {
        ErpPayrollDO payroll = payrollMapper.selectByIdForUpdate(id);
        if (payroll == null) {
            throw exception(PAYROLL_NOT_EXISTS);
        }
        return payroll;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyPayment(Long id, BigDecimal amount, Long paymentId) {
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, DocumentBizTypeConstants.PAYROLL, id);
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal totalAmount = nullToZero(payroll.getTotalNetAmount());
        BigDecimal paidAmount = nullToZero(payroll.getPaidAmount());
        if (payAmount.compareTo(totalAmount.subtract(paidAmount)) > 0) {
            throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, payAmount, totalAmount.subtract(paidAmount));
        }
        BigDecimal newPaidAmount = paidAmount.add(payAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        boolean fullPaid = newPaidAmount.compareTo(totalAmount) >= 0;
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getPaidAmount, newPaidAmount)
                .set(ErpPayrollDO::getStatus, fullPaid
                        ? PayrollStatusEnum.PAID.getStatus() : PayrollStatusEnum.CONFIRMED.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_SOURCE_AMOUNT_CHANGED, DocumentBizTypeConstants.PAYROLL, id);
        }
        if (fullPaid) {
            reimburseService.markPaidByPayroll(id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reversePayment(Long id, BigDecimal amount, Long paymentId) {
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        boolean wasPaid = Objects.equals(payroll.getStatus(), PayrollStatusEnum.PAID.getStatus());
        if (!wasPaid && !Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, id);
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal totalAmount = nullToZero(payroll.getTotalNetAmount());
        BigDecimal newPaidAmount = nullToZero(payroll.getPaidAmount()).subtract(payAmount)
                .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        boolean fullPaid = newPaidAmount.compareTo(totalAmount) >= 0;
        payroll.setPaidAmount(newPaidAmount);
        payroll.setStatus(fullPaid ? PayrollStatusEnum.PAID.getStatus() : PayrollStatusEnum.CONFIRMED.getStatus());
        payrollMapper.updateById(payroll);
        if (wasPaid && !fullPaid) {
            reimburseService.revertPaidByPayroll(id);
        }
    }

    @Override
    public PayrollRespVO getPayroll(Long id) {
        ErpPayrollDO payroll = validatePayrollExists(id);
        PayrollRespVO respVO = buildPayrollRespVOList(Collections.singletonList(payroll)).get(0);
        respVO.setItems(buildPayrollItemRespVOList(id, payrollItemMapper.selectListByPayrollId(id)));
        return respVO;
    }

    @Override
    public PageResult<PayrollRespVO> getPayrollPage(PayrollPageReqVO pageReqVO) {
        PageResult<ErpPayrollDO> pageResult = payrollMapper.selectPage(pageReqVO);
        return new PageResult<>(buildPayrollRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPayroll(Long id) {
        // 1. 先锁工资结算，再锁工资单头
        reimburseService.lockPayWithSalary();
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_CONFIRM_FAIL_STATUS, id);
        }
        // 2. 确认前补并晚审批的随工资报销
        mergeApprovedSalaryReimburses(payroll, Boolean.TRUE.equals(payroll.getTaxEnabled()));
        // 3. 带状态条件更新，抢占并发确认
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                .set(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getConfirmUserId, SecurityFrameworkUtils.getLoginUserId())
                .set(ErpPayrollDO::getConfirmTime, LocalDateTime.now()));
        if (updated == 0) {
            throw exception(PAYROLL_CONFIRM_FAIL_STATUS, id);
        }
        LocalDate businessDate = parsePeriod(payroll.getPeriodYm()).atEndOfMonth();
        // 4. 优先按 erp_payroll_item_alloc 拆解过账到各项目（严禁与 item 双计！）
        List<ErpPayrollItemAllocDO> allocs = safeList(payrollItemAllocMapper.selectListByPayrollId(id));
        if (CollUtil.isNotEmpty(allocs)) {
            for (ErpPayrollItemAllocDO alloc : allocs) {
                BigDecimal workAmount = nullToZero(alloc.getWorkAmount());
                if (workAmount.signum() <= 0) {
                    continue;
                }
                ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
                costReqVO.setProjectId(alloc.getProjectId());
                costReqVO.setCostType(CostTypeEnum.LABOR.getCostType());
                costReqVO.setCostCodeId(0L);
                costReqVO.setSourceType(DocumentBizTypeConstants.PAYROLL);
                costReqVO.setSourceId(id);
                costReqVO.setSourceItemId(alloc.getId());
                costReqVO.setAmount(workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                costReqVO.setBusinessDate(businessDate);
                costReqVO.setRemark("工资单 " + payroll.getNo());
                projectCostService.repostCost(costReqVO);
            }
        } else {
            // 历史兜底：仅当完全不存在 alloc 记录时按 item.projectId 过账
            List<ErpPayrollItemDO> items = payrollItemMapper.selectListByPayrollId(id);
            for (ErpPayrollItemDO item : items) {
                BigDecimal workAmount = nullToZero(item.getWorkAmount());
                if (workAmount.signum() <= 0 || item.getProjectId() == null) {
                    continue;
                }
                ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
                costReqVO.setProjectId(item.getProjectId());
                costReqVO.setCostType(CostTypeEnum.LABOR.getCostType());
                costReqVO.setCostCodeId(0L);
                costReqVO.setSourceType(DocumentBizTypeConstants.PAYROLL);
                costReqVO.setSourceId(id);
                costReqVO.setSourceItemId(item.getId());
                costReqVO.setAmount(workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                costReqVO.setBusinessDate(businessDate);
                costReqVO.setRemark("工资单 " + payroll.getNo());
                projectCostService.repostCost(costReqVO);
            }
        }
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "CONFIRM",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPayroll(Long id) {
        returnPayroll(id, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPayroll(Long id, String returnReason) {
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        if ((payroll.getPaidAmount() != null && payroll.getPaidAmount().signum() > 0)
                || hasPendingPayment(id)) {
            throw exception(PAYROLL_VOID_FAIL_PAID, id);
        }
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                .set(ErpPayrollDO::getConfirmUserId, null)
                .set(ErpPayrollDO::getConfirmTime, null));
        if (updated == 0) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.PAYROLL, id);
        reimburseService.releasePayroll(id);
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "RETURN",
                PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, StrUtil.trimToNull(returnReason), null);
    }

    private boolean hasPendingPayment(Long payrollId) {
        return paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(DocumentBizTypeConstants.PAYROLL, payrollId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidPayroll(Long id) {
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        if (payroll.getPaidAmount() != null && payroll.getPaidAmount().signum() > 0) {
            throw exception(PAYROLL_VOID_FAIL_PAID, id);
        }
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getStatus, PayrollStatusEnum.VOIDED.getStatus()));
        if (updated == 0) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.PAYROLL, id);
        workLogItemMapper.clearPayrollId(id);
        reimburseService.releasePayroll(id);
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "VOID",
                PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.VOIDED.getStatus(),
                null, null, null);
    }

    private Map<PayrollGroupKey, SalaryReimburseAllocation> buildSalaryReimburseAllocations(
            List<ErpFinReimburseDO> reimburses) {
        Map<PayrollGroupKey, SalaryReimburseAllocation> result = new LinkedHashMap<>();
        if (CollUtil.isEmpty(reimburses)) {
            return result;
        }
        Map<Long, List<ErpFinReimburseItemDO>> itemsByReimburseId = new LinkedHashMap<>();
        List<ErpFinReimburseItemDO> items = safeList(reimburseService.getReimburseItemList(
                convertSet(reimburses, ErpFinReimburseDO::getId)));
        for (ErpFinReimburseItemDO item : items) {
            itemsByReimburseId.computeIfAbsent(item.getReimburseId(), key -> new ArrayList<>()).add(item);
        }
        for (ErpFinReimburseDO reimburse : reimburses) {
            List<ErpFinReimburseItemDO> reimburseItems = itemsByReimburseId.get(reimburse.getId());
            if (CollUtil.isEmpty(reimburseItems)) {
                throw exception(REIMBURSE_ITEM_EMPTY);
            }
            Set<Long> teamIds = new LinkedHashSet<>();
            for (ErpFinReimburseItemDO item : reimburseItems) {
                Long projectId = item.getProjectId() != null
                        ? item.getProjectId() : reimburse.getProjectId();
                if (item.getWorkerId() == null || projectId == null) {
                    throw exception(PAYROLL_REIMBURSE_ITEM_NOT_MATCHED, reimburse.getNo(),
                            item.getWorkerId(), projectId);
                }
                if (!Objects.equals(projectId, reimburse.getProjectId())) {
                    throw exception(REIMBURSE_PAY_WITH_SALARY_PROJECT_MISMATCH,
                            projectId, reimburse.getProjectId());
                }
                teamIds.add(item.getTeamId());
            }
            if (teamIds.size() > 1) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_TEAM_MISMATCH);
            }
            Long teamId = reimburseItems.get(0).getTeamId();
            BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            Map<Long, BigDecimal> allocatedAmounts = ErpReimburseAllocator.allocate(
                    reimburseItems, payableAmount);
            for (ErpFinReimburseItemDO item : reimburseItems) {
                Long projectId = item.getProjectId() != null ? item.getProjectId() : reimburse.getProjectId();
                PayrollGroupKey key = new PayrollGroupKey(item.getWorkerId(), projectId);
                SalaryReimburseAllocation allocated = new SalaryReimburseAllocation(
                        nullToZero(allocatedAmounts.get(item.getId())), teamId);
                result.merge(key, allocated, (left, right) -> new SalaryReimburseAllocation(
                        left.amount().add(right.amount()),
                        left.teamId() != null ? left.teamId() : right.teamId()));
            }
        }
        return result;
    }

    private void mergeApprovedSalaryReimburses(ErpPayrollDO payroll, boolean taxEnabled) {
        List<ErpPayrollItemDO> items = payrollItemMapper.selectListByPayrollId(payroll.getId());
        PayrollScopeTypeEnum scopeType = PayrollScopeTypeEnum.getByType(payroll.getScopeType());
        if (scopeType == null) {
            throw exception(PAYROLL_SCOPE_INVALID, payroll.getScopeType(), payroll.getScopeId());
        }
        if (scopeType != PayrollScopeTypeEnum.ALL && payroll.getScopeId() == null) {
            throw exception(PAYROLL_SCOPE_INVALID, payroll.getScopeType(), null);
        }
        Long projectId = scopeType == PayrollScopeTypeEnum.PROJECT ? payroll.getScopeId() : null;
        Long teamId = scopeType == PayrollScopeTypeEnum.TEAM ? payroll.getScopeId() : null;
        YearMonth period = parsePeriod(payroll.getPeriodYm());
        List<ErpFinReimburseDO> reimburses = safeList(reimburseService.getApprovedSalaryReimburseList(
                period.atEndOfMonth(), projectId, teamId));
        if (CollUtil.isEmpty(reimburses)) {
            recalculatePayrollTotals(payroll.getId());
            return;
        }
        Map<PayrollGroupKey, SalaryReimburseAllocation> allocations =
                buildSalaryReimburseAllocations(reimburses);
        if (scopeType == PayrollScopeTypeEnum.ALL) {
            // 统一合并单按 workerId 归集全部随薪报销到其唯一 project_id = NULL 行
            Map<Long, ErpPayrollItemDO> itemByWorker = new LinkedHashMap<>();
            for (ErpPayrollItemDO item : items) {
                if (item.getWorkerId() != null && item.getProjectId() == null) {
                    itemByWorker.putIfAbsent(item.getWorkerId(), item);
                }
            }
            Map<Long, SalaryReimburseAllocation> byWorker = new LinkedHashMap<>();
            allocations.forEach((key, allocation) -> {
                if (nullToZero(allocation.amount()).signum() <= 0) {
                    return;
                }
                byWorker.merge(key.workerId(), allocation, (left, right) -> new SalaryReimburseAllocation(
                        left.amount().add(right.amount()),
                        left.teamId() != null ? left.teamId() : right.teamId()));
            });
            Set<Long> missingWorkerIds = convertSet(byWorker.keySet(),
                    workerId -> itemByWorker.containsKey(workerId) ? null : workerId);
            Map<Long, ErpWorkerDO> workerMap = convertMap(
                    safeList(workerService.getWorkerList(missingWorkerIds)), ErpWorkerDO::getId);
            List<ErpPayrollItemAllocDO> payrollAllocs = safeList(
                    payrollItemAllocMapper.selectListByPayrollId(payroll.getId()));
            Map<Long, List<ErpPayrollItemAllocDO>> allocsByItemId = new LinkedHashMap<>();
            Set<Long> allocProjectIds = new LinkedHashSet<>();
            for (ErpPayrollItemAllocDO a : payrollAllocs) {
                allocsByItemId.computeIfAbsent(a.getPayrollItemId(), k -> new ArrayList<>()).add(a);
                if (a.getProjectId() != null) {
                    allocProjectIds.add(a.getProjectId());
                }
            }
            Set<Long> overheadProjectIds = resolveOverheadProjectIds(allocProjectIds, null);
            byWorker.forEach((workerId, allocation) -> {
                ErpPayrollItemDO item = itemByWorker.get(workerId);
                if (item == null) {
                    ErpWorkerDO worker = workerMap.get(workerId);
                    if (worker == null) {
                        throw exception(WORKER_NOT_EXISTS);
                    }
                    item = buildEmptyMergedItem(worker, allocation.teamId(), null, allocation.amount());
                    item.setPayrollId(payroll.getId());
                    recalculateItemFromAllocs(item, Collections.emptyList(), overheadProjectIds,
                            taxEnabled, false, null);
                    payrollItemMapper.insert(item);
                    itemByWorker.put(workerId, item);
                    return;
                }
                item.setReimburseAmount(nullToZero(item.getReimburseAmount()).add(allocation.amount())
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                List<ErpPayrollItemAllocDO> itemAllocs = allocsByItemId.getOrDefault(
                        item.getId(), Collections.emptyList());
                recalculateItemFromAllocs(item, itemAllocs, overheadProjectIds,
                        taxEnabled, false, null);
                payrollItemMapper.updateById(item);
            });
        } else {
            // 历史 PROJECT / TEAM 范围兼容
            Map<PayrollGroupKey, ErpPayrollItemDO> itemByGroup = new LinkedHashMap<>();
            for (ErpPayrollItemDO item : items) {
                if (item.getWorkerId() != null && item.getProjectId() != null) {
                    itemByGroup.putIfAbsent(
                            new PayrollGroupKey(item.getWorkerId(), item.getProjectId()), item);
                }
            }
            Set<Long> missingWorkerIds = convertSet(allocations.keySet(),
                    key -> itemByGroup.containsKey(key) ? null : key.workerId());
            Map<Long, ErpWorkerDO> workerMap = convertMap(
                    safeList(workerService.getWorkerList(missingWorkerIds)), ErpWorkerDO::getId);
            allocations.forEach((key, allocation) -> {
                validateSalaryReimburseScope(key, allocation, projectId, teamId);
                BigDecimal amount = allocation.amount();
                if (amount.signum() <= 0) {
                    return;
                }
                ErpPayrollItemDO item = itemByGroup.get(key);
                if (item == null) {
                    ErpWorkerDO worker = workerMap.get(key.workerId());
                    if (worker == null) {
                        throw exception(WORKER_NOT_EXISTS);
                    }
                    PayrollGroup group = new PayrollGroup(key.workerId(), key.projectId(),
                            allocation.teamId() != null ? allocation.teamId() : teamId, null);
                    item = buildLegacyPayrollItem(group, worker, taxEnabled, amount);
                    item.setPayrollId(payroll.getId());
                    payrollItemMapper.insert(item);
                    itemByGroup.put(key, item);
                    return;
                }
                item.setReimburseAmount(nullToZero(item.getReimburseAmount()).add(amount)
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                recalculatePayrollItemWithOffsetCap(item, taxEnabled);
                payrollItemMapper.updateById(item);
            });
        }
        reimburseService.linkPayroll(convertSet(reimburses, ErpFinReimburseDO::getId), payroll.getId());
        recalculatePayrollTotals(payroll.getId());
    }

    private static void validateSalaryReimburseScope(PayrollGroupKey key,
                                                      SalaryReimburseAllocation allocation,
                                                      Long projectId, Long teamId) {
        if (projectId != null && !Objects.equals(key.projectId(), projectId)) {
            throw exception(PAYROLL_REIMBURSE_SCOPE_NOT_MATCHED,
                    key.workerId(), key.projectId(), allocation.teamId());
        }
        if (teamId != null && !Objects.equals(allocation.teamId(), teamId)) {
            throw exception(PAYROLL_REIMBURSE_SCOPE_NOT_MATCHED,
                    key.workerId(), key.projectId(), allocation.teamId());
        }
    }

    private static BigDecimal requirePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw exception(PAYMENT_ITEM_AMOUNT_INVALID);
        }
        return amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private ErpPayrollItemDO buildEmptyMergedItem(ErpWorkerDO worker, Long teamId,
                                                  Long workTypeId, BigDecimal reimburseAmountValue) {
        String taxType = worker != null && StrUtil.isNotBlank(worker.getTaxType())
                ? worker.getTaxType() : TaxTypeEnum.NONE.getType();
        String payMode = worker != null && StrUtil.isNotBlank(worker.getPayMode())
                ? worker.getPayMode() : WorkerPayModeEnum.DAILY.getMode();
        Long resolvedWorkTypeId = workTypeId != null ? workTypeId
                : (worker != null ? worker.getWorkTypeId() : null);
        BigDecimal zeroAmt = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal zeroHrs = BigDecimal.ZERO.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        return ErpPayrollItemDO.builder()
                .workerId(worker != null ? worker.getId() : null)
                .teamId(teamId)
                .projectId(null)
                .workTypeId(resolvedWorkTypeId)
                .payMode(payMode)
                .normalHours(zeroHrs)
                .overtimeHours(zeroHrs)
                .projectWorkAmount(zeroAmt)
                .overheadWorkAmount(zeroAmt)
                .workAmount(zeroAmt)
                .reimburseAmount(nullToZero(reimburseAmountValue).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                .grossAmount(zeroAmt)
                .loanOffsetAmount(zeroAmt)
                .deductionAmount(zeroAmt)
                .taxType(taxType)
                .taxableAmount(zeroAmt)
                .taxAmount(BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP))
                .netAmount(zeroAmt)
                .bankName(worker != null ? worker.getBankName() : null)
                .bankBranchName(worker != null ? worker.getBankBranchName() : null)
                .bankUnionNo(worker != null ? worker.getBankUnionNo() : null)
                .bankAccount(worker != null ? worker.getBankAccount() : null)
                .build();
    }

    private ErpPayrollItemDO buildLegacyPayrollItem(PayrollGroup group, ErpWorkerDO worker,
                                                    boolean taxEnabled, BigDecimal reimburseAmountValue) {
        BigDecimal normalHours = group.normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        BigDecimal overtimeHours = group.overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        BigDecimal workAmount = group.workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal reimburseAmount = nullToZero(reimburseAmountValue)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossAmount = workAmount.add(reimburseAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        String taxType = worker != null && StrUtil.isNotBlank(worker.getTaxType())
                ? worker.getTaxType() : TaxTypeEnum.NONE.getType();
        String payMode = worker != null && StrUtil.isNotBlank(worker.getPayMode())
                ? worker.getPayMode() : WorkerPayModeEnum.DAILY.getMode();
        BigDecimal taxAmount = taxEnabled
                ? ErpTaxCalculator.compute(taxType, grossAmount)
                : BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        BigDecimal netAmount = grossAmount.subtract(taxAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        Long workTypeId = group.workTypeId != null ? group.workTypeId
                : (worker != null ? worker.getWorkTypeId() : null);
        BigDecimal zeroAmt = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        return ErpPayrollItemDO.builder()
                .workerId(group.workerId)
                .teamId(group.teamId)
                .projectId(group.projectId)
                .workTypeId(workTypeId)
                .payMode(payMode)
                .normalHours(normalHours)
                .overtimeHours(overtimeHours)
                .projectWorkAmount(workAmount)
                .overheadWorkAmount(zeroAmt)
                .workAmount(workAmount)
                .reimburseAmount(reimburseAmount)
                .grossAmount(grossAmount)
                .loanOffsetAmount(zeroAmt)
                .deductionAmount(zeroAmt)
                .taxType(taxType)
                .taxableAmount(grossAmount)
                .taxAmount(taxAmount)
                .netAmount(netAmount)
                .bankName(worker != null ? worker.getBankName() : null)
                .bankBranchName(worker != null ? worker.getBankBranchName() : null)
                .bankUnionNo(worker != null ? worker.getBankUnionNo() : null)
                .bankAccount(worker != null ? worker.getBankAccount() : null)
                .build();
    }

    private Set<Long> resolveOverheadProjectIds(Collection<Long> projectIds, Long knownOverheadId) {
        Set<Long> result = new HashSet<>();
        if (knownOverheadId != null) {
            result.add(knownOverheadId);
        }
        if (CollUtil.isEmpty(projectIds)) {
            return result;
        }
        for (ErpProjectDO project : safeList(projectService.getProjectList(projectIds))) {
            if (ProjectTypeEnum.OVERHEAD.getType().equals(project.getProjectType())) {
                result.add(project.getId());
            }
        }
        return result;
    }

    private YearMonth parsePeriod(String periodYm) {
        try {
            return YearMonth.parse(periodYm, PERIOD_FORMATTER);
        } catch (Exception ex) {
            throw exception(PAYROLL_PERIOD_INVALID, periodYm);
        }
    }

    private static BigDecimal sum(List<ErpPayrollItemDO> items,
                                  java.util.function.Function<ErpPayrollItemDO, BigDecimal> getter,
                                  int scale) {
        return items.stream()
                .map(getter)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static <T> List<T> safeList(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }

    private static String buildAllDraftLockKey(String periodYm) {
        return "erp_payroll_draft:ALL:" + periodYm;
    }

    private static String formatSummaryMoney(BigDecimal value) {
        return new DecimalFormat("#,##0.00").format(nullToZero(value));
    }

    private List<PayrollRespVO> buildPayrollRespVOList(List<ErpPayrollDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                safeList(projectService.getProjectList(convertSet(list, payroll ->
                        PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                                ? payroll.getScopeId() : null))),
                ErpProjectDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                safeList(teamService.getTeamList(convertSet(list, payroll ->
                        PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType())
                                ? payroll.getScopeId() : null))),
                ErpTeamDO::getId);
        List<PayrollRespVO> result = BeanUtils.toBean(list, PayrollRespVO.class, vo -> {
            if (PayrollScopeTypeEnum.PROJECT.getType().equals(vo.getScopeType())) {
                ErpProjectDO project = projectMap.get(vo.getScopeId());
                vo.setScopeName(project != null ? project.getName()
                        : PayrollScopeTypeEnum.PROJECT.getName());
            } else if (PayrollScopeTypeEnum.TEAM.getType().equals(vo.getScopeType())) {
                ErpTeamDO team = teamMap.get(vo.getScopeId());
                vo.setScopeName(team != null ? team.getName()
                        : PayrollScopeTypeEnum.TEAM.getName());
            } else {
                vo.setScopeName("全公司（月度合并）");
            }
        });
        fillPendingPaymentReservations(result);
        return result;
    }

    private void fillPendingPaymentReservations(List<PayrollRespVO> list) {
        if (CollUtil.isEmpty(list)) {
            return;
        }
        for (PayrollRespVO row : list) {
            row.setPendingPaymentAmount(BigDecimal.ZERO);
            row.setPendingPaymentNos(Collections.emptyList());
        }
        if (paymentReservationQuery == null) {
            return;
        }
        Set<Long> confirmedIds = convertSet(list, row ->
                Objects.equals(row.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus()) ? row.getId() : null);
        if (CollUtil.isEmpty(confirmedIds)) {
            return;
        }
        Map<Long, PendingPaymentReservation> reservations = paymentReservationQuery.getPendingReservations(
                PaymentItemBizTypeEnum.PAYROLL.getBizType(), confirmedIds);
        if (CollUtil.isEmpty(reservations)) {
            return;
        }
        for (PayrollRespVO row : list) {
            if (!confirmedIds.contains(row.getId())) {
                continue;
            }
            PendingPaymentReservation reservation = reservations.get(row.getId());
            if (reservation == null || reservation.absAmount().signum() <= 0) {
                continue;
            }
            row.setPendingPaymentAmount(reservation.absAmount());
            row.setPendingPaymentNos(reservation.hasPending()
                    ? reservation.paymentNos() : Collections.emptyList());
        }
    }

    private List<PayrollItemRespVO> buildPayrollItemRespVOList(Long payrollId, List<ErpPayrollItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        List<ErpPayrollItemAllocDO> allAllocs = safeList(payrollItemAllocMapper.selectListByPayrollId(payrollId));
        Map<Long, List<ErpPayrollItemAllocDO>> allocsByItemId = new LinkedHashMap<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        for (ErpPayrollItemDO item : items) {
            if (item.getProjectId() != null) {
                projectIds.add(item.getProjectId());
            }
        }
        for (ErpPayrollItemAllocDO alloc : allAllocs) {
            allocsByItemId.computeIfAbsent(alloc.getPayrollItemId(), k -> new ArrayList<>()).add(alloc);
            if (alloc.getProjectId() != null) {
                projectIds.add(alloc.getProjectId());
            }
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                safeList(projectService.getProjectList(projectIds)),
                ErpProjectDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                safeList(teamService.getTeamList(convertSet(items, ErpPayrollItemDO::getTeamId))),
                ErpTeamDO::getId);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                safeList(workerService.getWorkerList(convertSet(items, ErpPayrollItemDO::getWorkerId))),
                ErpWorkerDO::getId);
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                safeList(workTypeService.getWorkTypeList(convertSet(items, ErpPayrollItemDO::getWorkTypeId))),
                ErpWorkTypeDO::getId);
        boolean sensitive = securityFrameworkService.hasPermission(SENSITIVE_PERMISSION);
        return BeanUtils.toBean(items, PayrollItemRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpTeamDO team = teamMap.get(vo.getTeamId());
            if (team != null) {
                vo.setTeamName(team.getName());
            }
            ErpWorkerDO worker = workerMap.get(vo.getWorkerId());
            if (worker != null) {
                vo.setWorkerName(worker.getName());
            }
            ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
            if (!sensitive) {
                vo.setBankAccount(ErpMaskUtils.maskBankAccount(vo.getBankAccount()));
            }
            List<ErpPayrollItemAllocDO> itemAllocs = allocsByItemId.getOrDefault(
                    vo.getId(), Collections.emptyList());
            List<PayrollItemAllocRespVO> allocVOs = BeanUtils.toBean(itemAllocs, PayrollItemAllocRespVO.class,
                    allocVO -> {
                        ErpProjectDO p = projectMap.get(allocVO.getProjectId());
                        if (p != null) {
                            allocVO.setProjectName(p.getName());
                            allocVO.setProjectType(p.getProjectType());
                        }
                    });
            vo.setAllocs(allocVOs);
            vo.setProjectSummary(buildProjectSummary(allocVOs, vo.getProjectName(), vo.getWorkAmount()));
        });
    }

    private static String buildProjectSummary(List<PayrollItemAllocRespVO> allocVOs,
                                                String fallbackProjectName,
                                                BigDecimal fallbackAmount) {
        if (CollUtil.isEmpty(allocVOs)) {
            if (StrUtil.isNotBlank(fallbackProjectName)) {
                return fallbackProjectName + " " + formatSummaryMoney(fallbackAmount);
            }
            return null;
        }
        Map<String, BigDecimal> byProjectName = new LinkedHashMap<>();
        for (PayrollItemAllocRespVO alloc : allocVOs) {
            String name = StrUtil.blankToDefault(alloc.getProjectName(), "项目#" + alloc.getProjectId());
            byProjectName.merge(name, nullToZero(alloc.getWorkAmount()), BigDecimal::add);
        }
        List<String> parts = new ArrayList<>();
        byProjectName.forEach((name, amt) -> parts.add(name + " " + formatSummaryMoney(amt)));
        return String.join(" / ", parts);
    }

    private record PayrollGroupKey(Long workerId, Long projectId) {
    }

    private record AllocKey(Long projectId, String sourceKind) {
    }

    private record SalaryReimburseAllocation(BigDecimal amount, Long teamId) {
    }

    private static class WorkerDraft {
        private final Long workerId;
        private final Long teamId;
        private final Long workTypeId;
        private final Map<AllocKey, AllocDraft> allocs = new LinkedHashMap<>();
        private BigDecimal reimburseAmount = BigDecimal.ZERO;

        private WorkerDraft(Long workerId, Long teamId, Long workTypeId) {
            this.workerId = workerId;
            this.teamId = teamId;
            this.workTypeId = workTypeId;
        }
    }

    private static class AllocDraft {
        private final Long projectId;
        private final String sourceKind;
        private BigDecimal normalHours = BigDecimal.ZERO;
        private BigDecimal overtimeHours = BigDecimal.ZERO;
        private BigDecimal workAmount = BigDecimal.ZERO;

        private AllocDraft(Long projectId, String sourceKind) {
            this.projectId = projectId;
            this.sourceKind = sourceKind;
        }
    }

    private static class PayrollGroup {
        private final Long workerId;
        private final Long projectId;
        private final Long teamId;
        private final Long workTypeId;
        private BigDecimal normalHours = BigDecimal.ZERO;
        private BigDecimal overtimeHours = BigDecimal.ZERO;
        private BigDecimal workAmount = BigDecimal.ZERO;
        private final List<Long> workLogItemIds = new ArrayList<>();

        private PayrollGroup(Long workerId, Long projectId, Long teamId, Long workTypeId) {
            this.workerId = workerId;
            this.projectId = projectId;
            this.teamId = teamId;
            this.workTypeId = workTypeId;
        }
    }

}
