package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMachineServiceImpl} 单机成本汇总单元测试。
 *
 * 覆盖与项目成本台账（MACHINE）对账口径：月结按 settleDate 归属账期、
 * 报销按审批金额分摊、无项目报销跳过、无机械调整与 MACHINE 其他支出进入公共行。
 */
@ExtendWith(MockitoExtension.class)
class ErpMachineServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MACHINE_ID = 10L;

    static {
        // LambdaQueryWrapper 需要提前初始化实体表信息
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinReimburseDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinOtherEntryDO.class);
    }

    @Mock
    private ErpMachineMapper machineMapper;
    @Mock
    private ErpMachineShiftMapper shiftMapper;
    @Mock
    private ErpMachineSettlementMapper settlementMapper;
    @Mock
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Mock
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpMachineServiceImpl machineService;

    @Test
    void getMachineCostSummary_shouldMatchProjectCostLedger() {
        when(settlementMapper.selectListByStatuses(any())).thenReturn(List.of(
                ErpMachineSettlementDO.builder()
                        .id(1L)
                        .status(MachineSettlementStatusEnum.CONFIRMED.getStatus())
                        .periodYm("2026-10")
                        // 跨月补结：period_ym=10 月但 settle_date=11 月，应按 11 月归属
                        .settleDate(LocalDate.of(2026, 11, 2))
                        .build()));
        when(settlementItemMapper.selectListBySettlementIds(List.of(1L))).thenReturn(List.of(
                settlementItem(11L, MACHINE_ID, "1200.000000"),
                settlementItem(12L, null, "-200.000000")));
        when(reimburseMapper.selectList(any())).thenReturn(List.of(
                ErpFinReimburseDO.builder()
                        .id(5L)
                        // 单头无项目：明细项目优先，明细也无项目则跳过（与成本台账一致）
                        .projectId(null)
                        .reimburseDate(LocalDate.of(2026, 11, 10))
                        .totalAmount(new BigDecimal("800.000000"))
                        .approvedAmount(new BigDecimal("500.000000"))
                        .status(ReimburseStatusEnum.APPROVED.getStatus())
                        .build()));
        when(reimburseItemMapper.selectListByReimburseIds(any())).thenReturn(List.of(
                reimburseItem(51L, 5L, PROJECT_ID, MACHINE_ID, "800.000000"),
                // 明细与单头均无项目归属的油修报销不写成本，汇总也应跳过
                reimburseItem(52L, 5L, null, MACHINE_ID, "300.000000")));
        when(otherEntryMapper.selectList(any())).thenReturn(List.of(
                ErpFinOtherEntryDO.builder()
                        .id(61L)
                        .projectId(PROJECT_ID)
                        .entryDate(LocalDate.of(2026, 11, 15))
                        .direction("OUT")
                        .includeInCost(true)
                        .costType("MACHINE")
                        .amount(new BigDecimal("100.000000"))
                        .build()));
        when(machineMapper.selectBatchIds(any())).thenReturn(List.of(
                ErpMachineDO.builder()
                        .id(MACHINE_ID)
                        .no("JX001")
                        .name("挖掘机")
                        .ownershipType("LEASED")
                        .build()));

        MachineCostSummaryReqVO reqVO = new MachineCostSummaryReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setPeriodYm("2026-11");

        List<MachineCostSummaryRespVO> rows = machineService.getMachineCostSummary(reqVO);

        assertThat(rows).hasSize(2);
        MachineCostSummaryRespVO machineRow = rows.get(0);
        assertThat(machineRow.getMachineId()).isEqualTo(MACHINE_ID);
        assertThat(machineRow.getSettlementAmount()).isEqualByComparingTo("1200.000000");
        // 审批金额 500 按明细原始金额比例分摊：800/1100 -> 51 行 363.636364，52 行无项目跳过
        assertThat(machineRow.getReimburseAmount()).isEqualByComparingTo("363.636364");
        assertThat(machineRow.getOtherEntryAmount()).isEqualByComparingTo("0.000000");
        assertThat(machineRow.getTotalAmount()).isEqualByComparingTo("1563.636364");
        assertThat(machineRow.getPublicExpense()).isFalse();

        MachineCostSummaryRespVO publicRow = rows.get(1);
        assertThat(publicRow.getPublicExpense()).isTrue();
        assertThat(publicRow.getMachineName()).isEqualTo("未指定机械公共成本");
        assertThat(publicRow.getSettlementAmount()).isEqualByComparingTo("-200.000000");
        assertThat(publicRow.getReimburseAmount()).isEqualByComparingTo("0.000000");
        assertThat(publicRow.getOtherEntryAmount()).isEqualByComparingTo("100.000000");
        assertThat(publicRow.getTotalAmount()).isEqualByComparingTo("-100.000000");
    }

    private static ErpMachineSettlementItemDO settlementItem(Long id, Long machineId, String amount) {
        return ErpMachineSettlementItemDO.builder()
                .id(id)
                .settlementId(1L)
                .itemType("ADJUST")
                .projectId(PROJECT_ID)
                .machineId(machineId)
                .amount(new BigDecimal(amount))
                .isActive(1)
                .build();
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, Long reimburseId, Long projectId,
                                                       Long machineId, String amount) {
        return ErpFinReimburseItemDO.builder()
                .id(id)
                .reimburseId(reimburseId)
                .projectId(projectId)
                .machineId(machineId)
                .expenseCategory("MACHINE_FUEL")
                .amount(new BigDecimal(amount))
                .build();
    }

}
