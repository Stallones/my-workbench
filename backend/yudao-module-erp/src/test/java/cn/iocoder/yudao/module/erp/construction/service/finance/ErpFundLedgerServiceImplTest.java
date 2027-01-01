package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountBalanceRespVO;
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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyKey;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyResolver;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_BALANCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_OPENING_DATE_AFTER_POSTED_FLOWS;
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
 * 销售退出后旧销售收款不再进入资金总账：覆盖期初 + ERP 采购付款 +
 * 施工 CASH 收款/付款 + 转账 + 其他收支的余额与项目筛选。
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
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Mock
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Mock
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private CounterpartyResolver counterpartyResolver;

    @InjectMocks
    private ErpFundLedgerServiceImpl fundLedgerService;

    @Test
    void summary_openingPlusConstructionReceiptAndPayment() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("10000.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        ErpFinOwnerReceiptDO constructionReceipt = ownerReceipt(3L, ACCOUNT_ID,
                BEGIN_DATE, "3000.000000");
        ErpFinPaymentDO constructionPayment = constructionPayment(4L, "FK001",
                LocalDate.of(2026, 11, 10), "1000.000000", "OTHER");
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(constructionReceipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(constructionPayment));
        // 余额由总账行计算：需返回截至 endDate 的全历史流水
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(constructionReceipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(constructionPayment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 4L, "1000.000000", 10)));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getAccountName()).isEqualTo("基本户");
        assertThat(result.getOpeningBalance()).isEqualByComparingTo("10000.000000");
        assertThat(result.getErpPaymentAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getUnattributedHistoricalPaymentAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("3000.000000");
        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("12000.000000");
    }

    @Test
    void summary_newPaymentProjectFilter_usesAllocationTable() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        reqVO.setProjectId(9L);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, 9L, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO payment = constructionPayment(20L, "FK-PUR",
                LocalDate.of(2026, 11, 12), "500.000000", PaymentTypeEnum.PURCHASE.getType());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 20L, "500.000000", 10)));
        when(paymentItemProjectMapper.selectListByProjectId(9L)).thenReturn(List.of(
                paymentItemProject(20L, 1L, 9L, "300.000000", "PROPORTIONAL")));
        // 余额按全账计算
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(payment));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("300.000000");
        // Running Balance 仍按全账：未归属项目部分不得从余额中消失
        assertThat(result.getBalance()).isEqualByComparingTo("-500.000000");
    }

    @Test
    void ledgerPage_mapsPurchaseAndMachinePaymentTypes() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setProjectId(null);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO purchasePayment = constructionPayment(21L, "FK-PUR",
                LocalDate.of(2026, 11, 10), "100.000000", PaymentTypeEnum.PURCHASE.getType());
        ErpFinPaymentDO machinePayment = constructionPayment(22L, "FK-MAC",
                LocalDate.of(2026, 11, 11), "50.000000", PaymentTypeEnum.MACHINE.getType());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(purchasePayment, machinePayment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection())).thenReturn(List.of(
                paymentItem(1L, 21L, "100.000000", 10),
                paymentItem(2L, 22L, "50.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getSourceType)
                .containsExactly("OPENING", "PURCHASE_PAYMENT", "MACHINE_PAYMENT");
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getSourceName)
                .containsExactly("期初余额", "采购付款", "机械付款");
        assertThat(result.getEndBalance()).isEqualByComparingTo("-150.000000");
    }

    @Test
    void ledgerPage_projectFilter_usesAllocationAndMarksProportional() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setProjectId(9L);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO payment = constructionPayment(23L, "FK-RB",
                LocalDate.of(2026, 11, 10), "500.000000", PaymentTypeEnum.REIMBURSE.getType());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 23L, "500.000000", 10)));
        when(paymentItemProjectMapper.selectListByProjectId(9L)).thenReturn(List.of(
                paymentItemProject(23L, 1L, 9L, "300.000000", "PROPORTIONAL")));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(project(9L, "项目A")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(1);
        FundLedgerLineRespVO line = result.getList().get(0);
        assertThat(line.getSourceType()).isEqualTo("REIMBURSE");
        assertThat(line.getProjectId()).isEqualTo(9L);
        assertThat(line.getProjectName()).isEqualTo("项目A");
        assertThat(line.getAmount()).isEqualByComparingTo("300.000000");
        assertThat(line.getAllocationBasis()).isEqualTo("PROPORTIONAL");
        assertThat(line.getProjectAllocationEstimated()).isTrue();
        // 全账余额仍为 500 支出，不因项目筛选而断裂
        assertThat(line.getBalance()).isEqualByComparingTo("-500.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("-500.000000");
        assertThat(result.getTotalExpense()).isEqualByComparingTo("300.000000");
    }

    @Test
    void ledgerPage_projectFilter_headerProjectWinsOverAllocation() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setProjectId(9L);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO payment = constructionPayment(24L, "FK-HEAD",
                LocalDate.of(2026, 11, 10), "500.000000", PaymentTypeEnum.SALARY.getType());
        payment.setProjectId(9L);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 24L, "500.000000", 10)));
        when(paymentItemProjectMapper.selectListByProjectId(9L)).thenReturn(List.of(
                paymentItemProject(24L, 1L, 9L, "300.000000", "PROPORTIONAL")));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(project(9L, "项目A")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).getAmount()).isEqualByComparingTo("500.000000");
        assertThat(result.getList().get(0).getAllocationBasis()).isNull();
        assertThat(result.getList().get(0).getBalance()).isEqualByComparingTo("-500.000000");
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
    void saveAccountOpening_dateAfterPostedPayment_throws() {
        FundAccountOpeningSaveReqVO reqVO = openingReq("1000.00");
        LocalDate openingDate = LocalDate.of(2026, 12, 15);
        reqVO.setOpeningDate(openingDate);
        when(erpAdapter.getAccountForUpdate(ACCOUNT_ID)).thenReturn(account());
        ErpFinPaymentDO payment = constructionPayment(12L, "FK20261212000001",
                LocalDate.of(2026, 12, 12), "500.000000", PaymentTypeEnum.SALARY.getType());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, openingDate.minusDays(1)))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 12L, "500.000000", 10)));

        assertThatThrownBy(() -> fundLedgerService.saveAccountOpening(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_OPENING_DATE_AFTER_POSTED_FLOWS.getCode())
                .hasMessageContaining("基本户")
                .hasMessageContaining("FK20261212000001")
                .hasMessageContaining("2026-12-12");
        verify(accountOpeningMapper, never()).insert(any(ErpFinAccountOpeningDO.class));
        verify(accountOpeningMapper, never()).updateById(any(ErpFinAccountOpeningDO.class));
    }

    @Test
    void saveAccountOpening_dateAfterPostedReceiptTransferOrOtherEntry_throws() {
        FundAccountOpeningSaveReqVO reqVO = openingReq("1000.00");
        LocalDate openingDate = LocalDate.of(2026, 12, 15);
        reqVO.setOpeningDate(openingDate);
        when(erpAdapter.getAccountForUpdate(ACCOUNT_ID)).thenReturn(account());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, openingDate.minusDays(1)))
                .thenReturn(List.of(ownerReceipt(21L, ACCOUNT_ID, LocalDate.of(2026, 12, 10), "800.000000")));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, openingDate.minusDays(1)))
                .thenReturn(List.of(ledgerTransfer(31L, "ZZ-01", ACCOUNT_ID, 2L,
                        LocalDate.of(2026, 12, 11), "200.000000")));
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, openingDate.minusDays(1)))
                .thenReturn(List.of(ledgerOtherEntry(41L, "QT-01", ACCOUNT_ID,
                        LocalDate.of(2026, 12, 13), "OUT", "50.000000")));

        assertThatThrownBy(() -> fundLedgerService.saveAccountOpening(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_OPENING_DATE_AFTER_POSTED_FLOWS.getCode())
                .hasMessageContaining("3 笔")
                .hasMessageContaining("SKD-21")
                .hasMessageContaining("2026-12-10");
    }

    @Test
    void saveAccountOpening_dateOnOrBeforeEarliestPostedFlow_succeeds() {
        FundAccountOpeningSaveReqVO reqVO = openingReq("1000.00");
        LocalDate openingDate = LocalDate.of(2026, 12, 12);
        reqVO.setOpeningDate(openingDate);
        when(erpAdapter.getAccountForUpdate(ACCOUNT_ID)).thenReturn(account());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, openingDate.minusDays(1)))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, openingDate.minusDays(1)))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, openingDate.minusDays(1)))
                .thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, openingDate.minusDays(1)))
                .thenReturn(List.of());
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(null);
        doAnswer(invocation -> {
            ErpFinAccountOpeningDO opening = invocation.getArgument(0);
            opening.setId(51L);
            return 1;
        }).when(accountOpeningMapper).insert(any(ErpFinAccountOpeningDO.class));

        Long id = fundLedgerService.saveAccountOpening(reqVO);

        assertThat(id).isEqualTo(51L);
        verify(accountOpeningMapper).insert(any(ErpFinAccountOpeningDO.class));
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
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        // 期初日到 endDate 的累计收款含 500（总账余额从全历史开始，再按期初日截断）
        ErpFinOwnerReceiptDO cumulativeReceipt = ownerReceipt(3L, ACCOUNT_ID,
                LocalDate.of(2026, 10, 20), "500.000000");
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(cumulativeReceipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("1500.000000");
    }

    @Test
    void summary_failedHeaderCountsOnlySuccessfulItems() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO failedPayment = constructionPayment(4L, "FK-FAIL",
                LocalDate.of(2026, 11, 10), "1000.000000", "OTHER");
        failedPayment.setStatus(30);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(failedPayment));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(failedPayment));
        // 单头失败，但其中一条明细成功 300；Mapper 只返回 status=10 明细
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 4L, "300.000000", 10)));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionPaymentAmount()).isEqualByComparingTo("300.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("-300.000000");
    }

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
        LocalDateTime endTime = endDate.plusDays(1).atStartOfDay();
        // 账户 B 的 1/15 收款发生在 B 的期初日 2/1 之前，已包含在 B 的 5000 期初余额中
        ErpFinOwnerReceiptDO preOpeningReceipt = ownerReceipt(10L, 2L,
                LocalDate.of(2026, 1, 15), "3000.000000");
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of(preOpeningReceipt));
        when(paymentMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of(preOpeningReceipt));
        when(paymentMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getOpeningBalance()).isEqualByComparingTo("15000.000000");
        // 期初日前的流水已包含在期初余额中，统计卡片与余额同口径排除，避免重复计算
        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("15000.000000");
    }

    @Test
    void summary_constructionCashReceiptsRangeAndBalance() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("10000.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        // Mapper 已过滤 status=10、settlement_type=CASH
        ErpFinOwnerReceiptDO receipt = ownerReceipt(1L, ACCOUNT_ID, BEGIN_DATE, "3000.000000");
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("3000.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("13000.000000");
    }

    @Test
    void summary_constructionReceiptCumulativeIncludesPeriodBeforeBeginDate() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        LocalDate openingDate = LocalDate.of(2026, 10, 1);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID))
                .thenReturn(opening("5000.000000", openingDate));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        // 区间内展示 1000，总账累计口径（期初日到 endDate）另有 4000
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(ownerReceipt(1L, ACCOUNT_ID, BEGIN_DATE, "1000.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(ownerReceipt(1L, ACCOUNT_ID,
                        LocalDate.of(2026, 10, 20), "4000.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("9000.000000");
    }

    @Test
    void summary_allAccounts_constructionReceiptBeforeOpeningDateExcluded() {
        LocalDate beginDate = LocalDate.of(2026, 1, 1);
        LocalDate endDate = LocalDate.of(2026, 3, 1);
        FundLedgerSummaryReqVO reqVO = new FundLedgerSummaryReqVO();
        reqVO.setBeginDate(beginDate);
        reqVO.setEndDate(endDate);
        when(accountOpeningMapper.selectListAll()).thenReturn(List.of(
                opening(1L, "10000.000000", LocalDate.of(2026, 1, 1)),
                opening(2L, "5000.000000", LocalDate.of(2026, 2, 1))));
        when(paymentMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), eq(beginDate), eq(endDate)))
                .thenReturn(List.of());
        // 账户 B 的 1/15 收款发生在 B 的期初日 2/1 之前，已包含在 B 的 5000 期初余额中
        when(ownerReceiptMapper.selectListForLedger(isNull(), isNull(), isNull(), eq(endDate)))
                .thenReturn(List.of(
                        ownerReceipt(10L, 2L, LocalDate.of(2026, 1, 15), "3000.000000"),
                        ownerReceipt(11L, 1L, LocalDate.of(2026, 2, 10), "2000.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getOpeningBalance()).isEqualByComparingTo("15000.000000");
        // 余额只计期初日之后的 CASH 收款：15000 + 2000，而不是 15000 + 5000
        assertThat(result.getBalance()).isEqualByComparingTo("17000.000000");
    }

    // ========== 收支明细总账（逐笔） ==========

    @Test
    void ledgerPage_runningBalanceAndTotals() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("1000.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(ownerReceipt(11L, ACCOUNT_ID,
                        LocalDate.of(2026, 11, 5), "500.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(constructionPayment(12L, "FK001",
                        LocalDate.of(2026, 11, 10), "200.000000", "OTHER")));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 12L, "200.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of(ledgerTransfer(13L, "ZZ001", ACCOUNT_ID, 2L,
                        LocalDate.of(2026, 11, 15), "100.000000")));
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of(ledgerOtherEntry(14L, "QT001", ACCOUNT_ID,
                        LocalDate.of(2026, 11, 20), "IN", "50.000000")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(
                ACCOUNT_ID, account(),
                2L, ErpAccountDO.builder().id(2L).name("备用金").status(0).build()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getTotal()).isEqualTo(5L);
        assertThat(result.getList()).hasSize(5);
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getSourceType)
                .containsExactly("OPENING", "PROJECT_RECEIPT", "PROJECT_PAYMENT",
                        "TRANSFER_OUT", "OTHER_INCOME");
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getBalance)
                .containsExactly(new BigDecimal("1000.000000"), new BigDecimal("1500.000000"),
                        new BigDecimal("1300.000000"), new BigDecimal("1200.000000"),
                        new BigDecimal("1250.000000"));
        assertThat(result.getBeginBalance()).isEqualByComparingTo("0.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("1250.000000");
        // 期初与转账不计入本期收入/支出
        assertThat(result.getTotalIncome()).isEqualByComparingTo("550.000000");
        assertThat(result.getTotalExpense()).isEqualByComparingTo("200.000000");
        assertThat(result.getTransferInAmount()).isEqualByComparingTo("0.000000");
        assertThat(result.getTransferOutAmount()).isEqualByComparingTo("100.000000");
        assertThat(result.getBalanced()).isTrue();
        assertThat(result.getCheckDifference()).isEqualByComparingTo("0.000000");
        // 转账对方账户名称
        assertThat(result.getList().get(3).getCounterpartyName()).isEqualTo("备用金");
    }

    @Test
    void ledgerPage_transferWithFee_splitsFeeAsExternalExpenseAndKeepsBalanced() {
        FundLedgerLinePageReqVO reqVO = new FundLedgerLinePageReqVO();
        reqVO.setBeginDate(BEGIN_DATE);
        reqVO.setEndDate(END_DATE);
        reqVO.setSourceType("TRANSFER");
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);

        ErpFinAccountTransferDO transfer = ledgerTransfer(13L, "ZZ001", ACCOUNT_ID, 2L,
                LocalDate.of(2026, 11, 15), "1000.000000");
        transfer.setFeeAmount(new BigDecimal("15.000000"));
        transfer.setPurpose("劳务费");
        transfer.setBankTxnNo("CCB001");
        transfer.setFromBankName("中国建设银行");

        when(accountOpeningMapper.selectListAll()).thenReturn(List.of(opening("2000.000000")));
        when(ownerReceiptMapper.selectListForLedger(null, null, null, END_DATE)).thenReturn(List.of());
        when(paymentMapper.selectListForLedger(null, null, null, END_DATE)).thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(null, END_DATE)).thenReturn(List.of(transfer));
        when(otherEntryMapper.selectListForLedger(null, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(
                ACCOUNT_ID, account(),
                2L, ErpAccountDO.builder().id(2L).name("张三农行卡").status(0).accountType("PRIVATE").build()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getTotal()).isEqualTo(3L);
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getSourceType)
                .containsExactly("TRANSFER_OUT", "TRANSFER_IN", "TRANSFER_FEE");
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getInternal)
                .containsExactly(true, true, false);
        // 转出账户 2000 - 1000 - 15 = 985；转入账户 0 + 1000 = 1000；合计期末 1985
        assertThat(result.getList().get(0).getBalance()).isEqualByComparingTo("1000.000000");
        assertThat(result.getList().get(1).getBalance()).isEqualByComparingTo("1000.000000");
        assertThat(result.getList().get(2).getBalance()).isEqualByComparingTo("985.000000");
        assertThat(result.getList().get(2).getCounterpartyName()).isEqualTo("中国建设银行");
        assertThat(result.getList().get(2).getRemark()).contains("用途：劳务费", "流水号：CCB001");
        assertThat(result.getTotalIncome()).isEqualByComparingTo("0.000000");
        assertThat(result.getTotalExpense()).isEqualByComparingTo("15.000000");
        assertThat(result.getTransferOutAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getTransferInAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("1985.000000");
        assertThat(result.getBalanced()).isTrue();
        assertThat(result.getCheckDifference()).isEqualByComparingTo("0.000000");
    }

    @Test
    void ledgerPage_projectFilterKeepsRunningBalance() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setProjectId(9L);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("1000.000000"));
        ErpFinOwnerReceiptDO receipt = ownerReceipt(11L, ACCOUNT_ID,
                LocalDate.of(2026, 11, 5), "500.000000");
        receipt.setProjectId(9L);
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(receipt));
        ErpFinPaymentDO unrelatedPayment = constructionPayment(12L, "FK001",
                LocalDate.of(2026, 11, 10), "200.000000", "OTHER");
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(unrelatedPayment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 12L, "200.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(project(9L, "项目A")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        // 项目筛选只保留施工收款行；期初/无项目施工付款被过滤
        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).getSourceType()).isEqualTo("PROJECT_RECEIPT");
        assertThat(result.getList().get(0).getProjectName()).isEqualTo("项目A");
        // 行余额仍是真实账户余额，不受项目筛选影响
        assertThat(result.getList().get(0).getBalance()).isEqualByComparingTo("1500.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("1300.000000");
        assertThat(result.getTotalIncome()).isEqualByComparingTo("500.000000");
        assertThat(result.getTotalExpense()).isEqualByComparingTo("0.000000");
    }

    @Test
    void ledgerPage_excludesFlowsBeforeOpeningDate() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        LocalDate openingDate = LocalDate.of(2026, 11, 10);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID))
                .thenReturn(opening("5000.000000", openingDate));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(
                        ownerReceipt(10L, ACCOUNT_ID, LocalDate.of(2026, 11, 5), "999.000000"),
                        ownerReceipt(11L, ACCOUNT_ID, LocalDate.of(2026, 11, 10), "1000.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        // 期初日之前的 999 已包含在期初余额中，不再重复计入
        assertThat(result.getList()).hasSize(2);
        assertThat(result.getList()).extracting(FundLedgerLineRespVO::getBizNo)
                .containsExactly(null, "SKD-11");
        assertThat(result.getEndBalance()).isEqualByComparingTo("6000.000000");
        assertThat(result.getList().get(1).getBalance()).isEqualByComparingTo("6000.000000");
    }

    @Test
    void ledgerPage_openingAfterEndDate_excluded() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        // 期初日晚于查询 endDate：本期不应出现期初行，也不应把期初前的流水计入
        LocalDate openingDate = LocalDate.of(2026, 12, 5);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID))
                .thenReturn(opening("5000.000000", openingDate));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(ownerReceipt(10L, ACCOUNT_ID,
                        LocalDate.of(2026, 11, 5), "999.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).isEmpty();
        assertThat(result.getTotal()).isZero();
        assertThat(result.getEndBalance()).isEqualByComparingTo("0.000000");
        assertThat(result.getBeginBalance()).isEqualByComparingTo("0.000000");
        assertThat(result.getBalanced()).isTrue();
    }

    @Test
    void ledgerPage_invalidDateRange_throws() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setBeginDate(END_DATE);
        reqVO.setEndDate(BEGIN_DATE);

        assertThatThrownBy(() -> fundLedgerService.getFundLedgerPage(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_LEDGER_DATE_RANGE_INVALID.getCode());
        verifyNoInteractions(accountOpeningMapper, erpAdapter);
    }

    @Test
    void accountBalances_includeTransfersAndExcludeOpeningFromIncome() {
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("1000.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, null))
                .thenReturn(List.of(ownerReceipt(11L, ACCOUNT_ID,
                        LocalDate.of(2026, 11, 5), "500.000000")));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, null))
                .thenReturn(List.of(constructionPayment(12L, "FK001",
                        LocalDate.of(2026, 11, 10), "200.000000", "SUBCONTRACT")));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 12L, "200.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, null))
                .thenReturn(List.of(ledgerTransfer(13L, "ZZ001", 2L, ACCOUNT_ID,
                        LocalDate.of(2026, 11, 15), "100.000000")));
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, null))
                .thenReturn(List.of(ledgerOtherEntry(14L, "QT001", ACCOUNT_ID,
                        LocalDate.of(2026, 11, 20), "OUT", "50.000000")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        List<FundAccountBalanceRespVO> result = fundLedgerService.getAccountBalanceList(ACCOUNT_ID);

        assertThat(result).hasSize(1);
        FundAccountBalanceRespVO balance = result.get(0);
        assertThat(balance.getAccountName()).isEqualTo("基本户");
        assertThat(balance.getAccountType()).isEqualTo("PUBLIC");
        assertThat(balance.getOpeningDate()).isEqualTo(BEGIN_DATE);
        assertThat(balance.getOpeningBalance()).isEqualByComparingTo("1000.000000");
        // 累计流入含转账转入 100，不含期初
        assertThat(balance.getIncomeAmount()).isEqualByComparingTo("600.000000");
        // 累计流出含施工付款 200 + 其他支出 50
        assertThat(balance.getExpenseAmount()).isEqualByComparingTo("250.000000");
        assertThat(balance.getBalance()).isEqualByComparingTo("1350.000000");
    }

    @Test
    void accountBalances_accountNotExists_returnsEmpty() {
        when(erpAdapter.getAccount(99L)).thenReturn(null);

        assertThat(fundLedgerService.getAccountBalanceList(99L)).isEmpty();
        verifyNoInteractions(accountOpeningMapper, accountTransferMapper, otherEntryMapper);
    }

    @Test
    void summary_includesTransfersAndOtherEntries() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("1000.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(ownerReceiptMapper.selectListForLedger(eq(ACCOUNT_ID), isNull(), any(), any()))
                .thenReturn(List.of());
        when(paymentMapper.selectListForLedger(eq(ACCOUNT_ID), isNull(), any(), any()))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of(ledgerTransfer(13L, "ZZ001", 2L, ACCOUNT_ID,
                        LocalDate.of(2026, 11, 15), "500.000000")));
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE))
                .thenReturn(List.of(ledgerOtherEntry(14L, "QT001", ACCOUNT_ID,
                        LocalDate.of(2026, 11, 20), "IN", "200.000000")));

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        // 与 /page、/account-balances 同口径：期初 1000 + 转入 500 + 其他收入 200
        assertThat(result.getBalance()).isEqualByComparingTo("1700.000000");
    }

    @Test
    void ledgerPage_subcontractorPayeeNameResolved() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setKeyword("分包队");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO payment = constructionPayment(12L, "FK001",
                LocalDate.of(2026, 11, 10), "100.000000", "SUBCONTRACT");
        payment.setPayeeType("SUBCONTRACTOR");
        payment.setPayeeId(10L);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 12L, "100.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));
        when(counterpartyResolver.resolveNames(anyCollection())).thenReturn(Map.of(
                new CounterpartyKey("SUBCONTRACTOR", 10L), "分包队"));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).getCounterpartyName()).isEqualTo("分包队");
    }

    @Test
    void ledgerPage_reimburseOtherPayee_resolvesFallbackCounterpartyAndSupportsKeywordSearch() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        reqVO.setProjectId(9L);
        reqVO.setKeyword("张三");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO payment = constructionPayment(31L, "FK-RB-OTHER",
                LocalDate.of(2026, 11, 10), "500.000000", PaymentTypeEnum.REIMBURSE.getType());
        payment.setPayeeType("OTHER");
        payment.setPayeeId(null);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(payment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection()))
                .thenReturn(List.of(paymentItem(1L, 31L, "500.000000", 10)));
        when(paymentItemProjectMapper.selectListByProjectId(9L)).thenReturn(List.of(
                paymentItemProject(31L, 1L, 9L, "300.000000", "PROPORTIONAL")));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(project(9L, "项目A")));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));
        when(counterpartyResolver.resolveFallbackPaymentPayeeNames(Map.of(31L, PaymentTypeEnum.REIMBURSE.getType())))
                .thenReturn(Map.of(31L, "第三方张三"));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(1);
        FundLedgerLineRespVO line = result.getList().get(0);
        assertThat(line.getCounterpartyName()).isEqualTo("第三方张三");
        assertThat(line.getProjectId()).isEqualTo(9L);
        assertThat(line.getAmount()).isEqualByComparingTo("300.000000");
        assertThat(line.getAllocationBasis()).isEqualTo("PROPORTIONAL");
    }

    @Test
    void ledgerPage_fallbackCounterpartySkipsAlreadyResolvedAndCoversMeal() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("0.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        ErpFinPaymentDO archivedPayment = constructionPayment(41L, "FK-RB-WORKER",
                LocalDate.of(2026, 11, 10), "200.000000", PaymentTypeEnum.REIMBURSE.getType());
        archivedPayment.setPayeeType("WORKER");
        archivedPayment.setPayeeId(101L);
        ErpFinPaymentDO mealPayment = constructionPayment(42L, "FK-MEAL-OTHER",
                LocalDate.of(2026, 11, 11), "150.000000", PaymentTypeEnum.MEAL.getType());
        mealPayment.setPayeeType("OTHER");
        mealPayment.setPayeeId(null);
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(archivedPayment, mealPayment));
        when(paymentItemMapper.selectListSuccessByPaymentIds(anyCollection())).thenReturn(List.of(
                paymentItem(1L, 41L, "200.000000", 10),
                paymentItem(2L, 42L, "150.000000", 10)));
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));
        when(counterpartyResolver.resolveNames(anyCollection())).thenReturn(Map.of(
                new CounterpartyKey("WORKER", 101L), "李四"));
        when(counterpartyResolver.resolveFallbackPaymentPayeeNames(Map.of(42L, PaymentTypeEnum.MEAL.getType())))
                .thenReturn(Map.of(42L, "王五食堂"));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(3);
        assertThat(result.getList().get(1).getCounterpartyName()).isEqualTo("李四");
        assertThat(result.getList().get(2).getCounterpartyName()).isEqualTo("王五食堂");
        verify(counterpartyResolver).resolveFallbackPaymentPayeeNames(Map.of(42L, PaymentTypeEnum.MEAL.getType()));
    }

    @Test
    void ledgerPage_ownerReceiptWithQualDeductions_usesNetCashAmount() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        ErpFinOwnerReceiptDO receipt = ownerReceiptWithNetCash(71L, ACCOUNT_ID,
                LocalDate.of(2026, 11, 5), "1000.000000", "950.000000", "30.000000", "20.000000");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("100.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).hasSize(2);
        assertThat(result.getList().get(1).getSourceType()).isEqualTo("PROJECT_RECEIPT");
        assertThat(result.getList().get(1).getAmount()).isEqualByComparingTo("950.000000");
        assertThat(result.getList().get(1).getBalance()).isEqualByComparingTo("1050.000000");
        assertThat(result.getTotalIncome()).isEqualByComparingTo("950.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("1050.000000");
    }

    @Test
    void summary_ownerReceiptWithQualDeductions_usesNetCashAmount() {
        FundLedgerSummaryReqVO reqVO = summaryReq();
        ErpFinOwnerReceiptDO receipt = ownerReceiptWithNetCash(71L, ACCOUNT_ID,
                LocalDate.of(2026, 11, 5), "1000.000000", "950.000000", "30.000000", "20.000000");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("100.000000"));
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, BEGIN_DATE, END_DATE))
                .thenReturn(List.of());
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());

        FundLedgerSummaryRespVO result = fundLedgerService.getFundLedgerSummary(reqVO);

        assertThat(result.getConstructionReceiptAmount()).isEqualByComparingTo("950.000000");
        assertThat(result.getBalance()).isEqualByComparingTo("1050.000000");
    }

    @Test
    void accountBalances_ownerReceiptWithQualDeductions_usesNetCashAmount() {
        ErpFinOwnerReceiptDO receipt = ownerReceiptWithNetCash(71L, ACCOUNT_ID,
                LocalDate.of(2026, 11, 5), "1000.000000", "950.000000", "30.000000", "20.000000");
        when(erpAdapter.getAccount(ACCOUNT_ID)).thenReturn(account());
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(opening("100.000000"));
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, null))
                .thenReturn(List.of(receipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, null)).thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, null)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, null)).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(ACCOUNT_ID, account()));

        List<FundAccountBalanceRespVO> result = fundLedgerService.getAccountBalanceList(ACCOUNT_ID);

        assertThat(result).hasSize(1);
        FundAccountBalanceRespVO balance = result.get(0);
        assertThat(balance.getOpeningBalance()).isEqualByComparingTo("100.000000");
        assertThat(balance.getIncomeAmount()).isEqualByComparingTo("950.000000");
        assertThat(balance.getBalance()).isEqualByComparingTo("1050.000000");
    }

    @Test
    void ledgerPage_fullQualDeductionReceipt_generatesZeroBankLedgerLines() {
        FundLedgerLinePageReqVO reqVO = ledgerPageReq();
        ErpFinOwnerReceiptDO fullDeductReceipt = ownerReceiptWithNetCash(72L, ACCOUNT_ID,
                LocalDate.of(2026, 11, 6), "500.000000", "0.000000", "300.000000", "200.000000");
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_ID)).thenReturn(null);
        when(ownerReceiptMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of(fullDeductReceipt));
        when(paymentMapper.selectListForLedger(ACCOUNT_ID, null, null, END_DATE))
                .thenReturn(List.of());
        when(accountTransferMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());
        when(otherEntryMapper.selectListForLedger(ACCOUNT_ID, END_DATE)).thenReturn(List.of());

        FundLedgerPageRespVO result = fundLedgerService.getFundLedgerPage(reqVO);

        assertThat(result.getList()).isEmpty();
        assertThat(result.getTotal()).isZero();
        assertThat(result.getTotalIncome()).isEqualByComparingTo("0.000000");
        assertThat(result.getEndBalance()).isEqualByComparingTo("0.000000");
    }

    private static FundLedgerLinePageReqVO ledgerPageReq() {
        FundLedgerLinePageReqVO reqVO = new FundLedgerLinePageReqVO();
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setBeginDate(BEGIN_DATE);
        reqVO.setEndDate(END_DATE);
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        return reqVO;
    }

    private static ErpFinPaymentDO constructionPayment(Long id, String no, LocalDate date,
                                                      String amount, String paymentType) {
        return ErpFinPaymentDO.builder()
                .id(id)
                .no(no)
                .accountId(ACCOUNT_ID)
                .paymentDate(date)
                .paymentType(paymentType)
                .totalAmount(new BigDecimal(amount))
                .status(20)
                .build();
    }

    private static ErpFinAccountTransferDO ledgerTransfer(Long id, String no, Long fromAccountId,
                                                          Long toAccountId, LocalDate date,
                                                          String amount) {
        return ErpFinAccountTransferDO.builder()
                .id(id)
                .no(no)
                .fromAccountId(fromAccountId)
                .toAccountId(toAccountId)
                .transferDate(date)
                .amount(new BigDecimal(amount))
                .status(10)
                .build();
    }

    private static ErpFinOtherEntryDO ledgerOtherEntry(Long id, String no, Long accountId,
                                                       LocalDate date, String direction,
                                                       String amount) {
        return ErpFinOtherEntryDO.builder()
                .id(id)
                .no(no)
                .accountId(accountId)
                .entryDate(date)
                .direction(direction)
                .amount(new BigDecimal(amount))
                .status(10)
                .build();
    }

    private static ErpFinPaymentItemProjectDO paymentItemProject(Long paymentId, Long paymentItemId,
                                                                Long projectId, String amount,
                                                                String allocationBasis) {
        return ErpFinPaymentItemProjectDO.builder()
                .paymentId(paymentId)
                .paymentItemId(paymentItemId)
                .projectId(projectId)
                .amount(new BigDecimal(amount))
                .allocationBasis(allocationBasis)
                .build();
    }

    private static ErpProjectDO project(Long id, String name) {
        return ErpProjectDO.builder().id(id).name(name).build();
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
        return ErpAccountDO.builder().id(ACCOUNT_ID).name("基本户").status(0)
                .accountType("PUBLIC").build();
    }

    private static ErpFinOwnerReceiptDO ownerReceipt(Long id, Long accountId,
                                                     LocalDate receiptDate, String amount) {
        return ErpFinOwnerReceiptDO.builder()
                .id(id)
                .no("SKD-" + id)
                .accountId(accountId)
                .receiptDate(receiptDate)
                .settlementType("CASH")
                .status(10)
                .amount(new BigDecimal(amount))
                .build();
    }

    private static ErpFinOwnerReceiptDO ownerReceiptWithNetCash(Long id, Long accountId,
                                                                LocalDate receiptDate, String amount,
                                                                String netCashAmount, String qualTaxDeduct,
                                                                String qualMgmtFee) {
        ErpFinOwnerReceiptDO receipt = ownerReceipt(id, accountId, receiptDate, amount);
        receipt.setNetCashAmount(new BigDecimal(netCashAmount));
        receipt.setQualTaxDeductAmount(new BigDecimal(qualTaxDeduct));
        receipt.setQualMgmtFeeAmount(new BigDecimal(qualMgmtFee));
        return receipt;
    }

    private static ErpFinPaymentItemDO paymentItem(Long id, Long paymentId, String amount, Integer status) {
        return ErpFinPaymentItemDO.builder()
                .id(id)
                .paymentId(paymentId)
                .amount(new BigDecimal(amount))
                .status(status)
                .build();
    }

}
