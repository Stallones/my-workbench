package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectDocMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_BALANCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_LEDGER_DATE_RANGE_INVALID;

/**
 * erp 资金台账 Service 实现类
 *
 * ERP 收付款只统计 status=20（已审核）；erp 收款只统计已过账 CASH，erp 付款只统计 status=20（已过账）。
 * 项目筛选：ERP 单据通过 erp_project_doc 关联，erp 收付款直接按 project_id。
 */
@Service
@Validated
public class ErpFundLedgerServiceImpl implements ErpFundLedgerService {

    private static final int AMOUNT_SCALE = 6;
    private static final Set<String> RECEIPT_DOC_TYPES = Set.of(
            "RECEIPT", "FINANCE_RECEIPT", "ERP_FINANCE_RECEIPT");
    private static final Set<String> PAYMENT_DOC_TYPES = Set.of(
            "PAYMENT", "FINANCE_PAYMENT", "ERP_FINANCE_PAYMENT");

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
    private ErpMasterDataAdapter erpAdapter;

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
        LocalDate cumulativeBeginDate;
        Map<Long, LocalDate> openingDateByAccount = Collections.emptyMap();
        if (reqVO.getAccountId() != null) {
            opening = accountOpeningMapper.selectByAccountId(reqVO.getAccountId());
            respVO.setOpeningBalance(opening != null ? nullToZero(opening.getOpeningBalance()) : zero());
            respVO.setOpeningDate(opening != null ? opening.getOpeningDate() : null);
            ErpAccountDO account = erpAdapter.getAccount(reqVO.getAccountId());
            respVO.setAccountName(account != null ? account.getName() : null);
            // 余额从账户期初日期起算；没有期初则从最早流水起算
            cumulativeBeginDate = opening != null ? opening.getOpeningDate() : null;
        } else {
            List<ErpFinAccountOpeningDO> openings = accountOpeningMapper.selectListAll();
            respVO.setOpeningBalance(openings.stream()
                    .map(item -> nullToZero(item.getOpeningBalance()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
            // 全账户余额 = 各账户（期初 + 该账户期初日之后流水）之和，需按账户期初日分别过滤
            openingDateByAccount = convertMap(openings, ErpFinAccountOpeningDO::getAccountId,
                    ErpFinAccountOpeningDO::getOpeningDate);
            cumulativeBeginDate = null;
        }
        // 3. 查询区间内的发生额（用于展示）
        LocalDateTime beginTime = reqVO.getBeginDate() != null ? reqVO.getBeginDate().atStartOfDay() : null;
        LocalDateTime endTime = reqVO.getEndDate() != null
                ? reqVO.getEndDate().plusDays(1).atStartOfDay() : null;
        List<ErpFinanceReceiptDO> receipts = erpAdapter.getApprovedReceiptList(
                reqVO.getAccountId(), beginTime, endTime);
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
        Set<Long> receiptIds = convertSet(erpDocs, doc ->
                RECEIPT_DOC_TYPES.contains(doc.getBizType()) ? doc.getBizId() : null);
        Set<Long> paymentIds = convertSet(erpDocs, doc ->
                PAYMENT_DOC_TYPES.contains(doc.getBizType()) ? doc.getBizId() : null);
        if (reqVO.getProjectId() != null) {
            receipts = receipts.stream().filter(receipt -> receiptIds.contains(receipt.getId())).toList();
            erpPayments = erpPayments.stream().filter(payment -> paymentIds.contains(payment.getId())).toList();
        }
        respVO.setErpReceiptAmount(sumReceiptAmount(receipts));
        respVO.setErpPaymentAmount(sumErpPaymentAmount(erpPayments));
        respVO.setConstructionReceiptAmount(sumConstructionReceiptAmount(constructionReceipts));
        respVO.setConstructionPaymentAmount(sumSuccessfulPaymentAmount(constructionPayments));
        // 4. 余额口径：截至 endDate 的累计发生额（不是仅查询区间）；展示金额仍为区间发生额
        boolean cumulativeSameAsRange = Objects.equals(cumulativeBeginDate, reqVO.getBeginDate());
        List<ErpFinanceReceiptDO> cumulativeReceipts;
        List<ErpFinancePaymentDO> cumulativeErpPayments;
        List<ErpFinOwnerReceiptDO> cumulativeConstructionReceipts;
        List<ErpFinPaymentDO> cumulativeConstructionPayments;
        if (cumulativeSameAsRange) {
            cumulativeReceipts = receipts;
            cumulativeErpPayments = erpPayments;
            cumulativeConstructionReceipts = constructionReceipts;
            cumulativeConstructionPayments = constructionPayments;
        } else {
            LocalDateTime cumulativeBeginTime = cumulativeBeginDate != null
                    ? cumulativeBeginDate.atStartOfDay() : null;
            cumulativeReceipts = erpAdapter.getApprovedReceiptList(
                    reqVO.getAccountId(), cumulativeBeginTime, endTime);
            cumulativeErpPayments = erpAdapter.getApprovedPaymentList(
                    reqVO.getAccountId(), cumulativeBeginTime, endTime);
            cumulativeConstructionReceipts = ownerReceiptMapper.selectListForLedger(
                    reqVO.getAccountId(), reqVO.getProjectId(), cumulativeBeginDate, reqVO.getEndDate());
            cumulativeConstructionPayments = paymentMapper.selectListForLedger(
                    reqVO.getAccountId(), reqVO.getProjectId(), cumulativeBeginDate, reqVO.getEndDate());
            if (reqVO.getProjectId() != null) {
                cumulativeReceipts = cumulativeReceipts.stream()
                        .filter(receipt -> receiptIds.contains(receipt.getId())).toList();
                cumulativeErpPayments = cumulativeErpPayments.stream()
                        .filter(payment -> paymentIds.contains(payment.getId())).toList();
            }
        }
        // 4.1 全账户：剔除各账户期初日之前的流水，避免与已含该流水的期初余额重复计算
        if (reqVO.getAccountId() == null && !openingDateByAccount.isEmpty()) {
            cumulativeReceipts = filterByOpeningDate(cumulativeReceipts, openingDateByAccount,
                    ErpFinanceReceiptDO::getAccountId,
                    receipt -> receipt.getReceiptTime() != null ? receipt.getReceiptTime().toLocalDate() : null);
            cumulativeErpPayments = filterByOpeningDate(cumulativeErpPayments, openingDateByAccount,
                    ErpFinancePaymentDO::getAccountId,
                    payment -> payment.getPaymentTime() != null ? payment.getPaymentTime().toLocalDate() : null);
            cumulativeConstructionReceipts = filterByOpeningDate(cumulativeConstructionReceipts,
                    openingDateByAccount, ErpFinOwnerReceiptDO::getAccountId,
                    ErpFinOwnerReceiptDO::getReceiptDate);
            cumulativeConstructionPayments = filterByOpeningDate(cumulativeConstructionPayments, openingDateByAccount,
                    ErpFinPaymentDO::getAccountId, ErpFinPaymentDO::getPaymentDate);
        }
        // 5. 余额 = 期初 + 从期初日/最早流水到 endDate 的 ERP 收款 + 施工收款
        //          - ERP 付款 - 施工付款
        respVO.setBalance(nullToZero(respVO.getOpeningBalance())
                .add(sumReceiptAmount(cumulativeReceipts))
                .add(sumConstructionReceiptAmount(cumulativeConstructionReceipts))
                .subtract(sumErpPaymentAmount(cumulativeErpPayments))
                .subtract(sumSuccessfulPaymentAmount(cumulativeConstructionPayments))
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        return respVO;
    }

    /**
     * 全账户模式下按各账户期初日过滤流水：无期初的账户保留全部流水；
     * 有期初的账户只保留期初日（含）之后的流水，避免与期初余额重复。
     */
    private static <T> List<T> filterByOpeningDate(List<T> flows, Map<Long, LocalDate> openingDateByAccount,
                                                   Function<T, Long> accountIdGetter,
                                                   Function<T, LocalDate> dateGetter) {
        return flows.stream().filter(flow -> {
            LocalDate openingDate = openingDateByAccount.get(accountIdGetter.apply(flow));
            if (openingDate == null) {
                return true;
            }
            LocalDate flowDate = dateGetter.apply(flow);
            return flowDate == null || !flowDate.isBefore(openingDate);
        }).toList();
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

    private static BigDecimal sumReceiptAmount(List<ErpFinanceReceiptDO> receipts) {
        return receipts.stream()
                .map(receipt -> nullToZero(receipt.getReceiptPrice()))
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

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
