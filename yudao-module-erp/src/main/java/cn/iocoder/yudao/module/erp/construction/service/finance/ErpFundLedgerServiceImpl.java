package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountBalanceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerLinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerLineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerPageRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectDocMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_BALANCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_LEDGER_DATE_RANGE_INVALID;

/**
 * erp 资金台账 Service 实现类
 *
 * 旧销售收款只读、不进入总账；采购付款只统计 status=20（已审核）；
 * 施工收款只统计已过账 CASH，施工付款只统计 status=20（已过账）。
 * 项目筛选：ERP 单据通过 erp_project_doc 关联，erp 收付款直接按 project_id。
 */
@Service
@Validated
public class ErpFundLedgerServiceImpl implements ErpFundLedgerService {

    private static final int AMOUNT_SCALE = 6;
    private static final Set<String> PAYMENT_DOC_TYPES = Set.of(
            "PAYMENT", "FINANCE_PAYMENT", "ERP_FINANCE_PAYMENT");

    // ========== 资金来源 ==========
    private static final String SOURCE_OPENING = "OPENING";
    private static final String SOURCE_PURCHASE_PAYMENT = "PURCHASE_PAYMENT";
    private static final String SOURCE_PROJECT_RECEIPT = "PROJECT_RECEIPT";
    private static final String SOURCE_SALARY = "SALARY";
    private static final String SOURCE_REIMBURSE = "REIMBURSE";
    private static final String SOURCE_PROJECT_PAYMENT = "PROJECT_PAYMENT";
    private static final String SOURCE_TRANSFER_IN = "TRANSFER_IN";
    private static final String SOURCE_TRANSFER_OUT = "TRANSFER_OUT";
    private static final String SOURCE_OTHER_INCOME = "OTHER_INCOME";
    private static final String SOURCE_OTHER_EXPENSE = "OTHER_EXPENSE";
    /** 查询参数中的组合来源：匹配转入 + 转出 */
    private static final String SOURCE_TYPE_TRANSFER_FILTER = "TRANSFER";
    /** 查询参数中的组合来源：匹配其他收入 + 其他支出 */
    private static final String SOURCE_TYPE_OTHER_FILTER = "OTHER";

    private static final String DIRECTION_IN = "IN";
    private static final String DIRECTION_OUT = "OUT";

    // ========== 对方类型 ==========
    private static final String COUNTERPARTY_ACCOUNT = "ACCOUNT";
    private static final String COUNTERPARTY_CUSTOMER = "CUSTOMER";
    private static final String COUNTERPARTY_SUPPLIER = "SUPPLIER";
    private static final String COUNTERPARTY_WORKER = "WORKER";
    private static final String COUNTERPARTY_TEAM = "TEAM";
    private static final String COUNTERPARTY_EMPLOYEE = "EMPLOYEE";

    // ========== 排序来源优先级 ==========
    private static final int SOURCE_PRIORITY_OPENING = 0;
    private static final int SOURCE_PRIORITY_TRANSFER = 1;
    private static final int SOURCE_PRIORITY_OTHER = 2;
    private static final int SOURCE_PRIORITY_BUSINESS = 3;

    private static final Map<String, String> SOURCE_NAMES = Map.ofEntries(
            Map.entry(SOURCE_OPENING, "期初余额"),
            Map.entry(SOURCE_PURCHASE_PAYMENT, "采购付款"),
            Map.entry(SOURCE_PROJECT_RECEIPT, "项目收款"),
            Map.entry(SOURCE_SALARY, "工资付款"),
            Map.entry(SOURCE_REIMBURSE, "报销付款"),
            Map.entry(SOURCE_PROJECT_PAYMENT, "项目付款"),
            Map.entry(SOURCE_TRANSFER_IN, "转账转入"),
            Map.entry(SOURCE_TRANSFER_OUT, "转账转出"),
            Map.entry(SOURCE_OTHER_INCOME, "其他收入"),
            Map.entry(SOURCE_OTHER_EXPENSE, "其他支出"));

