package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationAdjustmentItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReconciliationItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReconciliationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReconciliationBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReconciliationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinReconciliationServiceImpl} 的单元测试：期间唯一/重叠、明细汇总、差异、确认锁定、作废
 */
@ExtendWith(MockitoExtension.class)
class ErpFinReconciliationServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long CUSTOMER_ID = 3L;
    private static final Long RECON_ID = 4L;
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

    @Mock
    private ErpFinReconciliationMapper reconciliationMapper;
    @Mock
    private ErpFinReconciliationItemMapper reconciliationItemMapper;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinReceivableMapper receivableMapper;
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

    @InjectMocks
    private ErpFinReconciliationServiceImpl reconciliationService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinReceivableDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinOwnerReceiptDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinMeasurementDO.class);
    }

    @Test
    void createReconciliation_draftWithDzNoAndCustomerSnapshot() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(customerContract());
        when(reconciliationMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_START, PERIOD_END))
                .thenReturn(null);
        when(reconciliationMapper.selectListOverlapping(CONTRACT_ID, PERIOD_START, PERIOD_END, null))
                .thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.RECONCILIATION_NO_PREFIX))
                .thenReturn("DZ20261118000001");
        doAnswer(invocation -> {
            ErpFinReconciliationDO inserted = invocation.getArgument(0);
            inserted.setId(RECON_ID);
            return 1;
        }).when(reconciliationMapper).insert(any(ErpFinReconciliationDO.class));

        Long id = reconciliationService.createReconciliation(saveReq());

        ArgumentCaptor<ErpFinReconciliationDO> captor =
                ArgumentCaptor.forClass(ErpFinReconciliationDO.class);
        verify(reconciliationMapper).insert(captor.capture());
        ErpFinReconciliationDO reconciliation = captor.getValue();
        assertThat(id).isEqualTo(RECON_ID);
        assertThat(reconciliation.getNo()).isEqualTo("DZ20261118000001");
        assertThat(reconciliation.getCustomerId()).isEqualTo(CUSTOMER_ID);
        assertThat(reconciliation.getStatus()).isEqualTo(ReconciliationStatusEnum.DRAFT.getStatus());
        assertThat(reconciliation.getOpeningBalance()).isEqualByComparingTo("0.000000");
        assertThat(reconciliation.getClosingBalance()).isEqualByComparingTo("0.000000");
        verify(documentEventService).record(DocumentBizTypeConstants.RECONCILIATION, RECON_ID, "CREATE",
                null, ReconciliationStatusEnum.DRAFT.getStatus(), null, null, null);
    }

    @Test
    void createReconciliation_exactPeriodExists_throws() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(customerContract());
        when(reconciliationMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_START, PERIOD_END))
                .thenReturn(draftReconciliation());

        assertThatThrownBy(() -> reconciliationService.createReconciliation(saveReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_PERIOD_EXISTS.getCode());
        verify(reconciliationMapper, never()).insert(any(ErpFinReconciliationDO.class));
    }

    @Test
    void createReconciliation_overlap_throws() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(customerContract());
        when(reconciliationMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_START, PERIOD_END))
                .thenReturn(null);
        when(reconciliationMapper.selectListOverlapping(CONTRACT_ID, PERIOD_START, PERIOD_END, null))
                .thenReturn(Collections.singletonList(draftReconciliation()));

        assertThatThrownBy(() -> reconciliationService.createReconciliation(saveReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_PERIOD_OVERLAP.getCode());
    }

    @Test
    void createReconciliation_duplicateKey_throwsPeriodExists() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(customerContract());
        when(reconciliationMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_START, PERIOD_END))
                .thenReturn(null);
        when(reconciliationMapper.selectListOverlapping(CONTRACT_ID, PERIOD_START, PERIOD_END, null))
                .thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.RECONCILIATION_NO_PREFIX))
                .thenReturn("DZ20261118000001");
        when(reconciliationMapper.insert(any(ErpFinReconciliationDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate period"));

        assertThatThrownBy(() -> reconciliationService.createReconciliation(saveReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_PERIOD_EXISTS.getCode());
    }

    @Test
    void updateReconciliation_duplicateKey_throwsPeriodExists() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(customerContract());
        when(reconciliationMapper.selectByContractAndPeriod(CONTRACT_ID, PERIOD_START, PERIOD_END))
                .thenReturn(null);
        when(reconciliationMapper.selectListOverlapping(CONTRACT_ID, PERIOD_START, PERIOD_END, RECON_ID))
                .thenReturn(Collections.emptyList());
        when(reconciliationMapper.updateById(any(ErpFinReconciliationDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate period"));

        assertThatThrownBy(() -> reconciliationService.updateReconciliation(saveReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_PERIOD_EXISTS.getCode());
    }

    @Test
    void generateReconciliation_assemblesItemsOpeningAndSummary() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(customerContract());
        ErpFinMeasurementDO measurement = ErpFinMeasurementDO.builder()
                .id(100L)
                .no("JL20261115000001")
                .netAmount(new BigDecimal("40000"))
                .status(MeasurementStatusEnum.APPROVED.getStatus())
                .measureDate(LocalDate.of(2026, 11, 15))
                .approveTime(LocalDateTime.of(2026, 11, 15, 10, 0))
                .build();
        when(measurementMapper.selectList(any())).thenReturn(Collections.singletonList(measurement));
        ErpFinReceivableDO periodReceivable = receivable("YS20261120000001", 200L, "SETTLEMENT",
                "5000", LocalDate.of(2026, 11, 20));
        ErpFinReceivableDO priorReceivable = receivable("YS20261001000001", 201L, "OPENING",
                "10000", LocalDate.of(2026, 10, 1));
        when(receivableMapper.selectList(any()))
                .thenReturn(Collections.singletonList(periodReceivable))
                .thenReturn(Collections.singletonList(priorReceivable));
        ErpFinOwnerReceiptDO periodReceipt = ErpFinOwnerReceiptDO.builder()
                .id(300L)
                .no("SK20261125000001")
                .amount(new BigDecimal("30000"))
                .receiptDate(LocalDate.of(2026, 11, 25))
                .status(10)
                .build();
        when(ownerReceiptMapper.selectList(any()))
                .thenReturn(Collections.singletonList(periodReceipt))
                .thenReturn(Collections.emptyList());

        reconciliationService.generateReconciliation(RECON_ID);

        ArgumentCaptor<ErpFinReconciliationItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinReconciliationItemDO.class);
        verify(reconciliationItemMapper, times(4)).insert(itemCaptor.capture());
        List<ErpFinReconciliationItemDO> items = itemCaptor.getAllValues();
        assertThat(items).extracting(ErpFinReconciliationItemDO::getBizType)
                .containsExactly("CONTRACT", "MEASUREMENT", "RECEIVABLE", "RECEIPT");
        assertThat(items.get(0).getDirection()).isZero();
        assertThat(items.get(1).getDirection()).isEqualTo(1);
        assertThat(items.get(3).getDirection()).isEqualTo(-1);
        // 期初 10000；本期我方 = 40000 + 5000 - 30000 = 15000；期末 25000
        assertThat(reconciliation.getOpeningBalance()).isEqualByComparingTo("10000.000000");
        assertThat(reconciliation.getOurAmount()).isEqualByComparingTo("15000.000000");
        assertThat(reconciliation.getTheirAmount()).isEqualByComparingTo("15000.000000");
        assertThat(reconciliation.getDifferenceAmount()).isEqualByComparingTo("0.000000");
        assertThat(reconciliation.getClosingBalance()).isEqualByComparingTo("25000.000000");
        verify(reconciliationMapper).updateById(reconciliation);
        verify(documentEventService).record(DocumentBizTypeConstants.RECONCILIATION, RECON_ID,
                "GENERATE", ReconciliationStatusEnum.DRAFT.getStatus(),
                ReconciliationStatusEnum.DRAFT.getStatus(), null, null, null);
    }

    @Test
    void updateItems_recomputesDifferenceAndHeader() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setOpeningBalance(new BigDecimal("10000"));
        ErpFinReconciliationItemDO item = item(500L, ReconciliationBizTypeEnum.MEASUREMENT,
                1, "40000", "40000");
        List<ErpFinReconciliationItemDO> items = new ArrayList<>(Collections.singletonList(item));
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID)).thenReturn(items);
        ReconciliationItemUpdateReqVO reqVO = new ReconciliationItemUpdateReqVO();
        reqVO.setReconciliationId(RECON_ID);
        ReconciliationItemUpdateReqVO.Item reqItem = new ReconciliationItemUpdateReqVO.Item();
        reqItem.setId(500L);
        reqItem.setTheirAmount(new BigDecimal("39000"));
        reqItem.setDescription("甲方确认 39000");
        reqVO.setItems(Collections.singletonList(reqItem));

        reconciliationService.updateReconciliationItems(reqVO);

        ArgumentCaptor<ErpFinReconciliationItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinReconciliationItemDO.class);
        verify(reconciliationItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getTheirAmount()).isEqualByComparingTo("39000.000000");
        assertThat(itemCaptor.getValue().getDifferenceAmount()).isEqualByComparingTo("1000.000000");
        assertThat(reconciliation.getOurAmount()).isEqualByComparingTo("40000.000000");
        assertThat(reconciliation.getTheirAmount()).isEqualByComparingTo("39000.000000");
        assertThat(reconciliation.getDifferenceAmount()).isEqualByComparingTo("1000.000000");
        assertThat(reconciliation.getClosingBalance()).isEqualByComparingTo("50000.000000");
        verify(reconciliationMapper).updateById(reconciliation);
    }

    @Test
    void updateItems_nullTheirAmount_keepsOriginal() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setOpeningBalance(new BigDecimal("10000"));
        ErpFinReconciliationItemDO item = item(500L, ReconciliationBizTypeEnum.MEASUREMENT,
                1, "40000", "39000");
        List<ErpFinReconciliationItemDO> items = new ArrayList<>(Collections.singletonList(item));
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID)).thenReturn(items);
        ReconciliationItemUpdateReqVO reqVO = new ReconciliationItemUpdateReqVO();
        reqVO.setReconciliationId(RECON_ID);
        ReconciliationItemUpdateReqVO.Item reqItem = new ReconciliationItemUpdateReqVO.Item();
        reqItem.setId(500L);
        reqItem.setTheirAmount(null);
        reqVO.setItems(Collections.singletonList(reqItem));

        reconciliationService.updateReconciliationItems(reqVO);

        // theirAmount 为空时保留原值 39000，不被 0 覆盖；差异仍为 1000
        assertThat(item.getTheirAmount()).isEqualByComparingTo("39000.000000");
        assertThat(item.getDifferenceAmount()).isEqualByComparingTo("1000.000000");
        assertThat(reconciliation.getTheirAmount()).isEqualByComparingTo("39000.000000");
    }

    @Test
    void confirm_differenceWithoutRemark_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID))
                .thenReturn(Collections.singletonList(
                        item(500L, ReconciliationBizTypeEnum.MEASUREMENT, 1, "1000", "900")));
        when(receivableMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(ownerReceiptMapper.selectList(any())).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> reconciliationService.confirmReconciliation(RECON_ID, null))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_BALANCE_MISMATCH.getCode());
        assertThat(reconciliation.getStatus()).isEqualTo(ReconciliationStatusEnum.DRAFT.getStatus());
        verify(reconciliationMapper, never()).updateById(any(ErpFinReconciliationDO.class));
    }

    @Test
    void confirm_emptyItems_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID))
                .thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> reconciliationService.confirmReconciliation(RECON_ID, null))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_ITEM_EMPTY.getCode());
    }

    @Test
    void confirm_differenceWithComment_confirmsAndLocks() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID))
                .thenReturn(Collections.singletonList(
                        item(500L, ReconciliationBizTypeEnum.MEASUREMENT, 1, "1000", "900")));
        when(receivableMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(ownerReceiptMapper.selectList(any())).thenReturn(Collections.emptyList());

        reconciliationService.confirmReconciliation(RECON_ID, "差异 100 元为甲方扣款");

        assertThat(reconciliation.getStatus()).isEqualTo(ReconciliationStatusEnum.CONFIRMED.getStatus());
        assertThat(reconciliation.getRemark()).isEqualTo("差异 100 元为甲方扣款");
        assertThat(reconciliation.getConfirmTime()).isNotNull();
        assertThat(reconciliation.getDifferenceAmount()).isEqualByComparingTo("100.000000");
        verify(reconciliationMapper).updateById(reconciliation);
        verify(documentEventService).record(DocumentBizTypeConstants.RECONCILIATION, RECON_ID,
                "CONFIRM", ReconciliationStatusEnum.DRAFT.getStatus(),
                ReconciliationStatusEnum.CONFIRMED.getStatus(), reconciliation.getConfirmedBy(),
                "差异 100 元为甲方扣款", null);
    }

    @Test
    void updateReconciliation_confirmed_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setStatus(ReconciliationStatusEnum.CONFIRMED.getStatus());
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);

        assertThatThrownBy(() -> reconciliationService.updateReconciliation(saveReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_UPDATE_FAIL_CONFIRMED.getCode());
    }

    @Test
    void deleteReconciliation_confirmed_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setStatus(ReconciliationStatusEnum.CONFIRMED.getStatus());
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);

        assertThatThrownBy(() -> reconciliationService.deleteReconciliation(RECON_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_DELETE_FAIL_CONFIRMED.getCode());
        verify(reconciliationMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void voidReconciliation_draft_setsVoid() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);

        reconciliationService.voidReconciliation(RECON_ID);

        assertThat(reconciliation.getStatus()).isEqualTo(ReconciliationStatusEnum.VOID.getStatus());
        verify(reconciliationMapper).updateById(reconciliation);
        verify(documentEventService).record(DocumentBizTypeConstants.RECONCILIATION, RECON_ID, "VOID",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Test
    void voidReconciliation_confirmed_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setStatus(ReconciliationStatusEnum.CONFIRMED.getStatus());
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);

        assertThatThrownBy(() -> reconciliationService.voidReconciliation(RECON_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_VOID_FAIL_CONFIRMED.getCode());
    }

    @Test
    void addAdjustmentItem_insertsAndRecomputesHeader() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setOpeningBalance(new BigDecimal("10000"));
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);
        List<ErpFinReconciliationItemDO> items = new ArrayList<>();
        items.add(item(500L, ReconciliationBizTypeEnum.MEASUREMENT, 1, "40000", "40000"));
        when(reconciliationItemMapper.selectListByReconciliationId(RECON_ID)).thenReturn(items);
        doAnswer(invocation -> {
            ErpFinReconciliationItemDO inserted = invocation.getArgument(0);
            inserted.setId(600L);
            items.add(inserted);
            return 1;
        }).when(reconciliationItemMapper).insert(any(ErpFinReconciliationItemDO.class));
        ReconciliationAdjustmentItemReqVO reqVO = new ReconciliationAdjustmentItemReqVO();
        reqVO.setReconciliationId(RECON_ID);
        reqVO.setDirection(-1);
        reqVO.setOurAmount(new BigDecimal("1000"));
        reqVO.setTheirAmount(new BigDecimal("1000"));
        reqVO.setDescription("期初差错调整");

        Long id = reconciliationService.addAdjustmentItem(reqVO);

        assertThat(id).isEqualTo(600L);
        ErpFinReconciliationItemDO adjustment = items.get(1);
        assertThat(adjustment.getBizType()).isEqualTo(ReconciliationBizTypeEnum.ADJUSTMENT.getBizType());
        assertThat(adjustment.getBizId()).isNull();
        assertThat(adjustment.getDirection()).isEqualTo(-1);
        assertThat(adjustment.getOurAmount()).isEqualByComparingTo("1000.000000");
        assertThat(adjustment.getTheirAmount()).isEqualByComparingTo("1000.000000");
        assertThat(adjustment.getDifferenceAmount()).isEqualByComparingTo("0.000000");
        // 40000 - 1000 = 39000；期末 10000 + 39000 = 49000
        assertThat(reconciliation.getOurAmount()).isEqualByComparingTo("39000.000000");
        assertThat(reconciliation.getClosingBalance()).isEqualByComparingTo("49000.000000");
        verify(reconciliationMapper).updateById(reconciliation);
    }

    @Test
    void generateReconciliation_confirmed_throws() {
        ErpFinReconciliationDO reconciliation = draftReconciliation();
        reconciliation.setStatus(ReconciliationStatusEnum.CONFIRMED.getStatus());
        when(reconciliationMapper.selectByIdForUpdate(RECON_ID)).thenReturn(reconciliation);

        assertThatThrownBy(() -> reconciliationService.generateReconciliation(RECON_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECONCILIATION_STATUS_INVALID.getCode());
    }

    private static ReconciliationSaveReqVO saveReq() {
        ReconciliationSaveReqVO reqVO = new ReconciliationSaveReqVO();
        reqVO.setId(RECON_ID);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setPeriodStart(PERIOD_START);
        reqVO.setPeriodEnd(PERIOD_END);
        return reqVO;
    }

    private static ErpFinReconciliationDO draftReconciliation() {
        return ErpFinReconciliationDO.builder()
                .id(RECON_ID)
                .no("DZ20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .customerId(CUSTOMER_ID)
                .periodStart(PERIOD_START)
                .periodEnd(PERIOD_END)
                .openingBalance(BigDecimal.ZERO)
                .ourAmount(BigDecimal.ZERO)
                .theirAmount(BigDecimal.ZERO)
                .differenceAmount(BigDecimal.ZERO)
                .closingBalance(BigDecimal.ZERO)
                .status(ReconciliationStatusEnum.DRAFT.getStatus())
                .build();
    }

    private static ErpContractDO customerContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .no("HT20261101000001")
                .projectId(PROJECT_ID)
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .partyId(CUSTOMER_ID)
                .name("某某工程业主合同")
                .contractAmount(new BigDecimal("1000000"))
                .build();
    }

    private static ErpFinReceivableDO receivable(String no, Long id, String sourceType,
                                                       String amount, LocalDate receivableDate) {
        return ErpFinReceivableDO.builder()
                .id(id)
                .no(no)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .customerId(CUSTOMER_ID)
                .sourceType(sourceType)
                .receivableDate(receivableDate)
                .dueDate(receivableDate.plusDays(30))
                .amount(new BigDecimal(amount))
                .receivedAmount(BigDecimal.ZERO)
                .unreceivedAmount(new BigDecimal(amount))
                .status(ReceivableStatusEnum.PENDING.getStatus())
                .build();
    }

    private static ErpFinReconciliationItemDO item(Long id, ReconciliationBizTypeEnum bizType,
                                                         int direction, String our, String their) {
        BigDecimal ourAmount = new BigDecimal(our);
        BigDecimal theirAmount = new BigDecimal(their);
        return ErpFinReconciliationItemDO.builder()
                .id(id)
                .reconciliationId(RECON_ID)
                .bizType(bizType.getBizType())
                .bizId(100L)
                .direction(direction)
                .ourAmount(ourAmount)
                .theirAmount(theirAmount)
                .differenceAmount(ourAmount.subtract(theirAmount))
                .build();
    }

}
