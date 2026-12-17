package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementItemTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_ADJUST_MACHINE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_ALREADY_PAID_CANNOT_VOID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_CONTRACT_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_OVER_PAID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_REVERSE_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_PAYABLE_NEGATIVE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMachineSettlementServiceImpl} 的单元测试
 *
 * 覆盖：台班月结原子占坑、确认逐明细过账（正/负）、已付不可作废、超付拒绝。
 */
@ExtendWith(MockitoExtension.class)
class ErpMachineSettlementServiceImplTest {

    private static final Long SETTLEMENT_ID = 1200L;
    private static final Long SHIFT_ID = 1300L;
    private static final Long MACHINE_ID = 1400L;
    private static final Long PROJECT_ID = 1500L;
    private static final Long SUPPLIER_ID = 1600L;
    private static final LocalDate WORK_DATE = LocalDate.of(2026, 11, 10);
    private static final LocalDateTime CONFIRM_TIME = LocalDateTime.of(2026, 11, 11, 9, 30);

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpMachineSettlementDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpMachineSettlementItemDO.class);
    }

    @Mock
    private ErpMachineSettlementMapper settlementMapper;
    @Mock
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Mock
    private ErpMachineShiftMapper shiftMapper;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private PaymentReservationQuery paymentReservationQuery;
    @Mock
    private ErpConfirmUserSupport confirmUserSupport;

    @InjectMocks
    private ErpMachineSettlementServiceImpl settlementService;

    @Test
    void createSettlement_shiftItem_locksShiftAndDerivesAmount() {
        when(shiftMapper.selectById(SHIFT_ID)).thenReturn(shift(SHIFT_ID, "1.000000", "1200.00"));
        when(noRedisDAO.generate(anyString())).thenReturn("JXJS20261118000001");
        doAnswer(invocation -> {
            ErpMachineSettlementDO settlement = invocation.getArgument(0);
            settlement.setId(SETTLEMENT_ID);
            return 1;
        }).when(settlementMapper).insert(any(ErpMachineSettlementDO.class));
        when(shiftMapper.lockForSettlement(SHIFT_ID, SETTLEMENT_ID, SUPPLIER_ID)).thenReturn(1);

        Long id = settlementService.createSettlement(settlementReq(shiftItem(SHIFT_ID, "999.00")));

        assertThat(id).isEqualTo(SETTLEMENT_ID);
        ArgumentCaptor<ErpMachineSettlementDO> headerCaptor =
                ArgumentCaptor.forClass(ErpMachineSettlementDO.class);
        verify(settlementMapper).insert(headerCaptor.capture());
        assertThat(headerCaptor.getValue().getShiftAmount()).isEqualByComparingTo("1200.000000");
        assertThat(headerCaptor.getValue().getAdjustAmount()).isEqualByComparingTo("0.000000");
        assertThat(headerCaptor.getValue().getPayableAmount()).isEqualByComparingTo("1200.000000");
        assertThat(headerCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        ArgumentCaptor<ErpMachineSettlementItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpMachineSettlementItemDO.class);
        verify(settlementItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("1200.000000");
        assertThat(itemCaptor.getValue().getMachineId()).isEqualTo(MACHINE_ID);
        assertThat(itemCaptor.getValue().getIsActive()).isEqualTo(1);
        verify(shiftMapper).lockForSettlement(SHIFT_ID, SETTLEMENT_ID, SUPPLIER_ID);
        verify(projectCostService).hasUnreversedCost(
                DocumentBizTypeConstants.MACHINE_SHIFT, SHIFT_ID);
    }

    @Test
    void createSettlement_shiftAlreadySettled_throwsAndDoesNotLock() {
        ErpMachineShiftDO shift = shift(SHIFT_ID, "1.000000", "1200.00");
        shift.setSettlementId(999L);
        when(shiftMapper.selectById(SHIFT_ID)).thenReturn(shift);

        assertThatThrownBy(() -> settlementService.createSettlement(
                settlementReq(shiftItem(SHIFT_ID, "1200.00"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED.getCode());
        verify(settlementMapper, never()).insert(any(ErpMachineSettlementDO.class));
        verify(shiftMapper, never()).lockForSettlement(anyLong(), anyLong(), anyLong());
    }

    @Test
    void createSettlement_negativePayable_throwsBeforeInsert() {
        when(shiftMapper.selectById(SHIFT_ID)).thenReturn(shift(SHIFT_ID, "1.000000", "1200.00"));
        MachineSettlementItemSaveReqVO adjust = new MachineSettlementItemSaveReqVO();
        adjust.setItemType(MachineSettlementItemTypeEnum.ADJUST.getType());
        adjust.setProjectId(PROJECT_ID);
        adjust.setAmount(new BigDecimal("-1500.00"));
        adjust.setDescription("扣款");

        assertThatThrownBy(() -> settlementService.createSettlement(
                settlementReq(shiftItem(SHIFT_ID, "0"), adjust)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SETTLEMENT_PAYABLE_NEGATIVE.getCode());
        verify(settlementMapper, never()).insert(any(ErpMachineSettlementDO.class));
        verify(shiftMapper, never()).lockForSettlement(anyLong(), anyLong(), anyLong());
    }

    @Test
    void updateSettlement_locksUnionAscending_releasesRemovedAndAcquiresAdded() {
        when(settlementMapper.selectByIdForUpdate(SETTLEMENT_ID)).thenReturn(
                settlement(MachineSettlementStatusEnum.DRAFT.getStatus(),
                        "1200.000000", "0.000000"));
        ErpMachineShiftDO retained = shift(SHIFT_ID, "1.000000", "1200.00");
        retained.setSettlementId(SETTLEMENT_ID);
        ErpMachineShiftDO removed = shift(1301L, "1.000000", "1200.00");
        removed.setSettlementId(SETTLEMENT_ID);
        ErpMachineShiftDO added = shift(1302L, "1.000000", "1200.00");
        when(shiftMapper.selectListBySettlementId(SETTLEMENT_ID))
                .thenReturn(List.of(retained, removed));
        when(shiftMapper.selectById(SHIFT_ID)).thenReturn(retained);
        when(shiftMapper.selectById(1302L)).thenReturn(added);
        when(shiftMapper.selectListByIdsForUpdate(any()))
                .thenReturn(List.of(retained, removed, added));
        when(shiftMapper.releaseSettlement(1301L, SETTLEMENT_ID)).thenReturn(1);
        when(shiftMapper.lockForSettlement(1302L, SETTLEMENT_ID, SUPPLIER_ID)).thenReturn(1);
        when(settlementMapper.update(isNull(), any())).thenReturn(1);

        MachineSettlementSaveReqVO reqVO = settlementReq(
                shiftItem(SHIFT_ID, "0"), shiftItem(1302L, "0"));
        reqVO.setId(SETTLEMENT_ID);
        settlementService.updateSettlement(reqVO);

        ArgumentCaptor<Collection<Long>> idsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(shiftMapper).selectListByIdsForUpdate(idsCaptor.capture());
        assertThat(idsCaptor.getValue()).containsExactly(SHIFT_ID, 1301L, 1302L);
        InOrder inOrder = inOrder(shiftMapper, settlementItemMapper);
        inOrder.verify(shiftMapper).releaseSettlement(1301L, SETTLEMENT_ID);
        inOrder.verify(settlementItemMapper).deleteBySettlementId(SETTLEMENT_ID);
        inOrder.verify(shiftMapper).lockForSettlement(1302L, SETTLEMENT_ID, SUPPLIER_ID);
    }

    @Test
    void confirmSettlement_postsPositiveAndNegativeItems() {
        ErpMachineSettlementDO settlement = settlement(
                MachineSettlementStatusEnum.DRAFT.getStatus(), "1200.000000", "0.000000");
        when(settlementMapper.selectByIdForUpdate(SETTLEMENT_ID)).thenReturn(settlement);
        ErpMachineSettlementItemDO shiftItem = settlementItem(1L, MachineSettlementItemTypeEnum.SHIFT,
                "1200.000000", 1);
        ErpMachineSettlementItemDO adjustItem = settlementItem(2L, MachineSettlementItemTypeEnum.ADJUST,
                "-200.000000", 1);
        when(settlementItemMapper.selectActiveListBySettlementId(SETTLEMENT_ID))
                .thenReturn(List.of(shiftItem, adjustItem));
        when(settlementMapper.update(isNull(), any())).thenReturn(1);
        when(confirmUserSupport.currentStamp())
                .thenReturn(new ErpConfirmUserSupport.ConfirmStamp(901L, "李四", CONFIRM_TIME));

        settlementService.confirmSettlement(SETTLEMENT_ID);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(costCaptor.capture());
        assertThat(costCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(costCaptor.getValue().getCostType()).isEqualTo("MACHINE");
        assertThat(costCaptor.getValue().getSourceType())
                .isEqualTo(DocumentBizTypeConstants.MACHINE_SETTLEMENT);
        assertThat(costCaptor.getValue().getSourceId()).isEqualTo(SETTLEMENT_ID);
        assertThat(costCaptor.getValue().getSourceItemId()).isEqualTo(1L);
        assertThat(costCaptor.getValue().getAmount()).isEqualByComparingTo("1200.000000");
        ArgumentCaptor<ProjectCostOffsetSaveReqVO> offsetCaptor =
                ArgumentCaptor.forClass(ProjectCostOffsetSaveReqVO.class);
        verify(projectCostService).addOffsetCost(offsetCaptor.capture());
        assertThat(offsetCaptor.getValue().getSourceItemId()).isEqualTo(2L);
        assertThat(offsetCaptor.getValue().getAmount()).isEqualByComparingTo("200.000000");

        ArgumentCaptor<LambdaUpdateWrapper<ErpMachineSettlementDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(settlementMapper).update(isNull(), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values())
                .contains(901L, "李四", CONFIRM_TIME);
    }

    @Test
    void getSettlementPage_resolvesLatestConfirmUserNickname() {
        ErpMachineSettlementDO settlement = settlement(
                MachineSettlementStatusEnum.CONFIRMED.getStatus(), "1200.000000", "0.000000");
        settlement.setConfirmUserId(901L);
        settlement.setConfirmedBy("旧昵称");
        when(settlementMapper.selectPage(any(MachineSettlementPageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(settlement), 1L));
        when(erpAdapter.getSupplierMap(any())).thenReturn(Map.of());
        when(projectService.getProjectList(any())).thenReturn(List.of());
        when(confirmUserSupport.resolveUserNicknameMap(any()))
                .thenReturn(Map.of(901L, "新昵称"));
        when(confirmUserSupport.resolveDisplayConfirmedBy(901L, "旧昵称", Map.of(901L, "新昵称")))
                .thenReturn("新昵称");

        PageResult<MachineSettlementRespVO> result =
                settlementService.getSettlementPage(new MachineSettlementPageReqVO());

        assertThat(result.getList().get(0).getConfirmUserId()).isEqualTo(901L);
        assertThat(result.getList().get(0).getConfirmedBy()).isEqualTo("新昵称");
    }

    @Test
    void voidSettlement_paidAmountNotZero_throws() {
        when(settlementMapper.selectByIdForUpdate(SETTLEMENT_ID)).thenReturn(
                settlement(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        "1200.000000", "100.000000"));

        assertThatThrownBy(() -> settlementService.voidSettlement(SETTLEMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SETTLEMENT_ALREADY_PAID_CANNOT_VOID.getCode());
        verify(settlementItemMapper, never()).deactivateBySettlementId(anyLong());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void applyPayment_overPayable_throwsWithoutUpdate() {
        when(settlementMapper.selectByIdForUpdate(SETTLEMENT_ID)).thenReturn(
                settlement(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        "1200.000000", "1000.000000"));

        assertThatThrownBy(() -> settlementService.applyPayment(
                SETTLEMENT_ID, new BigDecimal("300.00"), 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_SETTLEMENT_OVER_PAID.getCode());
        verify(settlementMapper, never()).update(isNull(), any());
    }

    @Test
    void reversePayment_paidLessThanAmount_throwsWithoutUpdate() {
        when(settlementMapper.selectByIdForUpdate(SETTLEMENT_ID)).thenReturn(
                settlement(MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        "1200.000000", "100.000000"));

        assertThatThrownBy(() -> settlementService.reversePayment(
                SETTLEMENT_ID, new BigDecimal("300.00"), 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SETTLEMENT_REVERSE_AMOUNT_INVALID.getCode());
        verify(settlementMapper, never()).update(isNull(), any());
    }

    @Test
    void hasActivePayment_delegatesToPaymentReservationQuery() {
        when(paymentReservationQuery.hasActivePayment(
                DocumentBizTypeConstants.MACHINE_SETTLEMENT, SETTLEMENT_ID))
                .thenReturn(false);

        assertThat(settlementService.hasActivePayment(SETTLEMENT_ID)).isFalse();
        verify(paymentReservationQuery).hasActivePayment(
                DocumentBizTypeConstants.MACHINE_SETTLEMENT, SETTLEMENT_ID);
    }

    @Test
    void createSettlement_draftLeaseContract_throwsContractStatusInvalid() {
        MachineSettlementSaveReqVO reqVO = settlementReq(shiftItem(SHIFT_ID, "1200.00"));
        reqVO.setContractId(77L);
        ErpContractDO contract = ErpContractDO.builder()
                .id(77L)
                .contractType(ContractTypeEnum.LEASE.getType())
                .partyId(SUPPLIER_ID)
                .status(0)
                .build();
        when(contractMapper.selectById(77L)).thenReturn(contract);

        assertThatThrownBy(() -> settlementService.createSettlement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SETTLEMENT_CONTRACT_STATUS_INVALID.getCode());
        verify(settlementMapper, never()).insert(any(ErpMachineSettlementDO.class));
    }

    @Test
    void createSettlement_adjustMachineNotLeased_throws() {
        MachineSettlementSaveReqVO reqVO = settlementReq(shiftItem(SHIFT_ID, "1200.00"));
        MachineSettlementItemSaveReqVO adjust = new MachineSettlementItemSaveReqVO();
        adjust.setItemType(MachineSettlementItemTypeEnum.ADJUST.getType());
        adjust.setProjectId(PROJECT_ID);
        adjust.setMachineId(MACHINE_ID);
        adjust.setAmount(new BigDecimal("-100.00"));
        reqVO.setItems(List.of(shiftItem(SHIFT_ID, "1200.00"), adjust));
        when(machineService.validateMachineExists(MACHINE_ID)).thenReturn(
                ErpMachineDO.builder()
                        .id(MACHINE_ID)
                        .ownershipType(MachineOwnershipTypeEnum.OWNED.getType())
                        .supplierId(SUPPLIER_ID)
                        .build());

        assertThatThrownBy(() -> settlementService.createSettlement(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SETTLEMENT_ADJUST_MACHINE_INVALID.getCode());
        verify(settlementMapper, never()).insert(any(ErpMachineSettlementDO.class));
    }

    // ========== 构造 ==========

    private static MachineSettlementSaveReqVO settlementReq(MachineSettlementItemSaveReqVO... items) {
        MachineSettlementSaveReqVO reqVO = new MachineSettlementSaveReqVO();
        reqVO.setSupplierId(SUPPLIER_ID);
        reqVO.setPeriodYm("2026-11");
        reqVO.setSettleDate(LocalDate.of(2026, 11, 30));
        reqVO.setItems(List.of(items));
        return reqVO;
    }

    private static MachineSettlementItemSaveReqVO shiftItem(Long shiftId, String ignoredAmount) {
        MachineSettlementItemSaveReqVO item = new MachineSettlementItemSaveReqVO();
        item.setItemType(MachineSettlementItemTypeEnum.SHIFT.getType());
        item.setProjectId(PROJECT_ID);
        item.setShiftId(shiftId);
        item.setAmount(new BigDecimal(ignoredAmount));
        return item;
    }

    private static ErpMachineShiftDO shift(Long id, String days, String rate) {
        return ErpMachineShiftDO.builder()
                .id(id)
                .no("TB20261118000001")
                .projectId(PROJECT_ID)
                .machineId(MACHINE_ID)
                .supplierId(SUPPLIER_ID)
                .workDate(WORK_DATE)
                .periodYm("2026-11")
                .shiftDays(new BigDecimal(days))
                .dailyRate(new BigDecimal(rate))
                .amount(new BigDecimal(days).multiply(new BigDecimal(rate)))
                .status(MachineShiftStatusEnum.CONFIRMED.getStatus())
                .overtimeConfirmed(false)
                .build();
    }

    private static ErpMachineSettlementDO settlement(Integer status, String payable, String paid) {
        return ErpMachineSettlementDO.builder()
                .id(SETTLEMENT_ID)
                .no("JXJS20261118000001")
                .supplierId(SUPPLIER_ID)
                .projectId(PROJECT_ID)
                .periodYm("2026-11")
                .settleDate(LocalDate.of(2026, 11, 30))
                .shiftAmount(new BigDecimal(payable))
                .adjustAmount(BigDecimal.ZERO)
                .payableAmount(new BigDecimal(payable))
                .paidAmount(new BigDecimal(paid))
                .status(status)
                .build();
    }

    private static ErpMachineSettlementItemDO settlementItem(Long id, MachineSettlementItemTypeEnum type,
                                                             String amount, Integer active) {
        return ErpMachineSettlementItemDO.builder()
                .id(id)
                .settlementId(SETTLEMENT_ID)
                .itemType(type.getType())
                .projectId(PROJECT_ID)
                .shiftId(type == MachineSettlementItemTypeEnum.SHIFT ? SHIFT_ID : null)
                .machineId(MACHINE_ID)
                .workDate(WORK_DATE)
                .shiftDays(BigDecimal.ONE)
                .dailyRate(new BigDecimal("1200.00"))
                .amount(new BigDecimal(amount))
                .description(type == MachineSettlementItemTypeEnum.SHIFT ? "台班" : "扣款")
                .isActive(active)
                .build();
    }

}
