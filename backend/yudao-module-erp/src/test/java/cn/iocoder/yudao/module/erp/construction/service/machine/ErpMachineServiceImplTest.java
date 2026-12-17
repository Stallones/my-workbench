package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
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
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_UPDATE_SUPPLIER_HAS_SHIFT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMachineServiceImpl} 单机成本汇总单元测试。
 *
 * 覆盖以项目成本台账（MACHINE）为事实来源的对账口径：已确认台班、已过账月结、
 * 已结清报销、MACHINE 其他支出均按台账原分录汇总；失活月结明细、未结清报销与
 * 已反冲成本不计入；单机合计 + 公共兜底 = 台账 MACHINE 总成本。
 */
@ExtendWith(MockitoExtension.class)
class ErpMachineServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpMachineDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long MACHINE_ID = 10L;

    @Mock
    private ErpMachineMapper machineMapper;
    @Mock
    private ErpMachineShiftMapper shiftMapper;
    @Mock
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Mock
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Mock
    private ErpProjectCostMapper projectCostMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpMachineServiceImpl machineService;

    @Test
    void updateMachine_supplierChangedWithShift_throws() {
        when(machineMapper.selectByIdForUpdate(MACHINE_ID)).thenReturn(leasedMachine(5L));
        when(shiftMapper.selectCountByMachineId(MACHINE_ID)).thenReturn(1L);

        MachineSaveReqVO reqVO = leasedSaveReq(6L);

        assertThatThrownBy(() -> machineService.updateMachine(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_UPDATE_SUPPLIER_HAS_SHIFT.getCode());
        verify(machineMapper, never()).update(any(ErpMachineDO.class), any(LambdaUpdateWrapper.class));
    }

    @Test
    void updateMachine_leavesAuditFieldsForMybatisHandler() {
        when(machineMapper.selectByIdForUpdate(MACHINE_ID)).thenReturn(leasedMachine(5L));
        when(shiftMapper.selectCountByMachineId(MACHINE_ID)).thenReturn(0L);
        when(settlementItemMapper.selectCountByMachineId(MACHINE_ID)).thenReturn(0L);

        machineService.updateMachine(leasedSaveReq(5L));

        ArgumentCaptor<ErpMachineDO> captor = ArgumentCaptor.forClass(ErpMachineDO.class);
        verify(machineMapper).update(captor.capture(), any(LambdaUpdateWrapper.class));
        assertThat(captor.getValue().getUpdater()).isNull();
        assertThat(captor.getValue().getUpdateTime()).isNull();
    }

    @Test
    void getMachineCostSummary_shouldMatchProjectCostLedger() {
        when(projectCostMapper.selectListUnreversedByCostType(
                eq(CostTypeEnum.MACHINE.getCostType()), eq(PROJECT_ID),
                eq(LocalDate.of(2026, 11, 1)), eq(LocalDate.of(2026, 11, 30))))
                .thenReturn(List.of(
                        cost(1L, DocumentBizTypeConstants.MACHINE_SETTLEMENT, 1L, 11L, "1200.000000"),
                        cost(2L, DocumentBizTypeConstants.MACHINE_SETTLEMENT, 1L, 12L, "-200.000000"),
                        cost(3L, DocumentBizTypeConstants.MACHINE_SHIFT, 21L, 0L, "300.000000"),
                        cost(4L, DocumentBizTypeConstants.REIMBURSE, 5L, 51L, "363.636364"),
                        cost(5L, DocumentBizTypeConstants.REIMBURSE, 5L, 52L, "900.000000"),
                        cost(6L, DocumentBizTypeConstants.OTHER_ENTRY, 61L, 0L, "100.000000")));
        when(settlementItemMapper.selectBatchIds(any())).thenReturn(List.of(
                settlementItem(11L, MACHINE_ID, "1200.000000", 1),
                settlementItem(12L, null, "-200.000000", 1)));
        when(shiftMapper.selectBatchIds(any())).thenReturn(List.of(
                ErpMachineShiftDO.builder()
                        .id(21L)
                        .projectId(PROJECT_ID)
                        .machineId(MACHINE_ID)
                        .build()));
        when(reimburseItemMapper.selectBatchIds(any())).thenReturn(List.of(
                reimburseItem(51L, MACHINE_ID, "800.000000"),
                reimburseItem(52L, null, "900.000000")));
        when(machineMapper.selectBatchIds(any())).thenReturn(List.of(machine()));

        MachineCostSummaryReqVO reqVO = new MachineCostSummaryReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setPeriodYm("2026-11");

        List<MachineCostSummaryRespVO> rows = machineService.getMachineCostSummary(reqVO);

        assertThat(rows).hasSize(2);
        MachineCostSummaryRespVO machineRow = rows.get(0);
        assertThat(machineRow.getMachineId()).isEqualTo(MACHINE_ID);
        // 月结 1200 + 已确认台班 300，均计入台班租金
        assertThat(machineRow.getSettlementAmount()).isEqualByComparingTo("1500.000000");
        assertThat(machineRow.getReimburseAmount()).isEqualByComparingTo("363.636364");
        assertThat(machineRow.getOtherEntryAmount()).isEqualByComparingTo("0.000000");
        assertThat(machineRow.getTotalAmount()).isEqualByComparingTo("1863.636364");
        assertThat(machineRow.getPublicExpense()).isFalse();

        MachineCostSummaryRespVO publicRow = rows.get(1);
        assertThat(publicRow.getPublicExpense()).isTrue();
        assertThat(publicRow.getMachineName()).isEqualTo("未指定机械公共成本");
        assertThat(publicRow.getSettlementAmount()).isEqualByComparingTo("-200.000000");
        assertThat(publicRow.getReimburseAmount()).isEqualByComparingTo("900.000000");
        assertThat(publicRow.getOtherEntryAmount()).isEqualByComparingTo("100.000000");
        assertThat(publicRow.getTotalAmount()).isEqualByComparingTo("800.000000");
    }

    @Test
    void getMachineCostSummary_excludesInactiveSettlementItemAndEmptyLedgerReturnsPublicRow() {
        when(projectCostMapper.selectListUnreversedByCostType(
                eq(CostTypeEnum.MACHINE.getCostType()), isNull(), isNull(), isNull()))
                .thenReturn(List.of(
                        cost(1L, DocumentBizTypeConstants.MACHINE_SETTLEMENT, 1L, 11L, "1000.000000")));
        when(settlementItemMapper.selectBatchIds(any())).thenReturn(List.of(
                settlementItem(11L, MACHINE_ID, "1000.000000", 0)));

        List<MachineCostSummaryRespVO> rows = machineService.getMachineCostSummary(null);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getPublicExpense()).isTrue();
        assertThat(rows.get(0).getTotalAmount()).isEqualByComparingTo("0.000000");
        verify(machineMapper, never()).selectBatchIds(any());
    }

    @Test
    void getMachineCostSummary_mapsReimburseItemMachineIdToMachineRow() {
        when(projectCostMapper.selectListUnreversedByCostType(any(), any(), any(), any()))
                .thenReturn(List.of(
                        cost(1L, DocumentBizTypeConstants.REIMBURSE, 5L, 51L, "200.000000"),
                        cost(2L, DocumentBizTypeConstants.REIMBURSE, 5L, 52L, "300.000000")));
        when(reimburseItemMapper.selectBatchIds(any())).thenReturn(List.of(
                reimburseItem(51L, MACHINE_ID, "200.000000"),
                reimburseItem(52L, null, "300.000000")));
        when(machineMapper.selectBatchIds(any())).thenReturn(List.of(machine()));

        MachineCostSummaryReqVO reqVO = new MachineCostSummaryReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setPeriodYm("2026-11");

        List<MachineCostSummaryRespVO> rows = machineService.getMachineCostSummary(reqVO);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getMachineId()).isEqualTo(MACHINE_ID);
        assertThat(rows.get(0).getReimburseAmount()).isEqualByComparingTo("200.000000");
        assertThat(rows.get(1).getPublicExpense()).isTrue();
        assertThat(rows.get(1).getReimburseAmount()).isEqualByComparingTo("300.000000");
    }

    @Test
    void getMachineCostSummary_withoutPeriod_queriesAllBusinessDates() {
        when(projectCostMapper.selectListUnreversedByCostType(
                eq(CostTypeEnum.MACHINE.getCostType()), isNull(), isNull(), isNull()))
                .thenReturn(List.of());

        List<MachineCostSummaryRespVO> rows = machineService.getMachineCostSummary(new MachineCostSummaryReqVO());

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getPublicExpense()).isTrue();
        verify(projectCostMapper).selectListUnreversedByCostType("MACHINE", null, null, null);
    }

    private static ErpProjectCostDO cost(Long id, String sourceType, Long sourceId,
                                          Long sourceItemId, String amount) {
        return ErpProjectCostDO.builder()
                .id(id)
                .projectId(PROJECT_ID)
                .costType(CostTypeEnum.MACHINE.getCostType())
                .sourceType(sourceType)
                .sourceId(sourceId)
                .sourceItemId(sourceItemId)
                .amount(new BigDecimal(amount))
                .direction(1)
                .postingVersion(0)
                .build();
    }

    private static ErpMachineSettlementItemDO settlementItem(Long id, Long machineId, String amount,
                                                              Integer isActive) {
        return ErpMachineSettlementItemDO.builder()
                .id(id)
                .settlementId(1L)
                .itemType("ADJUST")
                .projectId(PROJECT_ID)
                .machineId(machineId)
                .amount(new BigDecimal(amount))
                .isActive(isActive)
                .build();
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, Long machineId, String amount) {
        return ErpFinReimburseItemDO.builder()
                .id(id)
                .reimburseId(5L)
                .projectId(PROJECT_ID)
                .machineId(machineId)
                .expenseCategory("MACHINE_FUEL")
                .amount(new BigDecimal(amount))
                .build();
    }

    private static ErpMachineDO machine() {
        return ErpMachineDO.builder()
                .id(MACHINE_ID)
                .no("JX001")
                .name("挖掘机")
                .ownershipType("LEASED")
                .build();
    }

    private static ErpMachineDO leasedMachine(Long supplierId) {
        return ErpMachineDO.builder()
                .id(MACHINE_ID)
                .name("25T汽车吊")
                .ownershipType("LEASED")
                .supplierId(supplierId)
                .billingUnit("DAY")
                .defaultDailyRate(new BigDecimal("1200"))
                .status(0)
                .build();
    }

    private static MachineSaveReqVO leasedSaveReq(Long supplierId) {
        MachineSaveReqVO reqVO = new MachineSaveReqVO();
        reqVO.setId(MACHINE_ID);
        reqVO.setName("25T汽车吊");
        reqVO.setOwnershipType("LEASED");
        reqVO.setSupplierId(supplierId);
        return reqVO;
    }

}
