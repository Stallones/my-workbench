package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_BALANCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_LEDGER_DATE_RANGE_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFundLedgerServiceImpl} 的单元测试
 *
 * 覆盖：期初 + ERP 已审核收付 + erp 已过账付款的余额、项目筛选、期初 upsert 与校验。
 */
@ExtendWith(MockitoExtension.class)
class ErpFundLedgerServiceImplTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final LocalDate BEGIN_DATE = LocalDate.of(2026, 11, 1);
    private static final LocalDate END_DATE = LocalDate.of(2026, 11, 30);

    @Mock
    private ErpFinAccountOpeningMapper accountOpeningMapper;
    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpProjectDocMapper projectErpDocMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    @InjectMocks
    private ErpFundLedgerServiceImpl fundLedgerService;

    @Test
    void summary_openingPlusErpAndErpPayments() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("10000.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(receipt(1L, "5000.000000")));
        when(erpAdapter.getApprovedPaymentList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(erpPayment(2L, "2000.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(constructionPayment(3L, "1000.000000")));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 3L, "1000.000000", 10)));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getAccountName()).isEqualTo("基本户");
        assertThat(result.getOpeningBalance()).isEqualByComparingTo("10000.000000");
        assertThat(result.getErpReceiptAmount()).isEqualByComparingTo("5000.000000");
        assertThat(result.getErpPaymentAmount()).isEqualByComparingTo("2000.000000");
        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("12000.000000");
    }

    @Test
    void summary_projectFilter_usesErpDocMappingAndPaymentProject() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        reqVO.setProjectId(9L);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(projectErpDocMapper.selectListByProjectId(9L)).thenReturn(List.of(
                erpDoc("RECEIPT", 1L),
                erpDoc("PAYMENT", 2L)));
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(receipt(1L, "100.000000"), receipt(8L, "999.000000")));
        when(erpAdapter.getApprovedPaymentList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(erpPayment(2L, "50.000000"), erpPayment(7L, "888.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, 9L, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(constructionPayment(3L, "10.000000")));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 3L, "10.000000", 10)));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getErpReceiptAmount()).isEqualByComparingTo("100.000000");
        assertThat(result.getErpPaymentAmount()).isEqualByComparingTo("50.000000");
        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("10.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("40.000000");
    }

    @Test
    void summary_invalidDateRange_throws() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        reqVO.setBeginDate(END_DATE);
        reqVO.setEndDate(BEGIN_DATE);

        assertThatThrownBy(() -> fundLedgerService.getFundLedgerSummary(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_LEDGER_DATE_RANGE_INVALID.getCode());
        verifyNoInteractions(accountOpeningMapper, erpAdapter, paymentMapper);
    }

    @Test
    void saveAccountOpening_insert_whenAbsent() {
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(null);
        doAnswer(invocation -> {
            ErpFinAccountOpeningDO opening = invocation.getArgument(0);
            opening.setId(50L);
            return 1;
        }).when(accountOpeningMapper).insert(any(ErpFinAccountOpeningDO.class));

        Long id = fundLedgerService.saveAccountOpening(openingReq("10000.00"));

        assertThat(id).isEqualTo(50L);
        ArgumentCaptor<ErpFinAccountOpeningDO> captor =
                ArgumentCaptor.forClass(ErpFinAccountOpeningDO.class);
        verify(accountOpeningMapper).insert(captor.capture());
        assertThat(captor.getValue().getOpeningBalance()).isEqualByComparingTo("10000.000000");
        assertThat(captor.getValue().getOpeningDate()).isEqualTo(BEGIN_DATE);
        verify(erpAdapter).validateAccount(ACCOUNT_ID);
    }

    @Test
    void saveAccountOpening_update_whenExists() {
        ErpFinAccountOpeningDO existing = opening("100.000000");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(existing);

        Long id = fundLedgerService.saveAccountOpening(openingReq("200.00"));

        assertThat(id).isEqualTo(existing.getId());
        ArgumentCaptor<ErpFinAccountOpeningDO> captor =
                ArgumentCaptor.forClass(ErpFinAccountOpeningDO.class);
        verify(accountOpeningMapper).updateById(captor.capture());
        assertThat(captor.getValue().getOpeningBalance()).isEqualByComparingTo("200.000000");
        verify(accountOpeningMapper, never()).insert(any(ErpFinAccountOpeningDO.class));
    }

    @Test
    void saveAccountOpening_nullBalance_throws() {
        FundAccountOpeningSaveReqVO reqVO = openingReq("100.00");
        reqVO.setOpeningBalance(null);

        assertThatThrownBy(() -> fundLedgerService.saveAccountOpening(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_OPENING_BALANCE_INVALID.getCode());
        verify(accountOpeningMapper, never()).insert(any(ErpFinAccountOpeningDO.class));
    }

    @Test
    void deleteAccountOpening_notExists_throws() {
        when(accountOpeningMapper.selectById(50L)).thenReturn(null);

        assertThatThrownBy(() -> fundLedgerService.deleteAccountOpening(50L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_OPENING_NOT_EXISTS.getCode());
    }

    @Test
    void summary_balanceIncludesFlowsBetweenOpeningDateAndBeginDate() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        LocalDate openingDate = LocalDate.of(2026, 10, 1);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID))
                .thenReturn(opening("1000.000000", openingDate));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        // 查询区间内无收款
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        // 期初日到 endDate 的累计收款含 500
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, openingDate.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of(receipt(1L, "500.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getErpReceiptAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("1500.000000");
    }

    @Test
    void summary_failedHeaderCountsOnlySuccessfulItems() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        ErpFinPaymentDO failedPayment = constructionPayment(3L, "1000.000000");
        failedPayment.setStatus(30);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(failedPayment));
        // 单头失败，但其中一条明细成功 300；Mapper 只返回 status=10 明细
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 3L, "300.000000", 10)));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("300.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("-300.000000");
    }

    // ========== 构造辅助 ==========

    @Test
    void summary_allAccounts_excludesFlowsBeforeEachAccountOpeningDate() {
        LocalDate beginDate = LocalDate.of(2026, 1, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 1);
        FundLedgerSummaryReqVO reqVO = new FundLedgerSummaryReqVO();
        reqVO.setBeginDate(beginDate);
        reqVO.setEndDate(endDate);
        when(accountOpeningMapper.selectListAll()).thenReturn(List.of(
                opening(1L, "10000.000000", LocalDate.of(2026, 1, 1)),
                opening(2L, "5000.000000", LocalDate.of(2026, 2, 1))));
        LocalDateTime beginTime = beginDate.atStartOfDay();
        LocalDateTime endTime = endDate.plusDays(1).atStartOfDay();
        // 账户 B 的 1/15 收款发生在 B 的期初日 2/1 之前，已包含在 B 的 5000 期初余额中
        ErpFinanceReceiptDO preOpeningReceipt = receipt(10L, "3000.000000", 2L,
                LocalDate.of(2026, 1, 15).atStartOfDay());
        when(erpAdapter.getApprovedReceiptList(isNull(), eq(beginTime), eq(endTime)))
                .thenReturn(List.of(preOpeningReceipt));
        when(erpAdapter.getApprovedPaymentList(isNull(), eq(beginTime), eq(endTime)))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        when(erpAdapter.getApprovedReceiptList(isNull(), isNull(), eq(endTime)))
                .thenReturn(List.of(preOpeningReceipt));
        when(erpAdapter.getApprovedPaymentList(isNull(), isNull(), eq(endTime)))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getOpeningBalance()).isEqualByComparingTo("15000.000000");
        // 区间展示仍为该区间发生的流水
        assertThat(result.getErpReceiptAmount()).isEqualByComparingTo("3000.000000");
        // 余额不得把期初日前的流水重复叠加：15000，而不是 18000
        assertThat(result.getBalance()).isEqualByComparingTo("15000.000000");
    }

    @Test
    void summary_erpCashReceiptsRangeAndBalance() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("10000.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        when(erpAdapter.getApprovedPaymentList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        // Mapper 已过滤 status=10、settlement_type=CASH
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(erpReceipt(1L, ACCOUNT_ID, BEGIN_DATE, "3000.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("3000.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("13000.000000");
    }

    @Test
    void summary_erpReceiptCumulativeIncludesPeriodBeforeBeginDate() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        LocalDate openingDate = LocalDate.of(2026, 10, 1);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID))
                .thenReturn(opening("5000.000000", openingDate));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        when(erpAdapter.getApprovedReceiptList(ACCOUNT_ID, openingDate.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        when(erpAdapter.getApprovedPaymentList(ACCOUNT_ID, BEGIN_DATE.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        when(erpAdapter.getApprovedPaymentList(ACCOUNT_ID, openingDate.atStartOfDay(),
                END_DATE.plusDays(1).atStartOfDay())).thenReturn(List.of());
        // 区间内展示 1000，累计口径（期初日到 endDate）另有 3000
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(erpReceipt(1L, ACCOUNT_ID, BEGIN_DATE, "1000.000000")));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, openingDate, END_DATE))
                .thenReturn(List.of(erpReceipt(1L, ACCOUNT_ID, LocalDate.of(2026, 10, 20),
                        "4000.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("9000.000000");
    }

    @Test
    void summary_allAccounts_erpReceiptBeforeOpeningDateExcluded() {
        LocalDate beginDate = LocalDate.of(2026, 1, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 1);
        FundLedgerSummaryReqVO reqVO = new FundLedgerSummaryReqVO();
        reqVO.setBeginDate(beginDate);
        reqVO.setEndDate(endDate);
        when(accountOpeningMapper.selectListAll()).thenReturn(List.of(
                opening(1L, "10000.000000", LocalDate.of(2026, 1, 1)),
                opening(2L, "5000.000000", LocalDate.of(2026, 2, 1))));
        LocalDateTime endTime = endDate.plusDays(1).atStartOfDay();
        when(erpAdapter.getApprovedReceiptList(isNull(), eq(beginDate.atStartOfDay()), eq(endTime)))
                .thenReturn(List.of());
        when(erpAdapter.getApprovedReceiptList(isNull(), isNull(), eq(endTime)))
                .thenReturn(List.of());
        when(erpAdapter.getApprovedPaymentList(isNull(), eq(beginDate.atStartOfDay()), eq(endTime)))
                .thenReturn(List.of());
        when(erpAdapter.getApprovedPaymentList(isNull(), isNull(), eq(endTime)))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        // 账户 B 的 1/15 收款发生在 B 的期初日 2/1 之前，已包含在 B 的 5000 期初余额中
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of(
                        erpReceipt(10L, 2L, LocalDate.of(2026, 1, 15), "3000.000000"),
                        erpReceipt(11L, 1L, LocalDate.of(2026, 2, 10), "2000.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getOpeningBalance()).isEqualByComparingTo("15000.000000");
        // 余额只计期初日之后的 CASH 收款：15000 + 2000，而不是 15000 + 5000
        assertThat(result.getBalance()).isEqualByComparingTo("17000.000000");
    }

    private static FundLedgerSummaryReqVO summaryReq() {
        FundLedgerSummaryReqVO reqVO = new FundLedgerSummaryReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setBeginDate(BEGIN_DATE);
        reqVO.setEndDate(END_DATE);
        return reqVO;
    }

    private static FundAccountOpeningSaveReqVO openingReq(String balance) {
        FundAccountOpeningSaveReqVO reqVO = new FundAccountOpeningSaveReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setOpeningDate(BEGIN_DATE);
        reqVO.setOpeningBalance(new BigDecimal(balance));
        return reqVO;
    }

    private static ErpFinAccountOpeningDO opening(String balance) {
        return opening(balance, BEGIN_DATE);
    }

    private static ErpFinAccountOpeningDO opening(String balance, LocalDate openingDate) {
        return opening(ACCOUNT_ID, balance, openingDate);
    }

    private static ErpFinAccountOpeningDO opening(Long accountId, String balance, LocalDate openingDate) {
        return ErpFinAccountOpeningDO.builder()
                .id(50L)
                .accountId(accountId)
                .openingDate(openingDate)
                .openingBalance(new BigDecimal(balance))
                .build();
    }

    private static ErpAccountDO account() {
        return ErpAccountDO.builder().id(ACCOUNT_ID).name("基本户").status(0).build();
    }

    private static ErpFinanceReceiptDO receipt(Long id, String amount) {
        return ErpFinanceReceiptDO.builder().id(id).receiptPrice(new BigDecimal(amount)).build();
    }

    private static ErpFinanceReceiptDO receipt(Long id, String amount, Long accountId, LocalDateTime receiptTime) {
        return ErpFinanceReceiptDO.builder()
                .id(id)
                .receiptPrice(new BigDecimal(amount))
                .accountId(accountId)
                .receiptTime(receiptTime)
                .build();
    }

    private static ErpFinancePaymentDO erpPayment(Long id, String amount) {
        return ErpFinancePaymentDO.builder().id(id).paymentPrice(new BigDecimal(amount)).build();
    }

    private static ErpFinOwnerReceiptDO erpReceipt(Long id, Long accountId,
                                                               LocalDate receiptDate, String amount) {
        return ErpFinOwnerReceiptDO.builder()
                .id(id)
                .accountId(accountId)
                .receiptDate(receiptDate)
                .settlementType("CASH")
                .status(10)
                .amount(new BigDecimal(amount))
                .build();
    }

    private static ErpFinPaymentDO constructionPayment(Long id, String amount) {
        return ErpFinPaymentDO.builder()
                .id(id)
                .totalAmount(new BigDecimal(amount))
                .status(20)
                .build();
    }

    private static ErpFinPaymentItemDO paymentItem(Long id, Long paymentId,
                                                         String amount, Integer status) {
        return ErpFinPaymentItemDO.builder()
                .id(id)
                .paymentId(paymentId)
                .amount(new BigDecimal(amount))
                .status(status)
                .build();
    }

    private static ErpProjectDocDO erpDoc(String bizType, Long bizId) {
        return ErpProjectDocDO.builder().bizType(bizType).bizId(bizId).build();
    }

}
