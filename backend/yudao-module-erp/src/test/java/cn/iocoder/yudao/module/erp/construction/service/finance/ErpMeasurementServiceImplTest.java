package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionCorrectReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngQuotaService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockConsumptionCorrectCmd;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMeasurementServiceImpl} 的单元测试：
 * 快照、组合校验、审定金额/扣款/净额、BOQ 超量、重复审定、作废反冲、到期日来源。
 */
@ExtendWith(MockitoExtension.class)
class ErpMeasurementServiceImplTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaUpdateWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinPaymentPlanDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinMeasurementDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long BOQ_ITEM_ID = 3L;
    private static final Long ITEM_ID = 4L;
    private static final Long MEASUREMENT_ID = 5L;
    private static final Long RECEIVABLE_ID = 6L;
    private static final Long PLAN_ID = 7L;
    private static final Long CONSUMPTION_ID = 8L;
    private static final Long WAREHOUSE_ID = 9L;
    private static final String PERIOD_YM = "2026-11";
    private static final String MEASUREMENT_NO = "JL20261118000001";
    private static final LocalDate MEASURE_DATE = LocalDate.of(2026, 11, 10);
    private static final LocalDate PLAN_DUE_DATE = LocalDate.of(2026, 12, 1);
    private static final LocalDate MANUAL_DUE_DATE = LocalDate.of(2026, 12, 31);

    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Mock
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpBoqItemMapper boqItemMapper;
    @Mock
    private ErpFinPaymentPlanMapper paymentPlanMapper;
    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpFinReceivableService receivableService;
    @Mock
    private ErpFinRetentionService retentionService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpEngQuotaMapper engQuotaMapper;
    @Mock
    private ErpEngChangeOrderService engChangeOrderService;
    @Mock
    private ErpEngDailyMeasureService engDailyMeasureService;
    @Mock
    private ErpEngReworkService engReworkService;
    @Mock
    private ErpEngQuotaService engQuotaService;
    @Mock
    private ErpPricingItemService pricingItemService;

    @InjectMocks
    private ErpMeasurementServiceImpl measurementService;

    // ==================== 创建 ====================

    @Test
    void createMeasurement_snapshotsBoqAndCalculatesDeclaredAmount() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));
        when(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX)).thenReturn(MEASUREMENT_NO);
        doAnswer(invocation -> {
            ErpFinMeasurementDO measurement = invocation.getArgument(0);
            measurement.setId(MEASUREMENT_ID);
            return 1;
        }).when(measurementMapper).insert(any(ErpFinMeasurementDO.class));

        measurementService.createMeasurement(buildSaveReqVO("HANDMADE001", "100"));

        ArgumentCaptor<ErpFinMeasurementDO> headerCaptor =
                ArgumentCaptor.forClass(ErpFinMeasurementDO.class);
        verify(measurementMapper).insert(headerCaptor.capture());
        ErpFinMeasurementDO header = headerCaptor.getValue();
        assertThat(header.getNo()).isEqualTo(MEASUREMENT_NO);
        assertThat(header.getStatus()).isEqualTo(MeasurementStatusEnum.DRAFT.getStatus());
        assertThat(header.getDeclaredAmount()).isEqualByComparingTo("50000.000000");
        assertThat(header.getMonthlyRetentionRate()).isEqualByComparingTo("0.000000");
        assertThat(header.getReceivableId()).isNull();

        ArgumentCaptor<ErpFinMeasurementItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinMeasurementItemDO.class);
        verify(measurementItemMapper).insert(itemCaptor.capture());
        ErpFinMeasurementItemDO item = itemCaptor.getValue();
        assertThat(item.getMeasurementId()).isEqualTo(MEASUREMENT_ID);
        assertThat(item.getItemCode()).isEqualTo("0101");
        assertThat(item.getItemName()).isEqualTo("土方开挖");
        assertThat(item.getUnit()).isEqualTo("m3");
        assertThat(item.getUnitPrice()).isEqualByComparingTo("500.000000");
        assertThat(item.getDeclaredAmount()).isEqualByComparingTo("50000.000000");
        verify(documentEventService).record(DocumentBizTypeConstants.MEASUREMENT, MEASUREMENT_ID, "CREATE",
                null, MeasurementStatusEnum.DRAFT.getStatus(), null, null, null);
    }

    @Test
    void createMeasurement_periodExists_throws091_001() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        ErpFinMeasurementDO existing = measurement(MeasurementStatusEnum.DRAFT.getStatus());
        existing.setId(99L);
        when(measurementMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_YM)).thenReturn(existing);

        assertThatThrownBy(() -> measurementService.createMeasurement(buildSaveReqVO("HANDMADE001", "100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_PERIOD_EXISTS.getCode());
        verify(measurementMapper, never()).insert(any(ErpFinMeasurementDO.class));
    }

    @Test
    void createMeasurement_duplicateBoqItem_throws091_005() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));
        MeasurementSaveReqVO reqVO = buildSaveReqVO("HANDMADE001", "100");
        MeasurementItemSaveReqVO duplicate = new MeasurementItemSaveReqVO();
        duplicate.setBoqItemId(BOQ_ITEM_ID);
        duplicate.setDeclaredQuantity(new BigDecimal("50"));
        reqVO.setItems(List.of(reqVO.getItems().get(0), duplicate));

        assertThatThrownBy(() -> measurementService.createMeasurement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_ITEM_DUPLICATE.getCode());
    }

    @Test
    void createMeasurement_boqNotMeasurable_propagates090_009() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                        .exception(BOQ_ITEM_LEAF_REQUIRED, BOQ_ITEM_ID));

        assertThatThrownBy(() -> measurementService.createMeasurement(buildSaveReqVO("HANDMADE001", "100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_LEAF_REQUIRED.getCode());
        verify(measurementMapper, never()).insert(any(ErpFinMeasurementDO.class));
    }

    // ==================== 修改 / 提交 ====================

    @Test
    void updateMeasurement_notDraft_throws091_006() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.DECLARED.getStatus()));

        assertThatThrownBy(() -> measurementService.updateMeasurement(buildSaveReqVO(null, "100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(measurementItemMapper, never()).deleteByMeasurementId(any());
    }

    @Test
    void submitMeasurement_refreshesSnapshotAndSumsAndSnapshotsRate() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.DRAFT.getStatus());
        measurement.setDeclaredAmount(new BigDecimal("0"));
        measurement.setMonthlyRetentionRate(new BigDecimal("0"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "400");
        when(measurementItemMapper.selectListByMeasurementId(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));
        when(retentionService.resolveMonthlyRetentionRate(PERIOD_YM, CONTRACT_ID))
                .thenReturn(new BigDecimal("0.03"));

        measurementService.submitMeasurement(MEASUREMENT_ID);

        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.DECLARED.getStatus());
        assertThat(measurement.getDeclaredAmount()).isEqualByComparingTo("50000.000000");
        assertThat(measurement.getMonthlyRetentionRate()).isEqualByComparingTo("0.030000");
        assertThat(measurement.getSubmitTime()).isNotNull();
        assertThat(item.getUnitPrice()).isEqualByComparingTo("500.000000");
        assertThat(item.getDeclaredAmount()).isEqualByComparingTo("50000.000000");
        assertThat(item.getItemCode()).isEqualTo("0101");
        verify(measurementMapper).updateById(measurement);
        verify(documentEventService).record(DocumentBizTypeConstants.MEASUREMENT, MEASUREMENT_ID, "SUBMIT",
                MeasurementStatusEnum.DRAFT.getStatus(), MeasurementStatusEnum.DECLARED.getStatus(),
                null, null, null);
    }

    @Test
    void submitMeasurement_zeroDeclaredAmount_throws091_003() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.DRAFT.getStatus());
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        when(measurementItemMapper.selectListByMeasurementId(MEASUREMENT_ID))
                .thenReturn(List.of(measurementItem(ITEM_ID, BOQ_ITEM_ID, "0", "500")));
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));

        assertThatThrownBy(() -> measurementService.submitMeasurement(MEASUREMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_ITEM_EMPTY.getCode());
        verify(measurementMapper, never()).updateById(any(ErpFinMeasurementDO.class));
        verify(retentionService, never()).resolveMonthlyRetentionRate(anyString(), any());
    }

    // ==================== 审定 ====================

    @Test
    void approveMeasurement_calculatesRetentionDeductionNetAndCreatesReceivable() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        ErpBoqItemDO boqItem = boqItem("100", "500", "0", "0");
        when(boqItemService.getBoqItemListForUpdate(any())).thenReturn(List.of(boqItem));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(Collections.emptyList());
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable());

        MeasurementApproveReqVO reqVO = buildApproveReqVO("100", "5000", "3000", "500", "0");
        reqVO.setDueDate(MANUAL_DUE_DATE);
        measurementService.approveMeasurement(reqVO);

        // 50,000 × 3% 质保金；扣款 10,000；净额 40,000
        assertThat(measurement.getApprovedAmount()).isEqualByComparingTo("50000.000000");
        assertThat(measurement.getDeductAdvanceAmount()).isEqualByComparingTo("5000.000000");
        assertThat(measurement.getDeductMaterialAmount()).isEqualByComparingTo("3000.000000");
        assertThat(measurement.getDeductRetentionAmount()).isEqualByComparingTo("1500.000000");
        assertThat(measurement.getDeductPenaltyAmount()).isEqualByComparingTo("500.000000");
        assertThat(measurement.getDeductionAmount()).isEqualByComparingTo("10000.000000");
        assertThat(measurement.getNetAmount()).isEqualByComparingTo("40000.000000");
        assertThat(measurement.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.APPROVED.getStatus());
        assertThat(measurement.getApproveTime()).isNotNull();
        assertThat(item.getApprovedQuantity()).isEqualByComparingTo("100.000000");
        assertThat(item.getApprovedAmount()).isEqualByComparingTo("50000.000000");
        assertThat(boqItem.getMeasuredQuantity()).isEqualByComparingTo("100.000000");
        assertThat(boqItem.getMeasuredAmount()).isEqualByComparingTo("50000.000000");
        verify(boqItemMapper).updateById(boqItem);
        verify(retentionService).addRetained(CONTRACT_ID, new BigDecimal("1500.000000"));
        verify(receivableService).createAutoReceivable(
                eq(ReceivableSourceTypeEnum.MEASUREMENT), eq(MEASUREMENT_ID), eq(MEASUREMENT_NO),
                eq(PROJECT_ID), eq(CONTRACT_ID), eq(MEASURE_DATE), eq(new BigDecimal("40000.000000")),
                isNull(), eq(MANUAL_DUE_DATE), eq(DueDateSourceEnum.MANUAL), anyString());
        verify(documentEventService).record(DocumentBizTypeConstants.MEASUREMENT, MEASUREMENT_ID, "APPROVE",
                MeasurementStatusEnum.DECLARED.getStatus(), MeasurementStatusEnum.APPROVED.getStatus(),
                null, "审定意见", null);
    }

    @Test
    void approveMeasurement_overMeasure_throws090_007() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("60"));

        assertThatThrownBy(() -> measurementService.approveMeasurement(buildApproveReqVO("50", "0", "0", "0", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_OVER_MEASURE.getCode());
        verify(retentionService, never()).addRetained(any(), any());
        verify(receivableService, never()).createAutoReceivable(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any());
    }

    @Test
    void approveMeasurement_duplicateApprove_throws091_009() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.APPROVED.getStatus()));

        assertThatThrownBy(() -> measurementService.approveMeasurement(
                buildApproveReqVO("100", "0", "0", "0", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_APPROVE_FAIL_STATUS.getCode());
        verify(measurementItemMapper, never()).selectListByMeasurementIdForUpdate(any());
    }

    @Test
    void approveMeasurement_requestItemMismatch_throws091_016() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500")));
        MeasurementApproveReqVO reqVO = buildApproveReqVO("100", "0", "0", "0", "0");
        reqVO.getItems().get(0).setId(999L);

        assertThatThrownBy(() -> measurementService.approveMeasurement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_APPROVE_ITEM_MISMATCH.getCode());
    }

    @Test
    void approveMeasurement_approvedQuantityExceedDeclared_throws091_010() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500")));

        assertThatThrownBy(() -> measurementService.approveMeasurement(
                buildApproveReqVO("110", "0", "0", "0", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_APPROVED_EXCEED_DECLARED.getCode());
    }

    @Test
    void approveMeasurement_netNegative_throws091_017() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));

        // 审定 5,000；扣款 5,000 + 1,000 + 质保金 150 > 5,000，净额为负
        assertThatThrownBy(() -> measurementService.approveMeasurement(
                buildApproveReqVO("10", "5000", "1000", "0", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_NET_NEGATIVE.getCode());
        verify(retentionService, never()).addRetained(any(), any());
        verify(receivableService, never()).createAutoReceivable(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any());
    }

    @Test
    void approveMeasurement_explicitPlan_usesPlanDueDateAndWritesBack() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        measurement.setMonthlyRetentionRate(new BigDecimal("0"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));
        ErpFinPaymentPlanDO paymentPlan = pendingPlan();
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(paymentPlan);
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable());
        MeasurementApproveReqVO reqVO = buildApproveReqVO("100", "0", "0", "0", "0");
        reqVO.setPaymentPlanId(PLAN_ID);

        measurementService.approveMeasurement(reqVO);

        assertThat(paymentPlan.getStatus()).isEqualTo(10);
        assertThat(paymentPlan.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        verify(paymentPlanMapper).updateById(paymentPlan);
        assertThat(measurement.getPaymentPlanId()).isEqualTo(PLAN_ID);
        verify(receivableService).createAutoReceivable(
                eq(ReceivableSourceTypeEnum.MEASUREMENT), eq(MEASUREMENT_ID), eq(MEASUREMENT_NO),
                eq(PROJECT_ID), eq(CONTRACT_ID), eq(MEASURE_DATE), eq(new BigDecimal("50000.000000")),
                eq(PLAN_ID), eq(PLAN_DUE_DATE), eq(DueDateSourceEnum.PLAN), anyString());
    }

    @Test
    void approveMeasurement_autoMatchesProgressPlan() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        measurement.setMonthlyRetentionRate(new BigDecimal("0"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));
        ErpFinPaymentPlanDO paymentPlan = pendingPlan();
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(List.of(paymentPlan));
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(paymentPlan);
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable());

        measurementService.approveMeasurement(buildApproveReqVO("100", "0", "0", "0", "0"));

        assertThat(paymentPlan.getStatus()).isEqualTo(10);
        assertThat(paymentPlan.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        assertThat(measurement.getPaymentPlanId()).isEqualTo(PLAN_ID);
        verify(receivableService).createAutoReceivable(
                eq(ReceivableSourceTypeEnum.MEASUREMENT), eq(MEASUREMENT_ID), eq(MEASUREMENT_NO),
                eq(PROJECT_ID), eq(CONTRACT_ID), eq(MEASURE_DATE), eq(new BigDecimal("50000.000000")),
                eq(PLAN_ID), eq(PLAN_DUE_DATE), eq(DueDateSourceEnum.PLAN), anyString());
    }

    @Test
    void approveMeasurement_noPlan_usesContractPaymentDays() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        measurement.setMonthlyRetentionRate(new BigDecimal("0"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(Collections.emptyList());
        LocalDate termsDueDate = MEASURE_DATE.plusDays(45);
        when(receivableService.calculateDueDate(MEASURE_DATE, CONTRACT_ID)).thenReturn(termsDueDate);
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable());

        measurementService.approveMeasurement(buildApproveReqVO("100", "0", "0", "0", "0"));

        assertThat(measurement.getPaymentPlanId()).isNull();
        verify(receivableService).createAutoReceivable(
                eq(ReceivableSourceTypeEnum.MEASUREMENT), eq(MEASUREMENT_ID), eq(MEASUREMENT_NO),
                eq(PROJECT_ID), eq(CONTRACT_ID), eq(MEASURE_DATE), eq(new BigDecimal("50000.000000")),
                isNull(), eq(termsDueDate), eq(DueDateSourceEnum.TERMS), anyString());
    }

    // ==================== 作废 ====================

    // ==================== 消耗更正 ====================

    @Test
    void correctConsumption_approvedRow_postsDifferenceAndRecordsEvent() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setConsumptionPostingVersion(1);
        ErpEngineeringConsumptionDO row = consumptionRow(20, 1, "2.5");
        when(consumptionMapper.selectById(CONSUMPTION_ID)).thenReturn(row);
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        when(consumptionMapper.selectOneForUpdate(any(), eq(CONSUMPTION_ID))).thenReturn(row);
        MeasurementConsumptionCorrectReqVO req = new MeasurementConsumptionCorrectReqVO();
        req.setConsumptionId(CONSUMPTION_ID);
        req.setQuantity(new BigDecimal("4"));
        req.setReason("现场填报数量有误");

        measurementService.correctConsumption(req);

        ArgumentCaptor<ErpStockConsumptionCorrectCmd> cmdCaptor =
                ArgumentCaptor.forClass(ErpStockConsumptionCorrectCmd.class);
        verify(stockLedgerService).correctConsumption(cmdCaptor.capture());
        ErpStockConsumptionCorrectCmd cmd = cmdCaptor.getValue();
        assertThat(cmd.getSourceId()).isEqualTo(MEASUREMENT_ID);
        assertThat(cmd.getConsumptionId()).isEqualTo(CONSUMPTION_ID);
        assertThat(cmd.getOldQuantity()).isEqualByComparingTo("2.5");
        assertThat(cmd.getNewQuantity()).isEqualByComparingTo("4");
        assertThat(cmd.getPostingVersion()).isEqualTo(2);
        ArgumentCaptor<ErpEngineeringConsumptionDO> updateCaptor =
                ArgumentCaptor.forClass(ErpEngineeringConsumptionDO.class);
        verify(consumptionMapper).updateById((ErpEngineeringConsumptionDO) updateCaptor.capture());
        assertThat(updateCaptor.getValue().getId()).isEqualTo(CONSUMPTION_ID);
        assertThat(updateCaptor.getValue().getQuantity()).isEqualByComparingTo("4");
        assertThat(updateCaptor.getValue().getPostingVersion()).isEqualTo(2);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.MEASUREMENT),
                eq(MEASUREMENT_ID), eq("CONSUMPTION_CORRECTION"),
                eq(MeasurementStatusEnum.APPROVED.getStatus()),
                eq(MeasurementStatusEnum.APPROVED.getStatus()), isNull(),
                eq("现场填报数量有误"), contains("\"oldQuantity\":\"2.500000\""));
    }

    @Test
    void correctConsumption_notApproved_throws091_031() {
        ErpEngineeringConsumptionDO row = consumptionRow(20, 1, "2.5");
        when(consumptionMapper.selectById(CONSUMPTION_ID)).thenReturn(row);
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.DECLARED.getStatus()));
        when(consumptionMapper.selectOneForUpdate(any(), eq(CONSUMPTION_ID))).thenReturn(row);
        MeasurementConsumptionCorrectReqVO req = new MeasurementConsumptionCorrectReqVO();
        req.setConsumptionId(CONSUMPTION_ID);
        req.setQuantity(new BigDecimal("4"));
        req.setReason("调整");

        assertThatThrownBy(() -> measurementService.correctConsumption(req))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MEASUREMENT_CONSUMPTION_CORRECTION_STATUS.getCode());
        verify(stockLedgerService, never()).correctConsumption(any());
        verify(documentEventService, never()).record(any(), any(), any(), any(), any(),
                any(), any(), any());
    }

    @Test
    void voidMeasurement_correctedConsumption_throws091_032() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setConsumptionPostingVersion(1);
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        when(consumptionMapper.selectListBySource("MEASUREMENT", MEASUREMENT_ID))
                .thenReturn(List.of(consumptionRow(20, 2, "4")));

        assertThatThrownBy(() -> measurementService.voidMeasurement(MEASUREMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MEASUREMENT_CONSUMPTION_CORRECTION_VOID_BLOCKED.getCode());
        verify(receivableService, never()).getReceivableBySource(any(), any());
        verify(measurementMapper, never()).updateById(any(ErpFinMeasurementDO.class));
    }

    @Test
    void voidMeasurement_approved_reversesReceivableBoqRetentionAndPlan() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setReceivableId(RECEIVABLE_ID);
        measurement.setPaymentPlanId(PLAN_ID);
        measurement.setDeductRetentionAmount(new BigDecimal("1500"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinReceivableDO receivable = receivable("0");
        when(receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID)).thenReturn(receivable);
        when(receivableMapper.selectListByIdsForUpdate(List.of(RECEIVABLE_ID))).thenReturn(List.of(receivable));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        item.setApprovedQuantity(new BigDecimal("100"));
        item.setApprovedAmount(new BigDecimal("50000"));
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID)).thenReturn(List.of(item));
        ErpBoqItemDO boqItem = boqItem("100", "500", "100", "50000");
        when(boqItemService.getBoqItemListForUpdate(any())).thenReturn(List.of(boqItem));
        ErpFinPaymentPlanDO paymentPlan = pendingPlan();
        paymentPlan.setStatus(10);
        paymentPlan.setReceivableId(RECEIVABLE_ID);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(paymentPlan);
        when(paymentPlanMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        measurementService.voidMeasurement(MEASUREMENT_ID);

        verify(receivableService).voidAutoReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID);
        assertThat(boqItem.getMeasuredQuantity()).isEqualByComparingTo("0.000000");
        assertThat(boqItem.getMeasuredAmount()).isEqualByComparingTo("0.000000");
        verify(boqItemMapper).updateById(boqItem);
        verify(retentionService).reverseRetained(CONTRACT_ID, new BigDecimal("1500.000000"));
        assertThat(paymentPlan.getStatus()).isZero();
        assertThat(paymentPlan.getReceivableId()).isNull();
        // 清空 receivable_id 必须走显式 UpdateWrapper，updateById 会忽略 null
        verify(paymentPlanMapper).update(isNull(), any(LambdaUpdateWrapper.class));
        verify(paymentPlanMapper, never()).updateById(any(ErpFinPaymentPlanDO.class));
        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.VOID.getStatus());
        verify(documentEventService).record(DocumentBizTypeConstants.MEASUREMENT, MEASUREMENT_ID, "VOID",
                MeasurementStatusEnum.APPROVED.getStatus(), MeasurementStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Test
    void voidMeasurement_missingDeletedBoqRow_skipsAndReversesOthers() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setReceivableId(RECEIVABLE_ID);
        measurement.setPaymentPlanId(PLAN_ID);
        measurement.setDeductRetentionAmount(new BigDecimal("1500"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinReceivableDO receivable = receivable("0");
        when(receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID)).thenReturn(receivable);
        when(receivableMapper.selectListByIdsForUpdate(List.of(RECEIVABLE_ID))).thenReturn(List.of(receivable));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);
        // 历史数据：BOQ A 已被删除（审定量为 0），BOQ B 正常反冲；锁定查询只返回 B
        ErpFinMeasurementItemDO deletedBoqRow = measurementItem(10L, 99L, "50", "500");
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        item.setApprovedQuantity(new BigDecimal("100"));
        item.setApprovedAmount(new BigDecimal("50000"));
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(deletedBoqRow, item));
        ErpBoqItemDO boqItem = boqItem("100", "500", "100", "50000");
        when(boqItemService.getBoqItemListForUpdate(any())).thenReturn(List.of(boqItem));
        ErpFinPaymentPlanDO paymentPlan = pendingPlan();
        paymentPlan.setStatus(10);
        paymentPlan.setReceivableId(RECEIVABLE_ID);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(paymentPlan);
        when(paymentPlanMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        measurementService.voidMeasurement(MEASUREMENT_ID);

        assertThat(boqItem.getMeasuredQuantity()).isEqualByComparingTo("0.000000");
        assertThat(boqItem.getMeasuredAmount()).isEqualByComparingTo("0.000000");
        verify(boqItemMapper).updateById(boqItem);
        verify(retentionService).reverseRetained(CONTRACT_ID, new BigDecimal("1500.000000"));
        assertThat(paymentPlan.getStatus()).isZero();
        assertThat(paymentPlan.getReceivableId()).isNull();
        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.VOID.getStatus());
    }

    @Test
    void voidMeasurement_receivableReceived_throws091_013() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.APPROVED.getStatus()));
        ErpFinReceivableDO receivable = receivable("100");
        when(receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID)).thenReturn(receivable);
        when(receivableMapper.selectListByIdsForUpdate(List.of(RECEIVABLE_ID))).thenReturn(List.of(receivable));

        assertThatThrownBy(() -> measurementService.voidMeasurement(MEASUREMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_VOID_FAIL_RECEIVED.getCode());
        verify(receivableService, never()).voidAutoReceivableBySource(any(), any());
        verify(retentionService, never()).reverseRetained(any(), any());
        verify(boqItemService, never()).getBoqItemListForUpdate(any());
        verify(measurementMapper, never()).updateById(any(ErpFinMeasurementDO.class));
    }

    @Test
    void voidMeasurement_draft_voidsWithoutDownstreamReversal() {
        ErpFinMeasurementDO measurement = measurement(MeasurementStatusEnum.DRAFT.getStatus());
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);

        measurementService.voidMeasurement(MEASUREMENT_ID);

        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.VOID.getStatus());
        verify(measurementMapper).updateById(measurement);
        verify(receivableService, never()).getReceivableBySource(any(), any());
        verify(retentionService, never()).reverseRetained(any(), any());
        verify(documentEventService).record(DocumentBizTypeConstants.MEASUREMENT, MEASUREMENT_ID, "VOID",
                MeasurementStatusEnum.DRAFT.getStatus(), MeasurementStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Test
    void voidMeasurement_repeatVoid_throws091_012() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.VOID.getStatus()));

        assertThatThrownBy(() -> measurementService.voidMeasurement(MEASUREMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_VOID_FAIL_STATUS.getCode());
        verify(measurementMapper, never()).updateById(any(ErpFinMeasurementDO.class));
    }

    // ==================== 测试数据 ====================

    private static MeasurementSaveReqVO buildSaveReqVO(String no, String quantity) {
        MeasurementSaveReqVO reqVO = new MeasurementSaveReqVO();
        reqVO.setId(MEASUREMENT_ID);
        reqVO.setNo(no);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setPeriodYm(PERIOD_YM);
        reqVO.setMeasureDate(MEASURE_DATE);
        MeasurementItemSaveReqVO item = new MeasurementItemSaveReqVO();
        item.setBoqItemId(BOQ_ITEM_ID);
        item.setDeclaredQuantity(new BigDecimal(quantity));
        reqVO.setItems(List.of(item));
        return reqVO;
    }

    private static MeasurementApproveReqVO buildApproveReqVO(String approvedQuantity, String advance,
                                                             String material, String penalty, String other) {
        MeasurementApproveReqVO reqVO = new MeasurementApproveReqVO();
        reqVO.setId(MEASUREMENT_ID);
        MeasurementApproveItemReqVO item = new MeasurementApproveItemReqVO();
        item.setId(ITEM_ID);
        item.setApprovedQuantity(new BigDecimal(approvedQuantity));
        reqVO.setItems(List.of(item));
        reqVO.setDeductAdvanceAmount(new BigDecimal(advance));
        reqVO.setDeductMaterialAmount(new BigDecimal(material));
        reqVO.setDeductPenaltyAmount(new BigDecimal(penalty));
        reqVO.setDeductOtherAmount(new BigDecimal(other));
        reqVO.setComment("审定意见");
        return reqVO;
    }

    private static ErpContractDO ownerContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .name("某某工程业主合同")
                .contractType(ContractTypeEnum.OWNER.getType())
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .partyId(10L)
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .paymentDays(45)
                .build();
    }

    private static ErpBoqItemDO boqItem(String quantity, String unitPrice,
                                              String measuredQuantity, String measuredAmount) {
        return ErpBoqItemDO.builder()
                .id(BOQ_ITEM_ID)
                .no("QD20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .parentId(0L)
                .itemCode("0101")
                .itemName("土方开挖")
                .unit("m3")
                .quantity(new BigDecimal(quantity))
                .unitPrice(new BigDecimal(unitPrice))
                .amount(new BigDecimal(quantity).multiply(new BigDecimal(unitPrice)))
                .measuredQuantity(new BigDecimal(measuredQuantity))
                .measuredAmount(new BigDecimal(measuredAmount))
                .status(BoqItemStatusEnum.ENABLED.getStatus())
                .build();
    }

    private static ErpFinMeasurementDO measurement(Integer status) {
        return ErpFinMeasurementDO.builder()
                .id(MEASUREMENT_ID)
                .no(MEASUREMENT_NO)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .periodYm(PERIOD_YM)
                .measureDate(MEASURE_DATE)
                .declaredAmount(new BigDecimal("50000"))
                .approvedAmount(new BigDecimal("0"))
                .deductAdvanceAmount(new BigDecimal("0"))
                .deductMaterialAmount(new BigDecimal("0"))
                .deductRetentionAmount(new BigDecimal("0"))
                .deductPenaltyAmount(new BigDecimal("0"))
                .deductOtherAmount(new BigDecimal("0"))
                .deductionAmount(new BigDecimal("0"))
                .netAmount(new BigDecimal("0"))
                .monthlyRetentionRate(new BigDecimal("0.03"))
                .status(status)
                .build();
    }

    private static ErpFinMeasurementDO approvedCandidate() {
        return measurement(MeasurementStatusEnum.DECLARED.getStatus());
    }

    private static ErpFinMeasurementItemDO measurementItem(Long id, Long boqItemId,
                                                                 String declaredQuantity, String unitPrice) {
        BigDecimal quantity = new BigDecimal(declaredQuantity);
        BigDecimal price = new BigDecimal(unitPrice);
        return ErpFinMeasurementItemDO.builder()
                .id(id)
                .measurementId(MEASUREMENT_ID)
                .projectId(PROJECT_ID)
                .boqItemId(boqItemId)
                .itemCode("0101")
                .itemName("土方开挖")
                .unit("m3")
                .declaredQuantity(quantity)
                .approvedQuantity(new BigDecimal("0"))
                .unitPrice(price)
                .declaredAmount(quantity.multiply(price))
                .approvedAmount(new BigDecimal("0"))
                .build();
    }

    private static ErpFinReceivableDO receivable() {
        return receivable("0");
    }

    private static ErpFinReceivableDO receivable(String receivedAmount) {
        return ErpFinReceivableDO.builder()
                .id(RECEIVABLE_ID)
                .no("YS20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .sourceType(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType())
                .sourceId(MEASUREMENT_ID)
                .receivableDate(MEASURE_DATE)
                .dueDate(MANUAL_DUE_DATE)
                .dueDateSource(DueDateSourceEnum.MANUAL.getDueDateSource())
                .amount(new BigDecimal("50000"))
                .receivedAmount(new BigDecimal(receivedAmount))
                .unreceivedAmount(new BigDecimal("50000").subtract(new BigDecimal(receivedAmount)))
                .status(ReceivableStatusEnum.PENDING.getStatus())
                .build();
    }

    private static ErpEngineeringConsumptionDO consumptionRow(Integer status, Integer postingVersion,
                                                              String quantity) {
        return ErpEngineeringConsumptionDO.builder()
                .id(CONSUMPTION_ID)
                .sourceType("MEASUREMENT")
                .sourceId(MEASUREMENT_ID)
                .sourceItemId(ITEM_ID)
                .projectId(PROJECT_ID)
                .boqItemId(BOQ_ITEM_ID)
                .itemCode("M-001")
                .itemName("水泥")
                .ownerType("A")
                .warehouseId(WAREHOUSE_ID)
                .quantity(new BigDecimal(quantity))
                .unit("t")
                .status(status)
                .postingVersion(postingVersion)
                .build();
    }

    // ==================== 阶段三：四分类与来源单 ====================

    @Test
    void createMeasurement_importsSourceDocs_fourCategoryTotals() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));
        ErpEngQuotaDO quota = ErpEngQuotaDO.builder()
                .id(21L)
                .code("DE-DEMO")
                .name("旧件拆除")
                .unit("台")
                .unitPrice(new BigDecimal("100"))
                .status(0)
                .build();
        when(engQuotaMapper.selectById(21L)).thenReturn(quota);
        when(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX)).thenReturn(MEASUREMENT_NO);
        doAnswer(invocation -> {
            ErpFinMeasurementDO measurement = invocation.getArgument(0);
            measurement.setId(MEASUREMENT_ID);
            return 1;
        }).when(measurementMapper).insert(any(ErpFinMeasurementDO.class));

        ErpEngChangeOrderDO changeOrder = ErpEngChangeOrderDO.builder()
                .id(11L).no("BG20261121000001").projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .status(10).totalAmount(new BigDecimal("10000"))
                .build();
        when(engChangeOrderService.lockForMeasurement(11L, CONTRACT_ID, PROJECT_ID, null))
                .thenReturn(changeOrder);
        when(engChangeOrderService.getChangeOrderItems(11L)).thenReturn(List.of(
                changeOrderItem(31L, 11L, 1, "10", "1200", "12000"),
                changeOrderItem(32L, 11L, -1, "2", "1000", "-2000")));
        when(engChangeOrderService.claimForMeasurement(11L, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(changeOrder);

        ErpEngReworkDO rework = ErpEngReworkDO.builder()
                .id(12L).no("FG20261121000001").projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .liabilityType("OWNER").status(10).totalAmount(new BigDecimal("5000"))
                .build();
        when(engReworkService.lockForMeasurement(12L, CONTRACT_ID, PROJECT_ID, null))
                .thenReturn(rework);
        when(engReworkService.getReworkItems(12L)).thenReturn(List.of(
                reworkItem(41L, 12L, "5", "1000", "5000")));
        when(engReworkService.claimForMeasurement(12L, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(rework);

        MeasurementSaveReqVO reqVO = buildSaveReqVO("HANDMADE001", "10");
        MeasurementItemSaveReqVO demolition = new MeasurementItemSaveReqVO();
        demolition.setWorkCategory("DEMOLITION");
        demolition.setPricingSource("QUOTA");
        demolition.setQuotaId(21L);
        demolition.setDeclaredQuantity(new BigDecimal("8"));
        reqVO.setItems(List.of(reqVO.getItems().get(0), demolition));
        reqVO.setChangeOrderIds(List.of(11L));
        reqVO.setReworkIds(List.of(12L));

        measurementService.createMeasurement(reqVO);

        ArgumentCaptor<ErpFinMeasurementDO> headerCaptor =
                ArgumentCaptor.forClass(ErpFinMeasurementDO.class);
        verify(measurementMapper).insert(headerCaptor.capture());
        ErpFinMeasurementDO header = headerCaptor.getValue();
        assertThat(header.getDeclaredAmount()).isEqualByComparingTo("20800.000000");
        assertThat(header.getNewInstallDeclaredAmount()).isEqualByComparingTo("5000.000000");
        assertThat(header.getDemolitionDeclaredAmount()).isEqualByComparingTo("800.000000");
        assertThat(header.getChangeVisaDeclaredAmount()).isEqualByComparingTo("10000.000000");
        assertThat(header.getReworkDeclaredAmount()).isEqualByComparingTo("5000.000000");

        ArgumentCaptor<ErpFinMeasurementItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinMeasurementItemDO.class);
        verify(measurementItemMapper, times(5)).insert(itemCaptor.capture());
        ErpFinMeasurementItemDO negativeChange = itemCaptor.getAllValues().stream()
                .filter(item -> "CHANGE_VISA".equals(item.getWorkCategory())
                        && item.getDeclaredQuantity().signum() < 0)
                .findFirst().orElseThrow();
        assertThat(negativeChange.getDeclaredQuantity()).isEqualByComparingTo("-2.000000");
        assertThat(negativeChange.getDeclaredAmount()).isEqualByComparingTo("-2000.000000");
        assertThat(negativeChange.getSourceDocNo()).isEqualTo("BG20261121000001");
        verify(engChangeOrderService).claimForMeasurement(11L, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID);
        verify(engReworkService).claimForMeasurement(12L, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID);
    }

    @Test
    void updateMeasurement_preservesSourceDocConsumptions() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID))
                .thenReturn(measurement(MeasurementStatusEnum.DRAFT.getStatus()));
        when(measurementMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_YM)).thenReturn(null);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem("100", "500", "0", "0"));
        ErpEngChangeOrderDO changeOrder = ErpEngChangeOrderDO.builder()
                .id(11L).no("BG20261121000001").projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .status(10).totalAmount(new BigDecimal("12000"))
                .build();
        when(engChangeOrderService.lockForMeasurement(
                11L, CONTRACT_ID, PROJECT_ID, MEASUREMENT_ID)).thenReturn(changeOrder);
        when(engChangeOrderService.getChangeOrderItems(11L)).thenReturn(List.of(
                changeOrderItem(31L, 11L, 1, "10", "1200", "12000")));
        when(engChangeOrderService.claimForMeasurement(11L, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID))
                .thenReturn(changeOrder);
        // 旧草稿：来源单行 id=77 下挂了通过独立接口录入的消耗行
        ErpFinMeasurementItemDO oldSourceItem = ErpFinMeasurementItemDO.builder()
                .id(77L).measurementId(MEASUREMENT_ID).projectId(PROJECT_ID)
                .workCategory("CHANGE_VISA").pricingSource("BOQ").boqItemId(BOQ_ITEM_ID)
                .itemCode("0101").itemName("土方开挖").unit("m3")
                .declaredQuantity(new BigDecimal("10")).unitPrice(new BigDecimal("1200"))
                .declaredAmount(new BigDecimal("12000"))
                .sourceDocType("CHANGE_ORDER").sourceDocId(11L)
                .sourceDocNo("BG20261121000001").sourceDocItemId(31L)
                .isActive(1)
                .build();
        when(measurementItemMapper.selectListByMeasurementId(MEASUREMENT_ID))
                .thenReturn(List.of(oldSourceItem));
        ErpEngineeringConsumptionDO oldConsumption = ErpEngineeringConsumptionDO.builder()
                .id(66L).sourceType("MEASUREMENT").sourceId(MEASUREMENT_ID).sourceItemId(77L)
                .projectId(PROJECT_ID).boqItemId(55L).itemCode("M-001").itemName("水泥")
                .ownerType("A").warehouseId(WAREHOUSE_ID).quantity(new BigDecimal("2.5"))
                .unit("t").status(0).postingVersion(0).build();
        when(consumptionMapper.selectListBySource("MEASUREMENT", MEASUREMENT_ID))
                .thenReturn(List.of(oldConsumption));
        when(measurementMapper.update(any(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        java.util.concurrent.atomic.AtomicLong nextItemId =
                new java.util.concurrent.atomic.AtomicLong(88L);
        when(measurementItemMapper.insert(any(ErpFinMeasurementItemDO.class))).thenAnswer(invocation -> {
            ErpFinMeasurementItemDO item = invocation.getArgument(0);
            item.setId(nextItemId.getAndIncrement());
            return 1;
        });

        MeasurementSaveReqVO reqVO = buildSaveReqVO("HANDMADE001", "100");
        reqVO.setChangeOrderIds(List.of(11L));
        measurementService.updateMeasurement(reqVO);

        ArgumentCaptor<ErpEngineeringConsumptionDO> consumptionCaptor =
                ArgumentCaptor.forClass(ErpEngineeringConsumptionDO.class);
        verify(consumptionMapper).insert(consumptionCaptor.capture());
        ErpEngineeringConsumptionDO restored = consumptionCaptor.getValue();
        // 手工行先插入 id=88，来源单行插入 id=89；消耗必须回挂到新的来源单行
        assertThat(restored.getSourceItemId()).isEqualTo(89L);
        assertThat(restored.getBoqItemId()).isEqualTo(55L);
        assertThat(restored.getOwnerType()).isEqualTo("A");
        assertThat(restored.getQuantity()).isEqualByComparingTo("2.5");
        assertThat(restored.getStatus()).isZero();
    }

    @Test
    void approveMeasurement_approvedUnitPriceDifferentFromBoq_throws() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500")));
        MeasurementApproveReqVO reqVO = buildApproveReqVO("100", "0", "0", "0", "0");
        reqVO.getItems().get(0).setApprovedUnitPrice(new BigDecimal("600"));

        assertThatThrownBy(() -> measurementService.approveMeasurement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MEASUREMENT_APPROVED_PRICE_LOCKED.getCode());
    }

    @Test
    void approveMeasurement_negativeApprovedAmount_throws() {
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approvedCandidate());
        ErpFinMeasurementItemDO negativeChange = measurementItem(444L, null, "-10", "1000");
        negativeChange.setWorkCategory("CHANGE_VISA");
        negativeChange.setSourceDocType("CHANGE_ORDER");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(negativeChange));
        MeasurementApproveReqVO reqVO = new MeasurementApproveReqVO();
        reqVO.setId(MEASUREMENT_ID);
        MeasurementApproveItemReqVO changeReq = new MeasurementApproveItemReqVO();
        changeReq.setId(444L);
        changeReq.setApprovedQuantity(new BigDecimal("-10"));
        changeReq.setApprovedUnitPrice(new BigDecimal("1000"));
        reqVO.setItems(List.of(changeReq));
        reqVO.setDeductAdvanceAmount(BigDecimal.ZERO);
        reqVO.setDeductMaterialAmount(BigDecimal.ZERO);
        reqVO.setDeductPenaltyAmount(BigDecimal.ZERO);
        reqVO.setDeductOtherAmount(BigDecimal.ZERO);
        reqVO.setDueDate(MANUAL_DUE_DATE);

        assertThatThrownBy(() -> measurementService.approveMeasurement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_APPROVED_NEGATIVE.getCode());
        verify(consumptionMapper, never()).insert(any(ErpEngineeringConsumptionDO.class));
    }

    @Test
    void approveMeasurement_negativeChangeRowAndApprovedUnitPrice() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        measurement.setMonthlyRetentionRate(new BigDecimal("0.03"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO newInstall = measurementItem(ITEM_ID, BOQ_ITEM_ID, "100", "500");
        ErpFinMeasurementItemDO negativeChange = measurementItem(444L, null, "-10", "1000");
        negativeChange.setWorkCategory("CHANGE_VISA");
        negativeChange.setSourceDocType("CHANGE_ORDER");
        negativeChange.setSourceDocId(11L);
        negativeChange.setSourceDocNo("BG20261121000001");
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(newInstall, negativeChange));
        when(boqItemService.getBoqItemListForUpdate(any()))
                .thenReturn(List.of(boqItem("100", "500", "0", "0")));
        when(measurementItemMapper.sumApprovedQuantityByBoqItemId(BOQ_ITEM_ID)).thenReturn(new BigDecimal("0"));
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(Collections.emptyList());
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable());

        MeasurementApproveReqVO reqVO = new MeasurementApproveReqVO();
        reqVO.setId(MEASUREMENT_ID);
        MeasurementApproveItemReqVO newInstallReq = new MeasurementApproveItemReqVO();
        newInstallReq.setId(ITEM_ID);
        newInstallReq.setApprovedQuantity(new BigDecimal("100"));
        MeasurementApproveItemReqVO changeReq = new MeasurementApproveItemReqVO();
        changeReq.setId(444L);
        changeReq.setApprovedQuantity(new BigDecimal("-10"));
        changeReq.setApprovedUnitPrice(new BigDecimal("1000"));
        reqVO.setItems(List.of(newInstallReq, changeReq));
        reqVO.setDeductAdvanceAmount(BigDecimal.ZERO);
        reqVO.setDeductMaterialAmount(BigDecimal.ZERO);
        reqVO.setDeductPenaltyAmount(BigDecimal.ZERO);
        reqVO.setDeductOtherAmount(BigDecimal.ZERO);
        reqVO.setDueDate(MANUAL_DUE_DATE);

        measurementService.approveMeasurement(reqVO);

        assertThat(measurement.getApprovedAmount()).isEqualByComparingTo("40000.000000");
        assertThat(measurement.getNewInstallApprovedAmount()).isEqualByComparingTo("50000.000000");
        assertThat(measurement.getChangeVisaApprovedAmount()).isEqualByComparingTo("-10000.000000");
        assertThat(measurement.getDeductRetentionAmount()).isEqualByComparingTo("1200.000000");
        assertThat(measurement.getNetAmount()).isEqualByComparingTo("38800.000000");
        assertThat(newInstall.getApprovedUnitPrice()).isEqualByComparingTo("500.000000");
        assertThat(negativeChange.getApprovedUnitPrice()).isEqualByComparingTo("1000.000000");
        assertThat(negativeChange.getApprovedAmount()).isEqualByComparingTo("-10000.000000");
        // 负变更行不得累计 BOQ 已计量
        assertThat(measurement.getStatus()).isEqualTo(MeasurementStatusEnum.APPROVED.getStatus());
        verify(boqItemMapper).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void approveMeasurement_zeroApprovedUnitPriceQuota_skipsZeroReceivable() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO item = measurementItem(ITEM_ID, null, "100", "500");
        item.setPricingSource("QUOTA");
        item.setQuotaId(999L);
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(item));
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(Collections.emptyList());
        MeasurementApproveReqVO reqVO = buildApproveReqVO("100", "0", "0", "0", "0");
        reqVO.getItems().get(0).setApprovedUnitPrice(BigDecimal.ZERO);
        reqVO.setDueDate(MANUAL_DUE_DATE);

        measurementService.approveMeasurement(reqVO);

        assertThat(item.getApprovedUnitPrice()).isEqualByComparingTo("0.000000");
        assertThat(item.getApprovedAmount()).isEqualByComparingTo("0.000000");
        assertThat(measurement.getApprovedAmount()).isEqualByComparingTo("0.000000");
        assertThat(measurement.getNetAmount()).isEqualByComparingTo("0.000000");
        assertThat(measurement.getReceivableId()).isNull();
        verify(engQuotaService).accumulateMeasured(999L,
                new BigDecimal("100.000000"), new BigDecimal("0.000000"));
        verify(receivableService, never()).createAutoReceivable(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any());
    }

    @Test
    void createMeasurement_demolitionOmittedPricingSource_defaultsToQuota() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(engQuotaMapper.selectById(21L)).thenReturn(ErpEngQuotaDO.builder()
                .id(21L).projectId(0L).contractId(0L)
                .code("DE-DEMO").name("旧件拆除").unit("台")
                .unitPrice(new BigDecimal("100")).status(0).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX)).thenReturn(MEASUREMENT_NO);
        doAnswer(invocation -> {
            ErpFinMeasurementDO measurement = invocation.getArgument(0);
            measurement.setId(MEASUREMENT_ID);
            return 1;
        }).when(measurementMapper).insert(any(ErpFinMeasurementDO.class));

        MeasurementSaveReqVO reqVO = buildSaveReqVO("HANDMADE002", "5");
        MeasurementItemSaveReqVO demolition = new MeasurementItemSaveReqVO();
        demolition.setWorkCategory("DEMOLITION");
        demolition.setPricingSource(null);
        demolition.setQuotaId(21L);
        demolition.setDeclaredQuantity(new BigDecimal("5"));
        reqVO.setItems(List.of(demolition));

        measurementService.createMeasurement(reqVO);

        ArgumentCaptor<ErpFinMeasurementItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinMeasurementItemDO.class);
        verify(measurementItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkCategory()).isEqualTo("DEMOLITION");
        assertThat(itemCaptor.getValue().getPricingSource()).isEqualTo("QUOTA");
        assertThat(itemCaptor.getValue().getQuotaId()).isEqualTo(21L);
        assertThat(itemCaptor.getValue().getDeclaredAmount()).isEqualByComparingTo("500.000000");
    }

    @Test
    void createMeasurement_demolitionMissingQuotaId_throwsWithQuotaIdParam() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        MeasurementSaveReqVO reqVO = buildSaveReqVO("HANDMADE003", "5");
        MeasurementItemSaveReqVO demolition = new MeasurementItemSaveReqVO();
        demolition.setWorkCategory("DEMOLITION");
        demolition.setPricingSource(null);
        demolition.setBoqItemId(BOQ_ITEM_ID);
        demolition.setQuotaId(null);
        demolition.setDeclaredQuantity(new BigDecimal("5"));
        reqVO.setItems(List.of(demolition));

        assertThatThrownBy(() -> measurementService.createMeasurement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MEASUREMENT_ITEM_BOQ_OR_QUOTA_REQUIRED.getCode())
                .hasMessage("计量明细(null)必须选择合同清单项或定额");
    }

    @Test
    void approveAndVoidMeasurement_negativeQuotaChangeOrder_doesNotPolluteQuotaMeasured() {
        ErpFinMeasurementDO measurement = approvedCandidate();
        measurement.setMonthlyRetentionRate(BigDecimal.ZERO);
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(measurement);
        ErpFinMeasurementItemDO manualQuotaItem = measurementItem(101L, null, "10", "100");
        manualQuotaItem.setWorkCategory("DEMOLITION");
        manualQuotaItem.setPricingSource("QUOTA");
        manualQuotaItem.setQuotaId(21L);
        ErpFinMeasurementItemDO negativeQuotaChange = measurementItem(102L, null, "-2", "150");
        negativeQuotaChange.setWorkCategory("CHANGE_VISA");
        negativeQuotaChange.setPricingSource("QUOTA");
        negativeQuotaChange.setQuotaId(22L);
        negativeQuotaChange.setSourceDocType("CHANGE_ORDER");
        negativeQuotaChange.setSourceDocId(11L);
        negativeQuotaChange.setSourceDocNo("BG20261121000001");
        negativeQuotaChange.setSourceDocItemId(31L);
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(List.of(manualQuotaItem, negativeQuotaChange));
        when(paymentPlanMapper.selectListPendingByContractAndStage(CONTRACT_ID, "PROGRESS", MEASURE_DATE))
                .thenReturn(Collections.emptyList());
        ErpFinReceivableDO receivable = receivable("0");
        when(receivableService.createAutoReceivable(any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any())).thenReturn(receivable);

        MeasurementApproveReqVO reqVO = new MeasurementApproveReqVO();
        reqVO.setId(MEASUREMENT_ID);
        MeasurementApproveItemReqVO approveManual = new MeasurementApproveItemReqVO();
        approveManual.setId(101L);
        approveManual.setApprovedQuantity(new BigDecimal("10"));
        MeasurementApproveItemReqVO approveNegChange = new MeasurementApproveItemReqVO();
        approveNegChange.setId(102L);
        approveNegChange.setApprovedQuantity(new BigDecimal("-2"));
        reqVO.setItems(List.of(approveManual, approveNegChange));
        reqVO.setDeductAdvanceAmount(BigDecimal.ZERO);
        reqVO.setDeductMaterialAmount(BigDecimal.ZERO);
        reqVO.setDeductPenaltyAmount(BigDecimal.ZERO);
        reqVO.setDeductOtherAmount(BigDecimal.ZERO);
        reqVO.setDueDate(MANUAL_DUE_DATE);

        measurementService.approveMeasurement(reqVO);

        verify(engQuotaService).accumulateMeasured(21L,
                new BigDecimal("10.000000"), new BigDecimal("1000.000000"));
        verify(engQuotaService, never()).accumulateMeasured(eq(22L), any(), any());

        when(receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID)).thenReturn(receivable);
        when(receivableMapper.selectListByIdsForUpdate(List.of(RECEIVABLE_ID))).thenReturn(List.of(receivable));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);

        measurementService.voidMeasurement(MEASUREMENT_ID);

        verify(engQuotaService).accumulateMeasured(21L,
                new BigDecimal("-10.000000"), new BigDecimal("-1000.000000"));
        verify(engQuotaService, never()).accumulateMeasured(eq(22L), any(), any());
    }

    @Test
    void createMeasurement_pricingItemUnifiedSelection() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX)).thenReturn(MEASUREMENT_NO);
        doAnswer(invocation -> {
            ((ErpFinMeasurementDO) invocation.getArgument(0)).setId(MEASUREMENT_ID);
            return 1;
        }).when(measurementMapper).insert(any(ErpFinMeasurementDO.class));
        when(pricingItemService.validatePricingItemUsable(901L, PROJECT_ID, CONTRACT_ID))
                .thenReturn(ErpPricingItemDO.builder()
                        .id(901L).scopeType("CONTRACT_IN").specMode("STANDARD").boqItemId(BOQ_ITEM_ID)
                        .code("DY-0001").name("无缝钢管").material("碳钢").materialGrade("20#")
                        .connMethod("电弧焊").dn("15mm").unit("米").unitPrice(new BigDecimal("5.19")).build());
        when(pricingItemService.validatePricingItemUsable(902L, PROJECT_ID, CONTRACT_ID))
                .thenReturn(ErpPricingItemDO.builder()
                        .id(902L).scopeType("CONTRACT_OUT").specMode("CUSTOM").legacyQuotaId(null)
                        .code("JJ001").name("管沟人工开挖").description("特殊工况管沟人工开挖")
                        .material("碳钢").unit("米").unitPrice(new BigDecimal("40.00")).build());

        MeasurementItemSaveReqVO inItem = new MeasurementItemSaveReqVO();
        inItem.setWorkCategory("NEW_INSTALL");
        inItem.setPricingItemId(901L);
        inItem.setDeclaredQuantity(new BigDecimal("10"));
        inItem.setUnitPrice(new BigDecimal("999")); // 合同内强制锁定单价

        MeasurementItemSaveReqVO outItem = new MeasurementItemSaveReqVO();
        outItem.setWorkCategory("DEMOLITION");
        outItem.setPricingItemId(902L);
        outItem.setDeclaredQuantity(new BigDecimal("5"));
        outItem.setUnitPrice(new BigDecimal("45")); // 合同外支持申报微调

        MeasurementSaveReqVO saveReqVO = new MeasurementSaveReqVO();
        saveReqVO.setProjectId(PROJECT_ID);
        saveReqVO.setContractId(CONTRACT_ID);
        saveReqVO.setPeriodYm("2026-11");
        saveReqVO.setMeasureDate(LocalDate.of(2026, 11, 22));
        saveReqVO.setItems(List.of(inItem, outItem));

        measurementService.createMeasurement(saveReqVO);

        ArgumentCaptor<ErpFinMeasurementItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinMeasurementItemDO.class);
        verify(measurementItemMapper, times(2)).insert(itemCaptor.capture());
        List<ErpFinMeasurementItemDO> savedItems = itemCaptor.getAllValues();
        assertThat(savedItems.get(0).getPricingItemId()).isEqualTo(901L);
        assertThat(savedItems.get(0).getPricingSource()).isEqualTo("BOQ");
        assertThat(savedItems.get(0).getUnitPrice()).isEqualByComparingTo("5.19");
        assertThat(savedItems.get(0).getDeclaredAmount()).isEqualByComparingTo("51.90");
        assertThat(savedItems.get(1).getPricingItemId()).isEqualTo(902L);
        assertThat(savedItems.get(1).getPricingSource()).isEqualTo("QUOTA");
        assertThat(savedItems.get(1).getUnitPrice()).isEqualByComparingTo("45.00");
        assertThat(savedItems.get(1).getDeclaredAmount()).isEqualByComparingTo("225.00");
    }

    @Test
    void createAndApproveAndVoid_dailyMeasureAndZeroAmountDailyVisa() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ownerContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX)).thenReturn(MEASUREMENT_NO);
        doAnswer(invocation -> {
            ((ErpFinMeasurementDO) invocation.getArgument(0)).setId(MEASUREMENT_ID);
            return 1;
        }).when(measurementMapper).insert(any(ErpFinMeasurementDO.class));

        Long dmId = 701L;
        Long visaId = 801L;
        when(engDailyMeasureService.lockForMeasurement(dmId, CONTRACT_ID, PROJECT_ID, null))
                .thenReturn(ErpEngDailyMeasureDO.builder()
                        .id(dmId).no("DJ20261123000001").projectId(PROJECT_ID).contractId(CONTRACT_ID)
                        .status(10).build());
        when(engDailyMeasureService.getDailyMeasureItems(dmId)).thenReturn(List.of(
                ErpEngDailyMeasureItemDO.builder()
                        .id(7001L).dailyMeasureId(dmId).projectId(PROJECT_ID)
                        .workCategory("NEW_INSTALL").sourceMode("PRICING")
                        .pricingItemId(901L).boqItemId(null)
                        .itemCode("JJ001").itemName("合同外阀门").unit("个")
                        .quantity(new BigDecimal("2")).unitPrice(new BigDecimal("100"))
                        .amount(new BigDecimal("200.00")).build(),
                ErpEngDailyMeasureItemDO.builder()
                        .id(7002L).dailyMeasureId(dmId).projectId(PROJECT_ID)
                        .workCategory("DEMOLITION").sourceMode("CUSTOM")
                        .itemCode("").itemName("旧管拆改").unit("项")
                        .quantity(new BigDecimal("1")).unitPrice(new BigDecimal("50"))
                        .amount(new BigDecimal("50.00")).build()));

        when(engChangeOrderService.lockForMeasurement(visaId, CONTRACT_ID, PROJECT_ID, null))
                .thenReturn(ErpEngChangeOrderDO.builder()
                        .id(visaId).no("BG20261123000001").projectId(PROJECT_ID).contractId(CONTRACT_ID)
                        .title("配合甲供吊装").workContent("配合甲供吊装")
                        .workerCount(new BigDecimal("2")).workHours(new BigDecimal("16"))
                        .totalAmount(BigDecimal.ZERO).status(10).build());
        when(engChangeOrderService.getChangeOrderItems(visaId)).thenReturn(Collections.emptyList());

        MeasurementSaveReqVO reqVO = new MeasurementSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setPeriodYm(PERIOD_YM);
        reqVO.setMeasureDate(MEASURE_DATE);
        reqVO.setDailyMeasureIds(List.of(dmId));
        reqVO.setChangeOrderIds(List.of(visaId));

        measurementService.createMeasurement(reqVO);

        verify(engDailyMeasureService).claimForMeasurement(dmId, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID);
        verify(engChangeOrderService).claimForMeasurement(visaId, MEASUREMENT_ID, CONTRACT_ID, PROJECT_ID);

        ArgumentCaptor<ErpFinMeasurementItemDO> itemCaptor = ArgumentCaptor.forClass(ErpFinMeasurementItemDO.class);
        verify(measurementItemMapper, times(3)).insert(itemCaptor.capture());
        List<ErpFinMeasurementItemDO> inserted = itemCaptor.getAllValues();
        assertThat(inserted.get(0).getSourceDocType()).isEqualTo(DocumentBizTypeConstants.DAILY_MEASURE);
        assertThat(inserted.get(0).getPricingItemId()).isEqualTo(901L);
        assertThat(inserted.get(0).getDeclaredAmount()).isEqualByComparingTo("200.00");
        assertThat(inserted.get(1).getWorkCategory()).isEqualTo("DEMOLITION");
        assertThat(inserted.get(2).getWorkCategory()).isEqualTo("CHANGE_VISA");
        assertThat(inserted.get(2).getSpec()).isEqualTo("2人 · 16工时");
        assertThat(inserted.get(2).getDeclaredAmount()).isEqualByComparingTo("0.00");

        // 纯 0 元每日签证允许提交
        ErpFinMeasurementDO visaOnlyHeader = measurement(MeasurementStatusEnum.DRAFT.getStatus());
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(visaOnlyHeader);
        ErpFinMeasurementItemDO visaItem = inserted.get(2);
        visaItem.setId(99L);
        when(measurementItemMapper.selectListByMeasurementId(MEASUREMENT_ID)).thenReturn(List.of(visaItem));
        when(retentionService.resolveMonthlyRetentionRate(PERIOD_YM, CONTRACT_ID)).thenReturn(BigDecimal.ZERO);

        measurementService.submitMeasurement(MEASUREMENT_ID);
        assertThat(visaOnlyHeader.getStatus()).isEqualTo(MeasurementStatusEnum.DECLARED.getStatus());
        assertThat(visaOnlyHeader.getDeclaredAmount()).isEqualByComparingTo("0");

        // 草稿/已申报作废释放 dailyMeasure 与 changeOrder
        measurementService.voidMeasurement(MEASUREMENT_ID);
        verify(engDailyMeasureService).releaseForMeasurement(MEASUREMENT_ID);
        verify(engChangeOrderService).releaseForMeasurement(MEASUREMENT_ID);
    }

    @Test
    void returnMeasurement_approved_revertsToDraftAndReverses() {
        ErpFinMeasurementDO approved = measurement(MeasurementStatusEnum.APPROVED.getStatus());
        approved.setReceivableId(RECEIVABLE_ID);
        approved.setDeductRetentionAmount(new BigDecimal("1500"));
        when(measurementMapper.selectByIdForUpdate(MEASUREMENT_ID)).thenReturn(approved);
        when(consumptionMapper.selectListBySourceForUpdate(
                "MEASUREMENT", MEASUREMENT_ID)).thenReturn(Collections.emptyList());
        when(receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), MEASUREMENT_ID)).thenReturn(null);
        when(measurementItemMapper.selectListByMeasurementIdForUpdate(MEASUREMENT_ID))
                .thenReturn(Collections.emptyList());

        measurementService.returnMeasurement(MEASUREMENT_ID);

        verify(retentionService).reverseRetained(CONTRACT_ID, new BigDecimal("1500.000000"));
        verify(measurementMapper).update(isNull(), any());
        verify(measurementItemMapper, never()).deactivateByMeasurementId(any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.MEASUREMENT), eq(MEASUREMENT_ID),
                eq("RETURN"), eq(MeasurementStatusEnum.APPROVED.getStatus()),
                eq(MeasurementStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    // ==================== 分页分段筛选 ====================

    @Test
    @SuppressWarnings("unchecked")
    void getMeasurementPage_stageFilter_buildsExpectedStatusCondition() {
        when(measurementMapper.selectPage(any(MeasurementPageReqVO.class), any()))
                .thenReturn(PageResult.empty());

        MeasurementPageReqVO inProgressReq = new MeasurementPageReqVO();
        inProgressReq.setStage("IN_PROGRESS");
        inProgressReq.setStatus(MeasurementStatusEnum.APPROVED.getStatus()); // 分段优先于 status
        measurementService.getMeasurementPage(inProgressReq);

        MeasurementPageReqVO approvedReq = new MeasurementPageReqVO();
        approvedReq.setStage("APPROVED");
        approvedReq.setStatus(MeasurementStatusEnum.DRAFT.getStatus());
        measurementService.getMeasurementPage(approvedReq);

        MeasurementPageReqVO allNoStatusReq = new MeasurementPageReqVO();
        allNoStatusReq.setStage("ALL");
        measurementService.getMeasurementPage(allNoStatusReq);

        MeasurementPageReqVO allWithStatusReq = new MeasurementPageReqVO();
        allWithStatusReq.setStage("ALL");
        allWithStatusReq.setStatus(MeasurementStatusEnum.VOID.getStatus());
        measurementService.getMeasurementPage(allWithStatusReq);

        ArgumentCaptor<LambdaQueryWrapperX<ErpFinMeasurementDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapperX.class);
        verify(measurementMapper, times(4)).selectPage(any(MeasurementPageReqVO.class), wrapperCaptor.capture());
        List<LambdaQueryWrapperX<ErpFinMeasurementDO>> wrappers = wrapperCaptor.getAllValues();

        LambdaQueryWrapperX<ErpFinMeasurementDO> inProgressWrapper = wrappers.get(0);
        assertThat(inProgressWrapper.getSqlSegment()).contains("status").containsIgnoringCase("IN");
        assertThat(inProgressWrapper.getParamNameValuePairs().values())
                .containsExactlyInAnyOrder(
                        MeasurementStatusEnum.DRAFT.getStatus(),
                        MeasurementStatusEnum.DECLARED.getStatus());

        LambdaQueryWrapperX<ErpFinMeasurementDO> approvedWrapper = wrappers.get(1);
        assertThat(approvedWrapper.getSqlSegment()).contains("status").doesNotContainIgnoringCase(" IN ");
        assertThat(approvedWrapper.getParamNameValuePairs().values())
                .containsExactly(MeasurementStatusEnum.APPROVED.getStatus());

        LambdaQueryWrapperX<ErpFinMeasurementDO> allNoStatusWrapper = wrappers.get(2);
        assertThat(allNoStatusWrapper.getSqlSegment()).doesNotContain("status");
        assertThat(allNoStatusWrapper.getParamNameValuePairs()).isEmpty();

        LambdaQueryWrapperX<ErpFinMeasurementDO> allWithStatusWrapper = wrappers.get(3);
        assertThat(allWithStatusWrapper.getSqlSegment()).contains("status");
        assertThat(allWithStatusWrapper.getParamNameValuePairs().values())
                .containsExactly(MeasurementStatusEnum.VOID.getStatus());
    }

    private static ErpEngChangeOrderItemDO changeOrderItem(Long id, Long changeOrderId, Integer direction,
                                                           String quantity, String unitPrice, String amount) {
        return ErpEngChangeOrderItemDO.builder()
                .id(id).changeOrderId(changeOrderId).projectId(PROJECT_ID)
                .direction(direction).pricingSource("BOQ").boqItemId(BOQ_ITEM_ID)
                .itemCode("0101").itemName("土方开挖").unit("m3")
                .quantity(new BigDecimal(quantity)).unitPrice(new BigDecimal(unitPrice))
                .amount(new BigDecimal(amount)).build();
    }

    private static ErpEngReworkItemDO reworkItem(Long id, Long reworkId,
                                                 String quantity, String unitPrice, String amount) {
        return ErpEngReworkItemDO.builder()
                .id(id).reworkId(reworkId).projectId(PROJECT_ID)
                .pricingSource("BOQ").boqItemId(BOQ_ITEM_ID)
                .itemCode("0101").itemName("土方开挖").unit("m3")
                .quantity(new BigDecimal(quantity)).unitPrice(new BigDecimal(unitPrice))
                .amount(new BigDecimal(amount)).build();
    }

    private static ErpFinPaymentPlanDO pendingPlan() {
        return ErpFinPaymentPlanDO.builder()
                .id(PLAN_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .planStage("PROGRESS")
                .planName("进度款 1")
                .dueDate(PLAN_DUE_DATE)
                .amount(new BigDecimal("40000"))
                .status(0)
                .sort(1)
                .build();
    }

}
