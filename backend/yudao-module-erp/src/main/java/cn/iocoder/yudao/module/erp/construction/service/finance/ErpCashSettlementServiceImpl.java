package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CASH_SETTLEMENT_DIRECTION_INVALID;

/**
 * erp 收付款出纳池 Service 实现类
 *
 * 不建物理表：实时聚合甲方收款与付款单，补齐名称、源单摘要后按统一状态过滤并内存分页。
 */
@Service
@Validated
public class ErpCashSettlementServiceImpl implements ErpCashSettlementService {

    private static final int AMOUNT_SCALE = 6;
    private static final String DIRECTION_RECEIPT = "RECEIPT";
    private static final String DIRECTION_PAYMENT = "PAYMENT";
    private static final Integer CONFIRM_STATUS_PENDING = 0;
    private static final Integer CONFIRM_STATUS_CONFIRMED = 10;
    private static final Integer CONFIRM_STATUS_RETURNED = 40;

    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Resource
    private ErpFinReimburseMapper reimburseMapper;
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

    @Override
    public PageResult<CashSettlementRespVO> getCashSettlementPage(CashSettlementPageReqVO pageReqVO) {
        String direction = normalizeDirection(pageReqVO.getDirection());
        List<SettlementRow> rows = loadRows(pageReqVO.getProjectId(), direction, pageReqVO.getBizDate());
        enrichRows(rows);
        List<CashSettlementRespVO> result = rows.stream()
                .map(SettlementRow::getVo)
                .filter(row -> pageReqVO.getStatus() == null
                        || Objects.equals(pageReqVO.getStatus(), row.getConfirmStatus()))
                .filter(row -> matchesKeyword(row, pageReqVO.getKeyword()))
                .sorted(Comparator.<CashSettlementRespVO, LocalDate>comparing(
                                CashSettlementRespVO::getBizDate,
                                Comparator.<LocalDate>nullsLast(Comparator.reverseOrder()))
                        .thenComparing(CashSettlementRespVO::getId,
                                Comparator.<Long>nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toCollection(ArrayList::new));
        return page(pageReqVO, result);
    }

    @Override
    public CashSettlementSummaryRespVO getCashSettlementSummary(Long projectId) {
        List<SettlementRow> rows = loadRows(projectId, null, null);
        CashSettlementSummaryRespVO summary = new CashSettlementSummaryRespVO();
        summary.setPendingReceiptCount(0L);
        summary.setPendingReceiptAmount(zero());
        summary.setPendingPaymentCount(0L);
        summary.setPendingPaymentAmount(zero());
        summary.setTodayReceiptCount(0L);
        summary.setTodayReceiptAmount(zero());
        summary.setTodayPaymentCount(0L);
        summary.setTodayPaymentAmount(zero());
        LocalDate today = LocalDate.now();
        for (SettlementRow row : rows) {
            CashSettlementRespVO vo = row.getVo();
            BigDecimal amount = normalizeAmount(vo.getAmount());
            if (DIRECTION_RECEIPT.equals(vo.getDirection())) {
                if (CONFIRM_STATUS_PENDING.equals(vo.getConfirmStatus())) {
                    summary.setPendingReceiptCount(summary.getPendingReceiptCount() + 1);
                    summary.setPendingReceiptAmount(
                            normalizeAmount(summary.getPendingReceiptAmount().add(amount)));
                }
                if (Objects.equals(OwnerReceiptStatusEnum.POSTED.getStatus(), vo.getStatus())
                        && vo.getPostedTime() != null
                        && today.equals(vo.getPostedTime().toLocalDate())) {
                    summary.setTodayReceiptCount(summary.getTodayReceiptCount() + 1);
                    summary.setTodayReceiptAmount(
                            normalizeAmount(summary.getTodayReceiptAmount().add(amount)));
                }
            } else if (DIRECTION_PAYMENT.equals(vo.getDirection())) {
                if (CONFIRM_STATUS_PENDING.equals(vo.getConfirmStatus())) {
                    summary.setPendingPaymentCount(summary.getPendingPaymentCount() + 1);
                    summary.setPendingPaymentAmount(
                            normalizeAmount(summary.getPendingPaymentAmount().add(amount)));
                }
                if (Objects.equals(PaymentStatusEnum.POSTED.getStatus(), vo.getStatus())
                        && vo.getPostedTime() != null
                        && today.equals(vo.getPostedTime().toLocalDate())) {
                    summary.setTodayPaymentCount(summary.getTodayPaymentCount() + 1);
                    summary.setTodayPaymentAmount(
                            normalizeAmount(summary.getTodayPaymentAmount().add(amount)));
                }
            }
        }
        return summary;
    }

    private List<SettlementRow> loadRows(Long projectId, String direction, LocalDate[] bizDate) {
        LocalDate beginDate = bizDate != null && bizDate.length > 0 ? bizDate[0] : null;
        LocalDate endDate = bizDate != null && bizDate.length > 1 ? bizDate[1] : beginDate;
        if (beginDate != null && endDate != null && beginDate.isAfter(endDate)) {
            return Collections.emptyList();
        }
        List<SettlementRow> rows = new ArrayList<>();
        if (direction == null || DIRECTION_RECEIPT.equals(direction)) {
            rows.addAll(loadReceiptRows(projectId, beginDate, endDate));
        }
        if (direction == null || DIRECTION_PAYMENT.equals(direction)) {
            rows.addAll(loadPaymentRows(projectId, beginDate, endDate));
        }
        return rows;
    }

    private List<SettlementRow> loadReceiptRows(Long projectId, LocalDate beginDate, LocalDate endDate) {
        List<ErpFinOwnerReceiptDO> receipts = ownerReceiptMapper.selectList(
                new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                        .eqIfPresent(ErpFinOwnerReceiptDO::getProjectId, projectId)
                        .geIfPresent(ErpFinOwnerReceiptDO::getReceiptDate, beginDate)
                        .leIfPresent(ErpFinOwnerReceiptDO::getReceiptDate, endDate)
                        .orderByDesc(ErpFinOwnerReceiptDO::getReceiptDate)
                        .orderByDesc(ErpFinOwnerReceiptDO::getId));
        return receipts.stream().map(this::buildReceiptRow).collect(Collectors.toList());
    }

    private List<SettlementRow> loadPaymentRows(Long projectId, LocalDate beginDate, LocalDate endDate) {
        Set<Long> allocatedPaymentIds = projectId == null ? Collections.emptySet()
                : paymentItemProjectMapper.selectListByProjectId(projectId).stream()
                .map(ErpFinPaymentItemProjectDO::getPaymentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<ErpFinPaymentDO> payments = paymentMapper.selectList(
                new LambdaQueryWrapperX<ErpFinPaymentDO>()
                        .geIfPresent(ErpFinPaymentDO::getPaymentDate, beginDate)
                        .leIfPresent(ErpFinPaymentDO::getPaymentDate, endDate)
                        .orderByDesc(ErpFinPaymentDO::getPaymentDate)
                        .orderByDesc(ErpFinPaymentDO::getId));
        return payments.stream()
                .filter(payment -> projectId == null
                        || Objects.equals(projectId, payment.getProjectId())
                        || allocatedPaymentIds.contains(payment.getId()))
                .map(this::buildPaymentRow)
                .collect(Collectors.toList());
    }

    private SettlementRow buildReceiptRow(ErpFinOwnerReceiptDO receipt) {
        CashSettlementRespVO vo = new CashSettlementRespVO();
        vo.setId(receipt.getId());
        vo.setDirection(DIRECTION_RECEIPT);
        vo.setNo(receipt.getNo());
        vo.setBizType(receipt.getReceiptType());
        vo.setBizTypeName(ownerReceiptTypeName(receipt.getReceiptType()));
        vo.setProjectId(receipt.getProjectId());
        vo.setAmount(normalizeAmount(receipt.getNetCashAmount() != null
                ? receipt.getNetCashAmount() : receipt.getAmount()));
        vo.setAccountId(receipt.getAccountId());
        vo.setStatus(receipt.getStatus());
        vo.setStatusName(ownerReceiptStatusName(receipt.getStatus()));
        vo.setConfirmStatus(ownerReceiptConfirmStatus(receipt.getStatus()));
        vo.setReturnReason(receipt.getReturnReason());
        vo.setBizDate(receipt.getReceiptDate());
        vo.setCreateTime(receipt.getCreateTime());
        vo.setPostedTime(receipt.getPostedTime());
        vo.setSettlementType(receipt.getSettlementType());
        vo.setBankTxnNo(receipt.getBankTxnNo());
        vo.setQualTaxDeductAmount(normalizeAmount(receipt.getQualTaxDeductAmount()));
        vo.setQualMgmtFeeAmount(normalizeAmount(receipt.getQualMgmtFeeAmount()));
        vo.setNetCashAmount(normalizeAmount(receipt.getNetCashAmount() != null
                ? receipt.getNetCashAmount() : receipt.getAmount()));
        return new SettlementRow(vo, receipt.getCustomerId(), null, null);
    }

    private SettlementRow buildPaymentRow(ErpFinPaymentDO payment) {
        CashSettlementRespVO vo = new CashSettlementRespVO();
        vo.setId(payment.getId());
        vo.setDirection(DIRECTION_PAYMENT);
        vo.setNo(payment.getNo());
        vo.setBizType(payment.getPaymentType());
        vo.setBizTypeName(paymentTypeName(payment.getPaymentType()));
        vo.setProjectId(payment.getProjectId());
        vo.setAmount(normalizeAmount(payment.getTotalAmount()));
        vo.setAccountId(payment.getAccountId());
        vo.setStatus(payment.getStatus());
        vo.setStatusName(paymentStatusName(payment.getStatus()));
        vo.setConfirmStatus(paymentConfirmStatus(payment.getStatus()));
        vo.setReturnReason(payment.getReturnReason());
        vo.setBizDate(payment.getPaymentDate());
        vo.setCreateTime(payment.getCreateTime());
        vo.setPostedTime(payment.getPostedTime());
        vo.setPaymentMethod(payment.getPaymentMethod());
        return new SettlementRow(vo, null, payment.getPayeeType(), payment.getPayeeId());
    }

    private void enrichRows(List<SettlementRow> rows) {
        if (CollUtil.isEmpty(rows)) {
            return;
        }
        Set<Long> projectIds = collectIds(rows, row -> row.getVo().getProjectId());
        Map<Long, ErpProjectDO> projectMap = CollUtil.isEmpty(projectIds) ? Collections.emptyMap()
                : projectService.getProjectList(projectIds).stream()
                .collect(Collectors.toMap(ErpProjectDO::getId, item -> item, (first, second) -> first));
        Set<Long> accountIds = collectIds(rows, row -> row.getVo().getAccountId());
        Map<Long, ErpAccountDO> accountMap = CollUtil.isEmpty(accountIds) ? Collections.emptyMap()
                : erpAdapter.getAccountMap(accountIds);
        Set<Long> customerIds = collectIds(rows, SettlementRow::getCustomerId);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds) ? Collections.emptyMap()
                : erpAdapter.getCustomerMap(customerIds);
        Set<Long> supplierIds = collectIds(rows, row ->
                PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType()) ? row.getPayeeId() : null);
        Map<Long, ErpSupplierDO> supplierMap = CollUtil.isEmpty(supplierIds) ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        Set<Long> workerIds = collectIds(rows, row ->
                PayeeTypeEnum.WORKER.getType().equals(row.getPayeeType()) ? row.getPayeeId() : null);
        Map<Long, ErpWorkerDO> workerMap = CollUtil.isEmpty(workerIds) ? Collections.emptyMap()
                : workerService.getWorkerList(workerIds).stream()
                .collect(Collectors.toMap(ErpWorkerDO::getId, item -> item, (first, second) -> first));
        Set<Long> teamIds = collectIds(rows, row ->
                PayeeTypeEnum.TEAM.getType().equals(row.getPayeeType()) ? row.getPayeeId() : null);
        Map<Long, ErpTeamDO> teamMap = CollUtil.isEmpty(teamIds) ? Collections.emptyMap()
                : teamService.getTeamList(teamIds).stream()
                .collect(Collectors.toMap(ErpTeamDO::getId, item -> item, (first, second) -> first));
        Set<Long> employeeIds = collectIds(rows, row ->
                PayeeTypeEnum.EMPLOYEE.getType().equals(row.getPayeeType()) ? row.getPayeeId() : null);
        Map<Long, AdminUserDO> employeeMap = CollUtil.isEmpty(employeeIds) ? Collections.emptyMap()
                : adminUserService.getUserList(employeeIds).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, item -> item, (first, second) -> first));
        for (SettlementRow row : rows) {
            CashSettlementRespVO vo = row.getVo();
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpAccountDO account = accountMap.get(vo.getAccountId());
            if (account != null) {
                vo.setAccountName(account.getName());
            }
            if (DIRECTION_RECEIPT.equals(vo.getDirection())) {
                ErpCustomerDO customer = customerMap.get(row.getCustomerId());
                if (customer != null) {
                    vo.setCounterpartyName(customer.getName());
                }
            } else if (PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType())) {
                ErpSupplierDO supplier = supplierMap.get(row.getPayeeId());
                if (supplier != null) {
                    vo.setCounterpartyName(supplier.getName());
                }
            } else if (PayeeTypeEnum.WORKER.getType().equals(row.getPayeeType())) {
                ErpWorkerDO worker = workerMap.get(row.getPayeeId());
                if (worker != null) {
                    vo.setCounterpartyName(worker.getName());
                }
            } else if (PayeeTypeEnum.TEAM.getType().equals(row.getPayeeType())) {
                ErpTeamDO team = teamMap.get(row.getPayeeId());
                if (team != null) {
                    vo.setCounterpartyName(team.getName());
                }
            } else if (PayeeTypeEnum.EMPLOYEE.getType().equals(row.getPayeeType())) {
                AdminUserDO employee = employeeMap.get(row.getPayeeId());
                if (employee != null) {
                    vo.setCounterpartyName(employee.getNickname());
                }
            }
        }
        fillSourceSummaries(rows);
        fillMissingReimburseCounterpartyNames(rows);
        fillMissingMealCounterpartyNames(rows);
    }

    /**
     * 对于餐费付款单，从关联餐费统计的 payeeName 回填往来方名称；未填时兜底展示为"餐费"。
     */
    private void fillMissingMealCounterpartyNames(List<SettlementRow> rows) {
        Set<Long> missingPaymentIds = rows.stream()
                .map(SettlementRow::getVo)
                .filter(vo -> DIRECTION_PAYMENT.equals(vo.getDirection())
                        && StrUtil.isBlank(vo.getCounterpartyName())
                        && PaymentTypeEnum.MEAL.getType().equals(vo.getBizType()))
                .map(CashSettlementRespVO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (CollUtil.isEmpty(missingPaymentIds)) {
            return;
        }
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        if (mealRecordMapper != null) {
            List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                    new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                            .in(ErpFinPaymentItemDO::getPaymentId, missingPaymentIds)
                            .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.MEAL_RECORD.getBizType())
                            .orderByAsc(ErpFinPaymentItemDO::getId));
            Set<Long> mealRecordIds = items.stream()
                    .map(ErpFinPaymentItemDO::getBizId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (CollUtil.isNotEmpty(mealRecordIds)) {
                Map<Long, ErpMealRecordDO> recordMap = mealRecordMapper.selectBatchIds(mealRecordIds).stream()
                        .collect(Collectors.toMap(ErpMealRecordDO::getId, item -> item, (first, second) -> first));
                for (ErpFinPaymentItemDO item : items) {
                    ErpMealRecordDO record = recordMap.get(item.getBizId());
                    if (record != null && StrUtil.isNotBlank(record.getPayeeName())) {
                        namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                                .add(record.getPayeeName().trim());
                    }
                }
            }
        }
        for (SettlementRow row : rows) {
            CashSettlementRespVO vo = row.getVo();
            if (DIRECTION_PAYMENT.equals(vo.getDirection())
                    && StrUtil.isBlank(vo.getCounterpartyName())
                    && PaymentTypeEnum.MEAL.getType().equals(vo.getBizType())) {
                LinkedHashSet<String> names = namesByPayment.get(vo.getId());
                vo.setCounterpartyName(CollUtil.isNotEmpty(names) ? String.join("、", names) : "餐费");
            }
        }
    }

    /**
     * 对于自由输入姓名（payeeType=OTHER）的报销付款单，从关联报销单的 claimantName 回填往来方名称。
     */
    private void fillMissingReimburseCounterpartyNames(List<SettlementRow> rows) {
        if (reimburseMapper == null) {
            return;
        }
        Set<Long> missingPaymentIds = rows.stream()
                .map(SettlementRow::getVo)
                .filter(vo -> DIRECTION_PAYMENT.equals(vo.getDirection())
                        && StrUtil.isBlank(vo.getCounterpartyName())
                        && PaymentTypeEnum.REIMBURSE.getType().equals(vo.getBizType()))
                .map(CashSettlementRespVO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (CollUtil.isEmpty(missingPaymentIds)) {
            return;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                        .in(ErpFinPaymentItemDO::getPaymentId, missingPaymentIds)
                        .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.REIMBURSE.getBizType())
                        .orderByAsc(ErpFinPaymentItemDO::getId));
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Set<Long> reimburseIds = items.stream()
                .map(ErpFinPaymentItemDO::getBizId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (CollUtil.isEmpty(reimburseIds)) {
            return;
        }
        Map<Long, ErpFinReimburseDO> reimburseMap = reimburseMapper.selectBatchIds(reimburseIds).stream()
                .collect(Collectors.toMap(ErpFinReimburseDO::getId, item -> item, (first, second) -> first));
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            ErpFinReimburseDO reimburse = reimburseMap.get(item.getBizId());
            if (reimburse != null && StrUtil.isNotBlank(reimburse.getClaimantName())) {
                namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(reimburse.getClaimantName().trim());
            }
        }
        for (SettlementRow row : rows) {
            CashSettlementRespVO vo = row.getVo();
            if (DIRECTION_PAYMENT.equals(vo.getDirection()) && StrUtil.isBlank(vo.getCounterpartyName())) {
                LinkedHashSet<String> names = namesByPayment.get(vo.getId());
                if (CollUtil.isNotEmpty(names)) {
                    vo.setCounterpartyName(String.join("、", names));
                }
            }
        }
    }

    private void fillSourceSummaries(List<SettlementRow> rows) {
        Set<Long> receiptIds = collectIds(rows,
                row -> DIRECTION_RECEIPT.equals(row.getVo().getDirection()) ? row.getVo().getId() : null);
        Map<Long, String> receiptSourceNos = loadReceiptSourceNos(receiptIds);
        Set<Long> paymentIds = collectIds(rows,
                row -> DIRECTION_PAYMENT.equals(row.getVo().getDirection()) ? row.getVo().getId() : null);
        PaymentTxnSummary paymentTxnSummary = loadPaymentTxnSummary(paymentIds);
        for (SettlementRow row : rows) {
            CashSettlementRespVO vo = row.getVo();
            if (DIRECTION_RECEIPT.equals(vo.getDirection())) {
                vo.setSourceNoSummary(receiptSourceNos.get(vo.getId()));
            } else {
                vo.setSourceNoSummary(paymentTxnSummary.sourceNos().get(vo.getId()));
                String txnNo = paymentTxnSummary.bankTxnNos().get(vo.getId());
                if (StrUtil.isNotBlank(txnNo)) {
                    vo.setBankTxnNo(txnNo);
                }
            }
        }
    }

    private Map<Long, String> loadReceiptSourceNos(Set<Long> receiptIds) {
        if (CollUtil.isEmpty(receiptIds)) {
            return Collections.emptyMap();
        }
        List<ErpFinReceiptAllocationDO> allocations = receiptAllocationMapper.selectList(
                new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                        .in(ErpFinReceiptAllocationDO::getReceiptId, receiptIds)
                        .eq(ErpFinReceiptAllocationDO::getStatus,
                                ReceiptAllocationStatusEnum.NORMAL.getStatus())
                        .orderByAsc(ErpFinReceiptAllocationDO::getId));
        if (CollUtil.isEmpty(allocations)) {
            return Collections.emptyMap();
        }
        Set<Long> receivableIds = allocations.stream()
                .map(ErpFinReceiptAllocationDO::getReceivableId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (CollUtil.isEmpty(receivableIds)) {
            return Collections.emptyMap();
        }
        Map<Long, ErpFinReceivableDO> receivableMap = receivableMapper.selectByIds(receivableIds).stream()
                .collect(Collectors.toMap(ErpFinReceivableDO::getId, item -> item, (first, second) -> first));
        Map<Long, LinkedHashSet<String>> grouped = new LinkedHashMap<>();
        for (ErpFinReceiptAllocationDO allocation : allocations) {
            ErpFinReceivableDO receivable = receivableMap.get(allocation.getReceivableId());
            if (receivable != null && StrUtil.isNotBlank(receivable.getNo())) {
                grouped.computeIfAbsent(allocation.getReceiptId(), key -> new LinkedHashSet<>())
                        .add(receivable.getNo());
            }
        }
        Map<Long, String> result = new LinkedHashMap<>();
        grouped.forEach((receiptId, nos) -> result.put(receiptId, String.join(",", nos)));
        return result;
    }

    private PaymentTxnSummary loadPaymentTxnSummary(Set<Long> paymentIds) {
        if (CollUtil.isEmpty(paymentIds)) {
            return PaymentTxnSummary.empty();
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                        .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                        .orderByAsc(ErpFinPaymentItemDO::getId));
        if (CollUtil.isEmpty(items)) {
            return PaymentTxnSummary.empty();
        }
        Map<Long, LinkedHashSet<String>> bizNos = new LinkedHashMap<>();
        Map<Long, LinkedHashSet<String>> bankTxnNos = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            if (StrUtil.isNotBlank(item.getBizNo())) {
                bizNos.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(item.getBizNo());
            }
            if (StrUtil.isNotBlank(item.getBankTxnNo())) {
                bankTxnNos.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(item.getBankTxnNo());
            }
        }
        return new PaymentTxnSummary(joinGroups(bizNos), joinGroups(bankTxnNos));
    }

    private static Map<Long, String> joinGroups(Map<Long, LinkedHashSet<String>> grouped) {
        Map<Long, String> result = new LinkedHashMap<>();
        grouped.forEach((id, values) -> result.put(id, String.join(",", values)));
        return result;
    }

    private static Set<Long> collectIds(List<SettlementRow> rows,
                                        java.util.function.Function<SettlementRow, Long> getter) {
        return rows.stream()
                .map(getter)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean matchesKeyword(CashSettlementRespVO row, String keyword) {
        if (StrUtil.isBlank(keyword)) {
            return true;
        }
        String normalized = keyword.trim().toLowerCase(Locale.ROOT);
        return containsIgnoreCase(row.getNo(), normalized)
                || containsIgnoreCase(row.getCounterpartyName(), normalized)
                || containsIgnoreCase(row.getSourceNoSummary(), normalized);
    }

    private static boolean containsIgnoreCase(String value, String lowerCaseKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseKeyword);
    }

    private static String normalizeDirection(String direction) {
        if (StrUtil.isBlank(direction)) {
            return null;
        }
        String normalized = direction.trim().toUpperCase(Locale.ROOT);
        if (!DIRECTION_RECEIPT.equals(normalized) && !DIRECTION_PAYMENT.equals(normalized)) {
            throw exception(CASH_SETTLEMENT_DIRECTION_INVALID, direction);
        }
        return normalized;
    }

    private static Integer ownerReceiptConfirmStatus(Integer status) {
        if (Objects.equals(OwnerReceiptStatusEnum.DRAFT.getStatus(), status)) {
            return CONFIRM_STATUS_PENDING;
        }
        if (Objects.equals(OwnerReceiptStatusEnum.POSTED.getStatus(), status)) {
            return CONFIRM_STATUS_CONFIRMED;
        }
        if (Objects.equals(OwnerReceiptStatusEnum.VOID.getStatus(), status)) {
            return CONFIRM_STATUS_RETURNED;
        }
        return null;
    }

    private static Integer paymentConfirmStatus(Integer status) {
        if (Objects.equals(PaymentStatusEnum.DRAFT.getStatus(), status)
                || Objects.equals(PaymentStatusEnum.APPROVED.getStatus(), status)) {
            return CONFIRM_STATUS_PENDING;
        }
        if (Objects.equals(PaymentStatusEnum.POSTED.getStatus(), status)) {
            return CONFIRM_STATUS_CONFIRMED;
        }
        if (Objects.equals(PaymentStatusEnum.FAILED.getStatus(), status)
                || Objects.equals(PaymentStatusEnum.VOIDED.getStatus(), status)) {
            return CONFIRM_STATUS_RETURNED;
        }
        return null;
    }

    private static String ownerReceiptStatusName(Integer status) {
        if (Objects.equals(OwnerReceiptStatusEnum.DRAFT.getStatus(), status)) {
            return OwnerReceiptStatusEnum.DRAFT.getName();
        }
        if (Objects.equals(OwnerReceiptStatusEnum.POSTED.getStatus(), status)) {
            return OwnerReceiptStatusEnum.POSTED.getName();
        }
        if (Objects.equals(OwnerReceiptStatusEnum.VOID.getStatus(), status)) {
            return OwnerReceiptStatusEnum.VOID.getName();
        }
        return null;
    }

    private static String paymentStatusName(Integer status) {
        for (PaymentStatusEnum item : PaymentStatusEnum.values()) {
            if (Objects.equals(item.getStatus(), status)) {
                return item.getName();
            }
        }
        return null;
    }

    private static String ownerReceiptTypeName(String receiptType) {
        for (OwnerReceiptTypeEnum item : OwnerReceiptTypeEnum.values()) {
            if (Objects.equals(item.getReceiptType(), receiptType)) {
                return item.getName();
            }
        }
        return receiptType;
    }

    private static String paymentTypeName(String paymentType) {
        for (PaymentTypeEnum item : PaymentTypeEnum.values()) {
            if (Objects.equals(item.getType(), paymentType)) {
                return item.getName();
            }
        }
        return paymentType;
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

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private record PaymentTxnSummary(Map<Long, String> sourceNos, Map<Long, String> bankTxnNos) {

        private static PaymentTxnSummary empty() {
            return new PaymentTxnSummary(Collections.emptyMap(), Collections.emptyMap());
        }

    }

    private static final class SettlementRow {

        private final CashSettlementRespVO vo;
        private final Long customerId;
        private final String payeeType;
        private final Long payeeId;

        private SettlementRow(CashSettlementRespVO vo, Long customerId,
                              String payeeType, Long payeeId) {
            this.vo = vo;
            this.customerId = customerId;
            this.payeeType = payeeType;
            this.payeeId = payeeId;
        }

        private CashSettlementRespVO getVo() {
            return vo;
        }

        private Long getCustomerId() {
            return customerId;
        }

        private String getPayeeType() {
            return payeeType;
        }

        private Long getPayeeId() {
            return payeeId;
        }

    }

}
