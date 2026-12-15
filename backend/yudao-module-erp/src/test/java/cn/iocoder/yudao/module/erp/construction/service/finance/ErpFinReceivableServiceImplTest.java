package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinReceivableServiceImpl} 的单元测试：手工 CRUD、作废限制、金额校验、账期兜底
 */
@ExtendWith(MockitoExtension.class)
class ErpFinReceivableServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long CUSTOMER_ID = 3L;
    private static final Long RECEIVABLE_ID = 4L;
    private static final LocalDate RECEIVABLE_DATE = LocalDate.of(2026, 11, 18);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 18);

    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpFinPaymentPlanService paymentPlanService;

    @InjectMocks
    private ErpFinReceivableServiceImpl receivableService;

    @Test
    void createManualReceivable_generatesNoAndInitializesAmounts() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX)).thenReturn("YS20261118000001");
        ReceivableSaveReqVO createReqVO = buildReqVO("SETTLEMENT", "40000");

        receivableService.createManualReceivable(createReqVO);

        ArgumentCaptor<ErpFinReceivableDO> captor =
                ArgumentCaptor.forClass(ErpFinReceivableDO.class);
        verify(receivableMapper).insert(captor.capture());
        ErpFinReceivableDO receivable = captor.getValue();
        assertThat(receivable.getNo()).isEqualTo("YS20261118000001");
        assertThat(receivable.getSourceType()).isEqualTo(ReceivableSourceTypeEnum.SETTLEMENT.getSourceType());
        assertThat(receivable.getSourceId()).isNull();
        assertThat(receivable.getCustomerId()).isEqualTo(CUSTOMER_ID);
        assertThat(receivable.getDueDateSource()).isEqualTo(DueDateSourceEnum.MANUAL.getDueDateSource());
        assertThat(receivable.getAmount()).isEqualByComparingTo("40000.000000");
        assertThat(receivable.getReceivedAmount()).isEqualByComparingTo("0.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("40000.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PENDING.getStatus());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RECEIVABLE), eq(receivable.getId()),
                eq("CREATE"), isNull(), eq(ReceivableStatusEnum.PENDING.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void createManualReceivable_zeroAmount_throws() {
        assertThatThrownBy(() -> receivableService.createManualReceivable(buildReqVO("SETTLEMENT", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_AMOUNT_INVALID.getCode());
        verify(receivableMapper, never()).insert(any(ErpFinReceivableDO.class));
    }

    @Test
    void createManualReceivable_autoSourceType_throws() {
        assertThatThrownBy(() -> receivableService.createManualReceivable(buildReqVO("MEASUREMENT", "100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_SOURCE_TYPE_INVALID.getCode());
    }

    @Test
    void updateReceivable_receivedCannotChangeAmount() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "100",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1200");
        updateReqVO.setId(RECEIVABLE_ID);

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_RECEIVED.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_receivedAllowsRemarkOnly() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "100",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setRemark("仅改备注");

        receivableService.updateReceivable(updateReqVO);

        ArgumentCaptor<ErpFinReceivableDO> captor =
                ArgumentCaptor.forClass(ErpFinReceivableDO.class);
        verify(receivableMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getUnreceivedAmount()).isEqualByComparingTo("900.000000");
        assertThat(captor.getValue().getStatus()).isEqualTo(ReceivableStatusEnum.PARTIAL.getStatus());
        assertThat(captor.getValue().getRemark()).isEqualTo("仅改备注");
    }

    @Test
    void updateReceivable_changeReceivableDate_throwsImmutable() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setReceivableDate(RECEIVABLE_DATE.plusDays(1));

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_IMMUTABLE.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_changeSourceType_throwsImmutable() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));
        ReceivableSaveReqVO updateReqVO = buildReqVO("ADVANCE", "1000");
        updateReqVO.setId(RECEIVABLE_ID);

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_IMMUTABLE.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_changeProjectId_throwsImmutable() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setProjectId(99L);

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_IMMUTABLE.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_changeContractId_throwsImmutable() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setContractId(99L);

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_IMMUTABLE.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_receivedChangeDueDate_throwsReceived() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "100",
                        ReceivableStatusEnum.PARTIAL.getStatus()));
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setDueDate(DUE_DATE.plusDays(1));

        assertThatThrownBy(() -> receivableService.updateReceivable(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_UPDATE_FAIL_RECEIVED.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void updateReceivable_customerIdChanged_takesEffect() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        old.setCustomerId(null);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setCustomerId(88L);

        receivableService.updateReceivable(updateReqVO);

        ArgumentCaptor<ErpFinReceivableDO> captor =
                ArgumentCaptor.forClass(ErpFinReceivableDO.class);
        verify(receivableMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCustomerId()).isEqualTo(88L);
    }

    @Test
    void updateReceivable_customerNotResolved_keepsOldCustomerId() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        old.setCustomerId(9L);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        ErpContractDO supplierContract = customerContract();
        supplierContract.setPartyType(ContractPartyTypeEnum.SUPPLIER.getPartyType());
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(supplierContract);
        ReceivableSaveReqVO updateReqVO = buildReqVO("SETTLEMENT", "1000");
        updateReqVO.setId(RECEIVABLE_ID);
        updateReqVO.setCustomerId(null);

        receivableService.updateReceivable(updateReqVO);

        ArgumentCaptor<ErpFinReceivableDO> captor =
                ArgumentCaptor.forClass(ErpFinReceivableDO.class);
        verify(receivableMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCustomerId()).isEqualTo(9L);
    }

    @Test
    void voidReceivable_manualUnreceived_deletesRecord() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.voidReceivable(RECEIVABLE_ID);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
        verify(documentEventService).record(DocumentBizTypeConstants.RECEIVABLE, RECEIVABLE_ID, "DELETE",
                ReceivableStatusEnum.PENDING.getStatus(), null,
                null, null, null);
        verify(paymentPlanService, never()).resetPlanByReceivableId(any());
    }

    @Test
    void voidReceivable_withPaymentPlan_resetsPlanAndDeletes() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        old.setPaymentPlanId(77L);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.voidReceivable(RECEIVABLE_ID);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(paymentPlanService).resetPlanByReceivableId(RECEIVABLE_ID);
    }

    @Test
    void deleteReceivable_withPaymentPlan_resetsPlan() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        old.setPaymentPlanId(77L);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.deleteReceivable(RECEIVABLE_ID);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(paymentPlanService).resetPlanByReceivableId(RECEIVABLE_ID);
    }

    @Test
    void deleteReceivable_withoutPaymentPlan_doesNotResetPlan() {
        ErpFinReceivableDO old = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(old);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.deleteReceivable(RECEIVABLE_ID);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(paymentPlanService, never()).resetPlanByReceivableId(any());
    }

    @Test
    void voidReceivable_autoSource_throws() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("MEASUREMENT", 100L, "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));

        assertThatThrownBy(() -> receivableService.voidReceivable(RECEIVABLE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_VOID_FAIL_SOURCE.getCode());
    }

    @Test
    void voidReceivable_planGeneratedRetainageWithoutSourceId_voidsAndResetsPlan() {
        ErpFinReceivableDO planReceivable = receivable("RETAINAGE", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        planReceivable.setPaymentPlanId(100L);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(planReceivable);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.voidReceivable(RECEIVABLE_ID);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(paymentPlanService).resetPlanByReceivableId(RECEIVABLE_ID);
    }

    @Test
    void voidReceivable_received_throws() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "100",
                        ReceivableStatusEnum.PARTIAL.getStatus()));

        assertThatThrownBy(() -> receivableService.voidReceivable(RECEIVABLE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_VOID_FAIL_RECEIVED.getCode());
    }

    @Test
    void calculateDueDate_usesContractPaymentDays() {
        ErpContractDO contract = customerContract();
        contract.setPaymentDays(45);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(contract);

        assertThat(receivableService.calculateDueDate(RECEIVABLE_DATE, CONTRACT_ID))
                .isEqualTo(RECEIVABLE_DATE.plusDays(45));
    }

    @Test
    void calculateDueDate_paymentDaysNull_defaultsTo30() {
        ErpContractDO contract = customerContract();
        contract.setPaymentDays(null);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(contract);

        assertThat(receivableService.calculateDueDate(RECEIVABLE_DATE, CONTRACT_ID))
                .isEqualTo(RECEIVABLE_DATE.plusDays(30));
    }

    @Test
    void createAutoReceivable_generatesFromSource() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectBySource(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L))
                .thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX)).thenReturn("YS20261118000002");

        ErpFinReceivableDO receivable = receivableService.createAutoReceivable(
                ReceivableSourceTypeEnum.MEASUREMENT, 100L, "JL20261118000001", PROJECT_ID, CONTRACT_ID,
                RECEIVABLE_DATE, new BigDecimal("40000"), null, DUE_DATE, DueDateSourceEnum.TERMS, null);

        assertThat(receivable.getSourceId()).isEqualTo(100L);
        assertThat(receivable.getSourceNo()).isEqualTo("JL20261118000001");
        assertThat(receivable.getCustomerId()).isEqualTo(CUSTOMER_ID);
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("40000.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PENDING.getStatus());
        verify(receivableMapper).insert(receivable);
    }

    @Test
    void createAutoReceivable_duplicateSource_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        when(receivableMapper.selectBySource(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L))
                .thenReturn(receivable("MEASUREMENT", 100L, "40000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));

        assertThatThrownBy(() -> receivableService.createAutoReceivable(
                ReceivableSourceTypeEnum.MEASUREMENT, 100L, "JL20261118000001", PROJECT_ID, CONTRACT_ID,
                RECEIVABLE_DATE, new BigDecimal("40000"), null, DUE_DATE, DueDateSourceEnum.TERMS, null))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_SOURCE_EXISTS.getCode());
    }

    @Test
    void voidAutoReceivableBySource_voidsUnreceived() {
        ErpFinReceivableDO existing = receivable("MEASUREMENT", 100L, "40000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(receivableMapper.selectBySource(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L))
                .thenReturn(existing);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(existing);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        receivableService.voidAutoReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L);

        verify(receivableMapper).deleteById(RECEIVABLE_ID);
        verify(documentEventService).record(DocumentBizTypeConstants.RECEIVABLE, RECEIVABLE_ID, "DELETE",
                ReceivableStatusEnum.PENDING.getStatus(), null,
                null, null, null);
    }

    @Test
    void voidAutoReceivableBySource_received_throws() {
        ErpFinReceivableDO existing = receivable("MEASUREMENT", 100L, "40000", "100",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectBySource(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L))
                .thenReturn(existing);
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(existing);

        assertThatThrownBy(() -> receivableService.voidAutoReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), 100L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_VOID_FAIL_RECEIVED.getCode());
    }

    // ========== 收款核销回写 ==========

    @Test
    void applyReceiptAllocation_partial_updatesReceivedAndStatus() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        receivableService.applyReceiptAllocation(RECEIVABLE_ID, new BigDecimal("300"));

        assertThat(receivable.getReceivedAmount()).isEqualByComparingTo("300.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("700.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PARTIAL.getStatus());
        verify(receivableMapper).updateById(receivable);
    }

    @Test
    void applyReceiptAllocation_full_setsReceivedStatus() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "200",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        receivableService.applyReceiptAllocation(RECEIVABLE_ID, new BigDecimal("800"));

        assertThat(receivable.getReceivedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("0.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.RECEIVED.getStatus());
    }

    @Test
    void applyReceiptAllocation_exceedUnreceived_throws() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "900",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        assertThatThrownBy(() -> receivableService.applyReceiptAllocation(
                RECEIVABLE_ID, new BigDecimal("200")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_EXCEED_UNRECEIVED.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void applyReceiptAllocation_receivedOverflow_throwsInvalid() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "900",
                ReceivableStatusEnum.PARTIAL.getStatus());
        // 构造未收金额与已收不一致的脏数据，越过未收校验后仍应触发 092_012
        receivable.setUnreceivedAmount(new BigDecimal("500"));
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        assertThatThrownBy(() -> receivableService.applyReceiptAllocation(
                RECEIVABLE_ID, new BigDecimal("200")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_RECEIVED_AMOUNT_INVALID.getCode());
    }

    @Test
    void applyReceiptAllocation_statusNotAllocatable_throws() {
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID))
                .thenReturn(receivable("SETTLEMENT", null, "1000", "1000",
                        ReceivableStatusEnum.RECEIVED.getStatus()));

        assertThatThrownBy(() -> receivableService.applyReceiptAllocation(
                RECEIVABLE_ID, new BigDecimal("100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_RECEIVABLE_INVALID.getCode());
    }

    @Test
    void applyReceiptAllocation_zeroAmount_throws() {
        assertThatThrownBy(() -> receivableService.applyReceiptAllocation(
                RECEIVABLE_ID, BigDecimal.ZERO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIPT_ALLOCATION_AMOUNT_INVALID.getCode());
        verify(receivableMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void reverseReceiptAllocation_restoresUnreceivedAndStatus() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "300",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        receivableService.reverseReceiptAllocation(RECEIVABLE_ID, new BigDecimal("300"));

        assertThat(receivable.getReceivedAmount()).isEqualByComparingTo("0.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PENDING.getStatus());
        verify(receivableMapper).updateById(receivable);
    }

    @Test
    void reverseReceiptAllocation_partialFromReceived() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "1000",
                ReceivableStatusEnum.RECEIVED.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        receivableService.reverseReceiptAllocation(RECEIVABLE_ID, new BigDecimal("400"));

        assertThat(receivable.getReceivedAmount()).isEqualByComparingTo("600.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("400.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PARTIAL.getStatus());
    }

    @Test
    void reverseReceiptAllocation_negativeReceived_throws() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "100",
                ReceivableStatusEnum.PARTIAL.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        assertThatThrownBy(() -> receivableService.reverseReceiptAllocation(
                RECEIVABLE_ID, new BigDecimal("200")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_RECEIVED_AMOUNT_INVALID.getCode());
        verify(receivableMapper, never()).updateById(any(ErpFinReceivableDO.class));
    }

    @Test
    void reverseReceiptAllocation_voided_throws() {
        ErpFinReceivableDO receivable = receivable("SETTLEMENT", null, "1000", "100",
                ReceivableStatusEnum.VOID.getStatus());
        when(receivableMapper.selectByIdForUpdate(RECEIVABLE_ID)).thenReturn(receivable);

        assertThatThrownBy(() -> receivableService.reverseReceiptAllocation(
                RECEIVABLE_ID, new BigDecimal("100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_STATUS_INVALID.getCode());
    }

    @Test
    void getReceivablePage_stageFilterAndDraftReservations_workProperly() {
        ErpFinReceivableDO fullReserved = receivable("MEASUREMENT", 11L, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        fullReserved.setId(101L);
        fullReserved.setNo("YS20261214000001");
        ErpFinReceivableDO partialReserved = receivable("MEASUREMENT", 12L, "1000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        partialReserved.setId(102L);
        partialReserved.setNo("YS20261214000002");
        ErpFinReceivableDO received = receivable("MEASUREMENT", 13L, "500", "500",
                ReceivableStatusEnum.RECEIVED.getStatus());
        received.setId(103L);
        received.setNo("YS20261214000003");
        when(receivableMapper.selectListByReq(any(ReceivablePageReqVO.class)))
                .thenReturn(List.of(fullReserved, partialReserved, received));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));
        when(contractMapper.selectByIds(anyCollection()))
                .thenReturn(List.of(customerContract()));

        ErpFinOwnerReceiptDO draft1 = ErpFinOwnerReceiptDO.builder()
                .id(201L).no("SK20261214000001").status(OwnerReceiptStatusEnum.DRAFT.getStatus()).build();
        ErpFinOwnerReceiptDO draft2 = ErpFinOwnerReceiptDO.builder()
                .id(202L).no("SK20261214000002").status(OwnerReceiptStatusEnum.DRAFT.getStatus()).build();
        when(ownerReceiptMapper.selectListDraft()).thenReturn(List.of(draft1, draft2));
        when(receiptAllocationMapper.selectListActiveByReceiptIds(anyCollection())).thenReturn(List.of(
                ErpFinReceiptAllocationDO.builder().id(1L).receiptId(201L).receivableId(101L)
                        .amount(new BigDecimal("1000")).status(ReceiptAllocationStatusEnum.NORMAL.getStatus()).build(),
                ErpFinReceiptAllocationDO.builder().id(2L).receiptId(202L).receivableId(102L)
                        .amount(new BigDecimal("400")).status(ReceiptAllocationStatusEnum.NORMAL.getStatus()).build()));

        ReceivablePageReqVO pendingPushReq = new ReceivablePageReqVO();
        pendingPushReq.setStage("PENDING_PUSH");
        PageResult<ReceivableRespVO> pendingPush = receivableService.getReceivablePage(pendingPushReq);
        assertThat(pendingPush.getList())
                .extracting(ReceivableRespVO::getId)
                .containsExactly(102L);
        assertThat(pendingPush.getList().get(0).getPendingReceiptAmount()).isEqualByComparingTo("400.000000");
        assertThat(pendingPush.getList().get(0).getAvailableAmount()).isEqualByComparingTo("600.000000");
        assertThat(pendingPush.getList().get(0).getPendingReceiptNos()).containsExactly("SK20261214000002");

        ReceivablePageReqVO inTransitReq = new ReceivablePageReqVO();
        inTransitReq.setStage("IN_TRANSIT");
        PageResult<ReceivableRespVO> inTransit = receivableService.getReceivablePage(inTransitReq);
        assertThat(inTransit.getList())
                .extracting(ReceivableRespVO::getId)
                .containsExactlyInAnyOrder(101L, 102L);
        ReceivableRespVO fullVo = inTransit.getList().stream()
                .filter(vo -> Long.valueOf(101L).equals(vo.getId())).findFirst().orElseThrow();
        assertThat(fullVo.getAvailableAmount()).isEqualByComparingTo("0.000000");
        assertThat(fullVo.getPendingReceiptNos()).containsExactly("SK20261214000001");

        ReceivablePageReqVO receivedReq = new ReceivablePageReqVO();
        receivedReq.setStage("RECEIVED");
        PageResult<ReceivableRespVO> receivedPage = receivableService.getReceivablePage(receivedReq);
        assertThat(receivedPage.getList())
                .extracting(ReceivableRespVO::getId)
                .containsExactly(103L);
    }

    private static ReceivableSaveReqVO buildReqVO(String sourceType, String amount) {
        ReceivableSaveReqVO reqVO = new ReceivableSaveReqVO();
        reqVO.setNo("HANDMADE001");
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setSourceType(sourceType);
        reqVO.setReceivableDate(RECEIVABLE_DATE);
        reqVO.setDueDate(DUE_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static ErpContractDO customerContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .partyId(CUSTOMER_ID)
                .name("某某工程业主合同")
                .paymentDays(30)
                .build();
    }

    private static ErpFinReceivableDO receivable(String sourceType, Long sourceId,
                                                       String amount, String receivedAmount, Integer status) {
        return ErpFinReceivableDO.builder()
                .id(RECEIVABLE_ID)
                .no("YS20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .sourceType(sourceType)
                .sourceId(sourceId)
                .receivableDate(RECEIVABLE_DATE)
                .dueDate(DUE_DATE)
                .dueDateSource(DueDateSourceEnum.MANUAL.getDueDateSource())
                .amount(new BigDecimal(amount))
                .receivedAmount(new BigDecimal(receivedAmount))
                .unreceivedAmount(new BigDecimal(amount).subtract(new BigDecimal(receivedAmount)))
                .status(status)
                .build();
    }

}
