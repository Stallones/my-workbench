package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CASH_SETTLEMENT_DIRECTION_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ErpCashSettlementServiceImpl} 的单元测试：
 * 收款/付款统一映射、名称与源单号补齐后过滤、排序分页、出纳汇总。
 */
@ExtendWith(MockitoExtension.class)
class ErpCashSettlementServiceImplTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpFinOwnerReceiptDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpFinPaymentDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpFinReceiptAllocationDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpFinPaymentItemDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long CUSTOMER_ID = 2L;
    private static final Long SUPPLIER_ID = 3L;
    private static final Long ACCOUNT_ID = 4L;
    private static final Long RECEIPT_ID = 11L;
    private static final Long PAYMENT_ID = 12L;
    private static final Long RECEIVABLE_ID = 13L;
    private static final LocalDate RECEIPT_DATE = LocalDate.of(2026, 11, 23);
    private static final LocalDate PAYMENT_DATE = LocalDate.of(2026, 11, 24);

    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    @InjectMocks
    private ErpCashSettlementServiceImpl cashSettlementService;

    @Test
    void getCashSettlementPage_aggregatesMapsNamesSourcesAndFiltersKeyword() {
        stubPageData();
        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setStatus(10);

        PageResult<CashSettlementRespVO> page = cashSettlementService.getCashSettlementPage(reqVO);

        assertThat(page.getTotal()).isEqualTo(2L);
        CashSettlementRespVO payment = page.getList().get(0);
        assertThat(payment.getDirection()).isEqualTo("PAYMENT");
        assertThat(payment.getNo()).isEqualTo("FK20261124000001");
        assertThat(payment.getBizTypeName()).isEqualTo("采购付款");
        assertThat(payment.getProjectName()).isEqualTo("某某工程");
        assertThat(payment.getCounterpartyName()).isEqualTo("某某供应商");
        assertThat(payment.getSourceNoSummary()).isEqualTo("CG20261124000001");
        assertThat(payment.getAmount()).isEqualByComparingTo("800.000000");
        assertThat(payment.getAccountName()).isEqualTo("基本户");
        assertThat(payment.getStatus()).isEqualTo(PaymentStatusEnum.POSTED.getStatus());
        assertThat(payment.getStatusName()).isEqualTo("已过账");
        assertThat(payment.getConfirmStatus()).isEqualTo(10);
        assertThat(payment.getBankTxnNo()).isEqualTo("TXN-A,TXN-B");

        CashSettlementRespVO receipt = page.getList().get(1);
        assertThat(receipt.getDirection()).isEqualTo("RECEIPT");
        assertThat(receipt.getNo()).isEqualTo("SK20261123000001");
        assertThat(receipt.getCounterpartyName()).isEqualTo("某某建设集团");
        assertThat(receipt.getSourceNoSummary()).isEqualTo("YS20261123000001");
        assertThat(receipt.getAmount()).isEqualByComparingTo("950.000000");
        assertThat(receipt.getNetCashAmount()).isEqualByComparingTo("950.000000");
        assertThat(receipt.getQualTaxDeductAmount()).isEqualByComparingTo("30.000000");
        assertThat(receipt.getConfirmStatus()).isEqualTo(10);

        reqVO.setKeyword("建设集团");
        PageResult<CashSettlementRespVO> filtered =
                cashSettlementService.getCashSettlementPage(reqVO);
        assertThat(filtered.getList()).extracting(CashSettlementRespVO::getDirection)
                .containsExactly("RECEIPT");
    }

    @Test
    void getCashSettlementPage_memoryPaginationKeepsTotal() {
        stubPageData();
        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setStatus(10);
        reqVO.setPageNo(2);
        reqVO.setPageSize(1);

        PageResult<CashSettlementRespVO> page = cashSettlementService.getCashSettlementPage(reqVO);

        assertThat(page.getTotal()).isEqualTo(2L);
        assertThat(page.getList()).extracting(CashSettlementRespVO::getDirection)
                .containsExactly("RECEIPT");
    }

    @Test
    void getCashSettlementSummary_sumsPendingAndTodayConfirmed() {
        LocalDate today = LocalDate.now();
        when(ownerReceiptMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                receipt(21L, "SK-PENDING", "100", null,
                        OwnerReceiptStatusEnum.DRAFT.getStatus(), today.minusDays(2)),
                receipt(22L, "SK-TODAY", "200", "180",
                        OwnerReceiptStatusEnum.POSTED.getStatus(), today)));
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                payment(31L, "FK-PENDING", "300", PaymentStatusEnum.DRAFT.getStatus(),
                        today.minusDays(1)),
                payment(32L, "FK-TODAY", "400", PaymentStatusEnum.POSTED.getStatus(), today)));

        CashSettlementSummaryRespVO summary =
                cashSettlementService.getCashSettlementSummary(PROJECT_ID);

        assertThat(summary.getPendingReceiptCount()).isEqualTo(1L);
        assertThat(summary.getPendingReceiptAmount()).isEqualByComparingTo("100.000000");
        assertThat(summary.getPendingPaymentCount()).isEqualTo(1L);
        assertThat(summary.getPendingPaymentAmount()).isEqualByComparingTo("300.000000");
        assertThat(summary.getTodayReceiptCount()).isEqualTo(1L);
        assertThat(summary.getTodayReceiptAmount()).isEqualByComparingTo("180.000000");
        assertThat(summary.getTodayPaymentCount()).isEqualTo(1L);
        assertThat(summary.getTodayPaymentAmount()).isEqualByComparingTo("400.000000");
    }

    @Test
    void getCashSettlementSummary_usesPostedTimeInsteadOfBusinessDate() {
        LocalDate today = LocalDate.now();
        ErpFinOwnerReceiptDO postedToday = receipt(23L, "SK-POSTED-TODAY", "100", null,
                OwnerReceiptStatusEnum.POSTED.getStatus(), today.minusDays(1));
        postedToday.setPostedTime(today.atTime(9, 30));
        ErpFinOwnerReceiptDO postedYesterday = receipt(24L, "SK-POSTED-YESTERDAY", "200", null,
                OwnerReceiptStatusEnum.POSTED.getStatus(), today);
        postedYesterday.setPostedTime(today.minusDays(1).atTime(18, 0));
        when(ownerReceiptMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(postedToday, postedYesterday));
        ErpFinPaymentDO paymentToday = payment(33L, "FK-POSTED-TODAY", "300",
                PaymentStatusEnum.POSTED.getStatus(), today.minusDays(1));
        paymentToday.setPostedTime(today.atTime(10, 0));
        ErpFinPaymentDO paymentYesterday = payment(34L, "FK-POSTED-YESTERDAY", "400",
                PaymentStatusEnum.POSTED.getStatus(), today);
        paymentYesterday.setPostedTime(today.minusDays(1).atTime(20, 0));
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(paymentToday, paymentYesterday));

        CashSettlementSummaryRespVO summary =
                cashSettlementService.getCashSettlementSummary(PROJECT_ID);

        assertThat(summary.getTodayReceiptCount()).isEqualTo(1L);
        assertThat(summary.getTodayReceiptAmount()).isEqualByComparingTo("100.000000");
        assertThat(summary.getTodayPaymentCount()).isEqualTo(1L);
        assertThat(summary.getTodayPaymentAmount()).isEqualByComparingTo("300.000000");
    }

    @Test
    void getCashSettlementPage_approvedPaymentMapsToPendingPostedToConfirmed() {
        ErpFinPaymentDO approved = payment(PAYMENT_ID, "FK-APPROVED", "100",
                PaymentStatusEnum.APPROVED.getStatus(), PAYMENT_DATE);
        ErpFinPaymentDO posted = payment(PAYMENT_ID + 1, "FK-POSTED", "200",
                PaymentStatusEnum.POSTED.getStatus(), PAYMENT_DATE);
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(approved, posted));
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of());
        when(erpAdapter.getSupplierMap(anyCollection())).thenReturn(Map.of());
        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setDirection("PAYMENT");

        PageResult<CashSettlementRespVO> page =
                cashSettlementService.getCashSettlementPage(reqVO);

        assertThat(page.getList())
                .extracting(CashSettlementRespVO::getStatus, CashSettlementRespVO::getConfirmStatus)
                .containsExactlyInAnyOrder(
                        tuple(PaymentStatusEnum.APPROVED.getStatus(), 0),
                        tuple(PaymentStatusEnum.POSTED.getStatus(), 10));
    }

    @Test
    void getCashSettlementPage_projectFilterIncludesCrossProjectPaymentAllocation() {
        ErpFinPaymentDO crossProject = payment(PAYMENT_ID, "FK-CROSS", "100",
                PaymentStatusEnum.APPROVED.getStatus(), PAYMENT_DATE);
        crossProject.setProjectId(null);
        ErpFinPaymentDO sameProject = payment(PAYMENT_ID + 1, "FK-SAME", "200",
                PaymentStatusEnum.APPROVED.getStatus(), PAYMENT_DATE);
        ErpFinPaymentDO otherProject = payment(PAYMENT_ID + 2, "FK-OTHER", "300",
                PaymentStatusEnum.APPROVED.getStatus(), PAYMENT_DATE);
        otherProject.setProjectId(99L);
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(crossProject, sameProject, otherProject));
        when(paymentItemProjectMapper.selectListByProjectId(PROJECT_ID)).thenReturn(List.of(
                ErpFinPaymentItemProjectDO.builder()
                        .id(61L)
                        .paymentId(PAYMENT_ID)
                        .projectId(PROJECT_ID)
                        .build()));
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of());
        when(erpAdapter.getSupplierMap(anyCollection())).thenReturn(Map.of());
        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setDirection("PAYMENT");
        reqVO.setProjectId(PROJECT_ID);

        PageResult<CashSettlementRespVO> page =
                cashSettlementService.getCashSettlementPage(reqVO);

        assertThat(page.getList()).extracting(CashSettlementRespVO::getId)
                .containsExactlyInAnyOrder(PAYMENT_ID, PAYMENT_ID + 1);
    }

    @Test
    void getCashSettlementPage_reimburseOtherPayee_fillsClaimantName() {
        ErpFinPaymentDO reimbursePay = ErpFinPaymentDO.builder()
                .id(PAYMENT_ID + 10)
                .no("FK20261124000010")
                .paymentType("REIMBURSE")
                .payeeType("OTHER")
                .payeeId(null)
                .paymentMethod("BANK")
                .paymentDate(PAYMENT_DATE)
                .totalAmount(new BigDecimal("180"))
                .projectId(PROJECT_ID)
                .status(PaymentStatusEnum.DRAFT.getStatus())
                .build();
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(reimbursePay));
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                ErpFinPaymentItemDO.builder()
                        .id(81L)
                        .paymentId(PAYMENT_ID + 10)
                        .bizType("REIMBURSE")
                        .bizId(901L)
                        .bizNo("BX20261124000001")
                        .build()));
        when(reimburseMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(901L).claimantName("王五").build()));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));

        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setDirection("PAYMENT");
        reqVO.setKeyword("王五");

        PageResult<CashSettlementRespVO> page = cashSettlementService.getCashSettlementPage(reqVO);

        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getList().get(0).getCounterpartyName()).isEqualTo("王五");
    }

    @Test
    void getCashSettlementPage_invalidDirection_throws() {
        CashSettlementPageReqVO reqVO = new CashSettlementPageReqVO();
        reqVO.setDirection("OTHER");

        assertThatThrownBy(() -> cashSettlementService.getCashSettlementPage(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", CASH_SETTLEMENT_DIRECTION_INVALID.getCode());
    }

    private void stubPageData() {
        when(ownerReceiptMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(receipt(RECEIPT_ID, "SK20261123000001", "1000", "950",
                        OwnerReceiptStatusEnum.POSTED.getStatus(), RECEIPT_DATE)));
        when(paymentMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(payment(PAYMENT_ID, "FK20261124000001", "800",
                        PaymentStatusEnum.POSTED.getStatus(), PAYMENT_DATE)));
        when(receiptAllocationMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(ErpFinReceiptAllocationDO.builder()
                        .id(41L)
                        .receiptId(RECEIPT_ID)
                        .receivableId(RECEIVABLE_ID)
                        .status(ReceiptAllocationStatusEnum.NORMAL.getStatus())
                        .build()));
        when(receivableMapper.selectByIds(anyCollection())).thenReturn(List.of(
                ErpFinReceivableDO.builder()
                        .id(RECEIVABLE_ID)
                        .no("YS20261123000001")
                        .status(ReceivableStatusEnum.PARTIAL.getStatus())
                        .build()));
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                ErpFinPaymentItemDO.builder()
                        .id(51L)
                        .paymentId(PAYMENT_ID)
                        .bizNo("CG20261124000001")
                        .bankTxnNo("TXN-A")
                        .build(),
                ErpFinPaymentItemDO.builder()
                        .id(52L)
                        .paymentId(PAYMENT_ID)
                        .bizNo("CG20261124000001")
                        .bankTxnNo("TXN-B")
                        .build()));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(
                ACCOUNT_ID, ErpAccountDO.builder().id(ACCOUNT_ID).name("基本户").build()));
        when(erpAdapter.getCustomerMap(anyCollection())).thenReturn(Map.of(
                CUSTOMER_ID, ErpCustomerDO.builder().id(CUSTOMER_ID).name("某某建设集团").build()));
        when(erpAdapter.getSupplierMap(anyCollection())).thenReturn(Map.of(
                SUPPLIER_ID, ErpSupplierDO.builder().id(SUPPLIER_ID).name("某某供应商").build()));
    }

    private static ErpFinOwnerReceiptDO receipt(Long id, String no, String amount, String netCash,
                                                Integer status, LocalDate receiptDate) {
        return ErpFinOwnerReceiptDO.builder()
                .id(id)
                .no(no)
                .projectId(PROJECT_ID)
                .customerId(CUSTOMER_ID)
                .receiptType("PROGRESS")
                .settlementType("CASH")
                .accountId(ACCOUNT_ID)
                .receiptDate(receiptDate)
                .postedTime(Objects.equals(status, OwnerReceiptStatusEnum.POSTED.getStatus())
                        ? receiptDate.atTime(12, 0) : null)
                .amount(new BigDecimal(amount))
                .netCashAmount(netCash != null ? new BigDecimal(netCash) : null)
                .qualTaxDeductAmount(new BigDecimal("30"))
                .qualMgmtFeeAmount(new BigDecimal("20"))
                .bankTxnNo("TXN-SK")
                .status(status)
                .build();
    }

    private static ErpFinPaymentDO payment(Long id, String no, String amount,
                                           Integer status, LocalDate paymentDate) {
        return ErpFinPaymentDO.builder()
                .id(id)
                .no(no)
                .paymentType("PURCHASE")
                .payeeType("SUPPLIER")
                .payeeId(SUPPLIER_ID)
                .accountId(ACCOUNT_ID)
                .paymentMethod("BANK")
                .paymentDate(paymentDate)
                .postedTime(Objects.equals(status, PaymentStatusEnum.POSTED.getStatus())
                        ? paymentDate.atTime(12, 0) : null)
                .totalAmount(new BigDecimal(amount))
                .projectId(PROJECT_ID)
                .status(status)
                .build();
    }

}
