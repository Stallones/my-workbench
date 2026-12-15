package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_RETURN_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_ITEM_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_SUPPLIER_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ACCOUNT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_CONFIRM_POST_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_DRAFT_RESERVED_EXCEED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_LOAN_AMOUNT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_ITEM_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_PAYEE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_NET_AMOUNT_NOT_POSITIVE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_POST_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_PROJECT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_REIMBURSE_PAY_WITH_SALARY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_RETURN_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_TOTAL_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_VOID_FAIL_POSTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinPaymentServiceImpl} 的单元测试
 *
 * 覆盖：部分付款快照、超付/重复明细拒绝、过账回写、重复过账拒绝、失败重发、税金成本、状态限制。
 */
@ExtendWith(MockitoExtension.class)
class ErpFinPaymentServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinPaymentDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinPaymentItemDO.class);
    }

    private static final Long PAYMENT_ID = 800L;
    private static final Long PAYROLL_ID = 500L;
    private static final Long LOAN_ID = 600L;
    private static final Long REIMBURSE_ID = 700L;
    private static final Long PURCHASE_IN_ID = 900L;
    private static final Long PURCHASE_RETURN_ID = 901L;
    private static final Long MACHINE_SETTLEMENT_ID = 950L;
    private static final Long MACHINE_SHIFT_ID = 960L;
    private static final Long SUPPLIER_ID = 99L;
    private static final LocalDate PAYMENT_DATE = LocalDate.of(2026, 11, 18);

    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpPayrollService payrollService;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpFinLoanService finLoanService;
    @Mock
    private ErpMachineSettlementService machineSettlementService;
    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMealRecordService mealRecordService;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpProjectCostService projectCostService;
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
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpFundBalanceGuard fundBalanceGuard;

    @InjectMocks
    private ErpFinPaymentServiceImpl paymentService;

    @Test
    void createPayment_partialPayroll_snapshotsPayableAndPaid() {
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "400.000000"));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", PAYROLL_ID, "400.00"));

        Long id = paymentService.createPayment(reqVO);

        assertThat(id).isEqualTo(PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentDO> paymentCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentDO.class);
        verify(paymentMapper).insert(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getTotalAmount()).isEqualByComparingTo("400.000000");
        assertThat(paymentCaptor.getValue().getStatus()).isEqualTo(PaymentStatusEnum.DRAFT.getStatus());
        assertThat(paymentCaptor.getValue().getPaymentMethod()).isEqualTo("BANK");
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayableAmount()).isEqualByComparingTo("1000.000000");
        assertThat(itemCaptor.getValue().getPaidAmount()).isEqualByComparingTo("400.000000");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("400.000000");
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(0);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("CREATE"), isNull(), eq(PaymentStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull());
    }

    @Test
    void createPayment_exceedPayable_throws() {
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "800.000000"));
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", PAYROLL_ID, "300.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_duplicateItem_throws() {
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "0.000000"));
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", PAYROLL_ID, "100.00"),
                item("PAYROLL", PAYROLL_ID, "200.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_DUPLICATE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_sourceBoundWithoutBizId_throwsSourceInvalid() {
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", 0L, "100.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_manualOtherItemsWithoutBizId_allowedAndNotDeduplicated() {
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000002");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        PaymentSaveReqVO reqVO = paymentReq(item("OTHER", null, "100.00"),
                item("OTHER", null, "200.00"));

        Long id = paymentService.createPayment(reqVO);

        assertThat(id).isEqualTo(PAYMENT_ID);
        verify(paymentItemMapper, times(2)).insert(any(ErpFinPaymentItemDO.class));
    }

    @Test
    void createPayment_headerProjectMismatchSource_throws() {
        when(purchaseInMapper.selectById(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L));
        PaymentSaveReqVO reqVO = purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "100.00"));
        reqVO.setProjectId(2L);

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_PROJECT_MISMATCH.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_privateAdvancePurchaseIn_throws() {
        ErpPurchaseInDO purchaseIn = purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L);
        purchaseIn.setSettlementMode("PRIVATE_ADVANCE");
        when(purchaseInMapper.selectById(PURCHASE_IN_ID)).thenReturn(purchaseIn);
        PaymentSaveReqVO reqVO = purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "100.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_NOT_PAYABLE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void postPayment_netAmountNotPositive_throws() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "PURCHASE_IN", PURCHASE_IN_ID, "300.000000", 0),
                paymentItem(2L, "PURCHASE_RETURN", PURCHASE_RETURN_ID, "-300.000000", 0)));

        assertThatThrownBy(() -> paymentService.postPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_NET_AMOUNT_NOT_POSITIVE.getCode());
        verify(paymentMapper, never()).update(isNull(), any());
    }

    @Test
    void createPayment_reimbursePayWithSalary_throws() {
        ErpFinReimburseDO reimburse = reimburse(ReimburseStatusEnum.APPROVED.getStatus(),
                "200.000000", "0.000000");
        reimburse.setPayWithSalary(true);
        when(reimburseService.validateReimburseExists(REIMBURSE_ID)).thenReturn(reimburse);
        PaymentSaveReqVO reqVO = paymentReq(item("REIMBURSE", REIMBURSE_ID, "200.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_REIMBURSE_PAY_WITH_SALARY.getCode());
    }

    @Test
    void postPayment_partialPayroll_writesSourceAndMarksItemSuccess() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "0.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(payrollService).applyPayment(PAYROLL_ID, new BigDecimal("400.000000"), PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(10);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void postPayment_repeatedPost_rejected() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));

        assertThatThrownBy(() -> paymentService.postPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_POST_FAIL_STATUS.getCode());
        verifyNoInteractions(paymentItemMapper, payrollService, projectCostService);
    }

    @Test
    void postPayment_retry_onlyProcessesPendingItems() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.FAILED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO successItem = paymentItem(1L, "PAYROLL", PAYROLL_ID,
                "400.000000", 10);
        ErpFinPaymentItemDO retryItem = paymentItem(2L, "PAYROLL", 501L,
                "200.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(successItem, retryItem));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(payrollService.validatePayrollExists(501L))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "200.000000", "0.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(paymentItemMapper).resetFailedItems(PAYMENT_ID);
        verify(payrollService, times(1)).applyPayment(eq(501L), any(), eq(PAYMENT_ID));
        verify(payrollService, never()).applyPayment(eq(PAYROLL_ID), any(), any());
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper, times(1)).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getId()).isEqualTo(2L);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.FAILED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void postPayment_loanAmountMismatch_throws() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "LOAN", LOAN_ID, "100.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(finLoanService.getLoanForUpdate(LOAN_ID)).thenReturn(loan(
                LoanStatusEnum.PENDING.getStatus(), "1000.000000"));

        assertThatThrownBy(() -> paymentService.postPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_LOAN_AMOUNT_MISMATCH.getCode());
    }

    @Test
    void postPayment_loanPayable_setsLoanPaid() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "LOAN", LOAN_ID, "1000.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(finLoanService.getLoanForUpdate(LOAN_ID)).thenReturn(loan(
                LoanStatusEnum.PENDING.getStatus(), "1000.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(finLoanService).payLoanWithPayment(LOAN_ID, PAYMENT_ID);
        verifyNoInteractions(projectCostService);
    }

    @Test
    void postPayment_taxWritesCost() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setProjectId(1L);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(9L, "TAX", 0L, "50.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.postPayment(PAYMENT_ID);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(costCaptor.capture());
        assertThat(costCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(costCaptor.getValue().getCostType()).isEqualTo("TAX");
        assertThat(costCaptor.getValue().getSourceType()).isEqualTo(DocumentBizTypeConstants.PAYMENT);
        assertThat(costCaptor.getValue().getSourceId()).isEqualTo(PAYMENT_ID);
        assertThat(costCaptor.getValue().getSourceItemId()).isEqualTo(9L);
        assertThat(costCaptor.getValue().getAmount()).isEqualByComparingTo("50.000000");
        assertThat(costCaptor.getValue().getBusinessDate()).isEqualTo(PAYMENT_DATE);
    }

    @Test
    void postPayment_payrollDoesNotWriteCost() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "PAYROLL", PAYROLL_ID, "100.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "100.000000", "0.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verifyNoInteractions(projectCostService);
    }

    @Test
    void markPaymentItemFailed_reversesSourceAndSetsFailed() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.POSTED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID,
                "400.000000", 10);
        item.setPaymentId(PAYMENT_ID);
        when(paymentItemMapper.selectById(1L)).thenReturn(item);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("账户余额不足");

        paymentService.markPaymentItemFailed(reqVO);

        verify(payrollService).reversePayment(PAYROLL_ID, new BigDecimal("400.000000"), PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(20);
        assertThat(itemCaptor.getValue().getFailReason()).isEqualTo("账户余额不足");
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("FAIL"), eq(PaymentStatusEnum.POSTED.getStatus()),
                eq(PaymentStatusEnum.FAILED.getStatus()), isNull(), eq("账户余额不足"), isNull());
    }

    @Test
    void markPaymentItemFailed_notSuccess_throws() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.POSTED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID,
                "400.000000", 0);
        item.setPaymentId(PAYMENT_ID);
        when(paymentItemMapper.selectById(1L)).thenReturn(item);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("失败");

        assertThatThrownBy(() -> paymentService.markPaymentItemFailed(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_FAIL_STATUS.getCode());
        verifyNoInteractions(payrollService, projectCostService);
    }

    @Test
    void voidPayment_posted_throws() {
        when(paymentMapper.selectById(PAYMENT_ID)).thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));

        assertThatThrownBy(() -> paymentService.voidPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_VOID_FAIL_POSTED.getCode());
        verify(paymentMapper, never()).update(isNull(), any());
    }

    @Test
    void voidPayment_approved_setsVoided() {
        when(paymentMapper.selectById(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.voidPayment(PAYMENT_ID);

        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("VOID"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.VOIDED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void postPayment_reimburse_updatesSourceWithoutCost() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "REIMBURSE", REIMBURSE_ID, "200.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(reimburseService.validateReimburseExists(REIMBURSE_ID)).thenReturn(
                reimburse(ReimburseStatusEnum.APPROVED.getStatus(), "500.000000", "100.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(reimburseService).applyPayment(REIMBURSE_ID, new BigDecimal("200.000000"), PAYMENT_ID);
        verifyNoInteractions(projectCostService);
    }

    @Test
    void createPayment_reimburseWithLoanOffset_exceedPayable_throws() {
        ErpFinReimburseDO reimburse = reimburse(ReimburseStatusEnum.APPROVED.getStatus(),
                "1000.000000", "0.000000");
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        when(reimburseService.validateReimburseExists(REIMBURSE_ID)).thenReturn(reimburse);
        PaymentSaveReqVO reqVO = paymentReq(item("REIMBURSE", REIMBURSE_ID, "800.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_reimburseWithLoanOffset_snapshotsPayable() {
        ErpFinReimburseDO reimburse = reimburse(ReimburseStatusEnum.APPROVED.getStatus(),
                "1000.000000", "0.000000");
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        when(reimburseService.validateReimburseExists(REIMBURSE_ID)).thenReturn(reimburse);
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));

        paymentService.createPayment(paymentReq(item("REIMBURSE", REIMBURSE_ID, "700.00")));

        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayableAmount()).isEqualByComparingTo("700.000000");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("700.000000");
    }

    @Test
    void postPayment_reimburseWithLoanOffset_updatesPayableSnapshot() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "REIMBURSE", REIMBURSE_ID, "700.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        ErpFinReimburseDO reimburse = reimburse(ReimburseStatusEnum.APPROVED.getStatus(),
                "1000.000000", "0.000000");
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        when(reimburseService.validateReimburseExists(REIMBURSE_ID)).thenReturn(reimburse);

        paymentService.postPayment(PAYMENT_ID);

        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayableAmount()).isEqualByComparingTo("700.000000");
        verify(reimburseService).applyPayment(REIMBURSE_ID, new BigDecimal("700.000000"), PAYMENT_ID);
    }

    // ========== 机械月结付款 ==========

    @Test
    void createPayment_machineSettlement_snapshotsPayableAndSupplier() {
        when(machineSettlementService.getSettlementForUpdate(MACHINE_SETTLEMENT_ID))
                .thenReturn(machineSettlement(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        "1000.000000", "200.000000"));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));

        Long id = paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SETTLEMENT", MACHINE_SETTLEMENT_ID, "300.00")));

        assertThat(id).isEqualTo(PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayableAmount()).isEqualByComparingTo("1000.000000");
        assertThat(itemCaptor.getValue().getPaidAmount()).isEqualByComparingTo("200.000000");
        assertThat(itemCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(itemCaptor.getValue().getBizNo()).isEqualTo("JXJS20261118000001");
        verifyNoInteractions(projectCostService);
    }

    @Test
    void createPayment_machinePayeeNotSupplier_throws() {
        PaymentSaveReqVO reqVO = machinePaymentReq(
                item("MACHINE_SETTLEMENT", MACHINE_SETTLEMENT_ID, "300.00"));
        reqVO.setPayeeType(PayeeTypeEnum.OTHER.getType());
        reqVO.setPayeeId(null);

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_MACHINE_PAYEE_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_machinePaymentWithNonMachineItem_throws() {
        PaymentSaveReqVO reqVO = machinePaymentReq(item("TAX", 0L, "50.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_MACHINE_ITEM_TYPE_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void postPayment_machineSettlement_appliesPaymentWithoutCost() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setPaymentType(PaymentTypeEnum.MACHINE.getType());
        payment.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        payment.setPayeeId(SUPPLIER_ID);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "MACHINE_SETTLEMENT", MACHINE_SETTLEMENT_ID, "300.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(machineSettlementService.getSettlementForUpdate(MACHINE_SETTLEMENT_ID))
                .thenReturn(machineSettlement(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        "1000.000000", "200.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(machineSettlementService).applyPayment(
                MACHINE_SETTLEMENT_ID, new BigDecimal("300.000000"), PAYMENT_ID);
        verifyNoInteractions(projectCostService);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(allocationCaptor.getValue().getAmount()).isEqualByComparingTo("300.000000");
        assertThat(allocationCaptor.getValue().getAllocationBasis())
                .isEqualTo(ErpFinPaymentItemProjectDO.BASIS_EXACT);
    }

    @Test
    void markPaymentItemFailed_machineSettlement_reversesPayment() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.POSTED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(1L, "MACHINE_SETTLEMENT",
                MACHINE_SETTLEMENT_ID, "300.000000", 10);
        item.setPaymentId(PAYMENT_ID);
        when(paymentItemMapper.selectById(1L)).thenReturn(item);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("账户余额不足");

        paymentService.markPaymentItemFailed(reqVO);

        verify(machineSettlementService).reversePayment(
                MACHINE_SETTLEMENT_ID, new BigDecimal("300.000000"), PAYMENT_ID);
        verifyNoInteractions(projectCostService);
    }

    @Test
    void markPaymentItemFailed_reReadConcurrentFailed_throwsWithoutReverse() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        ErpFinPaymentItemDO firstRead = paymentItem(1L, "PAYROLL", PAYROLL_ID,
                "400.000000", 10);
        firstRead.setPaymentId(PAYMENT_ID);
        ErpFinPaymentItemDO secondRead = paymentItem(1L, "PAYROLL", PAYROLL_ID,
                "400.000000", 20);
        secondRead.setPaymentId(PAYMENT_ID);
        when(paymentItemMapper.selectById(1L)).thenReturn(firstRead, secondRead);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("并发已处理");

        assertThatThrownBy(() -> paymentService.markPaymentItemFailed(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_FAIL_STATUS.getCode());
        verifyNoInteractions(payrollService, reimburseService, finLoanService, projectCostService);
        verify(paymentMapper, never()).update(isNull(), any());
        verify(paymentItemMapper, never()).updateById(any(ErpFinPaymentItemDO.class));
    }

    @Test
    void postPayment_taxRetry_reactivatesAndReversesByPaymentItem() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setProjectId(1L);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(9L, "TAX", 0L, "50.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentItemMapper.selectById(9L)).thenReturn(item);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        // 首次过账：先重新激活（无副作用）再写成本
        paymentService.postPayment(PAYMENT_ID);
        // 标记失败：按 (paymentId, itemId) 反冲
        payment.setStatus(PaymentStatusEnum.POSTED.getStatus());
        PaymentFailReqVO failReqVO = new PaymentFailReqVO();
        failReqVO.setItemId(9L);
        failReqVO.setFailReason("账户余额不足");
        paymentService.markPaymentItemFailed(failReqVO);
        // 原单重发：模拟 resetFailedItems 将明细置回 0
        payment.setStatus(PaymentStatusEnum.FAILED.getStatus());
        item.setStatus(0);
        paymentService.postPayment(PAYMENT_ID);

        InOrder ordered = inOrder(projectCostService);
        ordered.verify(projectCostService).reactivateCost(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, 9L);
        ordered.verify(projectCostService).addCost(any(ProjectCostSaveReqVO.class));
        ordered.verify(projectCostService).reverseCostBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, 9L);
        ordered.verify(projectCostService).reactivateCost(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, 9L);
        ordered.verify(projectCostService).addCost(any(ProjectCostSaveReqVO.class));
    }

    // ========== 一步创建并过账 ==========

    @Test
    void createAndPostPayment_success_createsApprovesAndPosts() {
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "0.000000"));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        AtomicReference<ErpFinPaymentItemDO> insertedItem = new AtomicReference<>();
        doAnswer(invocation -> {
            insertedItem.set(invocation.getArgument(0));
            return 1;
        }).when(paymentItemMapper).insert(any(ErpFinPaymentItemDO.class));
        // 模拟创建后持久化：过账时重新读取刚插入的待处理明细
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID))
                .thenAnswer(invocation -> List.of(insertedItem.get()));
        // 审批时校验存在（草稿），过账时行锁读取（已审批）
        when(paymentMapper.selectById(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.DRAFT.getStatus()));
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        Long id = paymentService.createAndPostPayment(paymentReq(item("PAYROLL", PAYROLL_ID, "400.00")));

        assertThat(id).isEqualTo(PAYMENT_ID);
        // 创建 -> 审批 -> 过账，事件顺序完整
        InOrder ordered = inOrder(documentEventService);
        ordered.verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("CREATE"), isNull(), eq(PaymentStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull());
        ordered.verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("APPROVE"), eq(PaymentStatusEnum.DRAFT.getStatus()),
                eq(PaymentStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
        ordered.verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
        // 过账已回写源单，明细标记成功
        verify(payrollService).applyPayment(PAYROLL_ID, new BigDecimal("400.000000"), PAYMENT_ID);
        assertThat(insertedItem.get().getStatus()).isEqualTo(ErpFinPaymentItemMapper.STATUS_SUCCESS);
        verify(paymentMapper).selectByIdForUpdate(PAYMENT_ID);
    }

    @Test
    void createAndPostPayment_overPayable_throwsBeforeApproveAndPost() {
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "1000.000000", "800.000000"));

        assertThatThrownBy(() -> paymentService.createAndPostPayment(
                paymentReq(item("PAYROLL", PAYROLL_ID, "300.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());

        // 创建阶段即失败：不落库、不审批、不过账、不写事件
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
        verify(paymentMapper, never()).selectById(any());
        verify(paymentMapper, never()).selectByIdForUpdate(any());
        verify(paymentMapper, never()).update(isNull(), any());
        verify(paymentItemMapper, never()).insert(any(ErpFinPaymentItemDO.class));
        verifyNoInteractions(documentEventService);
        verify(payrollService, never()).applyPayment(any(), any(), any());
    }

    @Test
    void createAndPostPayment_declaresTransactionalWithRollbackForException() throws NoSuchMethodException {
        Method method = ErpFinPaymentServiceImpl.class.getMethod(
                "createAndPostPayment", PaymentSaveReqVO.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.rollbackFor()).contains(Exception.class);
    }

    // ========== 采购入/退负向轧差与项目分摊 ==========

    @Test
    void createPayment_purchaseReturnPositiveAmount_throws() {
        when(purchaseReturnMapper.selectById(PURCHASE_RETURN_ID))
                .thenReturn(purchaseReturn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 7L));

        PaymentSaveReqVO reqVO = purchasePaymentReq(item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "100"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_RETURN_AMOUNT_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_purchaseReturnExceedRefundable_throws() {
        when(purchaseReturnMapper.selectById(PURCHASE_RETURN_ID))
                .thenReturn(purchaseReturn(ErpAuditStatus.APPROVE.getStatus(), "1000", "900", 7L));

        PaymentSaveReqVO reqVO = purchasePaymentReq(item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "-200"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_RETURN_AMOUNT_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_purchaseInAndReturn_snapshotsAndAllowsNegativeDetail() {
        when(purchaseInMapper.selectById(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L));
        when(purchaseReturnMapper.selectById(PURCHASE_RETURN_ID))
                .thenReturn(purchaseReturn(ErpAuditStatus.APPROVE.getStatus(), "1000", "200", 1L));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        PaymentSaveReqVO reqVO = purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "500"),
                item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "-300"));

        paymentService.createPayment(reqVO);

        ArgumentCaptor<ErpFinPaymentDO> paymentCaptor = ArgumentCaptor.forClass(ErpFinPaymentDO.class);
        verify(paymentMapper).insert(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getTotalAmount()).isEqualByComparingTo("200.000000");
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper, times(2)).insert(itemCaptor.capture());
        ErpFinPaymentItemDO returnItem = itemCaptor.getAllValues().stream()
                .filter(item -> "PURCHASE_RETURN".equals(item.getBizType())).findFirst().orElseThrow();
        assertThat(returnItem.getAmount()).isEqualByComparingTo("-300.000000");
        assertThat(returnItem.getPayableAmount()).isEqualByComparingTo("1000.000000");
        assertThat(returnItem.getPaidAmount()).isEqualByComparingTo("200.000000");
        assertThat(returnItem.getProjectId()).isEqualTo(1L);
        assertThat(returnItem.getBizNo()).isEqualTo("CTH20261118000001");
    }

    @Test
    void createPayment_purchaseSupplierMismatch_throws() {
        when(purchaseInMapper.selectById(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L));
        PaymentSaveReqVO reqVO = purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "500"));
        reqVO.setPayeeId(SUPPLIER_ID + 1);

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_SUPPLIER_MISMATCH.getCode());
    }

    @Test
    void createPayment_salaryWithPurchaseItem_throws() {
        PaymentSaveReqVO reqVO = paymentReq(item("PURCHASE_IN", PURCHASE_IN_ID, "500"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_ITEM_TYPE_INVALID.getCode());
    }

    @Test
    void createPayment_purchaseWithNonPurchaseItem_throws() {
        PaymentSaveReqVO reqVO = purchasePaymentReq(item("PAYROLL", PAYROLL_ID, "500"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_ITEM_TYPE_INVALID.getCode());
    }

    @Test
    void createPayment_purchaseNetZero_throwsTotalAmountInvalid() {
        when(purchaseInMapper.selectById(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L));
        when(purchaseReturnMapper.selectById(PURCHASE_RETURN_ID))
                .thenReturn(purchaseReturn(ErpAuditStatus.APPROVE.getStatus(), "1000", "0", 1L));
        PaymentSaveReqVO reqVO = purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "300"),
                item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "-300"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_TOTAL_AMOUNT_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void postPayment_purchaseInAndReturn_writesPaymentPriceAndExactAllocations() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setPaymentType(PaymentTypeEnum.PURCHASE.getType());
        payment.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        payment.setPayeeId(SUPPLIER_ID);
        payment.setProjectId(null);
        payment.setTotalAmount(new BigDecimal("200.000000"));
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO inItem = purchasePaymentItem(1L, "PURCHASE_IN", PURCHASE_IN_ID, "400.000000");
        ErpFinPaymentItemDO returnItem = purchasePaymentItem(2L, "PURCHASE_RETURN",
                PURCHASE_RETURN_ID, "-200.000000");
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(inItem, returnItem));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(purchaseInMapper.selectByIdForUpdate(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "100", 1L));
        when(purchaseReturnMapper.selectByIdForUpdate(PURCHASE_RETURN_ID))
                .thenReturn(purchaseReturn(ErpAuditStatus.APPROVE.getStatus(), "500", "0", 2L));

        paymentService.postPayment(PAYMENT_ID);

        ArgumentCaptor<ErpPurchaseInDO> inCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(inCaptor.capture());
        assertThat(inCaptor.getValue().getPaymentPrice()).isEqualByComparingTo("500.000000");
        ArgumentCaptor<ErpPurchaseReturnDO> returnCaptor =
                ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateById(returnCaptor.capture());
        assertThat(returnCaptor.getValue().getRefundPrice()).isEqualByComparingTo("200.000000");
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper, times(2)).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getAllValues())
                .extracting(ErpFinPaymentItemProjectDO::getProjectId,
                        ErpFinPaymentItemProjectDO::getAmount,
                        ErpFinPaymentItemProjectDO::getAllocationBasis)
                .containsExactlyInAnyOrder(
                        tuple(1L, new BigDecimal("400.000000"),
                                ErpFinPaymentItemProjectDO.BASIS_EXACT),
                        tuple(2L, new BigDecimal("-200.000000"),
                                ErpFinPaymentItemProjectDO.BASIS_EXACT));
        verify(paymentItemProjectMapper).deleteByPaymentItemId(1L);
        verify(paymentItemProjectMapper).deleteByPaymentItemId(2L);
    }

    @Test
    void postPayment_crossProjectPayroll_proportionalWithResidualToLargest() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setProjectId(null);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(payrollService.validatePayrollExists(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), "400.000000", "0.000000"));
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(
                payrollItem(1L, 11L, "100.000000"),
                payrollItem(2L, 12L, "100.000000"),
                payrollItem(3L, 13L, "100.000000")));

        paymentService.postPayment(PAYMENT_ID);

        verify(payrollService).applyPayment(PAYROLL_ID, new BigDecimal("400.000000"), PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper, times(3)).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getAllValues())
                .extracting(ErpFinPaymentItemProjectDO::getProjectId,
                        ErpFinPaymentItemProjectDO::getAmount,
                        ErpFinPaymentItemProjectDO::getAllocationBasis)
                .containsExactlyInAnyOrder(
                        tuple(11L, new BigDecimal("133.333334"),
                                ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(12L, new BigDecimal("133.333333"),
                                ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(13L, new BigDecimal("133.333333"),
                                ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL));
        BigDecimal allocationSum = allocationCaptor.getAllValues().stream()
                .map(ErpFinPaymentItemProjectDO::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(allocationSum).isEqualByComparingTo("400.000000");
    }

    @Test
    void markPaymentItemFailed_purchaseIn_reversesPaymentPriceAndDeletesAllocation() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.POSTED.getStatus());
        payment.setPaymentType(PaymentTypeEnum.PURCHASE.getType());
        payment.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        payment.setPayeeId(SUPPLIER_ID);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        ErpFinPaymentItemDO item = purchasePaymentItem(1L, "PURCHASE_IN", PURCHASE_IN_ID, "400.000000");
        item.setStatus(ErpFinPaymentItemMapper.STATUS_SUCCESS);
        item.setPaymentId(PAYMENT_ID);
        when(paymentItemMapper.selectById(1L)).thenReturn(item);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(purchaseInMapper.selectByIdForUpdate(PURCHASE_IN_ID))
                .thenReturn(purchaseIn(ErpAuditStatus.APPROVE.getStatus(), "1000", "400", 1L));
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("银行退回");

        paymentService.markPaymentItemFailed(reqVO);

        ArgumentCaptor<ErpPurchaseInDO> inCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(inCaptor.capture());
        assertThat(inCaptor.getValue().getPaymentPrice()).isEqualByComparingTo("0.000000");
        verify(paymentItemProjectMapper).deleteByPaymentItemId(1L);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(20);
    }

    // ========== 机械台班直接付款 ==========

    @Test
    void createPayment_machineShift_snapshotsPayableAndSupplier() {
        when(machineShiftService.getShiftForUpdate(MACHINE_SHIFT_ID))
                .thenReturn(machineShift("1000.000000", "200.000000"));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));

        Long id = paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SHIFT", MACHINE_SHIFT_ID, "300.00")));

        assertThat(id).isEqualTo(PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayableAmount()).isEqualByComparingTo("1000.000000");
        assertThat(itemCaptor.getValue().getPaidAmount()).isEqualByComparingTo("200.000000");
        assertThat(itemCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(itemCaptor.getValue().getBizNo()).isEqualTo("TB20261118000001");
        verifyNoInteractions(projectCostService);
    }

    @Test
    void postPayment_machineShift_appliesPaymentWithoutCost() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setPaymentType(PaymentTypeEnum.MACHINE.getType());
        payment.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        payment.setPayeeId(SUPPLIER_ID);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "MACHINE_SHIFT", MACHINE_SHIFT_ID, "300.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(machineShiftService.getShiftForUpdate(MACHINE_SHIFT_ID))
                .thenReturn(machineShift("1000.000000", "200.000000"));

        paymentService.postPayment(PAYMENT_ID);

        verify(machineShiftService).applyPayment(
                MACHINE_SHIFT_ID, new BigDecimal("300.000000"), PAYMENT_ID);
        verifyNoInteractions(projectCostService);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocationCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper).insert(allocationCaptor.capture());
        assertThat(allocationCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(allocationCaptor.getValue().getAmount()).isEqualByComparingTo("300.000000");
        assertThat(allocationCaptor.getValue().getAllocationBasis())
                .isEqualTo(ErpFinPaymentItemProjectDO.BASIS_EXACT);
    }

    @Test
    void createPayment_machineShiftDraftReservedExceed_throws() {
        when(machineShiftService.getShiftForUpdate(MACHINE_SHIFT_ID))
                .thenReturn(machineShift("1000.000000", "0.000000"));
        ErpFinPaymentItemDO reservedItem = paymentItem(1L, "MACHINE_SHIFT",
                MACHINE_SHIFT_ID, "500.000000", 0);
        reservedItem.setPaymentId(999L);
        when(paymentItemMapper.selectListByBiz("MACHINE_SHIFT", MACHINE_SHIFT_ID))
                .thenReturn(List.of(reservedItem));
        ErpFinPaymentDO reservedPayment = payment(PaymentStatusEnum.DRAFT.getStatus());
        reservedPayment.setId(999L);
        reservedPayment.setNo("FK20261214000999");
        when(paymentMapper.selectBatchIds(any())).thenReturn(List.of(reservedPayment));

        assertThatThrownBy(() -> paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SHIFT", MACHINE_SHIFT_ID, "600.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_DRAFT_RESERVED_EXCEED.getCode())
                .hasMessageContaining("FK20261214000999");
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_machineShiftApprovedReservedExceed_throws() {
        when(machineShiftService.getShiftForUpdate(MACHINE_SHIFT_ID))
                .thenReturn(machineShift("1000.000000", "0.000000"));
        ErpFinPaymentItemDO reservedItem = paymentItem(1L, "MACHINE_SHIFT",
                MACHINE_SHIFT_ID, "500.000000", 0);
        reservedItem.setPaymentId(999L);
        when(paymentItemMapper.selectListByBiz("MACHINE_SHIFT", MACHINE_SHIFT_ID))
                .thenReturn(List.of(reservedItem));
        ErpFinPaymentDO reservedPayment = payment(PaymentStatusEnum.APPROVED.getStatus());
        reservedPayment.setId(999L);
        when(paymentMapper.selectBatchIds(any())).thenReturn(List.of(reservedPayment));

        assertThatThrownBy(() -> paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SHIFT", MACHINE_SHIFT_ID, "600.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_DRAFT_RESERVED_EXCEED.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void postPayment_draftWithoutAccount_throwsBeforeFundCheck() {
        ErpFinPaymentDO payment = payment(PaymentStatusEnum.APPROVED.getStatus());
        payment.setAccountId(null);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 0)));

        assertThatThrownBy(() -> paymentService.postPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ACCOUNT_REQUIRED.getCode());
        verifyNoInteractions(fundBalanceGuard, payrollService);
        verify(paymentMapper, never()).update(isNull(), any());
    }

    @Test
    void confirmPostPayment_draftWithAccount_approvesAndPostsInOneTransaction() {
        ErpFinPaymentDO draft = payment(PaymentStatusEnum.DRAFT.getStatus());
        draft.setAccountId(null);
        ErpFinPaymentDO approved = payment(PaymentStatusEnum.APPROVED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(draft, approved);
        when(paymentMapper.selectById(PAYMENT_ID)).thenReturn(draft);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID))
                .thenReturn(List.of(pendingPaymentItem("PREPAY", 400)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        PaymentConfirmReqVO reqVO = confirmReq(1L);

        paymentService.confirmPostPayment(reqVO);

        verify(paymentMapper, times(3)).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("APPROVE"), eq(PaymentStatusEnum.DRAFT.getStatus()),
                eq(PaymentStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void confirmPostPayment_approved_postsWithoutSecondApproval() {
        ErpFinPaymentDO approved = payment(PaymentStatusEnum.APPROVED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(approved);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID))
                .thenReturn(List.of(pendingPaymentItem("PREPAY", 400)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        PaymentConfirmReqVO reqVO = confirmReq(1L);

        paymentService.confirmPostPayment(reqVO);

        verify(paymentMapper, times(2)).update(isNull(), any());
        verify(documentEventService, never()).record(eq(DocumentBizTypeConstants.PAYMENT),
                eq(PAYMENT_ID), eq("APPROVE"), any(), any(), any(), any(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void confirmPostPayment_withoutAccount_throwsBeforeUpdate() {
        ErpFinPaymentDO draft = payment(PaymentStatusEnum.DRAFT.getStatus());
        draft.setAccountId(null);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(draft);
        PaymentConfirmReqVO reqVO = confirmReq(null);

        assertThatThrownBy(() -> paymentService.confirmPostPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ACCOUNT_REQUIRED.getCode());
        verify(paymentMapper, never()).update(isNull(), any());
    }

    @Test
    void confirmPostPayment_voided_throws() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.VOIDED.getStatus()));

        assertThatThrownBy(() -> paymentService.confirmPostPayment(confirmReq(1L)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_CONFIRM_POST_FAIL_STATUS.getCode());
    }

    @Test
    void returnPayment_draft_deletesDraftAndRecordsReason() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.DRAFT.getStatus()));
        when(paymentMapper.delete(any())).thenReturn(1);
        CashSettlementReturnReqVO reqVO = new CashSettlementReturnReqVO();
        reqVO.setId(PAYMENT_ID);
        reqVO.setReturnReason("账户信息不符");

        paymentService.returnPayment(reqVO);

        verify(paymentItemProjectMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentItemMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentMapper).delete(any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("RETURN"), eq(PaymentStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), eq("账户信息不符"), isNull());
    }

    @Test
    void returnPayment_approved_deletesAndRecordsFromStatus() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentMapper.delete(any())).thenReturn(1);
        CashSettlementReturnReqVO reqVO = new CashSettlementReturnReqVO();
        reqVO.setId(PAYMENT_ID);
        reqVO.setReturnReason("历史审批单退回");

        paymentService.returnPayment(reqVO);

        verify(paymentItemProjectMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentItemMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentMapper).delete(any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("RETURN"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                isNull(), isNull(), eq("历史审批单退回"), isNull());
    }

    @Test
    void returnPayment_posted_reversesItemsAndReturnsToDraft() {
        long itemId = 881L;
        ErpFinPaymentDO posted = payment(PaymentStatusEnum.POSTED.getStatus());
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(itemId).paymentId(PAYMENT_ID).bizType(PaymentItemBizTypeEnum.OTHER.getBizType())
                .status(ErpFinPaymentItemMapper.STATUS_SUCCESS).amount(new BigDecimal("100")).build();
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(posted);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        CashSettlementReturnReqVO reqVO = new CashSettlementReturnReqVO();
        reqVO.setId(PAYMENT_ID);
        reqVO.setReturnReason("付款金额有误");

        paymentService.returnPayment(reqVO);

        verify(projectCostService).reverseCostBySourceItem(DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, itemId);
        verify(paymentItemProjectMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentMapper).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("RETURN"), eq(PaymentStatusEnum.POSTED.getStatus()),
                eq(PaymentStatusEnum.DRAFT.getStatus()), isNull(), eq("付款金额有误"), isNull());
    }

    // ========== 构造辅助 ==========

    private static PaymentSaveReqVO paymentReq(PaymentItemSaveReqVO... items) {
        PaymentSaveReqVO reqVO = new PaymentSaveReqVO();
        reqVO.setPaymentType(PaymentTypeEnum.SALARY.getType());
        reqVO.setPayeeType(PayeeTypeEnum.WORKER.getType());
        reqVO.setPayeeId(11L);
        reqVO.setAccountId(1L);
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setProjectId(1L);
        reqVO.setItems(List.of(items));
        return reqVO;
    }

    private static PaymentSaveReqVO purchasePaymentReq(PaymentItemSaveReqVO... items) {
        PaymentSaveReqVO reqVO = new PaymentSaveReqVO();
        reqVO.setPaymentType(PaymentTypeEnum.PURCHASE.getType());
        reqVO.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        reqVO.setPayeeId(SUPPLIER_ID);
        reqVO.setAccountId(1L);
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setItems(List.of(items));
        return reqVO;
    }

    private static PaymentSaveReqVO machinePaymentReq(PaymentItemSaveReqVO... items) {
        PaymentSaveReqVO reqVO = new PaymentSaveReqVO();
        reqVO.setPaymentType(PaymentTypeEnum.MACHINE.getType());
        reqVO.setPayeeType(PayeeTypeEnum.SUPPLIER.getType());
        reqVO.setPayeeId(SUPPLIER_ID);
        reqVO.setAccountId(1L);
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setItems(List.of(items));
        return reqVO;
    }

    private static ErpMachineSettlementDO machineSettlement(Integer status, String payableAmount,
                                                            String paidAmount) {
        return ErpMachineSettlementDO.builder()
                .id(MACHINE_SETTLEMENT_ID)
                .no("JXJS20261118000001")
                .supplierId(SUPPLIER_ID)
                .projectId(1L)
                .periodYm("2026-11")
                .settleDate(PAYMENT_DATE)
                .payableAmount(new BigDecimal(payableAmount))
                .paidAmount(new BigDecimal(paidAmount))
                .status(status)
                .build();
    }

    private static ErpMachineShiftDO machineShift(String amount, String paidAmount) {
        return ErpMachineShiftDO.builder()
                .id(MACHINE_SHIFT_ID)
                .no("TB20261118000001")
                .projectId(1L)
                .machineId(2L)
                .supplierId(SUPPLIER_ID)
                .workDate(PAYMENT_DATE)
                .amount(new BigDecimal(amount))
                .paidAmount(new BigDecimal(paidAmount))
                .status(cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum
                        .CONFIRMED.getStatus())
                .build();
    }

    private static PaymentItemSaveReqVO item(String bizType, Long bizId, String amount) {
        PaymentItemSaveReqVO reqVO = new PaymentItemSaveReqVO();
        reqVO.setBizType(bizType);
        reqVO.setBizId(bizId);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static ErpAccountDO account() {
        return ErpAccountDO.builder().id(1L).name("基本户").status(0).build();
    }

    private static ErpFinPaymentDO payment(Integer status) {
        return ErpFinPaymentDO.builder()
                .id(PAYMENT_ID)
                .no("FK20261118000001")
                .paymentType(PaymentTypeEnum.SALARY.getType())
                .payeeType(PayeeTypeEnum.WORKER.getType())
                .payeeId(11L)
                .accountId(1L)
                .paymentMethod("BANK")
                .paymentDate(PAYMENT_DATE)
                .totalAmount(new BigDecimal("400.000000"))
                .status(status)
                .projectId(1L)
                .build();
    }

    private static ErpFinPaymentItemDO pendingPaymentItem(String bizType, long amount) {
        return ErpFinPaymentItemDO.builder()
                .id(1L)
                .paymentId(PAYMENT_ID)
                .bizType(bizType)
                .amount(BigDecimal.valueOf(amount))
                .status(ErpFinPaymentItemMapper.STATUS_PENDING)
                .build();
    }

    private static PaymentConfirmReqVO confirmReq(Long accountId) {
        PaymentConfirmReqVO reqVO = new PaymentConfirmReqVO();
        reqVO.setId(PAYMENT_ID);
        reqVO.setAccountId(accountId);
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setPaymentMethod("BANK");
        reqVO.setRemark("出纳核对");
        return reqVO;
    }

    private static ErpFinPaymentItemDO purchasePaymentItem(Long id, String bizType, Long bizId,
                                                           String amount) {
        return ErpFinPaymentItemDO.builder()
                .id(id)
                .paymentId(PAYMENT_ID)
                .bizType(bizType)
                .bizId(bizId)
                .payableAmount(new BigDecimal("1000.000000"))
                .paidAmount(BigDecimal.ZERO)
                .amount(new BigDecimal(amount))
                .status(ErpFinPaymentItemMapper.STATUS_PENDING)
                .build();
    }

    @Test
    void createAndPostMealPayment_updatesPaidAmountAndWritesAllocation() {
        Long mealRecordId = 970L;
        ErpMealRecordDO mealRecord = ErpMealRecordDO.builder()
                .id(mealRecordId)
                .no("CF20261215000001")
                .projectId(1L)
                .totalAmount(new BigDecimal("360.000000"))
                .paidAmount(BigDecimal.ZERO)
                .status(MealRecordStatusEnum.CONFIRMED.getStatus())
                .build();
        when(mealRecordService.getMealRecordForUpdate(mealRecordId)).thenReturn(mealRecord);
        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), mealRecordId))
                .thenReturn(List.of());
        when(noRedisDAO.generate(ErpNoRedisDAO.PAYMENT_NO_PREFIX)).thenReturn("FK20261215000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO entity = invocation.getArgument(0);
            entity.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));

        PaymentSaveReqVO reqVO = new PaymentSaveReqVO();
        reqVO.setPaymentType(PaymentTypeEnum.MEAL.getType());
        reqVO.setPayeeType(PayeeTypeEnum.OTHER.getType());
        reqVO.setPaymentMethod("BANK");
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setProjectId(1L);
        reqVO.setItems(List.of(item(PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), mealRecordId, "360.00")));

        Long createdId = paymentService.createPayment(reqVO);
        assertThat(createdId).isEqualTo(PAYMENT_ID);

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder()
                .id(PAYMENT_ID)
                .no("FK20261215000001")
                .paymentType(PaymentTypeEnum.MEAL.getType())
                .payeeType(PayeeTypeEnum.OTHER.getType())
                .accountId(8L)
                .totalAmount(new BigDecimal("360.000000"))
                .status(PaymentStatusEnum.APPROVED.getStatus())
                .build();
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), mealRecordId, "360.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        when(paymentItemMapper.updateById(any(ErpFinPaymentItemDO.class))).thenReturn(1);

        paymentService.postPayment(PAYMENT_ID);

        verify(mealRecordService).applyPayment(mealRecordId, new BigDecimal("360.000000"), PAYMENT_ID);
        verify(projectCostService, never()).addCost(any(ProjectCostSaveReqVO.class));
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper).insert(allocCaptor.capture());
        assertThat(allocCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(allocCaptor.getValue().getAmount()).isEqualByComparingTo("360.000000");
    }

    private static ErpPurchaseInDO purchaseIn(Integer status, String totalPrice, String paymentPrice,
                                              Long projectId) {
        return ErpPurchaseInDO.builder()
                .id(PURCHASE_IN_ID)
                .no("CGRK20261118000001")
                .status(status)
                .supplierId(SUPPLIER_ID)
                .projectId(projectId)
                .totalPrice(new BigDecimal(totalPrice))
                .paymentPrice(new BigDecimal(paymentPrice))
                .build();
    }

    private static ErpPurchaseReturnDO purchaseReturn(Integer status, String totalPrice, String refundPrice,
                                                      Long projectId) {
        return ErpPurchaseReturnDO.builder()
                .id(PURCHASE_RETURN_ID)
                .no("CTH20261118000001")
                .status(status)
                .supplierId(SUPPLIER_ID)
                .projectId(projectId)
                .totalPrice(new BigDecimal(totalPrice))
                .refundPrice(new BigDecimal(refundPrice))
                .build();
    }

    private static ErpPayrollItemDO payrollItem(Long id, Long projectId, String netAmount) {
        return ErpPayrollItemDO.builder()
                .id(id)
                .payrollId(PAYROLL_ID)
                .workerId(100L + id)
                .projectId(projectId)
                .netAmount(new BigDecimal(netAmount))
                .build();
    }

    private static ErpFinPaymentItemDO paymentItem(Long id, String bizType, Long bizId,
                                                         String amount, Integer status) {
        return ErpFinPaymentItemDO.builder()
                .id(id)
                .paymentId(PAYMENT_ID)
                .bizType(bizType)
                .bizId(bizId)
                .payableAmount(new BigDecimal("1000.000000"))
                .paidAmount(BigDecimal.ZERO)
                .amount(new BigDecimal(amount))
                .status(status)
                .build();
    }

    private static ErpPayrollDO payroll(Integer status, String totalNet, String paid) {
        return ErpPayrollDO.builder()
                .id(PAYROLL_ID)
                .no("GZ20261118000001")
                .periodYm("2026-11")
                .scopeType("ALL")
                .status(status)
                .taxEnabled(false)
                .totalGrossAmount(new BigDecimal(totalNet))
                .totalNetAmount(new BigDecimal(totalNet))
                .paidAmount(new BigDecimal(paid))
                .build();
    }

    private static ErpFinLoanDO loan(Integer status, String amount) {
        return ErpFinLoanDO.builder()
                .id(LOAN_ID)
                .no("JZ20261118000001")
                .borrowerType("WORKER")
                .borrowerId(11L)
                .amount(new BigDecimal(amount))
                .offsetAmount(BigDecimal.ZERO)
                .balanceAmount(new BigDecimal(amount))
                .status(status)
                .build();
    }

    private static ErpFinReimburseDO reimburse(Integer status, String approved, String paid) {
        return ErpFinReimburseDO.builder()
                .id(REIMBURSE_ID)
                .no("BX20261118000001")
                .applicantType("WORKER")
                .applicantId(11L)
                .reimburseDate(PAYMENT_DATE)
                .totalAmount(new BigDecimal(approved))
                .approvedAmount(new BigDecimal(approved))
                .paidAmount(new BigDecimal(paid))
                .payWithSalary(false)
                .status(status)
                .build();
    }

}
