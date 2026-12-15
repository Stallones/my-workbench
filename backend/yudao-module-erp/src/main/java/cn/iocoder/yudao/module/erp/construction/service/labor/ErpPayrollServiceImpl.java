package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanOffsetBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.tax.ErpTaxCalculator;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinLoanService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 工资 Service 实现类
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
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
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
    private ErpFinLoanService finLoanService;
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
        // 1. 解析工资月份、校验范围
        YearMonth period = parsePeriod(createReqVO.getPeriodYm());
        LocalDate begin = period.atDay(1);
        LocalDate end = period.atEndOfMonth();
        PayrollScopeTypeEnum scopeType = PayrollScopeTypeEnum.getByType(createReqVO.getScopeType());
        if (scopeType == null) {
            throw exception(PAYROLL_SCOPE_INVALID, createReqVO.getScopeType(), createReqVO.getScopeId());
        }
        Long projectId = null;
        Long teamId = null;
        if (scopeType == PayrollScopeTypeEnum.PROJECT) {
            if (createReqVO.getScopeId() == null) {
                throw exception(PAYROLL_SCOPE_INVALID, createReqVO.getScopeType(), null);
            }
            projectService.validateProjectExists(createReqVO.getScopeId());
            projectId = createReqVO.getScopeId();
        } else if (scopeType == PayrollScopeTypeEnum.TEAM) {
            if (createReqVO.getScopeId() == null) {
                throw exception(PAYROLL_SCOPE_INVALID, createReqVO.getScopeType(), null);
            }
            teamService.validateTeamExists(createReqVO.getScopeId());
            teamId = createReqVO.getScopeId();
        }
        reimburseService.lockPayWithSalary();
        // 2. 查询范围内已确认、且尚未进入工资单的记工明细
        List<ErpWorkLogDO> workLogs = workLogMapper.selectListConfirmedByPeriod(begin, end, projectId, teamId);
        if (CollUtil.isEmpty(workLogs)) {
            throw exception(PAYROLL_NO_WORK_LOG);
        }
        // 2.1 锁定记工单头，与作废/确认串行化；锁定后再次确认仍为已确认状态
        Map<Long, ErpWorkLogDO> workLogMap = convertMap(workLogs, ErpWorkLogDO::getId);
        List<ErpWorkLogDO> lockedWorkLogs = workLogMapper.selectListByIdsForUpdate(workLogMap.keySet());
        boolean workLogChanged = lockedWorkLogs.size() != workLogs.size()
                || lockedWorkLogs.stream().anyMatch(workLog -> !Objects.equals(
                        workLog.getStatus(), WorkLogStatusEnum.CONFIRMED.getStatus()));
        if (workLogChanged) {
            throw exception(PAYROLL_WORK_LOG_CHANGED);
        }
        List<ErpWorkLogItemDO> workLogItems = workLogItemMapper
                .selectListByLogIdsAndPayrollIdIsNull(workLogMap.keySet());
        if (CollUtil.isEmpty(workLogItems)) {
            throw exception(PAYROLL_NO_WORK_LOG);
        }
        // 2.2 项目范围内已有「月份 × 项目」草稿时，引导在草稿内补录，避免撞局部唯一索引
        if (scopeType == PayrollScopeTypeEnum.PROJECT) {
            payrollMapper.lockDraftScope(buildDraftLockKey(period.format(PERIOD_FORMATTER), projectId));
            ErpPayrollDO draft = payrollMapper.selectDraftForUpdate(createReqVO.getPeriodYm(), projectId);
            if (draft != null) {
                throw exception(PAYROLL_DRAFT_EXISTS, draft.getNo());
            }
        }
        // 3. 按工人 × 项目汇总工时与工时金额
        Map<PayrollGroupKey, PayrollGroup> groups = new LinkedHashMap<>();
        for (ErpWorkLogItemDO workLogItem : workLogItems) {
            ErpWorkLogDO workLog = workLogMap.get(workLogItem.getLogId());
            if (workLog == null) {
                continue;
            }
            PayrollGroupKey key = new PayrollGroupKey(workLogItem.getWorkerId(), workLog.getProjectId());
            PayrollGroup group = groups.computeIfAbsent(key, k -> new PayrollGroup(
                    workLogItem.getWorkerId(), workLog.getProjectId(),
                    workLogItem.getTeamId(), workLogItem.getWorkTypeId()));
            group.normalHours = group.normalHours.add(nullToZero(workLogItem.getNormalHours()));
            group.overtimeHours = group.overtimeHours.add(nullToZero(workLogItem.getOvertimeHours()));
            group.workAmount = group.workAmount.add(nullToZero(workLogItem.getAmount()));
            group.workLogItemIds.add(workLogItem.getId());
        }
        // 3.1 并入本期已审批、随工资发放的报销；按明细金额占比分摊审批金额后归集到工人 × 项目
        List<ErpFinReimburseDO> salaryReimburses = reimburseService.getApprovedSalaryReimburseList(
                end, projectId, teamId);
        Map<PayrollGroupKey, SalaryReimburseAllocation> reimburseAmountByGroup =
                buildSalaryReimburseAllocations(salaryReimburses);
        for (Map.Entry<PayrollGroupKey, SalaryReimburseAllocation> entry
                : reimburseAmountByGroup.entrySet()) {
            PayrollGroupKey key = entry.getKey();
            SalaryReimburseAllocation allocation = entry.getValue();
            validateSalaryReimburseScope(key, allocation, projectId, teamId);
            if (!groups.containsKey(key)) {
                groups.put(key, new PayrollGroup(key.workerId(), key.projectId(),
                        allocation.teamId() != null ? allocation.teamId() : teamId, null));
            }
        }
        // 4. 加载工人快照
        Set<Long> workerIds = convertSet(groups.keySet(), PayrollGroupKey::workerId);
        Map<Long, ErpWorkerDO> workerMap = convertMap(workerService.getWorkerList(workerIds),
                ErpWorkerDO::getId);
        boolean taxEnabled = Boolean.TRUE.equals(createReqVO.getTaxEnabled());
        List<ErpPayrollItemDO> payrollItems = new ArrayList<>();
        for (PayrollGroup group : groups.values()) {
            SalaryReimburseAllocation allocation = reimburseAmountByGroup.get(
                    new PayrollGroupKey(group.workerId, group.projectId));
            BigDecimal reimburseAmount = allocation != null ? allocation.amount() : null;
            ErpWorkerDO worker = workerMap.get(group.workerId);
            if (worker == null) {
                throw exception(WORKER_NOT_EXISTS);
            }
            payrollItems.add(buildPayrollItem(group, worker, taxEnabled, reimburseAmount));
        }
        // 5. 插入工资单头
        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYROLL_NO_PREFIX));
        payroll.setPeriodYm(createReqVO.getPeriodYm());
        payroll.setScopeType(scopeType.getType());
        payroll.setScopeId(scopeType == PayrollScopeTypeEnum.ALL ? null : createReqVO.getScopeId());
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
        // 6. 插入工资明细，并回填本次消费的记工明细 payroll_id
        for (ErpPayrollItemDO payrollItem : payrollItems) {
            payrollItem.setPayrollId(payroll.getId());
            payrollItemMapper.insert(payrollItem);
        }
        int claimedCount = 0;
        for (PayrollGroup group : groups.values()) {
            claimedCount += workLogItemMapper.updatePayrollId(group.workLogItemIds, payroll.getId());
        }
        // 并发保护：明细必须全部抢占成功，否则说明已被其他工资单占用，整体回滚
        if (claimedCount != workLogItems.size()) {
            throw exception(PAYROLL_WORK_LOG_CHANGED);
        }
        // 6.1 报销单回写工资单编号；已被其他工资单占用时整体回滚
        if (CollUtil.isNotEmpty(salaryReimburses)) {
            reimburseService.linkPayroll(convertSet(salaryReimburses, ErpFinReimburseDO::getId),
                    payroll.getId());
        }
        // 7. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, payroll.getId(), "CREATE",
                null, PayrollStatusEnum.DRAFT.getStatus(), null, null, null);
        return payroll.getId();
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
        // 3. 逐行调整税额 / 借支冲销 / 扣款，并重算 gross、net
        Map<Long, BigDecimal> loanOffsetByWorker = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            PayrollItemUpdateReqVO reqItem = reqItemMap.get(item.getId());
            BigDecimal loanOffset = reqItem != null && reqItem.getLoanOffsetAmount() != null
                    ? reqItem.getLoanOffsetAmount() : nullToZero(item.getLoanOffsetAmount());
            BigDecimal deduction = reqItem != null && reqItem.getDeductionAmount() != null
                    ? reqItem.getDeductionAmount() : nullToZero(item.getDeductionAmount());
            if (loanOffset.signum() < 0 || deduction.signum() < 0) {
                throw exception(PAYROLL_LOAN_OFFSET_INVALID);
            }
            BigDecimal gross = nullToZero(item.getGrossAmount());
            String taxType = item.getTaxType() != null ? item.getTaxType() : TaxTypeEnum.NONE.getType();
            BigDecimal tax;
            if (!newTaxEnabled || TaxTypeEnum.NONE.getType().equals(taxType)) {
                // 不扣税或工人口径为 NONE：税额归零；保留快照便于草稿内重新勾选扣税时重算
                tax = BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
            } else if (!oldTaxEnabled) {
                // 由不扣税切换为扣税：按快照口径重算，覆盖请求里的 taxAmount
                tax = ErpTaxCalculator.compute(taxType, gross);
            } else if (reqItem != null && reqItem.getTaxAmount() != null) {
                // 已扣税 -> 已扣税：请求 taxAmount 非空视为人工调整
                tax = reqItem.getTaxAmount().setScale(TAX_SCALE, RoundingMode.HALF_UP);
                if (tax.signum() < 0) {
                    throw exception(PAYROLL_LOAN_OFFSET_INVALID);
                }
            } else {
                // 已扣税 -> 已扣税：未传税额时按快照口径重算
                tax = ErpTaxCalculator.compute(taxType, gross);
            }
            // taxable_amount 按 plan 存 gross_amount（不是扣除 5000/800 后的金额）
            BigDecimal taxable = gross.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            BigDecimal netAmount = gross.subtract(tax).subtract(loanOffset).subtract(deduction)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            if (netAmount.signum() < 0) {
                throw exception(PAYROLL_NET_AMOUNT_NEGATIVE, item.getWorkerId());
            }
            item.setTaxType(taxType);
            item.setTaxableAmount(taxable);
            item.setTaxAmount(tax);
            item.setLoanOffsetAmount(loanOffset.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            item.setDeductionAmount(deduction.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            item.setNetAmount(netAmount);
            if (reqItem != null && reqItem.getRemark() != null) {
                item.setRemark(reqItem.getRemark());
            }
            loanOffsetByWorker.merge(item.getWorkerId(), item.getLoanOffsetAmount(), BigDecimal::add);
        }
        // 4. 每个工人所有明细的借支冲销合计不得超过未结清借支余额合计
        for (Map.Entry<Long, BigDecimal> entry : loanOffsetByWorker.entrySet()) {
            if (entry.getValue().signum() <= 0) {
                continue;
            }
            BigDecimal outstanding = finLoanService.getOutstandingBalance(entry.getKey());
            if (entry.getValue().compareTo(outstanding) > 0) {
                throw exception(PAYROLL_LOAN_OFFSET_EXCEED, entry.getKey());
            }
        }
        // 5. 先按状态条件更新单头，抢占草稿；受影响行数为 0 说明已被并发确认/删除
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
        // 6. 更新明细
        for (ErpPayrollItemDO item : items) {
            payrollItemMapper.updateById(item);
        }
        // 7. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, updateReqVO.getId(), "UPDATE",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePayroll(Long id) {
        // 与随工资报销审批的“可用草稿”判断串行化，避免审批时草稿被并发删除后失去归集入口
        reimburseService.lockPayWithSalary();
        // 1. 校验存在且为草稿
        ErpPayrollDO payroll = validatePayrollExists(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 带状态条件逻辑删除单头，避免并发确认后仍删除
        int deleted = payrollMapper.delete(new LambdaQueryWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(PAYROLL_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 3. 释放记工明细，逻辑删除明细
        workLogItemMapper.clearPayrollId(id);
        payrollItemMapper.deleteByPayrollId(id);
        // 4. 释放随工资发放的报销，避免 payroll_id 悬挂
        reimburseService.releasePayroll(id);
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
        // 1. 行锁查找或创建「月份 × 项目」草稿工资单
        String periodYm = YearMonth.from(workLog.getWorkDate()).format(PERIOD_FORMATTER);
        payrollMapper.lockDraftScope(buildDraftLockKey(periodYm, workLog.getProjectId()));
        ErpPayrollDO payroll = payrollMapper.selectDraftForUpdate(periodYm, workLog.getProjectId());
        boolean created = false;
        if (payroll == null) {
            payroll = new ErpPayrollDO();
            payroll.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYROLL_NO_PREFIX));
            payroll.setPeriodYm(periodYm);
            payroll.setScopeType(PayrollScopeTypeEnum.PROJECT.getType());
            payroll.setScopeId(workLog.getProjectId());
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
        }
        // 2. 按工人 × 项目汇总本次记工，增量并入既有明细或新建明细
        boolean taxEnabled = Boolean.TRUE.equals(payroll.getTaxEnabled());
        Map<Long, PayrollGroup> groups = buildWorkLogGroups(workLog, workLogItems);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(groups.keySet()),
                ErpWorkerDO::getId);
        for (PayrollGroup group : groups.values()) {
            ErpPayrollItemDO item = payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(
                    payroll.getId(), group.workerId, group.projectId);
            if (item != null) {
                item.setNormalHours(nullToZero(item.getNormalHours()).add(group.normalHours)
                        .setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                item.setOvertimeHours(nullToZero(item.getOvertimeHours()).add(group.overtimeHours)
                        .setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                item.setWorkAmount(nullToZero(item.getWorkAmount()).add(group.workAmount)
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                recalculatePayrollItemWithOffsetCap(item, taxEnabled);
                payrollItemMapper.updateById(item);
            } else {
                ErpPayrollItemDO newItem = buildPayrollItem(group,
                        workerMap.get(group.workerId), taxEnabled, BigDecimal.ZERO);
                newItem.setPayrollId(payroll.getId());
                payrollItemMapper.insert(newItem);
            }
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
            // 已确认未付款：先退回草稿，反冲整单项目成本与借支冲销，后续重确认会重算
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
                finLoanService.reverseOffset(DocumentBizTypeConstants.PAYROLL, payrollId);
                documentEventService.record(DocumentBizTypeConstants.PAYROLL, payrollId, "WITHDRAW_WORK_LOG",
                        PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                        null, "记工单 " + workLog.getNo() + " 作废退出，工资单退回草稿", null);
                payroll.setStatus(PayrollStatusEnum.DRAFT.getStatus());
            }
            if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
                continue;
            }
            // 扣减本次记工对工人 × 项目明细的贡献
            boolean taxEnabled = Boolean.TRUE.equals(payroll.getTaxEnabled());
            Map<Long, PayrollGroup> groups = buildWorkLogGroups(workLog, payrollWorkLogItems);
            for (PayrollGroup group : groups.values()) {
                ErpPayrollItemDO item = payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(
                        payrollId, group.workerId, group.projectId);
                if (item == null) {
                    continue;
                }
                item.setNormalHours(nullToZero(item.getNormalHours()).subtract(group.normalHours)
                        .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                item.setOvertimeHours(nullToZero(item.getOvertimeHours()).subtract(group.overtimeHours)
                        .max(BigDecimal.ZERO).setScale(HOURS_SCALE, RoundingMode.HALF_UP));
                item.setWorkAmount(nullToZero(item.getWorkAmount()).subtract(group.workAmount)
                        .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                recalculatePayrollItemWithOffsetCap(item, taxEnabled);
                if (nullToZero(item.getWorkAmount()).signum() <= 0
                        && nullToZero(item.getReimburseAmount()).signum() <= 0) {
                    payrollItemMapper.deleteById(item.getId());
                } else {
                    payrollItemMapper.updateById(item);
                }
            }
            clearWorkLogPayrollIds(payrollWorkLogItems, payrollId);
            // 明细清空则整单删除并释放随工资报销；否则重算合计
            if (payrollItemMapper.selectListByPayrollId(payrollId).isEmpty()) {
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
        // 1. 行锁校验存在且为已确认（只允许已确认工资单付款）
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, DocumentBizTypeConstants.PAYROLL, id);
        }
        // 2. 金额校验：不得超过实发金额 - 已付金额
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal totalAmount = nullToZero(payroll.getTotalNetAmount());
        BigDecimal paidAmount = nullToZero(payroll.getPaidAmount());
        if (payAmount.compareTo(totalAmount.subtract(paidAmount)) > 0) {
            throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, payAmount, totalAmount.subtract(paidAmount));
        }
        // 3. 带状态条件回写；全额时 -> 已发放，并回写随工资发放的报销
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
        // 1. 行锁校验状态
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        boolean wasPaid = Objects.equals(payroll.getStatus(), PayrollStatusEnum.PAID.getStatus());
        if (!wasPaid && !Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, id);
        }
        // 2. 回退已付金额；已发放回退为已确认
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal totalAmount = nullToZero(payroll.getTotalNetAmount());
        BigDecimal newPaidAmount = nullToZero(payroll.getPaidAmount()).subtract(payAmount)
                .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        boolean fullPaid = newPaidAmount.compareTo(totalAmount) >= 0;
        payroll.setPaidAmount(newPaidAmount);
        payroll.setStatus(fullPaid ? PayrollStatusEnum.PAID.getStatus() : PayrollStatusEnum.CONFIRMED.getStatus());
        payrollMapper.updateById(payroll);
        // 3. 已发放回退时，同步回滚随工资发放的报销
        if (wasPaid && !fullPaid) {
            reimburseService.revertPaidByPayroll(id);
        }
    }

    @Override
    public PayrollRespVO getPayroll(Long id) {
        ErpPayrollDO payroll = validatePayrollExists(id);
        PayrollRespVO respVO = buildPayrollRespVOList(Collections.singletonList(payroll)).get(0);
        respVO.setItems(buildPayrollItemRespVOList(payrollItemMapper.selectListByPayrollId(id)));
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
        // 1. 先锁工资结算，再锁工资单头，避免确认后新审批报销永久漏单
        reimburseService.lockPayWithSalary();
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYROLL_CONFIRM_FAIL_STATUS, id);
        }
        // 2. 确认前补并晚审批的随工资报销，避免草稿未生成时漏单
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
        List<ErpPayrollItemDO> items = payrollItemMapper.selectListByPayrollId(id);
        // 4. 按工人汇总借支冲销；按 workerId 升序加锁冲销，避免死锁
        Map<Long, BigDecimal> loanOffsetByWorker = new TreeMap<>();
        for (ErpPayrollItemDO item : items) {
            loanOffsetByWorker.merge(item.getWorkerId(),
                    nullToZero(item.getLoanOffsetAmount()), BigDecimal::add);
        }
        LocalDate confirmDate = LocalDate.now();
        for (Map.Entry<Long, BigDecimal> entry : loanOffsetByWorker.entrySet()) {
            if (entry.getValue().signum() > 0) {
                finLoanService.offsetLoans(entry.getKey(), LoanOffsetBizTypeEnum.PAYROLL.getBizType(),
                        id, entry.getValue(), confirmDate);
            }
        }
        // 5. 按明细写项目成本，业务日期取该月最后一天
        LocalDate businessDate = parsePeriod(payroll.getPeriodYm()).atEndOfMonth();
        for (ErpPayrollItemDO item : items) {
            BigDecimal workAmount = nullToZero(item.getWorkAmount());
            if (workAmount.signum() <= 0) {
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
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "CONFIRM",
                PayrollStatusEnum.DRAFT.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPayroll(Long id) {
        // 1. 行锁校验，避免与付款并发
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        if ((payroll.getPaidAmount() != null && payroll.getPaidAmount().signum() > 0)
                || hasPendingPayment(id)) {
            throw exception(PAYROLL_VOID_FAIL_PAID, id);
        }
        // 2. 带状态条件回退为草稿，保留明细供继续修改或删除
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                .set(ErpPayrollDO::getConfirmUserId, null)
                .set(ErpPayrollDO::getConfirmTime, null));
        if (updated == 0) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        // 3. 反冲项目成本与借支冲销（幂等），并释放随工资发放报销
        projectCostService.reverseCost(DocumentBizTypeConstants.PAYROLL, id);
        finLoanService.reverseOffset(DocumentBizTypeConstants.PAYROLL, id);
        reimburseService.releasePayroll(id);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "RETURN",
                PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    private boolean hasPendingPayment(Long payrollId) {
        if (paymentItemMapper == null || paymentMapper == null) {
            return false;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(
                DocumentBizTypeConstants.PAYROLL, payrollId);
        if (CollUtil.isEmpty(items)) {
            return false;
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        if (CollUtil.isEmpty(paymentIds)) {
            return false;
        }
        return paymentMapper.selectBatchIds(paymentIds).stream()
                .anyMatch(payment -> !Objects.equals(payment.getStatus(), PaymentStatusEnum.VOIDED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidPayroll(Long id) {
        // 1. 行锁校验，避免与部分付款并发（付款回写与作废必须串行）
        ErpPayrollDO payroll = getPayrollForUpdate(id);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        if (payroll.getPaidAmount() != null && payroll.getPaidAmount().signum() > 0) {
            throw exception(PAYROLL_VOID_FAIL_PAID, id);
        }
        // 2. 带状态条件更新
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<ErpPayrollDO>()
                .eq(ErpPayrollDO::getId, id)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus())
                .set(ErpPayrollDO::getStatus, PayrollStatusEnum.VOIDED.getStatus()));
        if (updated == 0) {
            throw exception(PAYROLL_VOID_FAIL_STATUS, id);
        }
        // 3. 反冲项目成本（幂等）
        projectCostService.reverseCost(DocumentBizTypeConstants.PAYROLL, id);
        // 4. 回滚借支冲销（幂等）
        finLoanService.reverseOffset(DocumentBizTypeConstants.PAYROLL, id);
        // 5. 释放记工明细，使工时重新可被生成工资
        workLogItemMapper.clearPayrollId(id);
        // 5.1 释放随工资发放的报销，报销状态保持已审批
        reimburseService.releasePayroll(id);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYROLL, id, "VOID",
                PayrollStatusEnum.CONFIRMED.getStatus(), PayrollStatusEnum.VOIDED.getStatus(),
                null, null, null);
    }

    /**
     * 将随工资发放的报销按明细分摊后，归集到工人 × 项目分组。
     *
     * 可并入金额 = approvedAmount - loanOffsetAmount；按明细 amount 占比分摊、尾差落最后一条；
     * 明细项目为空时回退报销单头项目。归集结果允许包含工资单中尚不存在的分组，
     * 由调用方补零工时工资行，避免合法报销导致整张工资单回滚。
     */
    private Map<PayrollGroupKey, SalaryReimburseAllocation> buildSalaryReimburseAllocations(
            List<ErpFinReimburseDO> reimburses) {
        Map<PayrollGroupKey, SalaryReimburseAllocation> result = new LinkedHashMap<>();
        if (CollUtil.isEmpty(reimburses)) {
            return result;
        }
        // 1. 批量加载明细并按报销单归组
        Map<Long, List<ErpFinReimburseItemDO>> itemsByReimburseId = new LinkedHashMap<>();
        List<ErpFinReimburseItemDO> items = reimburseService.getReimburseItemList(
                convertSet(reimburses, ErpFinReimburseDO::getId));
        for (ErpFinReimburseItemDO item : items) {
            itemsByReimburseId.computeIfAbsent(item.getReimburseId(), key -> new ArrayList<>()).add(item);
        }
        // 2. 逐张报销按可付金额分摊并归集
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

    /**
     * 将工资单范围内、已审批但尚未归集的随工资报销并入草稿。
     *
     * 由记工确认自动入单和工资确认各调用一次，分别覆盖“报销先审批”和“报销后审批”两种时序。
     * 报销涉及的工人 × 项目没有工资明细时，自动补一条零工时工资行。
     */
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
        List<ErpFinReimburseDO> reimburses = reimburseService.getApprovedSalaryReimburseList(
                period.atEndOfMonth(), projectId, teamId);
        if (CollUtil.isEmpty(reimburses)) {
            recalculatePayrollTotals(payroll.getId());
            return;
        }
        Map<PayrollGroupKey, ErpPayrollItemDO> itemByGroup = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            if (item.getWorkerId() != null && item.getProjectId() != null) {
                itemByGroup.putIfAbsent(
                        new PayrollGroupKey(item.getWorkerId(), item.getProjectId()), item);
            }
        }
        Map<PayrollGroupKey, SalaryReimburseAllocation> allocations =
                buildSalaryReimburseAllocations(reimburses);
        Set<Long> missingWorkerIds = convertSet(allocations.keySet(),
                key -> itemByGroup.containsKey(key) ? null : key.workerId());
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(missingWorkerIds), ErpWorkerDO::getId);
        allocations.forEach((key, allocation) -> {
            validateSalaryReimburseScope(key, allocation, projectId, teamId);
            BigDecimal amount = allocation.amount();
            ErpPayrollItemDO item = itemByGroup.get(key);
            if (amount.signum() <= 0) {
                return;
            }
            if (item == null) {
                ErpWorkerDO worker = workerMap.get(key.workerId());
                if (worker == null) {
                    throw exception(WORKER_NOT_EXISTS);
                }
                PayrollGroup group = new PayrollGroup(key.workerId(), key.projectId(),
                        allocation.teamId() != null ? allocation.teamId() : teamId, null);
                item = buildPayrollItem(group, worker, taxEnabled, amount);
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

    private ErpPayrollItemDO buildPayrollItem(PayrollGroup group, ErpWorkerDO worker,
                                                    boolean taxEnabled, BigDecimal reimburseAmountValue) {
        // 1. 工时与工时金额
        BigDecimal normalHours = group.normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        BigDecimal overtimeHours = group.overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        BigDecimal workAmount = group.workAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 2. 应发 = 工时金额 + 随工资发放的报销
        BigDecimal reimburseAmount = nullToZero(reimburseAmountValue)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossAmount = workAmount.add(reimburseAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 3. 工人个税口径快照；是否扣税只看 tax_enabled，口径保留以便草稿内切换后重算
        String taxType = worker != null && StrUtil.isNotBlank(worker.getTaxType())
                ? worker.getTaxType() : TaxTypeEnum.NONE.getType();
        BigDecimal taxAmount = taxEnabled
                ? ErpTaxCalculator.compute(taxType, grossAmount)
                : BigDecimal.ZERO.setScale(TAX_SCALE, RoundingMode.HALF_UP);
        // taxable_amount 按 plan 存 gross_amount（不是扣除 5000/800 后的金额）
        BigDecimal taxableAmount = grossAmount;
        // 4. 实发 = 应发 - 税 - 借支冲销 - 扣款（生成时后两项为 0）
        BigDecimal netAmount = grossAmount.subtract(taxAmount)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 5. 工人银行卡快照（DO 已解密）
        Long workTypeId = group.workTypeId;
        if (workTypeId == null && worker != null) {
            workTypeId = worker.getWorkTypeId();
        }
        return ErpPayrollItemDO.builder()
                .workerId(group.workerId)
                .teamId(group.teamId)
                .projectId(group.projectId)
                .workTypeId(workTypeId)
                .normalHours(normalHours)
                .overtimeHours(overtimeHours)
                .workAmount(workAmount)
                .reimburseAmount(reimburseAmount)
                .grossAmount(grossAmount)
                .loanOffsetAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                .deductionAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                .taxType(taxType)
                .taxableAmount(taxableAmount)
                .taxAmount(taxAmount)
                .netAmount(netAmount)
                .bankName(worker != null ? worker.getBankName() : null)
                .bankAccount(worker != null ? worker.getBankAccount() : null)
                .build();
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

    private static String buildDraftLockKey(String periodYm, Long projectId) {
        return "erp_payroll_draft:" + PayrollScopeTypeEnum.PROJECT.getType()
                + ":" + periodYm + ":" + projectId;
    }

    /**
     * 将工资单 DO 列表转换为 VO，并批量填充范围名称
     */
    private List<PayrollRespVO> buildPayrollRespVOList(List<ErpPayrollDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, payroll ->
                        PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                                ? payroll.getScopeId() : null)),
                ErpProjectDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                teamService.getTeamList(convertSet(list, payroll ->
                        PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType())
                                ? payroll.getScopeId() : null)),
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
                vo.setScopeName(PayrollScopeTypeEnum.ALL.getName());
            }
        });
        fillPendingPaymentReservations(result);
        return result;
    }

    /**
     * 填充待出纳确认付款单的在途占用金额与单号
     */
    private void fillPendingPaymentReservations(List<PayrollRespVO> list) {
        if (CollUtil.isEmpty(list)) {
            return;
        }
        for (PayrollRespVO row : list) {
            row.setPendingPaymentAmount(BigDecimal.ZERO);
            row.setPendingPaymentNos(Collections.emptyList());
        }
        if (paymentMapper == null || paymentItemMapper == null) {
            return;
        }
        Set<Long> confirmedIds = convertSet(list, row ->
                Objects.equals(row.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus()) ? row.getId() : null);
        if (CollUtil.isEmpty(confirmedIds)) {
            return;
        }
        List<ErpFinPaymentDO> pendingPayments = paymentMapper.selectListPendingConfirm();
        if (CollUtil.isEmpty(pendingPayments)) {
            return;
        }
        Map<Long, ErpFinPaymentDO> paymentMap = convertMap(pendingPayments, ErpFinPaymentDO::getId);
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentIds(paymentMap.keySet());
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Map<Long, BigDecimal> pendingAmountByPayroll = new LinkedHashMap<>();
        Map<Long, Set<String>> pendingNosByPayroll = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            if (!PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(item.getBizType())
                    || item.getBizId() == null || !confirmedIds.contains(item.getBizId())) {
                continue;
            }
            ErpFinPaymentDO payment = paymentMap.get(item.getPaymentId());
            if (payment == null) {
                continue;
            }
            BigDecimal itemAmount = nullToZero(item.getAmount()).abs();
            if (itemAmount.signum() == 0) {
                continue;
            }
            pendingAmountByPayroll.merge(item.getBizId(), itemAmount, BigDecimal::add);
            String docNo = StrUtil.isNotBlank(payment.getNo()) ? payment.getNo() : "#" + payment.getId();
            pendingNosByPayroll.computeIfAbsent(item.getBizId(), ignored -> new LinkedHashSet<>()).add(docNo);
        }
        for (PayrollRespVO row : list) {
            if (!confirmedIds.contains(row.getId())) {
                continue;
            }
            BigDecimal pendingAmount = pendingAmountByPayroll.getOrDefault(row.getId(), BigDecimal.ZERO);
            Set<String> pendingNos = pendingNosByPayroll.getOrDefault(row.getId(), Collections.emptySet());
            row.setPendingPaymentAmount(pendingAmount);
            row.setPendingPaymentNos(pendingAmount.signum() > 0 && !pendingNos.isEmpty()
                    ? new ArrayList<>(pendingNos) : Collections.emptyList());
        }
    }

    /**
     * 将工资明细 DO 列表转换为 VO，并批量填充项目、班组、工人、工种名称
     */
    private List<PayrollItemRespVO> buildPayrollItemRespVOList(List<ErpPayrollItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(items, ErpPayrollItemDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                teamService.getTeamList(convertSet(items, ErpPayrollItemDO::getTeamId)),
                ErpTeamDO::getId);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(convertSet(items, ErpPayrollItemDO::getWorkerId)),
                ErpWorkerDO::getId);
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                workTypeService.getWorkTypeList(convertSet(items, ErpPayrollItemDO::getWorkTypeId)),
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
        });
    }

    private record PayrollGroupKey(Long workerId, Long projectId) {
    }

    private record SalaryReimburseAllocation(BigDecimal amount, Long teamId) {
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