    private static final Comparator<LedgerLine> LEDGER_ORDER = Comparator
            .<LedgerLine, LocalDate>comparing(LedgerLine::getBizDate,
                    Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
            .thenComparing(LedgerLine::getOccurTime,
                    Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
            .thenComparingInt(LedgerLine::getSourcePriority)
            .thenComparing(LedgerLine::getSourceId,
                    Comparator.nullsLast(Comparator.<Long>naturalOrder()))
            .thenComparingInt(LedgerLine::getLineNo)
            .thenComparing(LedgerLine::getAccountId,
                    Comparator.nullsLast(Comparator.<Long>naturalOrder()));

    @Resource
    private ErpFinAccountOpeningMapper accountOpeningMapper;
    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpProjectDocMapper projectErpDocMapper;
    @Resource
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Resource
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private AdminUserService adminUserService;

    @Override
    public FundLedgerSummaryRespVO getFundLedgerSummary(FundLedgerSummaryReqVO reqVO) {
        // 1. 日期区间校验
        if (reqVO.getBeginDate() != null && reqVO.getEndDate() != null
                && reqVO.getBeginDate().isAfter(reqVO.getEndDate())) {
            throw exception(FIN_LEDGER_DATE_RANGE_INVALID);
        }
        FundLedgerSummaryRespVO respVO = new FundLedgerSummaryRespVO();
        respVO.setAccountId(reqVO.getAccountId());
        respVO.setBeginDate(reqVO.getBeginDate());
        respVO.setEndDate(reqVO.getEndDate());
        // 2. 期初：单账户取该账户期初；未指定账户时汇总全部期初
        ErpFinAccountOpeningDO opening = null;
        if (reqVO.getAccountId() != null) {
            opening = accountOpeningMapper.selectByAccountId(reqVO.getAccountId());
            respVO.setOpeningBalance(opening != null ? nullToZero(opening.getOpeningBalance()) : zero());
            respVO.setOpeningDate(opening != null ? opening.getOpeningDate() : null);
            ErpAccountDO account = erpAdapter.getAccount(reqVO.getAccountId());
            respVO.setAccountName(account != null ? account.getName() : null);
        } else {
            List<ErpFinAccountOpeningDO> openings = accountOpeningMapper.selectListAll();
            respVO.setOpeningBalance(openings.stream()
                    .map(item -> nullToZero(item.getOpeningBalance()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        }
        // 3. 查询区间内的发生额（用于展示）
        LocalDateTime beginTime = reqVO.getBeginDate() != null ? reqVO.getBeginDate().atStartOfDay() : null;
        LocalDateTime endTime = reqVO.getEndDate() != null
                ? reqVO.getEndDate().plusDays(1).atStartOfDay() : null;
        List<ErpFinancePaymentDO> erpPayments = erpAdapter.getApprovedPaymentList(
                reqVO.getAccountId(), beginTime, endTime);
        List<ErpFinOwnerReceiptDO> constructionReceipts = ownerReceiptMapper.selectListForLedger(
                reqVO.getAccountId(), reqVO.getProjectId(), reqVO.getBeginDate(), reqVO.getEndDate());
        List<ErpFinPaymentDO> constructionPayments = paymentMapper.selectListForLedger(
                reqVO.getAccountId(), reqVO.getProjectId(), reqVO.getBeginDate(), reqVO.getEndDate());
        // 3.1 项目筛选：按项目 ERP 单据关联过滤
        List<ErpProjectDocDO> erpDocs = reqVO.getProjectId() != null
                ? projectErpDocMapper.selectListByProjectId(reqVO.getProjectId())
                : Collections.emptyList();
        Set<Long> paymentIds = convertSet(erpDocs, doc ->
                PAYMENT_DOC_TYPES.contains(doc.getBizType()) ? doc.getBizId() : null);
        if (reqVO.getProjectId() != null) {
            erpPayments = erpPayments.stream().filter(payment -> paymentIds.contains(payment.getId())).toList();
        }
        respVO.setErpPaymentAmount(sumErpPaymentAmount(erpPayments));
        respVO.setConstructionReceiptAmount(sumConstructionReceiptAmount(constructionReceipts));
        respVO.setConstructionPaymentAmount(sumSuccessfulPaymentAmount(constructionPayments));
        // 4. 余额统一由总账行计算：与 /page、/account-balances 使用同一批资金来源
        //    （含转账与其他收支，按期初日期/endDate 截断）；项目筛选只影响上方展示金额，不影响余额。
        respVO.setBalance(normalizeAmount(
                sumSignedAmount(buildLedgerLines(reqVO.getAccountId(), reqVO.getEndDate()))));
        return respVO;
    }

    // ========== 收支明细总账（逐笔） ==========

    @Override
    public FundLedgerPageRespVO getFundLedgerPage(FundLedgerLinePageReqVO pageReqVO) {
        // 1. 日期区间校验
        if (pageReqVO.getBeginDate() != null && pageReqVO.getEndDate() != null
                && pageReqVO.getBeginDate().isAfter(pageReqVO.getEndDate())) {
            throw exception(FIN_LEDGER_DATE_RANGE_INVALID);
        }
        // 2. 构建截至 endDate 的全部资金来源（含期初），按账户计算 Running Balance
        List<LedgerLine> lines = buildLedgerLines(pageReqVO.getAccountId(), pageReqVO.getEndDate());
        lines.sort(LEDGER_ORDER);
        Map<Long, BigDecimal> closingBalanceByAccount = applyRunningBalance(lines);
        resolveLineNames(lines);
        // 3. 展示过滤：项目/方向/来源/关键字只影响展示行与本期合计，不影响账户余额
        List<LedgerLine> displayLines = lines.stream()
                .filter(line -> matchesDisplayFilter(line, pageReqVO))
                .toList();
        // 4. 汇总
        FundLedgerPageRespVO respVO = new FundLedgerPageRespVO();
        respVO.setTotal((long) displayLines.size());
        respVO.setBeginBalance(sumSignedAmountBefore(lines, pageReqVO.getBeginDate()));
        respVO.setEndBalance(sumSignedAmount(lines));
        BigDecimal totalIncome = zero();
        BigDecimal totalExpense = zero();
        BigDecimal transferInAmount = zero();
        BigDecimal transferOutAmount = zero();
        for (LedgerLine line : displayLines) {
            if (!line.isInternal()) {
                if (DIRECTION_IN.equals(line.getDirection())) {
                    totalIncome = totalIncome.add(line.getAmount());
                } else if (DIRECTION_OUT.equals(line.getDirection())) {
                    totalExpense = totalExpense.add(line.getAmount());
                }
            }
            if (SOURCE_TRANSFER_IN.equals(line.getSourceType())) {
                transferInAmount = transferInAmount.add(line.getAmount());
            } else if (SOURCE_TRANSFER_OUT.equals(line.getSourceType())) {
                transferOutAmount = transferOutAmount.add(line.getAmount());
            }
        }
        respVO.setTotalIncome(normalizeAmount(totalIncome));
        respVO.setTotalExpense(normalizeAmount(totalExpense));
        respVO.setTransferInAmount(normalizeAmount(transferInAmount));
        respVO.setTransferOutAmount(normalizeAmount(transferOutAmount));
        // 5. 校验：总账期末余额 = 各账户期末余额合计
        BigDecimal closingBalanceSum = closingBalanceByAccount.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal checkDifference = respVO.getEndBalance().subtract(normalizeAmount(closingBalanceSum));
        respVO.setCheckDifference(normalizeAmount(checkDifference));
        respVO.setBalanced(checkDifference.signum() == 0);
        // 6. 分页
        respVO.setList(buildLedgerLineRespVOList(paginateLines(displayLines, pageReqVO)));
        return respVO;
    }

    @Override
    public List<FundAccountBalanceRespVO> getAccountBalanceList(Long accountId) {
        // 1. 单账户读取：账户不存在时返回空（不要求启用，停用账户仍可查看历史余额）
        if (accountId != null && erpAdapter.getAccount(accountId) == null) {
            return Collections.emptyList();
        }
        // 2. 构建全部历史流水（已剔除各账户期初日之前的流水）
        List<LedgerLine> lines = buildLedgerLines(accountId, null);
        Map<Long, LocalDate> openingDateByAccount = new HashMap<>();
        Map<Long, BigDecimal> openingBalanceByAccount = new HashMap<>();
        Map<Long, BigDecimal> incomeByAccount = new HashMap<>();
        Map<Long, BigDecimal> expenseByAccount = new HashMap<>();
        Set<Long> accountIds = new LinkedHashSet<>();
        for (LedgerLine line : lines) {
            Long lineAccountId = line.getAccountId();
            if (lineAccountId == null) {
                continue;
            }
            accountIds.add(lineAccountId);
            if (SOURCE_OPENING.equals(line.getSourceType())) {
                openingDateByAccount.put(lineAccountId, line.getBizDate());
                openingBalanceByAccount.put(lineAccountId, line.getAmount());
                continue;
            }
            if (DIRECTION_IN.equals(line.getDirection())) {
                incomeByAccount.merge(lineAccountId, line.getAmount(), BigDecimal::add);
            } else if (DIRECTION_OUT.equals(line.getDirection())) {
                expenseByAccount.merge(lineAccountId, line.getAmount(), BigDecimal::add);
            }
        }
        if (accountId != null) {
            accountIds.add(accountId);
        }
        if (accountIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 3. 账户名称
        Map<Long, ErpAccountDO> accountMap = erpAdapter.getAccountMap(accountIds);
        // 4. 组装：余额 = 期初 + 累计流入 - 累计流出（流入/流出含转账，不含期初）
        List<FundAccountBalanceRespVO> list = new ArrayList<>(accountIds.size());
        accountIds.stream().sorted().forEach(id -> {
            FundAccountBalanceRespVO balance = new FundAccountBalanceRespVO();
            balance.setAccountId(id);
            ErpAccountDO account = accountMap.get(id);
            balance.setAccountName(account != null ? account.getName() : null);
            balance.setOpeningDate(openingDateByAccount.get(id));
            BigDecimal openingBalance = normalizeAmount(
                    openingBalanceByAccount.getOrDefault(id, BigDecimal.ZERO));
            BigDecimal incomeAmount = normalizeAmount(incomeByAccount.getOrDefault(id, BigDecimal.ZERO));
            BigDecimal expenseAmount = normalizeAmount(expenseByAccount.getOrDefault(id, BigDecimal.ZERO));
            balance.setOpeningBalance(openingBalance);
            balance.setIncomeAmount(incomeAmount);
            balance.setExpenseAmount(expenseAmount);
            balance.setBalance(normalizeAmount(openingBalance.add(incomeAmount).subtract(expenseAmount)));
            list.add(balance);
        });
        return list;
    }

    /**
     * 构建资金来源流水：期初、ERP 收付款、施工 CASH 收款、施工付款、账户转账、其他收支。
     *
     * 已按账户期初日过滤：有期初的账户只统计期初日（含）之后的流水，避免与期初余额重复。
     */
    private List<LedgerLine> buildLedgerLines(Long accountId, LocalDate endDate) {
        // 1. 期初（每账户最多一条）
        List<ErpFinAccountOpeningDO> openings;
        if (accountId != null) {
            ErpFinAccountOpeningDO opening = accountOpeningMapper.selectByAccountId(accountId);
            openings = opening != null ? Collections.singletonList(opening) : Collections.emptyList();
        } else {
            openings = accountOpeningMapper.selectListAll();
        }
        Map<Long, LocalDate> openingDateByAccount = new HashMap<>();
        List<LedgerLine> lines = new ArrayList<>();
        for (ErpFinAccountOpeningDO opening : openings) {
            openingDateByAccount.put(opening.getAccountId(), opening.getOpeningDate());
            // 期初日晚于 endDate 时该期初不计入本次期末余额，但期初日仍用于过滤来源流水
            if (endDate != null && opening.getOpeningDate() != null
                    && opening.getOpeningDate().isAfter(endDate)) {
                continue;
            }
            lines.add(LedgerLine.builder()
                    .sourceType(SOURCE_OPENING)
                    .sourceId(opening.getId())
                    .lineNo(1)
                    .bizDate(opening.getOpeningDate())
                    .occurTime(opening.getOpeningDate() != null
                            ? opening.getOpeningDate().atStartOfDay() : null)
                    .accountId(opening.getAccountId())
                    .direction(DIRECTION_IN)
                    .amount(normalizeAmount(opening.getOpeningBalance()))
                    .remark(opening.getRemark())
                    .internal(true)
                    .sourcePriority(SOURCE_PRIORITY_OPENING)
                    .build());
        }
        // 2. ERP 已审核采购付款（全历史，截止 endDate）；旧销售收款只读，不再进入资金总账
        LocalDateTime endTime = endDate != null ? endDate.plusDays(1).atStartOfDay() : null;
        List<ErpFinancePaymentDO> erpPayments = erpAdapter.getApprovedPaymentList(accountId, null, endTime);
        Map<String, Long> erpDocProjectMap = loadErpDocProjectMap(erpPayments);
        for (ErpFinancePaymentDO payment : erpPayments) {
            LocalDate bizDate = payment.getPaymentTime() != null
                    ? payment.getPaymentTime().toLocalDate() : null;
            if (isBeforeOpeningDate(bizDate, payment.getAccountId(), openingDateByAccount)) {
                continue;
            }
            lines.add(LedgerLine.builder()
                    .sourceType(SOURCE_PURCHASE_PAYMENT)
                    .sourceId(payment.getId())
                    .lineNo(1)
                    .bizNo(payment.getNo())
                    .bizDate(bizDate)
                    .occurTime(occurTimeOrStartOfDay(payment.getPaymentTime(), bizDate))
                    .accountId(payment.getAccountId())
                    .direction(DIRECTION_OUT)
                    .amount(normalizeAmount(payment.getPaymentPrice()))
                    .projectId(resolveErpDocProjectId(erpDocProjectMap, PAYMENT_DOC_TYPES, payment.getId()))
                    .counterpartyType(COUNTERPARTY_SUPPLIER)
                    .counterpartyId(payment.getSupplierId())
                    .remark(payment.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_BUSINESS)
                    .build());
        }
        // 3. 施工已过账 CASH 收款（Mapper 已过滤 status=10、settlement_type=CASH）
        List<ErpFinOwnerReceiptDO> constructionReceipts =
                ownerReceiptMapper.selectListForLedger(accountId, null, null, endDate);
        for (ErpFinOwnerReceiptDO receipt : constructionReceipts) {
            if (isBeforeOpeningDate(receipt.getReceiptDate(), receipt.getAccountId(),
                    openingDateByAccount)) {
                continue;
            }
            lines.add(LedgerLine.builder()
                    .sourceType(SOURCE_PROJECT_RECEIPT)
                    .sourceId(receipt.getId())
                    .lineNo(1)
                    .bizNo(receipt.getNo())
                    .bizDate(receipt.getReceiptDate())
                    .occurTime(occurTimeOrStartOfDay(receipt.getPostedTime(), receipt.getReceiptDate()))
                    .accountId(receipt.getAccountId())
                    .direction(DIRECTION_IN)
                    .amount(normalizeAmount(receipt.getAmount()))
                    .projectId(receipt.getProjectId())
                    .counterpartyType(COUNTERPARTY_CUSTOMER)
                    .counterpartyId(receipt.getCustomerId())
                    .remark(receipt.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_BUSINESS)
                    .build());
        }
        // 4. 施工已过账/部分失败付款：单头一行，金额取成功明细合计
        List<ErpFinPaymentDO> constructionPayments =
                paymentMapper.selectListForLedger(accountId, null, null, endDate);
        Map<Long, BigDecimal> successfulAmountByPayment =
                sumSuccessfulPaymentAmounts(constructionPayments);
        for (ErpFinPaymentDO payment : constructionPayments) {
            BigDecimal amount = successfulAmountByPayment.get(payment.getId());
            if (amount == null || amount.signum() <= 0) {
                continue;
            }
            if (isBeforeOpeningDate(payment.getPaymentDate(), payment.getAccountId(),
                    openingDateByAccount)) {
                continue;
            }
            lines.add(LedgerLine.builder()
                    .sourceType(resolvePaymentSourceType(payment.getPaymentType()))
                    .sourceId(payment.getId())
                    .lineNo(1)
                    .bizNo(payment.getNo())
                    .bizDate(payment.getPaymentDate())
                    .occurTime(occurTimeOrStartOfDay(payment.getPostedTime(), payment.getPaymentDate()))
                    .accountId(payment.getAccountId())
                    .direction(DIRECTION_OUT)
                    .amount(normalizeAmount(amount))
                    .projectId(payment.getProjectId())
                    .counterpartyType(resolvePayeeCounterpartyType(payment.getPayeeType()))
                    .counterpartyId(payment.getPayeeId())
                    .remark(payment.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_BUSINESS)
                    .build());
        }
        // 5. 账户转账：一条单据拆转出/转入两行
        List<ErpFinAccountTransferDO> transfers = accountTransferMapper.selectListForLedger(accountId, endDate);
        for (ErpFinAccountTransferDO transfer : transfers) {
            LocalDate bizDate = transfer.getTransferDate();
            LocalDateTime occurTime = bizDate != null ? bizDate.atStartOfDay() : null;
            BigDecimal amount = normalizeAmount(transfer.getAmount());
            if ((accountId == null || Objects.equals(accountId, transfer.getFromAccountId()))
                    && !isBeforeOpeningDate(bizDate, transfer.getFromAccountId(), openingDateByAccount)) {
                lines.add(LedgerLine.builder()
                        .sourceType(SOURCE_TRANSFER_OUT)
                        .sourceId(transfer.getId())
                        .lineNo(1)
                        .bizNo(transfer.getNo())
                        .bizDate(bizDate)
                        .occurTime(occurTime)
                        .accountId(transfer.getFromAccountId())
                        .direction(DIRECTION_OUT)
                        .amount(amount)
                        .counterpartyType(COUNTERPARTY_ACCOUNT)
                        .counterpartyId(transfer.getToAccountId())
                        .remark(transfer.getRemark())
                        .internal(true)
                        .sourcePriority(SOURCE_PRIORITY_TRANSFER)
                        .build());
            }
            if ((accountId == null || Objects.equals(accountId, transfer.getToAccountId()))
                    && !isBeforeOpeningDate(bizDate, transfer.getToAccountId(), openingDateByAccount)) {
                lines.add(LedgerLine.builder()
                        .sourceType(SOURCE_TRANSFER_IN)
                        .sourceId(transfer.getId())
                        .lineNo(2)
                        .bizNo(transfer.getNo())
                        .bizDate(bizDate)
                        .occurTime(occurTime)
                        .accountId(transfer.getToAccountId())
                        .direction(DIRECTION_IN)
                        .amount(amount)
                        .counterpartyType(COUNTERPARTY_ACCOUNT)
                        .counterpartyId(transfer.getFromAccountId())
                        .remark(transfer.getRemark())
                        .internal(true)
                        .sourcePriority(SOURCE_PRIORITY_TRANSFER)
                        .build());
            }
        }
        // 6. 其他收入/支出
        List<ErpFinOtherEntryDO> otherEntries = otherEntryMapper.selectListForLedger(accountId, endDate);
        for (ErpFinOtherEntryDO entry : otherEntries) {
            if (!DIRECTION_IN.equals(entry.getDirection())
                    && !DIRECTION_OUT.equals(entry.getDirection())) {
                continue;
            }
            if (isBeforeOpeningDate(entry.getEntryDate(), entry.getAccountId(), openingDateByAccount)) {
                continue;
            }
            lines.add(LedgerLine.builder()
                    .sourceType(DIRECTION_IN.equals(entry.getDirection())
                            ? SOURCE_OTHER_INCOME : SOURCE_OTHER_EXPENSE)
                    .sourceId(entry.getId())
                    .lineNo(1)
                    .bizNo(entry.getNo())
                    .bizDate(entry.getEntryDate())
                    .occurTime(entry.getEntryDate() != null
                            ? entry.getEntryDate().atStartOfDay() : null)
                    .accountId(entry.getAccountId())
                    .direction(entry.getDirection())
                    .amount(normalizeAmount(entry.getAmount()))
                    .projectId(entry.getProjectId())
                    .counterpartyName(entry.getCounterparty())
                    .remark(entry.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_OTHER)
                    .build());
        }
        // 7. 未指定账户的行无法按账户累计余额，直接剔除；最后按总账顺序排序
        lines.removeIf(line -> line.getAccountId() == null);
        lines.sort(LEDGER_ORDER);
        return lines;
    }

    /**
     * 按账户分组计算 Running Balance，返回各账户期末余额。
     *
     * 排序：bizDate → occurTime → 来源优先级（期初 0、转账 1、其他 2、业务单据 3）→ 来源 id → 行号。
     */
    private static Map<Long, BigDecimal> applyRunningBalance(List<LedgerLine> lines) {
        Map<Long, List<LedgerLine>> linesByAccount = new HashMap<>();
        for (LedgerLine line : lines) {
            linesByAccount.computeIfAbsent(line.getAccountId(), key -> new ArrayList<>()).add(line);
        }
        Map<Long, BigDecimal> closingBalanceByAccount = new HashMap<>();
        for (Map.Entry<Long, List<LedgerLine>> entry : linesByAccount.entrySet()) {
            List<LedgerLine> accountLines = entry.getValue();
            accountLines.sort(LEDGER_ORDER);
            BigDecimal runningBalance = zero();
            for (LedgerLine line : accountLines) {
                runningBalance = runningBalance.add(signedAmount(line));
                line.setBalance(runningBalance);
            }
            closingBalanceByAccount.put(entry.getKey(), runningBalance);
        }
        return closingBalanceByAccount;
    }

    /**
     * 补齐账户、项目、对方名称；关键字过滤依赖对方名称，因此在展示过滤前调用。
     */
    private void resolveLineNames(List<LedgerLine> lines) {
        if (CollUtil.isEmpty(lines)) {
            return;
        }
        Set<Long> accountIds = new HashSet<>();
        Set<Long> projectIds = new HashSet<>();
        Set<Long> customerIds = new HashSet<>();
        Set<Long> supplierIds = new HashSet<>();
        Set<Long> workerIds = new HashSet<>();
        Set<Long> teamIds = new HashSet<>();
        Set<Long> employeeIds = new HashSet<>();
        for (LedgerLine line : lines) {
            if (line.getAccountId() != null) {
                accountIds.add(line.getAccountId());
            }
            if (line.getProjectId() != null) {
                projectIds.add(line.getProjectId());
            }
            if (line.getCounterpartyId() == null || line.getCounterpartyType() == null) {
                continue;
            }
            if (COUNTERPARTY_ACCOUNT.equals(line.getCounterpartyType())) {
                accountIds.add(line.getCounterpartyId());
            } else if (COUNTERPARTY_CUSTOMER.equals(line.getCounterpartyType())) {
                customerIds.add(line.getCounterpartyId());
            } else if (COUNTERPARTY_SUPPLIER.equals(line.getCounterpartyType())) {
                supplierIds.add(line.getCounterpartyId());
            } else if (COUNTERPARTY_WORKER.equals(line.getCounterpartyType())) {
                workerIds.add(line.getCounterpartyId());
            } else if (COUNTERPARTY_TEAM.equals(line.getCounterpartyType())) {
                teamIds.add(line.getCounterpartyId());
            } else if (COUNTERPARTY_EMPLOYEE.equals(line.getCounterpartyType())) {
                employeeIds.add(line.getCounterpartyId());
            }
        }
        Map<Long, ErpAccountDO> accountMap = accountIds.isEmpty()
                ? Collections.emptyMap() : erpAdapter.getAccountMap(accountIds);
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Map<Long, ErpCustomerDO> customerMap = customerIds.isEmpty()
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty()
                ? Collections.emptyMap() : erpAdapter.getSupplierMap(supplierIds);
        Map<Long, ErpWorkerDO> workerMap = workerIds.isEmpty() ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = teamIds.isEmpty() ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Map<Long, AdminUserDO> employeeMap = employeeIds.isEmpty() ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
        for (LedgerLine line : lines) {
            ErpAccountDO account = accountMap.get(line.getAccountId());
            if (account != null) {
                line.setAccountName(account.getName());
            }
            ErpProjectDO project = projectMap.get(line.getProjectId());
            if (project != null) {
                line.setProjectName(project.getName());
            }
            if (line.getCounterpartyName() != null || line.getCounterpartyId() == null) {
                continue;
            }
            String counterpartyType = line.getCounterpartyType();
            Long counterpartyId = line.getCounterpartyId();
            if (COUNTERPARTY_ACCOUNT.equals(counterpartyType)) {
                account = accountMap.get(counterpartyId);
                if (account != null) {
                    line.setCounterpartyName(account.getName());
                }
            } else if (COUNTERPARTY_CUSTOMER.equals(counterpartyType)) {
                ErpCustomerDO customer = customerMap.get(counterpartyId);
                if (customer != null) {
                    line.setCounterpartyName(customer.getName());
                }
            } else if (COUNTERPARTY_SUPPLIER.equals(counterpartyType)) {
                ErpSupplierDO supplier = supplierMap.get(counterpartyId);
                if (supplier != null) {
                    line.setCounterpartyName(supplier.getName());
                }
            } else if (COUNTERPARTY_WORKER.equals(counterpartyType)) {
                ErpWorkerDO worker = workerMap.get(counterpartyId);
                if (worker != null) {
                    line.setCounterpartyName(worker.getName());
                }
            } else if (COUNTERPARTY_TEAM.equals(counterpartyType)) {
                ErpTeamDO team = teamMap.get(counterpartyId);
                if (team != null) {
                    line.setCounterpartyName(team.getName());
                }
            } else if (COUNTERPARTY_EMPLOYEE.equals(counterpartyType)) {
                AdminUserDO employee = employeeMap.get(counterpartyId);
                if (employee != null) {
                    line.setCounterpartyName(employee.getNickname());
                }
            }
        }
    }

    private static boolean matchesDisplayFilter(LedgerLine line, FundLedgerLinePageReqVO reqVO) {
        if (reqVO.getAccountId() != null && !Objects.equals(reqVO.getAccountId(), line.getAccountId())) {
            return false;
        }
        if (reqVO.getBeginDate() != null
                && (line.getBizDate() == null || line.getBizDate().isBefore(reqVO.getBeginDate()))) {
            return false;
        }
        if (reqVO.getEndDate() != null
                && (line.getBizDate() == null || line.getBizDate().isAfter(reqVO.getEndDate()))) {
            return false;
        }
        if (reqVO.getProjectId() != null && !Objects.equals(reqVO.getProjectId(), line.getProjectId())) {
            return false;
        }
        if (reqVO.getDirection() != null && !reqVO.getDirection().equals(line.getDirection())) {
            return false;
        }
        if (!matchesSourceType(reqVO.getSourceType(), line.getSourceType())) {
            return false;
        }
        String keyword = reqVO.getKeyword();
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        String lowerCaseKeyword = keyword.trim().toLowerCase(Locale.ROOT);
        return containsIgnoreCase(line.getBizNo(), lowerCaseKeyword)
                || containsIgnoreCase(line.getSourceName(), lowerCaseKeyword)
                || containsIgnoreCase(line.getCounterpartyName(), lowerCaseKeyword)
                || containsIgnoreCase(line.getRemark(), lowerCaseKeyword);
    }

    private static boolean matchesSourceType(String requestedSourceType, String lineSourceType) {
        if (requestedSourceType == null) {
            return true;
        }
        if (SOURCE_TYPE_TRANSFER_FILTER.equals(requestedSourceType)) {
            return SOURCE_TRANSFER_IN.equals(lineSourceType) || SOURCE_TRANSFER_OUT.equals(lineSourceType);
        }
        if (SOURCE_TYPE_OTHER_FILTER.equals(requestedSourceType)) {
            return SOURCE_OTHER_INCOME.equals(lineSourceType) || SOURCE_OTHER_EXPENSE.equals(lineSourceType);
        }
        return requestedSourceType.equals(lineSourceType);
    }

    private static boolean containsIgnoreCase(String value, String lowerCaseKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseKeyword);
    }

    private static List<LedgerLine> paginateLines(List<LedgerLine> lines,
                                                  FundLedgerLinePageReqVO reqVO) {
        int pageNo = reqVO.getPageNo() != null && reqVO.getPageNo() > 0 ? reqVO.getPageNo() : 1;
        int pageSize = reqVO.getPageSize() != null && reqVO.getPageSize() > 0
                ? reqVO.getPageSize() : 10;
        long fromIndexLong = (long) (pageNo - 1) * pageSize;
        int fromIndex = (int) Math.min(fromIndexLong, lines.size());
        int toIndex = Math.min(fromIndex + pageSize, lines.size());
        return lines.subList(fromIndex, toIndex);
    }

    private static List<FundLedgerLineRespVO> buildLedgerLineRespVOList(List<LedgerLine> lines) {
        List<FundLedgerLineRespVO> list = new ArrayList<>(lines.size());
        for (LedgerLine line : lines) {
            FundLedgerLineRespVO vo = new FundLedgerLineRespVO();
            vo.setLineKey(line.getLineKey());
            vo.setSourceType(line.getSourceType());
            vo.setSourceName(line.getSourceName());
            vo.setSourceId(line.getSourceId());
            vo.setBizNo(line.getBizNo());
            vo.setBizDate(line.getBizDate());
            vo.setOccurTime(line.getOccurTime());
            vo.setAccountId(line.getAccountId());
            vo.setAccountName(line.getAccountName());
            vo.setDirection(line.getDirection());
            vo.setAmount(line.getAmount());
            vo.setBalance(line.getBalance());
            vo.setProjectId(line.getProjectId());
            vo.setProjectName(line.getProjectName());
            vo.setCounterpartyName(line.getCounterpartyName());
            vo.setRemark(line.getRemark());
            vo.setInternal(line.isInternal());
            vo.setLineNo(line.getLineNo());
            list.add(vo);
        }
        return list;
    }

    private static BigDecimal sumSignedAmountBefore(List<LedgerLine> lines, LocalDate beginDate) {
        if (beginDate == null) {
            return zero();
        }
        return normalizeAmount(lines.stream()
                .filter(line -> line.getBizDate() != null && line.getBizDate().isBefore(beginDate))
                .map(ErpFundLedgerServiceImpl::signedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal sumSignedAmount(List<LedgerLine> lines) {
        return normalizeAmount(lines.stream()
                .map(ErpFundLedgerServiceImpl::signedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal signedAmount(LedgerLine line) {
        return DIRECTION_OUT.equals(line.getDirection())
                ? line.getAmount().negate() : line.getAmount();
    }

    private static boolean isBeforeOpeningDate(LocalDate bizDate, Long accountId,
                                               Map<Long, LocalDate> openingDateByAccount) {
        LocalDate openingDate = openingDateByAccount.get(accountId);
        return openingDate != null && bizDate != null && bizDate.isBefore(openingDate);
    }

    /**
     * 无业务发生时间的单据按业务日期 0 点排序，保证期初/转账/其他收支与业务单据的先后稳定。
     */
    private static LocalDateTime occurTimeOrStartOfDay(LocalDateTime occurTime, LocalDate bizDate) {
        if (occurTime != null) {
            return occurTime;
        }
        return bizDate != null ? bizDate.atStartOfDay() : null;
    }

    /**
     * ERP 付款单通过 erp_project_doc 关联项目：bizType + bizId => projectId。
     */
    private Map<String, Long> loadErpDocProjectMap(List<ErpFinancePaymentDO> payments) {
        Set<Long> bizIds = new HashSet<>();
        if (CollUtil.isNotEmpty(payments)) {
            bizIds.addAll(convertSet(payments, ErpFinancePaymentDO::getId));
        }
        if (bizIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<String> bizTypes = new HashSet<>(PAYMENT_DOC_TYPES);
        List<ErpProjectDocDO> docs = projectErpDocMapper.selectListByBizTypesAndBizIds(bizTypes, bizIds);
        Map<String, Long> projectMap = new HashMap<>();
        for (ErpProjectDocDO doc : docs) {
            if (doc.getProjectId() != null) {
                projectMap.putIfAbsent(erpDocKey(doc.getBizType(), doc.getBizId()), doc.getProjectId());
            }
        }
        return projectMap;
    }

    private static Long resolveErpDocProjectId(Map<String, Long> projectMap, Set<String> bizTypes,
                                               Long bizId) {
        if (bizId == null) {
            return null;
        }
        for (String bizType : bizTypes) {
            Long projectId = projectMap.get(erpDocKey(bizType, bizId));
            if (projectId != null) {
                return projectId;
            }
        }
        return null;
    }

    private static String erpDocKey(String bizType, Long bizId) {
        return bizType + "#" + bizId;
    }

    /**
     * 付款类型映射：SALARY→SALARY、REIMBURSE→REIMBURSE，其余→PROJECT_PAYMENT。
     */
    private static String resolvePaymentSourceType(String paymentType) {
        if (PaymentTypeEnum.SALARY.getType().equals(paymentType)) {
            return SOURCE_SALARY;
        }
        if (PaymentTypeEnum.REIMBURSE.getType().equals(paymentType)) {
            return SOURCE_REIMBURSE;
        }
        return SOURCE_PROJECT_PAYMENT;
    }

    private static String resolvePayeeCounterpartyType(String payeeType) {
        // 分包商的 payeeId 存的是供应商编号（付款表单也取供应商列表），按供应商解析名称
        if (PayeeTypeEnum.SUBCONTRACTOR.getType().equals(payeeType)) {
            return COUNTERPARTY_SUPPLIER;
        }
        for (PayeeTypeEnum payeeTypeEnum : PayeeTypeEnum.values()) {
            if (payeeTypeEnum.getType().equals(payeeType)) {
                return payeeType;
            }
        }
        return null;
    }

    /**
     * 施工付款按单头归集成功明细金额：失败单中已成功明细仍计入。
     */
    private Map<Long, BigDecimal> sumSuccessfulPaymentAmounts(List<ErpFinPaymentDO> payments) {
        if (CollUtil.isEmpty(payments)) {
            return Collections.emptyMap();
        }
        Set<Long> paymentIds = convertSet(payments, ErpFinPaymentDO::getId);
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListSuccessByPaymentIds(paymentIds);
        Map<Long, BigDecimal> amountByPayment = new HashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            amountByPayment.merge(item.getPaymentId(), nullToZero(item.getAmount()), BigDecimal::add);
        }
        return amountByPayment;
    }

    /**
     * 收支明细总账行（内部结构）
     */
    @Getter
    @Setter
    @Builder
    private static class LedgerLine {

        private String sourceType;
        private Long sourceId;
        private int lineNo;
        private String bizNo;
        private LocalDate bizDate;
        private LocalDateTime occurTime;
        private Long accountId;
        private String accountName;
        private String direction;
        private BigDecimal amount;
        private BigDecimal balance;
        private Long projectId;
        private String projectName;
        private String counterpartyName;
        private String counterpartyType;
        private Long counterpartyId;
        private String remark;
        private boolean internal;
        private int sourcePriority;

        String getSourceName() {
            return SOURCE_NAMES.getOrDefault(sourceType, sourceType);
        }

        String getLineKey() {
            return sourceType + ":" + sourceId + ":" + lineNo;
        }

    }

    @Override
    public FundAccountOpeningRespVO getAccountOpening(Long id) {
        return buildAccountOpeningRespVOList(Collections.singletonList(validateAccountOpeningExists(id))).get(0);
    }

    @Override
    public List<FundAccountOpeningRespVO> getAccountOpeningList(Long accountId) {
        List<ErpFinAccountOpeningDO> list;
        if (accountId != null) {
            ErpFinAccountOpeningDO opening = accountOpeningMapper.selectByAccountId(accountId);
            list = opening != null ? Collections.singletonList(opening) : Collections.emptyList();
        } else {
            list = accountOpeningMapper.selectListAll();
        }
        return buildAccountOpeningRespVOList(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveAccountOpening(FundAccountOpeningSaveReqVO saveReqVO) {
        // 1. 账户存在、余额非空
        erpAdapter.validateAccount(saveReqVO.getAccountId());
        if (saveReqVO.getOpeningBalance() == null) {
            throw exception(FIN_ACCOUNT_OPENING_BALANCE_INVALID);
        }
        BigDecimal openingBalance = saveReqVO.getOpeningBalance().setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 2. 按 accountId upsert，保证一个账户只有一条期初
        ErpFinAccountOpeningDO opening = accountOpeningMapper.selectByAccountId(saveReqVO.getAccountId());
        if (opening == null) {
            opening = BeanUtils.toBean(saveReqVO, ErpFinAccountOpeningDO.class);
            opening.setId(null);
            opening.setOpeningBalance(openingBalance);
            accountOpeningMapper.insert(opening);
        } else {
            opening.setOpeningDate(saveReqVO.getOpeningDate());
            opening.setOpeningBalance(openingBalance);
            opening.setRemark(saveReqVO.getRemark());
            accountOpeningMapper.updateById(opening);
        }
        return opening.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAccountOpening(Long id) {
        validateAccountOpeningExists(id);
        accountOpeningMapper.deleteById(id);
    }

    private ErpFinAccountOpeningDO validateAccountOpeningExists(Long id) {
        ErpFinAccountOpeningDO opening = accountOpeningMapper.selectById(id);
        if (opening == null) {
            throw exception(FIN_ACCOUNT_OPENING_NOT_EXISTS);
        }
        return opening;
    }

    private List<FundAccountOpeningRespVO> buildAccountOpeningRespVOList(List<ErpFinAccountOpeningDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpAccountDO> accountMap = erpAdapter.getAccountMap(
                convertSet(list, ErpFinAccountOpeningDO::getAccountId));
        return BeanUtils.toBean(list, FundAccountOpeningRespVO.class, vo -> {
            ErpAccountDO account = accountMap.get(vo.getAccountId());
            if (account != null) {
                vo.setAccountName(account.getName());
            }
        });
    }

    private BigDecimal sumSuccessfulPaymentAmount(List<ErpFinPaymentDO> payments) {
        if (CollUtil.isEmpty(payments)) {
            return zero();
        }
        Set<Long> paymentIds = convertSet(payments, ErpFinPaymentDO::getId);
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListSuccessByPaymentIds(paymentIds);
        return items.stream()
                .map(item -> nullToZero(item.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 汇总施工业务已过账 CASH 收款；Mapper 已过滤 status=10、settlement_type=CASH。
     */
    private static BigDecimal sumConstructionReceiptAmount(List<ErpFinOwnerReceiptDO> receipts) {
        if (CollUtil.isEmpty(receipts)) {
            return zero();
        }
        return receipts.stream()
                .map(receipt -> nullToZero(receipt.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal sumErpPaymentAmount(List<ErpFinancePaymentDO> payments) {
        return payments.stream()
                .map(payment -> nullToZero(payment.getPaymentPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
