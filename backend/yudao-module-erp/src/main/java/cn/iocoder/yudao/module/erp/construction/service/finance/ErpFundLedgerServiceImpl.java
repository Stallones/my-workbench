package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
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
import lombok.AllArgsConstructor;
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
 * 项目筛选：新统一付款优先按单头 project_id，其次按 erp_fin_payment_item_project 分摊；
 * 历史 erp_finance_payment 按付款明细反查采购入/退项目拆算，无明细回退 erp_project_doc，
 * 仍无归属的金额在汇总区单列「未归属项目历史采购付款」。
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
    private static final String SOURCE_MACHINE_PAYMENT = "MACHINE_PAYMENT";
    private static final String SOURCE_MEAL_PAYMENT = "MEAL_PAYMENT";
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

    /**
     * 付款分摊依据：精确归属 / 按源单明细净额占比固化 / 历史付款按明细 payment_price 拆算
     */
    private static final String ALLOCATION_BASIS_EXACT = "EXACT";
    private static final String ALLOCATION_BASIS_PROPORTIONAL = "PROPORTIONAL";
    private static final String ALLOCATION_BASIS_HISTORICAL_SPLIT = "HISTORICAL_SPLIT";
    /**
     * 跨项目付款分摊为负数时的净额抵扣展示：方向翻转、金额取绝对值，避免支出行出现负金额。
     */
    private static final String ALLOCATION_BASIS_NET_OFFSET = "NET_OFFSET";

    private static final Map<String, String> SOURCE_NAMES = Map.ofEntries(
            Map.entry(SOURCE_OPENING, "期初余额"),
            Map.entry(SOURCE_PURCHASE_PAYMENT, "采购付款"),
            Map.entry(SOURCE_PROJECT_RECEIPT, "项目收款"),
            Map.entry(SOURCE_SALARY, "工资付款"),
            Map.entry(SOURCE_REIMBURSE, "报销付款"),
            Map.entry(SOURCE_MACHINE_PAYMENT, "机械付款"),
            Map.entry(SOURCE_MEAL_PAYMENT, "餐费付款"),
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
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Resource
    private ErpFinancePaymentItemMapper financePaymentItemMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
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
        List<ErpFinAccountOpeningDO> openings;
        if (reqVO.getAccountId() != null) {
            opening = accountOpeningMapper.selectByAccountId(reqVO.getAccountId());
            openings = opening != null ? List.of(opening) : Collections.emptyList();
            respVO.setOpeningBalance(opening != null ? nullToZero(opening.getOpeningBalance()) : zero());
            respVO.setOpeningDate(opening != null ? opening.getOpeningDate() : null);
            ErpAccountDO account = erpAdapter.getAccount(reqVO.getAccountId());
            respVO.setAccountName(account != null ? account.getName() : null);
        } else {
            openings = accountOpeningMapper.selectListAll();
            respVO.setOpeningBalance(openings.stream()
                    .map(item -> nullToZero(item.getOpeningBalance()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        }
        // 2.1 期初日之前的流水已体现在期初余额中，展示金额必须同步剔除，否则与总账余额口径不一致
        Map<Long, LocalDate> openingDateByAccount = new HashMap<>();
        for (ErpFinAccountOpeningDO item : openings) {
            if (item.getAccountId() != null) {
                openingDateByAccount.put(item.getAccountId(), item.getOpeningDate());
            }
        }
        // 3. 查询区间内的发生额（用于展示）
        LocalDateTime beginTime = reqVO.getBeginDate() != null ? reqVO.getBeginDate().atStartOfDay() : null;
        LocalDateTime endTime = reqVO.getEndDate() != null
                ? reqVO.getEndDate().plusDays(1).atStartOfDay() : null;
        List<ErpFinancePaymentDO> erpPayments = erpAdapter.getApprovedPaymentList(
                reqVO.getAccountId(), beginTime, endTime).stream()
                .filter(payment -> !isBeforeOpeningDate(
                        payment.getPaymentTime() != null ? payment.getPaymentTime().toLocalDate() : null,
                        payment.getAccountId(), openingDateByAccount))
                .toList();
        List<ErpFinOwnerReceiptDO> constructionReceipts = ownerReceiptMapper.selectListForLedger(
                reqVO.getAccountId(), reqVO.getProjectId(), reqVO.getBeginDate(), reqVO.getEndDate())
                .stream()
                .filter(receipt -> !isBeforeOpeningDate(receipt.getReceiptDate(),
                        receipt.getAccountId(), openingDateByAccount))
                .toList();
        // 施工付款不再按单头 project_id 过滤：跨项目付款需通过分摊表归属到筛选项目
        List<ErpFinPaymentDO> constructionPayments = paymentMapper.selectListForLedger(
                reqVO.getAccountId(), null, reqVO.getBeginDate(), reqVO.getEndDate()).stream()
                .filter(payment -> !isBeforeOpeningDate(payment.getPaymentDate(),
                        payment.getAccountId(), openingDateByAccount))
                .toList();
        ErpPaymentAmounts erpPaymentAmounts = resolveErpPaymentAmounts(
                erpPayments, reqVO.getProjectId());
        respVO.setErpPaymentAmount(erpPaymentAmounts.getAmount());
        respVO.setUnattributedHistoricalPaymentAmount(erpPaymentAmounts.getUnattributedAmount());
        respVO.setConstructionReceiptAmount(sumConstructionReceiptAmount(constructionReceipts));
        respVO.setConstructionPaymentAmount(resolveConstructionPaymentAmount(
                constructionPayments, reqVO.getProjectId()));
        // 4. 余额统一由总账行计算：与 /page、/account-balances 使用同一批资金来源
        //    （含转账与其他收支，按期初日期/endDate 截断）；项目筛选只影响上方展示金额，不影响余额。
        respVO.setBalance(normalizeAmount(
                sumSignedAmount(buildLedgerLines(reqVO.getAccountId(), reqVO.getEndDate(), null))));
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
        List<LedgerLine> lines = buildLedgerLines(pageReqVO.getAccountId(), pageReqVO.getEndDate(),
                pageReqVO.getProjectId());
        lines.sort(LEDGER_ORDER);
        Map<Long, BigDecimal> closingBalanceByAccount = applyRunningBalance(lines);
        resolveLineNames(lines);
        // 3. 展示过滤：项目/方向/来源/关键字只影响展示行与本期合计，不影响账户余额
        List<LedgerLine> displayLines = lines.stream()
                .filter(line -> matchesDisplayFilter(line, pageReqVO))
                .toList();
        // 3.1 项目筛选：仅按分摊归属命中的行，展示金额收敛为本项目分摊额（余额仍为全账真实余额）
        displayLines = applyProjectAllocatedAmount(displayLines, pageReqVO.getProjectId());
        resolveMissingProjectNames(displayLines);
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
        // 4.1 项目筛选：历史采购付款未归属部分单列，避免静默遗漏
        if (pageReqVO.getProjectId() != null) {
            respVO.setUnattributedHistoricalPaymentAmount(
                    sumUnattributedHistoricalPaymentAmount(lines, pageReqVO));
        }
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
        List<LedgerLine> lines = buildLedgerLines(accountId, null, null);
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
            balance.setAccountType(account != null ? account.getAccountType() : null);
            balance.setHolderName(account != null ? account.getHolderName() : null);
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
     *
     * @param projectIdFilter 项目筛选，非空时为新付款加载分摊表金额、为历史采购付款按明细拆算项目归属；
     *                        为空时保持单头一行、不产生额外查询
     */
    private List<LedgerLine> buildLedgerLines(Long accountId, LocalDate endDate, Long projectIdFilter) {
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
        // 历史采购付款按明细反查原采购入/退项目并按 payment_price 拆算；无明细回退手工归属。
        // 单项目且全额归属时在未筛选视图展示项目；跨项目/部分未归属保持 projectId=null，由筛选视图按分摊行展示。
        HistoricalPaymentAttribution historicalAttribution =
                resolveHistoricalPaymentAttribution(erpPayments, erpDocProjectMap);
        for (ErpFinancePaymentDO payment : erpPayments) {
            LocalDate bizDate = payment.getPaymentTime() != null
                    ? payment.getPaymentTime().toLocalDate() : null;
            if (isBeforeOpeningDate(bizDate, payment.getAccountId(), openingDateByAccount)) {
                continue;
            }
            LedgerLine line = LedgerLine.builder()
                    .sourceType(SOURCE_PURCHASE_PAYMENT)
                    .sourceId(payment.getId())
                    .lineNo(1)
                    .bizNo(payment.getNo())
                    .bizDate(bizDate)
                    .occurTime(occurTimeOrStartOfDay(payment.getPaymentTime(), bizDate))
                    .accountId(payment.getAccountId())
                    .direction(DIRECTION_OUT)
                    .amount(normalizeAmount(payment.getPaymentPrice()))
                    .projectId(historicalAttribution.fullyAttributedProject(payment.getId(),
                            payment.getPaymentPrice()))
                    .counterpartyType(COUNTERPARTY_SUPPLIER)
                    .counterpartyId(payment.getSupplierId())
                    .remark(payment.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_BUSINESS)
                    .build();
            if (projectIdFilter != null) {
                BigDecimal allocatedAmount = historicalAttribution.amountFor(
                        payment.getId(), projectIdFilter);
                if (allocatedAmount.signum() != 0) {
                    line.setProjectAllocatedAmount(allocatedAmount);
                    line.setAllocationBasis(ALLOCATION_BASIS_HISTORICAL_SPLIT);
                    line.setProjectAllocationEstimated(false);
                }
            }
            BigDecimal unattributedAmount = historicalAttribution.unattributedAmountFor(payment.getId());
            if (unattributedAmount.signum() != 0) {
                line.setHistoricalUnattributedAmount(unattributedAmount);
            }
            lines.add(line);
        }
        // 3. 施工已过账 CASH 收款（Mapper 已过滤 status=10、settlement_type=CASH）
        List<ErpFinOwnerReceiptDO> constructionReceipts =
                ownerReceiptMapper.selectListForLedger(accountId, null, null, endDate);
        for (ErpFinOwnerReceiptDO receipt : constructionReceipts) {
            if (isBeforeOpeningDate(receipt.getReceiptDate(), receipt.getAccountId(),
                    openingDateByAccount)) {
                continue;
            }
            // 资金流水只认银行实收净额；历史数据未回填时退回毛额，全额扣抵（净额 0）不生成流入行
            BigDecimal netCashAmount = normalizeAmount(receipt.getNetCashAmount() != null
                    ? receipt.getNetCashAmount() : receipt.getAmount());
            if (netCashAmount.signum() <= 0) {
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
                    .amount(netCashAmount)
                    .projectId(receipt.getProjectId())
                    .counterpartyType(COUNTERPARTY_CUSTOMER)
                    .counterpartyId(receipt.getCustomerId())
                    .remark(receipt.getRemark())
                    .internal(false)
                    .sourcePriority(SOURCE_PRIORITY_BUSINESS)
                    .build());
        }
        // 4. 施工已过账/部分失败付款：无项目筛选时单头一行；项目筛选时优先单头 project_id，
        //    否则读取 erp_fin_payment_item_project 中该项目的 EXACT/PROPORTIONAL 分摊金额。
        List<ErpFinPaymentDO> constructionPayments =
                paymentMapper.selectListForLedger(accountId, null, null, endDate);
        Map<Long, BigDecimal> successfulAmountByPayment =
                sumSuccessfulPaymentAmounts(constructionPayments);
        Map<Long, ProjectAllocation> constructionPaymentAllocations = projectIdFilter != null
                ? loadPaymentItemProjectAllocations(projectIdFilter) : Collections.emptyMap();
        for (ErpFinPaymentDO payment : constructionPayments) {
            BigDecimal amount = successfulAmountByPayment.get(payment.getId());
            if (amount == null || amount.signum() <= 0) {
                continue;
            }
            if (isBeforeOpeningDate(payment.getPaymentDate(), payment.getAccountId(),
                    openingDateByAccount)) {
                continue;
            }
            LedgerLine line = LedgerLine.builder()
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
                    .build();
            ProjectAllocation allocation = constructionPaymentAllocations.get(payment.getId());
            if (projectIdFilter != null && allocation != null
                    && !Objects.equals(projectIdFilter, payment.getProjectId())) {
                line.setProjectAllocatedAmount(allocation.getAmount());
                line.setAllocationBasis(allocation.getAllocationBasis());
                line.setProjectAllocationEstimated(allocation.isEstimated());
            }
            lines.add(line);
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
                    .includeInCost(entry.getIncludeInCost())
                    .costType(entry.getCostType())
                    .bizType(entry.getBizType())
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
        if (reqVO.getProjectId() != null
                && !Objects.equals(reqVO.getProjectId(), line.getProjectId())
                && line.getProjectAllocatedAmount() == null) {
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

    /**
     * 项目筛选：仅命中该项目的分摊归属行，展示金额收敛为本项目分摊额；
     * 行余额与总账期末余额已在全量流水上计算，保持 D-027「Running Balance 不断裂」铁律。
     */
    private static List<LedgerLine> applyProjectAllocatedAmount(List<LedgerLine> lines, Long projectId) {
        if (projectId == null || CollUtil.isEmpty(lines)) {
            return lines;
        }
        List<LedgerLine> result = new ArrayList<>(lines.size());
        for (LedgerLine line : lines) {
            if (line.getProjectAllocatedAmount() == null
                    || Objects.equals(projectId, line.getProjectId())) {
                result.add(line);
                continue;
            }
            // 单头项目与筛选项目不一致，但存在分摊归属：复制一行并替换为本项目分摊金额。
            // 负数分摊（跨项目退货/调整抵扣）必须翻转方向并取绝对值，否则支出金额为负、
            // 本期收支合计与筛选项目净额都会反向。
            BigDecimal allocatedAmount = line.getProjectAllocatedAmount();
            boolean netOffset = allocatedAmount.signum() < 0;
            String direction = netOffset
                    ? (DIRECTION_OUT.equals(line.getDirection()) ? DIRECTION_IN : DIRECTION_OUT)
                    : line.getDirection();
            result.add(LedgerLine.builder()
                    .sourceType(line.getSourceType())
                    .sourceId(line.getSourceId())
                    .lineNo(line.getLineNo())
                    .bizNo(line.getBizNo())
                    .bizDate(line.getBizDate())
                    .occurTime(line.getOccurTime())
                    .accountId(line.getAccountId())
                    .accountName(line.getAccountName())
                    .direction(direction)
                    .amount(netOffset ? allocatedAmount.abs() : allocatedAmount)
                    .balance(line.getBalance())
                    .projectId(projectId)
                    .counterpartyName(line.getCounterpartyName())
                    .counterpartyType(line.getCounterpartyType())
                    .counterpartyId(line.getCounterpartyId())
                    .remark(line.getRemark())
                    .internal(line.isInternal())
                    .sourcePriority(line.getSourcePriority())
                    .projectAllocatedAmount(allocatedAmount)
                    .allocationBasis(netOffset ? ALLOCATION_BASIS_NET_OFFSET : line.getAllocationBasis())
                    .projectAllocationEstimated(line.isProjectAllocationEstimated())
                    .includeInCost(line.getIncludeInCost())
                    .costType(line.getCostType())
                    .bizType(line.getBizType())
                    .historicalUnattributedAmount(line.getHistoricalUnattributedAmount())
                    .build());
        }
        return result;
    }

    /**
     * 为项目分摊复制行补齐项目名称。
     */
    private void resolveMissingProjectNames(List<LedgerLine> lines) {
        Set<Long> projectIds = new LinkedHashSet<>();
        for (LedgerLine line : lines) {
            if (line.getProjectId() != null && line.getProjectName() == null) {
                projectIds.add(line.getProjectId());
            }
        }
        if (projectIds.isEmpty()) {
            return;
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(projectIds), ErpProjectDO::getId);
        for (LedgerLine line : lines) {
            ErpProjectDO project = projectMap.get(line.getProjectId());
            if (project != null) {
                line.setProjectName(project.getName());
            }
        }
    }

    /**
     * 历史 ERP 采购付款项目归属汇总：项目筛选时有值，未归属部分单列。
     */
    private ErpPaymentAmounts resolveErpPaymentAmounts(List<ErpFinancePaymentDO> payments, Long projectId) {
        if (CollUtil.isEmpty(payments)) {
            return new ErpPaymentAmounts(zero(), zero());
        }
        if (projectId == null) {
            return new ErpPaymentAmounts(sumErpPaymentAmount(payments), zero());
        }
        Map<String, Long> erpDocProjectMap = loadErpDocProjectMap(payments);
        HistoricalPaymentAttribution attribution =
                resolveHistoricalPaymentAttribution(payments, erpDocProjectMap);
        BigDecimal amount = zero();
        BigDecimal unattributedAmount = zero();
        for (ErpFinancePaymentDO payment : payments) {
            amount = amount.add(attribution.amountFor(payment.getId(), projectId));
            unattributedAmount = unattributedAmount.add(
                    attribution.unattributedAmountFor(payment.getId()));
        }
        return new ErpPaymentAmounts(normalizeAmount(amount), normalizeAmount(unattributedAmount));
    }

    /**
     * 新统一付款按项目筛选：优先单头 project_id，否则取 erp_fin_payment_item_project 的项目分摊金额。
     */
    private BigDecimal resolveConstructionPaymentAmount(List<ErpFinPaymentDO> payments, Long projectId) {
        if (CollUtil.isEmpty(payments)) {
            return zero();
        }
        Map<Long, BigDecimal> successfulAmountByPayment = sumSuccessfulPaymentAmounts(payments);
        if (projectId == null) {
            return normalizeAmount(successfulAmountByPayment.values().stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        Map<Long, ProjectAllocation> allocations = loadPaymentItemProjectAllocations(projectId);
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (ErpFinPaymentDO payment : payments) {
            BigDecimal cashAmount = successfulAmountByPayment.get(payment.getId());
            if (cashAmount == null || cashAmount.signum() <= 0) {
                continue;
            }
            if (projectId.equals(payment.getProjectId())) {
                totalAmount = totalAmount.add(cashAmount);
                continue;
            }
            ProjectAllocation allocation = allocations.get(payment.getId());
            if (allocation != null) {
                totalAmount = totalAmount.add(allocation.getAmount());
            }
        }
        return normalizeAmount(totalAmount);
    }

    /**
     * 读取指定项目的付款分摊行，按付款单归集金额并标记是否存在按比例分摊。
     */
    private Map<Long, ProjectAllocation> loadPaymentItemProjectAllocations(Long projectId) {
        if (projectId == null) {
            return Collections.emptyMap();
        }
        List<ErpFinPaymentItemProjectDO> allocations =
                paymentItemProjectMapper.selectListByProjectId(projectId);
        if (CollUtil.isEmpty(allocations)) {
            return Collections.emptyMap();
        }
        Map<Long, BigDecimal> amountByPayment = new HashMap<>();
        Map<Long, Boolean> proportionalByPayment = new HashMap<>();
        for (ErpFinPaymentItemProjectDO allocation : allocations) {
            if (allocation.getPaymentId() == null) {
                continue;
            }
            amountByPayment.merge(allocation.getPaymentId(),
                    normalizeAmount(allocation.getAmount()), BigDecimal::add);
            proportionalByPayment.merge(allocation.getPaymentId(),
                    ALLOCATION_BASIS_PROPORTIONAL.equals(allocation.getAllocationBasis()),
                    Boolean::logicalOr);
        }
        Map<Long, ProjectAllocation> result = new HashMap<>(amountByPayment.size());
        for (Map.Entry<Long, BigDecimal> entry : amountByPayment.entrySet()) {
            if (entry.getValue().signum() == 0) {
                continue;
            }
            boolean estimated = Boolean.TRUE.equals(proportionalByPayment.get(entry.getKey()));
            result.put(entry.getKey(), new ProjectAllocation(entry.getValue(),
                    estimated ? ALLOCATION_BASIS_PROPORTIONAL : ALLOCATION_BASIS_EXACT, estimated));
        }
        return result;
    }

    /**
     * 历史 erp_finance_payment(status=20) 项目归属：
     * ① 付款明细 biz_type=PURCHASE_IN/PURCHASE_RETURN 反查原采购入/退单 project_id，按明细 payment_price 拆算；
     * ② 无明细关联或原单无项目时回退 erp_project_doc 手工归属；
     * ③ 仍无归属的金额保留为未归属，汇总区单列「未归属项目历史采购付款」。
     */
    private HistoricalPaymentAttribution resolveHistoricalPaymentAttribution(
            List<ErpFinancePaymentDO> payments, Map<String, Long> manualDocProjectMap) {
        if (CollUtil.isEmpty(payments)) {
            return HistoricalPaymentAttribution.empty();
        }
        Set<Long> paymentIds = convertSet(payments, ErpFinancePaymentDO::getId);
        List<ErpFinancePaymentItemDO> items =
                financePaymentItemMapper.selectListByPaymentIds(paymentIds);
        Map<Long, List<ErpFinancePaymentItemDO>> itemsByPayment = new HashMap<>();
        Set<Long> purchaseInIds = new HashSet<>();
        Set<Long> purchaseReturnIds = new HashSet<>();
        if (CollUtil.isNotEmpty(items)) {
            for (ErpFinancePaymentItemDO item : items) {
                if (item.getPaymentId() == null) {
                    continue;
                }
                itemsByPayment.computeIfAbsent(item.getPaymentId(), key -> new ArrayList<>()).add(item);
                if (item.getBizId() == null) {
                    continue;
                }
                if (ErpBizTypeEnum.PURCHASE_IN.getType().equals(item.getBizType())) {
                    purchaseInIds.add(item.getBizId());
                } else if (ErpBizTypeEnum.PURCHASE_RETURN.getType().equals(item.getBizType())) {
                    purchaseReturnIds.add(item.getBizId());
                }
            }
        }
        Map<Long, Long> purchaseInProjectMap = new HashMap<>();
        if (!purchaseInIds.isEmpty()) {
            for (ErpPurchaseInDO purchaseIn : purchaseInMapper.selectByIds(purchaseInIds)) {
                purchaseInProjectMap.put(purchaseIn.getId(), purchaseIn.getProjectId());
            }
        }
        Map<Long, Long> purchaseReturnProjectMap = new HashMap<>();
        if (!purchaseReturnIds.isEmpty()) {
            for (ErpPurchaseReturnDO purchaseReturn : purchaseReturnMapper.selectByIds(purchaseReturnIds)) {
                purchaseReturnProjectMap.put(purchaseReturn.getId(), purchaseReturn.getProjectId());
            }
        }
        Map<Long, Map<Long, BigDecimal>> amountByPaymentProject = new HashMap<>();
        Map<Long, BigDecimal> unattributedAmountByPayment = new HashMap<>();
        for (ErpFinancePaymentDO payment : payments) {
            List<ErpFinancePaymentItemDO> paymentItems =
                    itemsByPayment.getOrDefault(payment.getId(), Collections.emptyList());
            Map<Long, BigDecimal> amountByProject = new HashMap<>();
            BigDecimal unresolvedAmount = BigDecimal.ZERO;
            BigDecimal itemAmountSum = BigDecimal.ZERO;
            for (ErpFinancePaymentItemDO item : paymentItems) {
                BigDecimal itemAmount = normalizeAmount(item.getPaymentPrice());
                itemAmountSum = itemAmountSum.add(itemAmount);
                Long projectId = null;
                if (ErpBizTypeEnum.PURCHASE_IN.getType().equals(item.getBizType())) {
                    projectId = purchaseInProjectMap.get(item.getBizId());
                } else if (ErpBizTypeEnum.PURCHASE_RETURN.getType().equals(item.getBizType())) {
                    projectId = purchaseReturnProjectMap.get(item.getBizId());
                }
                if (projectId != null) {
                    amountByProject.merge(projectId, itemAmount, BigDecimal::add);
                } else {
                    unresolvedAmount = unresolvedAmount.add(itemAmount);
                }
            }
            // 单头金额与明细金额的差额同样视为未归属部分，避免总额静默丢失
            BigDecimal remainderAmount = normalizeAmount(payment.getPaymentPrice())
                    .subtract(itemAmountSum);
            if (remainderAmount.signum() > 0) {
                unresolvedAmount = unresolvedAmount.add(remainderAmount);
            }
            // 无明细关联或原单无项目：回退 erp_project_doc 手工归属
            if (unresolvedAmount.signum() > 0) {
                Long manualProjectId = resolveErpDocProjectId(
                        manualDocProjectMap, PAYMENT_DOC_TYPES, payment.getId());
                if (manualProjectId != null) {
                    amountByProject.merge(manualProjectId, unresolvedAmount, BigDecimal::add);
                    unresolvedAmount = BigDecimal.ZERO;
                }
            }
            amountByProject.entrySet().removeIf(entry -> entry.getValue().signum() == 0);
            if (!amountByProject.isEmpty()) {
                amountByPaymentProject.put(payment.getId(), amountByProject);
            }
            if (unresolvedAmount.signum() > 0) {
                unattributedAmountByPayment.put(payment.getId(), normalizeAmount(unresolvedAmount));
            }
        }
        return new HistoricalPaymentAttribution(amountByPaymentProject, unattributedAmountByPayment);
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
            vo.setAllocationBasis(line.getAllocationBasis());
            vo.setProjectAllocationEstimated(line.isProjectAllocationEstimated());
            vo.setIncludeInCost(line.getIncludeInCost());
            vo.setCostType(line.getCostType());
            vo.setBizType(line.getBizType());
            vo.setCounterpartyName(line.getCounterpartyName());
            vo.setRemark(line.getRemark());
            vo.setInternal(line.isInternal());
            vo.setLineNo(line.getLineNo());
            list.add(vo);
        }
        return list;
    }

    /**
     * 汇总查询区间内（beginDate~endDate）历史采购付款的未归属金额。
     */
    private static BigDecimal sumUnattributedHistoricalPaymentAmount(List<LedgerLine> lines,
                                                                      FundLedgerLinePageReqVO reqVO) {
        return normalizeAmount(lines.stream()
                .filter(line -> SOURCE_PURCHASE_PAYMENT.equals(line.getSourceType()))
                .filter(line -> line.getHistoricalUnattributedAmount() != null)
                .filter(line -> reqVO.getBeginDate() == null
                        || (line.getBizDate() != null && !line.getBizDate().isBefore(reqVO.getBeginDate())))
                .filter(line -> reqVO.getEndDate() == null
                        || (line.getBizDate() != null && !line.getBizDate().isAfter(reqVO.getEndDate())))
                .map(LedgerLine::getHistoricalUnattributedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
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
     * 付款类型映射：SALARY→SALARY、REIMBURSE→REIMBURSE、PURCHASE→PURCHASE_PAYMENT、
     * MACHINE→MACHINE_PAYMENT，其余（TAX/OTHER/历史类型）→PROJECT_PAYMENT。
     */
    private static String resolvePaymentSourceType(String paymentType) {
        if (PaymentTypeEnum.SALARY.getType().equals(paymentType)) {
            return SOURCE_SALARY;
        }
        if (PaymentTypeEnum.REIMBURSE.getType().equals(paymentType)) {
            return SOURCE_REIMBURSE;
        }
        if (PaymentTypeEnum.PURCHASE.getType().equals(paymentType)) {
            return SOURCE_PURCHASE_PAYMENT;
        }
        if (PaymentTypeEnum.MACHINE.getType().equals(paymentType)) {
            return SOURCE_MACHINE_PAYMENT;
        }
        if (PaymentTypeEnum.MEAL.getType().equals(paymentType)) {
            return SOURCE_MEAL_PAYMENT;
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
        /**
         * 项目筛选命中的分摊金额；非空表示该行通过 erp_fin_payment_item_project / 历史明细拆算归属到筛选项目
         */
        private BigDecimal projectAllocatedAmount;
        /**
         * 分摊依据：EXACT / PROPORTIONAL / HISTORICAL_SPLIT
         */
        private String allocationBasis;
        /**
         * 是否为按比例估算的项目分摊金额
         */
        private boolean projectAllocationEstimated;
        /**
         * 其他收支：是否计入项目成本
         */
        private Boolean includeInCost;
        /**
         * 其他收支：计入成本的类型
         */
        private String costType;
        /**
         * 其他收支：关联业务类型
         */
        private String bizType;
        /**
         * 历史采购付款中无法归属到任何项目的金额（仅历史付款行）
         */
        private BigDecimal historicalUnattributedAmount;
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

    /**
     * 单个付款单在指定筛选项目下的分摊金额与依据。
     */
    @Getter
    @AllArgsConstructor
    private static class ProjectAllocation {

        private final BigDecimal amount;
        private final String allocationBasis;
        private final boolean estimated;

    }

    /**
     * 历史 ERP 采购付款的项目归属结果。
     */
    @Getter
    private static class HistoricalPaymentAttribution {

        private final Map<Long, Map<Long, BigDecimal>> amountByPaymentProject;
        private final Map<Long, BigDecimal> unattributedAmountByPayment;

        private HistoricalPaymentAttribution(Map<Long, Map<Long, BigDecimal>> amountByPaymentProject,
                                             Map<Long, BigDecimal> unattributedAmountByPayment) {
            this.amountByPaymentProject = amountByPaymentProject;
            this.unattributedAmountByPayment = unattributedAmountByPayment;
        }

        static HistoricalPaymentAttribution empty() {
            return new HistoricalPaymentAttribution(Collections.emptyMap(), Collections.emptyMap());
        }

        BigDecimal amountFor(Long paymentId, Long projectId) {
            Map<Long, BigDecimal> amountByProject = amountByPaymentProject.get(paymentId);
            if (amountByProject == null || projectId == null) {
                return BigDecimal.ZERO;
            }
            return amountByProject.getOrDefault(projectId, BigDecimal.ZERO);
        }

        /**
         * 单项目且全额归属时返回该项目，供未筛选视图展示；跨项目或存在未归属部分返回 null。
         */
        Long fullyAttributedProject(Long paymentId, BigDecimal paymentAmount) {
            Map<Long, BigDecimal> amountByProject = amountByPaymentProject.get(paymentId);
            if (amountByProject == null || amountByProject.size() != 1
                    || unattributedAmountByPayment.getOrDefault(paymentId, BigDecimal.ZERO).signum() != 0) {
                return null;
            }
            Map.Entry<Long, BigDecimal> entry = amountByProject.entrySet().iterator().next();
            return normalizeAmount(entry.getValue()).compareTo(normalizeAmount(paymentAmount)) == 0
                    ? entry.getKey() : null;
        }

        BigDecimal unattributedAmountFor(Long paymentId) {
            return unattributedAmountByPayment.getOrDefault(paymentId, BigDecimal.ZERO);
        }

    }

    /**
     * 历史 ERP 采购付款按项目汇总结果。
     */
    @Getter
    @AllArgsConstructor
    private static class ErpPaymentAmounts {

        private final BigDecimal amount;
        private final BigDecimal unattributedAmount;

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

    /**
     * 汇总施工业务已过账 CASH 收款的银行实收净额；Mapper 已过滤 status=10、settlement_type=CASH。
     */
    private static BigDecimal sumConstructionReceiptAmount(List<ErpFinOwnerReceiptDO> receipts) {
        if (CollUtil.isEmpty(receipts)) {
            return zero();
        }
        return receipts.stream()
                .map(receipt -> nullToZero(receipt.getNetCashAmount() != null
                        ? receipt.getNetCashAmount() : receipt.getAmount()))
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
