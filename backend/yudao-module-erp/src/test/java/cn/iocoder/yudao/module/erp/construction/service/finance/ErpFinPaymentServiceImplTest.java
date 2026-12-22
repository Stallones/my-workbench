package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyKey;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyResolver;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSource;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSourceRegistry;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSourceSnapshot;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ACCOUNT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_CONFIRM_POST_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_DRAFT_RESERVED_EXCEED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_RETURN_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_ITEM_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_PAYEE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_NET_AMOUNT_NOT_POSITIVE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_POST_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_ITEM_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_RETURN_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_PROJECT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_TOTAL_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_VOID_FAIL_POSTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
 * 覆盖：编排层校验（部分付款快照、超付/重复明细、在途占用、付款类型兼容性）、
 * 确定性 (bizType, bizId) 过账顺序、失败重发反冲、退回待确认、状态机约束与收款方回填。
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
    private static final Long PURCHASE_IN_ID = 900L;
    private static final Long PURCHASE_RETURN_ID = 901L;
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
    private ErpProjectService projectService;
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

    private final Map<String, FakeSource> sourcesByType = new LinkedHashMap<>();
    private final List<String> globalPostLog = new ArrayList<>();
    private final Map<CounterpartyKey, String> counterpartyNames = new LinkedHashMap<>();
    private final Map<Long, String> fallbackPayeeNames = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        sourcesByType.clear();
        globalPostLog.clear();
        counterpartyNames.clear();
        fallbackPayeeNames.clear();

        List<PayableSource> list = new ArrayList<>();
        list.add(register(new FakeSource("PURCHASE_IN", "PURCHASE", true, false)));
        list.add(register(new FakeSource("PURCHASE_RETURN", "PURCHASE", true, true)));
        list.add(register(new FakeSource("PAYROLL", null, true, false)));
        list.add(register(new FakeSource("REIMBURSE", null, true, false)));
        list.add(register(new FakeSource("MACHINE_SETTLEMENT", "MACHINE", true, false)));
        list.add(register(new FakeSource("MACHINE_SHIFT", "MACHINE", true, false)));
        list.add(register(new FakeSource("MEAL_RECORD", "MEAL", true, false)));
        list.add(register(new FakeSource("MEAL_SETTLEMENT", "MEAL", true, false)));
        list.add(register(new FakeSource("LOAN", null, false, false)));
        list.add(register(new FakeSource("TAX", null, false, false)));
        list.add(register(new FakeSource("OTHER", null, false, false)));
        list.add(register(new FakeSource("SUBCONTRACT_SETTLEMENT", null, false, false)));
        list.add(register(new FakeSource("PREPAY", null, false, false)));

        PayableSourceRegistry registry = new PayableSourceRegistry(list);
        CounterpartyResolver fakeCounterpartyResolver = new CounterpartyResolver() {
            @Override
            public Map<CounterpartyKey, String> resolveNames(Collection<CounterpartyKey> keys) {
                Map<CounterpartyKey, String> result = new LinkedHashMap<>();
                for (CounterpartyKey key : keys) {
                    String name = counterpartyNames.get(key);
                    if (name != null) {
                        result.put(key, name);
                    }
                }
                return result;
            }

            @Override
            public Map<Long, String> resolveFallbackPaymentPayeeNames(Map<Long, String> missingPaymentTypesById) {
                Map<Long, String> result = new LinkedHashMap<>();
                missingPaymentTypesById.keySet().forEach(id -> {
                    if (fallbackPayeeNames.containsKey(id)) {
                        result.put(id, fallbackPayeeNames.get(id));
                    }
                });
                return result;
            }
        };
        ReflectionTestUtils.setField(paymentService, "payableSourceRegistry", registry);
        ReflectionTestUtils.setField(paymentService, "counterpartyResolver", fakeCounterpartyResolver);
    }

    private FakeSource register(FakeSource source) {
        sourcesByType.put(source.bizType(), source);
        return source;
    }

    private FakeSource src(String bizType) {
        return sourcesByType.get(bizType);
    }

    // ========== 创建与建单校验 ==========

    @Test
    void createPayment_partialPayroll_snapshotsPayableAndPaid() {
        src("PAYROLL").putSnapshot(PAYROLL_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), new BigDecimal("400.000000"),
                        null, "GZ-500", null, Set.of()));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", PAYROLL_ID, "400.00"));

        Long id = paymentService.createPayment(reqVO);

        assertThat(id).isEqualTo(PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentDO> paymentCaptor = ArgumentCaptor.forClass(ErpFinPaymentDO.class);
        verify(paymentMapper).insert(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getTotalAmount()).isEqualByComparingTo("400.000000");
        assertThat(paymentCaptor.getValue().getStatus()).isEqualTo(PaymentStatusEnum.DRAFT.getStatus());
        assertThat(paymentCaptor.getValue().getPaymentMethod()).isEqualTo("BANK");
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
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
        src("PAYROLL").putSnapshot(PAYROLL_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), new BigDecimal("800.000000"),
                        null, "GZ-500", null, Set.of()));
        PaymentSaveReqVO reqVO = paymentReq(item("PAYROLL", PAYROLL_ID, "300.00"));

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_duplicateItem_throws() {
        src("PAYROLL").putSnapshot(PAYROLL_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), BigDecimal.ZERO,
                        null, "GZ-500", null, Set.of()));
        PaymentSaveReqVO reqVO = paymentReq(
                item("PAYROLL", PAYROLL_ID, "100.00"),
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
        PaymentSaveReqVO reqVO = paymentReq(
                item("OTHER", null, "100.00"),
                item("OTHER", null, "200.00"));

        Long id = paymentService.createPayment(reqVO);

        assertThat(id).isEqualTo(PAYMENT_ID);
        verify(paymentItemMapper, times(2)).insert(any(ErpFinPaymentItemDO.class));
    }

    @Test
    void createPayment_headerProjectMismatchSource_throws() {
        src("PURCHASE_IN").putSnapshot(PURCHASE_IN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), BigDecimal.ZERO,
                        1L, "CGRK-1", SUPPLIER_ID, Set.of(1L)));
        PaymentSaveReqVO reqVO = purchasePaymentReq(item("PURCHASE_IN", PURCHASE_IN_ID, "100.00"));
        reqVO.setProjectId(2L);

        assertThatThrownBy(() -> paymentService.createPayment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_PROJECT_MISMATCH.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_purchaseReturnPositiveOrOverRefund_throws() {
        src("PURCHASE_RETURN").putSnapshot(PURCHASE_RETURN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), new BigDecimal("900"),
                        7L, "CTH-1", SUPPLIER_ID, Set.of(7L)));

        assertThatThrownBy(() -> paymentService.createPayment(
                purchasePaymentReq(item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "100"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_RETURN_AMOUNT_INVALID.getCode());

        assertThatThrownBy(() -> paymentService.createPayment(
                purchasePaymentReq(item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "-200"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_RETURN_AMOUNT_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_purchaseInAndReturn_snapshotsAndAllowsNegativeDetail() {
        src("PURCHASE_IN").putSnapshot(PURCHASE_IN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), BigDecimal.ZERO,
                        1L, "CGRK20261118000001", SUPPLIER_ID, Set.of(1L)));
        src("PURCHASE_RETURN").putSnapshot(PURCHASE_RETURN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), new BigDecimal("200"),
                        1L, "CTH20261118000001", SUPPLIER_ID, Set.of(1L)));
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
                .filter(i -> "PURCHASE_RETURN".equals(i.getBizType())).findFirst().orElseThrow();
        assertThat(returnItem.getAmount()).isEqualByComparingTo("-300.000000");
        assertThat(returnItem.getBizNo()).isEqualTo("CTH20261118000001");
    }

    @Test
    void createPayment_paymentTypeAndPayeeCompatibilityGuards() {
        assertThatThrownBy(() -> paymentService.createPayment(
                paymentReq(item("PURCHASE_IN", PURCHASE_IN_ID, "500"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_ITEM_TYPE_INVALID.getCode());

        assertThatThrownBy(() -> paymentService.createPayment(
                purchasePaymentReq(item("PAYROLL", PAYROLL_ID, "500"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_ITEM_TYPE_INVALID.getCode());

        assertThatThrownBy(() -> paymentService.createPayment(
                machinePaymentReq(item("TAX", 0L, "50.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_MACHINE_ITEM_TYPE_INVALID.getCode());

        PaymentSaveReqVO nonSupplierMachine = machinePaymentReq(
                item("MACHINE_SETTLEMENT", 950L, "300.00"));
        nonSupplierMachine.setPayeeType(PayeeTypeEnum.OTHER.getType());
        nonSupplierMachine.setPayeeId(null);
        assertThatThrownBy(() -> paymentService.createPayment(nonSupplierMachine))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_MACHINE_PAYEE_INVALID.getCode());
    }

    @Test
    void createPayment_purchaseNetZero_throwsTotalAmountInvalid() {
        src("PURCHASE_IN").putSnapshot(PURCHASE_IN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), BigDecimal.ZERO,
                        1L, "CGRK-1", SUPPLIER_ID, Set.of(1L)));
        src("PURCHASE_RETURN").putSnapshot(PURCHASE_RETURN_ID,
                new PayableSourceSnapshot(new BigDecimal("1000"), BigDecimal.ZERO,
                        1L, "CTH-1", SUPPLIER_ID, Set.of(1L)));

        assertThatThrownBy(() -> paymentService.createPayment(purchasePaymentReq(
                item("PURCHASE_IN", PURCHASE_IN_ID, "300"),
                item("PURCHASE_RETURN", PURCHASE_RETURN_ID, "-300"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_TOTAL_AMOUNT_INVALID.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
    }

    @Test
    void createPayment_draftAndApprovedReservedExceed_throws() {
        src("MACHINE_SHIFT").putSnapshot(MACHINE_SHIFT_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), BigDecimal.ZERO,
                        1L, "TB20261118000001", SUPPLIER_ID, Set.of(1L)));
        ErpFinPaymentItemDO reservedItem = paymentItem(1L, "MACHINE_SHIFT",
                MACHINE_SHIFT_ID, "500.000000", 0);
        reservedItem.setPaymentId(999L);
        when(paymentItemMapper.selectListByBiz("MACHINE_SHIFT", MACHINE_SHIFT_ID))
                .thenReturn(List.of(reservedItem));

        ErpFinPaymentDO reservedDraft = payment(PaymentStatusEnum.DRAFT.getStatus());
        reservedDraft.setId(999L);
        reservedDraft.setNo("FK20261214000999");
        when(paymentMapper.selectBatchIds(any())).thenReturn(List.of(reservedDraft));
        assertThatThrownBy(() -> paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SHIFT", MACHINE_SHIFT_ID, "600.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_DRAFT_RESERVED_EXCEED.getCode())
                .hasMessageContaining("FK20261214000999");

        reservedDraft.setStatus(PaymentStatusEnum.APPROVED.getStatus());
        assertThatThrownBy(() -> paymentService.createPayment(machinePaymentReq(
                item("MACHINE_SHIFT", MACHINE_SHIFT_ID, "600.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_DRAFT_RESERVED_EXCEED.getCode());
    }

    // ========== 过账与 DB-1 确定性顺序 ==========

    @Test
    void postPayment_sortsPendingItemsDeterministicallyByBizTypeThenBizId() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(
                paymentItem(1L, "REIMBURSE", 20L, "100.000000", 0),
                paymentItem(2L, "PAYROLL", 30L, "100.000000", 0),
                paymentItem(3L, "PAYROLL", 10L, "100.000000", 0),
                paymentItem(4L, "REIMBURSE", 5L, "100.000000", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.postPayment(PAYMENT_ID);

        assertThat(globalPostLog).containsExactly(
                "PAYROLL:10",
                "PAYROLL:30",
                "REIMBURSE:5",
                "REIMBURSE:20");
    }

    @Test
    void postPayment_partialSource_dispatchesToSourceAndMarksItemSuccess() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.postPayment(PAYMENT_ID);

        assertThat(src("PAYROLL").postedBizIds).containsExactly(PAYROLL_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(ErpFinPaymentItemMapper.STATUS_SUCCESS);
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
        verifyNoInteractions(paymentItemMapper);
        assertThat(globalPostLog).isEmpty();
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
    void postPayment_retry_onlyProcessesPendingItems() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.FAILED.getStatus()));
        ErpFinPaymentItemDO successItem = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 10);
        ErpFinPaymentItemDO retryItem = paymentItem(2L, "PAYROLL", 501L, "200.000000", 0);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(successItem, retryItem));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.postPayment(PAYMENT_ID);

        verify(paymentItemMapper).resetFailedItems(PAYMENT_ID);
        assertThat(src("PAYROLL").postedBizIds).containsExactly(501L);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper, times(1)).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getId()).isEqualTo(2L);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.FAILED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());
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
        verifyNoInteractions(fundBalanceGuard);
        verify(paymentMapper, never()).update(isNull(), any());
    }

    // ========== 失败反冲、作废、确认过账、退回 ==========

    @Test
    void markPaymentItemFailed_reversesSourceClearsAllocationAndSetsFailed() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        ErpFinPaymentItemDO item = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 10);
        when(paymentItemMapper.selectById(1L)).thenReturn(item);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("账户余额不足");

        paymentService.markPaymentItemFailed(reqVO);

        verify(paymentItemProjectMapper).deleteByPaymentItemId(1L);
        assertThat(src("PAYROLL").reversedBizIds).containsExactly(PAYROLL_ID);
        ArgumentCaptor<ErpFinPaymentItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinPaymentItemDO.class);
        verify(paymentItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getStatus()).isEqualTo(20);
        assertThat(itemCaptor.getValue().getFailReason()).isEqualTo("账户余额不足");
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("FAIL"), eq(PaymentStatusEnum.POSTED.getStatus()),
                eq(PaymentStatusEnum.FAILED.getStatus()), isNull(), eq("账户余额不足"), isNull());
    }

    @Test
    void markPaymentItemFailed_notSuccessAndConcurrentReRead_rejectsWithoutReverse() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        ErpFinPaymentItemDO firstRead = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 10);
        ErpFinPaymentItemDO secondRead = paymentItem(1L, "PAYROLL", PAYROLL_ID, "400.000000", 20);
        when(paymentItemMapper.selectById(1L)).thenReturn(firstRead, secondRead);
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("并发已处理");

        assertThatThrownBy(() -> paymentService.markPaymentItemFailed(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_FAIL_STATUS.getCode());
        assertThat(src("PAYROLL").reversedBizIds).isEmpty();
        verify(paymentMapper, never()).update(isNull(), any());
    }

    @Test
    void markPaymentItemFailed_remainingNetNotPositiveWithNegativeItem_throws() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        ErpFinPaymentItemDO inItem = paymentItem(1L, "PURCHASE_IN", PURCHASE_IN_ID, "300.000000", 10);
        ErpFinPaymentItemDO retItem = paymentItem(2L, "PURCHASE_RETURN", PURCHASE_RETURN_ID, "-300.000000", 10);
        when(paymentItemMapper.selectById(1L)).thenReturn(inItem);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(inItem, retItem));
        PaymentFailReqVO reqVO = new PaymentFailReqVO();
        reqVO.setItemId(1L);
        reqVO.setFailReason("测试");

        assertThatThrownBy(() -> paymentService.markPaymentItemFailed(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_NET_AMOUNT_NOT_POSITIVE.getCode());
        assertThat(src("PURCHASE_IN").reversedBizIds).isEmpty();
    }

    @Test
    void reverseSuccessItems_reversesOnlySuccessItemsAndReturnsFlag() {
        ErpFinPaymentItemDO pending = paymentItem(1L, "REIMBURSE", 55L, "100.000000",
                ErpFinPaymentItemMapper.STATUS_PENDING);
        ErpFinPaymentItemDO success = paymentItem(2L, "REIMBURSE", 55L, "200.000000",
                ErpFinPaymentItemMapper.STATUS_SUCCESS);
        when(paymentItemMapper.selectListByBiz("REIMBURSE", 55L)).thenReturn(List.of(pending, success));
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        when(paymentItemMapper.selectById(2L)).thenReturn(success);
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        boolean reversed = paymentService.reverseSuccessItems("REIMBURSE", 55L, "报销作废 BX-55");

        assertThat(reversed).isTrue();
        assertThat(src("REIMBURSE").reversedBizIds).containsExactly(55L);
        verify(paymentItemMapper, never()).selectById(1L);

        when(paymentItemMapper.selectListByBiz("REIMBURSE", 56L)).thenReturn(List.of(pending));
        assertThat(paymentService.reverseSuccessItems("REIMBURSE", 56L, "报销作废 BX-56")).isFalse();
    }

    @Test
    void voidPayment_postedThrowsAndApprovedSetsVoided() {
        when(paymentMapper.selectById(PAYMENT_ID)).thenReturn(payment(PaymentStatusEnum.POSTED.getStatus()));
        assertThatThrownBy(() -> paymentService.voidPayment(PAYMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_VOID_FAIL_POSTED.getCode());

        when(paymentMapper.selectById(PAYMENT_ID)).thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        paymentService.voidPayment(PAYMENT_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("VOID"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.VOIDED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void confirmPostPayment_coversDraftApprovedMissingAccountAndVoided() {
        ErpFinPaymentDO draft = payment(PaymentStatusEnum.DRAFT.getStatus());
        draft.setAccountId(null);
        ErpFinPaymentDO approved = payment(PaymentStatusEnum.APPROVED.getStatus());
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(draft, approved);
        when(paymentMapper.selectById(PAYMENT_ID)).thenReturn(draft);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID))
                .thenReturn(List.of(paymentItem(1L, "PREPAY", null, "400", 0)));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        paymentService.confirmPostPayment(confirmReq(1L));

        verify(paymentMapper, times(3)).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("APPROVE"), eq(PaymentStatusEnum.DRAFT.getStatus()),
                eq(PaymentStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("POST"), eq(PaymentStatusEnum.APPROVED.getStatus()),
                eq(PaymentStatusEnum.POSTED.getStatus()), isNull(), isNull(), isNull());

        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(draft);
        assertThatThrownBy(() -> paymentService.confirmPostPayment(confirmReq(null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ACCOUNT_REQUIRED.getCode());

        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(payment(PaymentStatusEnum.VOIDED.getStatus()));
        assertThatThrownBy(() -> paymentService.confirmPostPayment(confirmReq(1L)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_CONFIRM_POST_FAIL_STATUS.getCode());
    }

    @Test
    void returnPayment_draftApprovedAndPostedTransitions() {
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.DRAFT.getStatus()));
        when(paymentMapper.delete(any())).thenReturn(1);
        CashSettlementReturnReqVO draftReq = new CashSettlementReturnReqVO();
        draftReq.setId(PAYMENT_ID);
        draftReq.setReturnReason("账户信息不符");

        paymentService.returnPayment(draftReq);
        verify(paymentItemProjectMapper).deleteByPaymentId(PAYMENT_ID);
        verify(paymentItemMapper).deleteByPaymentId(PAYMENT_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("RETURN"), eq(PaymentStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), eq("账户信息不符"), isNull());

        ErpFinPaymentDO posted = payment(PaymentStatusEnum.POSTED.getStatus());
        ErpFinPaymentItemDO item = paymentItem(881L, "OTHER", null, "100", 10);
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID)).thenReturn(posted);
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID)).thenReturn(List.of(item));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);
        CashSettlementReturnReqVO postedReq = new CashSettlementReturnReqVO();
        postedReq.setId(PAYMENT_ID);
        postedReq.setReturnReason("付款金额有误");

        paymentService.returnPayment(postedReq);
        assertThat(src("OTHER").reversedItemIds).containsExactly(881L);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT), eq(PAYMENT_ID),
                eq("RETURN"), eq(PaymentStatusEnum.POSTED.getStatus()),
                eq(PaymentStatusEnum.DRAFT.getStatus()), isNull(), eq("付款金额有误"), isNull());

        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.VOIDED.getStatus()));
        assertThatThrownBy(() -> paymentService.returnPayment(postedReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_RETURN_FAIL_STATUS.getCode());
    }

    // ========== 一步创建并过账 + 查询回填 ==========

    @Test
    void createAndPostPayment_success_createsApprovesAndPosts() {
        src("PAYROLL").putSnapshot(PAYROLL_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), BigDecimal.ZERO,
                        null, "GZ-500", null, Set.of()));
        when(noRedisDAO.generate(anyString())).thenReturn("FK20261118000001");
        doAnswer(invocation -> {
            ErpFinPaymentDO p = invocation.getArgument(0);
            p.setId(PAYMENT_ID);
            return 1;
        }).when(paymentMapper).insert(any(ErpFinPaymentDO.class));
        AtomicReference<ErpFinPaymentItemDO> insertedItem = new AtomicReference<>();
        doAnswer(invocation -> {
            insertedItem.set(invocation.getArgument(0));
            return 1;
        }).when(paymentItemMapper).insert(any(ErpFinPaymentItemDO.class));
        when(paymentItemMapper.selectListByPaymentId(PAYMENT_ID))
                .thenAnswer(invocation -> List.of(insertedItem.get()));
        when(paymentMapper.selectById(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.DRAFT.getStatus()));
        when(paymentMapper.selectByIdForUpdate(PAYMENT_ID))
                .thenReturn(payment(PaymentStatusEnum.APPROVED.getStatus()));
        when(paymentMapper.update(isNull(), any())).thenReturn(1);

        Long id = paymentService.createAndPostPayment(paymentReq(item("PAYROLL", PAYROLL_ID, "400.00")));

        assertThat(id).isEqualTo(PAYMENT_ID);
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
        assertThat(src("PAYROLL").postedBizIds).containsExactly(PAYROLL_ID);
        assertThat(insertedItem.get().getStatus()).isEqualTo(ErpFinPaymentItemMapper.STATUS_SUCCESS);
    }

    @Test
    void createAndPostPayment_overPayable_throwsBeforeApproveAndPost() {
        src("PAYROLL").putSnapshot(PAYROLL_ID,
                new PayableSourceSnapshot(new BigDecimal("1000.000000"), new BigDecimal("800.000000"),
                        null, "GZ-500", null, Set.of()));

        assertThatThrownBy(() -> paymentService.createAndPostPayment(
                paymentReq(item("PAYROLL", PAYROLL_ID, "300.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(paymentMapper, never()).insert(any(ErpFinPaymentDO.class));
        verifyNoInteractions(documentEventService);
    }

    @Test
    void createAndPostPayment_declaresTransactionalWithRollbackForException() throws NoSuchMethodException {
        Method method = ErpFinPaymentServiceImpl.class.getMethod(
                "createAndPostPayment", PaymentSaveReqVO.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.rollbackFor()).contains(Exception.class);
    }

    @Test
    void getPaymentPage_resolvesPayeeNamesAndFallbackViaCounterpartyResolver() {
        ErpFinPaymentDO workerPay = payment(PaymentStatusEnum.POSTED.getStatus());
        ErpFinPaymentDO mealPay = ErpFinPaymentDO.builder()
                .id(801L).no("FK-MEAL").paymentType("MEAL").payeeType("OTHER").build();
        when(paymentMapper.selectPage(any(PaymentPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(workerPay, mealPay), 2L));
        counterpartyNames.put(new CounterpartyKey("WORKER", 11L), "李工人");
        fallbackPayeeNames.put(801L, "工地食堂");

        PageResult<PaymentRespVO> page = paymentService.getPaymentPage(new PaymentPageReqVO());

        assertThat(page.getList()).hasSize(2);
        assertThat(page.getList().get(0).getPayeeName()).isEqualTo("李工人");
        assertThat(page.getList().get(1).getPayeeName()).isEqualTo("工地食堂");
    }

    // ========== 辅助 ==========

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

    private static PaymentItemSaveReqVO item(String bizType, Long bizId, String amount) {
        PaymentItemSaveReqVO reqVO = new PaymentItemSaveReqVO();
        reqVO.setBizType(bizType);
        reqVO.setBizId(bizId);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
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

    private static PaymentConfirmReqVO confirmReq(Long accountId) {
        PaymentConfirmReqVO reqVO = new PaymentConfirmReqVO();
        reqVO.setId(PAYMENT_ID);
        reqVO.setAccountId(accountId);
        reqVO.setPaymentDate(PAYMENT_DATE);
        reqVO.setPaymentMethod("BANK");
        reqVO.setRemark("出纳核对");
        return reqVO;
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

    private final class FakeSource implements PayableSource {

        private final String bizType;
        private final String group;
        private final boolean requiresBizId;
        private final boolean negativeAllowed;
        private final Map<Long, PayableSourceSnapshot> snapshots = new HashMap<>();
        private final List<Long> postedBizIds = new ArrayList<>();
        private final List<Long> reversedBizIds = new ArrayList<>();
        private final List<Long> reversedItemIds = new ArrayList<>();

        private FakeSource(String bizType, String group, boolean requiresBizId, boolean negativeAllowed) {
            this.bizType = bizType;
            this.group = group;
            this.requiresBizId = requiresBizId;
            this.negativeAllowed = negativeAllowed;
        }

        private void putSnapshot(Long bizId, PayableSourceSnapshot snapshot) {
            snapshots.put(bizId, snapshot);
        }

        @Override
        public String bizType() {
            return bizType;
        }

        @Override
        public String sourceGroup() {
            return group;
        }

        @Override
        public boolean requiresSourceBizId() {
            return requiresBizId;
        }

        @Override
        public boolean allowsNegativeAmount() {
            return negativeAllowed;
        }

        @Override
        public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
            if (!requiresBizId && !"LOAN".equals(bizType)) {
                return new PayableSourceSnapshot(amount, BigDecimal.ZERO, null, null, null, Collections.emptySet());
            }
            PayableSourceSnapshot snapshot = snapshots.get(bizId);
            if (snapshot == null) {
                throw exception(PAYMENT_SOURCE_INVALID, bizType, bizId);
            }
            return snapshot;
        }

        @Override
        public void validatePayeeOnDraft(PaymentSaveReqVO reqVO, PaymentItemSaveReqVO reqItem,
                                         PayableSourceSnapshot snapshot) {
            if ("MACHINE".equals(group) && !Objects.equals(snapshot.supplierId(), reqVO.getPayeeId())) {
                throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
            }
        }

        @Override
        public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
            postedBizIds.add(item.getBizId());
            globalPostLog.add(bizType + ":" + item.getBizId());
        }

        @Override
        public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
            reversedBizIds.add(item.getBizId());
            reversedItemIds.add(item.getId());
        }

    }

}
