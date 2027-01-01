package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemAllocDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemAllocMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ALLOCATION_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_REIMBURSE_PAY_WITH_SALARY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 工资、报销、机械月结、机械台班、餐费统计 {@link PayableSource} 实现单元测试
 */
@ExtendWith(MockitoExtension.class)
class LaborAndMachinePayableSourcesTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpFinReimburseItemDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPayrollDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPayrollItemDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMachineSettlementItemDO.class);
    }

    private static final Long PAYMENT_ID = 800L;
    private static final Long SUPPLIER_ID = 99L;

    @Mock
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Mock
    private ErpPayrollService payrollService;
    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpPayrollItemAllocMapper payrollItemAllocMapper;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Mock
    private ErpMachineSettlementService machineSettlementService;
    @Mock
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Mock
    private ErpMachineSettlementItemMapper machineSettlementItemMapper;
    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpMealRecordService mealRecordService;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpMealSettlementMapper mealSettlementMapper;

    private PaymentAllocationWriter allocationWriter;

    @BeforeEach
    void setUp() {
        allocationWriter = new PaymentAllocationWriter(paymentItemProjectMapper);
    }

    @Test
    void payrollSource_crossProjectPostWritesProportionalAllocationsAndReverseCallsService() {
        PayrollPayableSource source = new PayrollPayableSource(
                payrollService, payrollMapper, payrollItemMapper, payrollItemAllocMapper,
                reimburseMapper, reimburseItemMapper, allocationWriter);
        ErpPayrollDO payroll = ErpPayrollDO.builder()
                .id(500L).no("GZ-500").periodYm("2026-11").scopeType("ALL")
                .status(PayrollStatusEnum.CONFIRMED.getStatus())
                .totalNetAmount(new BigDecimal("400")).paidAmount(BigDecimal.ZERO).build();
        when(payrollService.validatePayrollExists(500L)).thenReturn(payroll);
        when(payrollItemMapper.selectListByPayrollId(500L)).thenReturn(List.of(
                ErpPayrollItemDO.builder().id(1L).payrollId(500L).projectId(11L).netAmount(new BigDecimal("100")).build(),
                ErpPayrollItemDO.builder().id(2L).payrollId(500L).projectId(12L).netAmount(new BigDecimal("100")).build(),
                ErpPayrollItemDO.builder().id(3L).payrollId(500L).projectId(13L).netAmount(new BigDecimal("100")).build()));
        when(payrollItemMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                ErpPayrollItemDO.builder().id(1L).payrollId(500L).projectId(11L).netAmount(new BigDecimal("100")).build(),
                ErpPayrollItemDO.builder().id(2L).payrollId(500L).projectId(12L).netAmount(new BigDecimal("100")).build(),
                ErpPayrollItemDO.builder().id(3L).payrollId(500L).projectId(13L).netAmount(new BigDecimal("100")).build()));

        PayableSourceSnapshot snapshot = source.resolveSnapshot(500L, new BigDecimal("400"));
        assertThat(snapshot.projectIds()).containsExactlyInAnyOrder(11L, 12L, 13L);

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(PAYMENT_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(1L).bizType("PAYROLL").bizId(500L).amount(new BigDecimal("400")).build();
        source.post(payment, item);
        verify(payrollService).applyPayment(500L, new BigDecimal("400"), PAYMENT_ID);

        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper, times(3)).insert(allocCaptor.capture());
        assertThat(allocCaptor.getAllValues())
                .extracting(ErpFinPaymentItemProjectDO::getProjectId,
                        ErpFinPaymentItemProjectDO::getAmount,
                        ErpFinPaymentItemProjectDO::getAllocationBasis)
                .containsExactlyInAnyOrder(
                        tuple(11L, new BigDecimal("133.333334"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(12L, new BigDecimal("133.333333"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(13L, new BigDecimal("133.333333"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL));

        source.reverse(payment, item);
        verify(payrollService).reversePayment(500L, new BigDecimal("400"), PAYMENT_ID);
    }

    @Test
    void payrollSource_unifiedAllocsWithOverheadAndReimburse_splitsByPersonWeights() {
        PayrollPayableSource source = new PayrollPayableSource(
                payrollService, payrollMapper, payrollItemMapper, payrollItemAllocMapper,
                reimburseMapper, reimburseItemMapper, allocationWriter);
        Long projectA = 1L;
        Long overheadProject = 99L;
        ErpPayrollDO payroll = ErpPayrollDO.builder()
                .id(600L).no("GZ-600").periodYm("2026-11").scopeType("ALL")
                .status(PayrollStatusEnum.CONFIRMED.getStatus())
                .totalNetAmount(new BigDecimal("10000.000000"))
                .paidAmount(BigDecimal.ZERO).build();
        when(payrollService.validatePayrollExists(600L)).thenReturn(payroll);
        // 工人 1：项目 A 记工 3000 + OVERHEAD 月薪 6000 + 项目 A 随薪报销 1000 = 应发 10000（实发 10000）
        // 权重：项目 A = 4000 (40%)，OVERHEAD = 6000 (60%)
        when(payrollItemMapper.selectListByPayrollId(600L)).thenReturn(List.of(
                ErpPayrollItemDO.builder().id(10L).payrollId(600L).workerId(11L).projectId(null)
                        .netAmount(new BigDecimal("10000.000000")).build()));
        when(payrollItemMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                ErpPayrollItemDO.builder().id(10L).payrollId(600L).workerId(11L).projectId(null)
                        .netAmount(new BigDecimal("10000.000000")).build()));
        when(payrollItemAllocMapper.selectListByPayrollId(600L)).thenReturn(List.of(
                ErpPayrollItemAllocDO.builder().id(101L).payrollId(600L).payrollItemId(10L)
                        .workerId(11L).projectId(projectA).sourceKind("WORK_LOG")
                        .workAmount(new BigDecimal("3000.000000")).build(),
                ErpPayrollItemAllocDO.builder().id(102L).payrollId(600L).payrollItemId(10L)
                        .workerId(11L).projectId(overheadProject).sourceKind("MONTHLY_SALARY")
                        .workAmount(new BigDecimal("6000.000000")).build()));
        when(payrollItemAllocMapper.selectListByPayrollIds(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(List.of(
                ErpPayrollItemAllocDO.builder().id(101L).payrollId(600L).payrollItemId(10L)
                        .workerId(11L).projectId(projectA).sourceKind("WORK_LOG")
                        .workAmount(new BigDecimal("3000.000000")).build(),
                ErpPayrollItemAllocDO.builder().id(102L).payrollId(600L).payrollItemId(10L)
                        .workerId(11L).projectId(overheadProject).sourceKind("MONTHLY_SALARY")
                        .workAmount(new BigDecimal("6000.000000")).build()));
        when(reimburseMapper.selectListByPayrollId(600L)).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(700L).payrollId(600L).projectId(projectA)
                        .approvedAmount(new BigDecimal("1000.000000"))
                        .loanOffsetAmount(BigDecimal.ZERO).build()));
        when(reimburseMapper.selectListByPayrollIds(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(700L).payrollId(600L).projectId(projectA)
                        .approvedAmount(new BigDecimal("1000.000000"))
                        .loanOffsetAmount(BigDecimal.ZERO).build()));
        when(reimburseItemMapper.selectListByReimburseIds(org.mockito.ArgumentMatchers.anyCollection()))
                .thenReturn(List.of(ErpFinReimburseItemDO.builder().id(7001L).reimburseId(700L)
                        .workerId(11L).projectId(projectA).amount(new BigDecimal("1000.000000")).build()));

        // 验证项目列表含 OVERHEAD
        PayableSourceSnapshot snapshot = source.resolveSnapshot(600L, new BigDecimal("10000"));
        assertThat(snapshot.projectIds()).containsExactlyInAnyOrder(projectA, overheadProject);

        // 验证全额付款按 40% / 60% 分摊，OVERHEAD 独立承担 6000
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(PAYMENT_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(1L).bizType("PAYROLL").bizId(600L).amount(new BigDecimal("10000.000000")).build();
        source.post(payment, item);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> allocCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper, times(2)).insert(allocCaptor.capture());
        assertThat(allocCaptor.getAllValues())
                .extracting(ErpFinPaymentItemProjectDO::getProjectId,
                        ErpFinPaymentItemProjectDO::getAmount)
                .containsExactlyInAnyOrder(
                        tuple(projectA, new BigDecimal("4000.000000")),
                        tuple(overheadProject, new BigDecimal("6000.000000")));

        // 验证按项目筛选应付台账
        when(payrollMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(payroll));
        when(payrollItemMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                ErpPayrollItemDO.builder().id(10L).payrollId(600L).workerId(11L).projectId(null)
                        .netAmount(new BigDecimal("10000.000000")).build()));
        List<PayableRespVO> projectARows = source.loadPayableRows(projectA);
        assertThat(projectARows).hasSize(1);
        assertThat(projectARows.get(0).getTotalAmount()).isEqualByComparingTo("4000.000000");
        List<PayableRespVO> overheadRows = source.loadPayableRows(overheadProject);
        assertThat(overheadRows).hasSize(1);
        assertThat(overheadRows.get(0).getTotalAmount()).isEqualByComparingTo("6000.000000");
    }

    @Test
    void reimburseSource_handlesPayWithSalaryLoanOffsetAndOtherClaimant() {
        ReimbursePayableSource source = new ReimbursePayableSource(
                reimburseService, reimburseMapper, reimburseItemMapper, allocationWriter);

        ErpFinReimburseDO salaryReimburse = ErpFinReimburseDO.builder()
                .id(701L).payWithSalary(true).status(ReimburseStatusEnum.APPROVED.getStatus())
                .approvedAmount(new BigDecimal("200")).build();
        when(reimburseService.validateReimburseExists(701L)).thenReturn(salaryReimburse);
        assertThatThrownBy(() -> source.resolveSnapshot(701L, new BigDecimal("200")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_REIMBURSE_PAY_WITH_SALARY.getCode());

        ErpFinReimburseDO normal = ErpFinReimburseDO.builder()
                .id(700L).no("BX-700").projectId(1L).payWithSalary(false)
                .claimantType("OTHER").claimantId(0L).claimantName("  张三  ")
                .reimburseDate(LocalDate.of(2026, 11, 26))
                .approvedAmount(new BigDecimal("1000")).loanOffsetAmount(new BigDecimal("300"))
                .paidAmount(BigDecimal.ZERO).status(ReimburseStatusEnum.APPROVED.getStatus()).build();
        when(reimburseService.validateReimburseExists(700L)).thenReturn(normal);
        when(reimburseService.getReimburseItemList(List.of(700L))).thenReturn(List.of());

        PayableSourceSnapshot snapshot = source.resolveSnapshot(700L, new BigDecimal("700"));
        assertThat(snapshot.payableAmount()).isEqualByComparingTo("700.000000");

        when(reimburseMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(normal));
        List<PayableRespVO> rows = source.loadPayableRows(null);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getPayeeType()).isEqualTo("OTHER");
        assertThat(rows.get(0).getPayeeId()).isNull();
        assertThat(rows.get(0).getPayeeName()).isEqualTo("张三");
        assertThat(rows.get(0).getUnpaidAmount()).isEqualByComparingTo("700.000000");
    }

    @Test
    void machineSettlementSource_postRequiresProjectAndAllowsNegativeAdjustmentWhileLedgerUsesPositiveWeights() {
        MachineSettlementPayableSource source = new MachineSettlementPayableSource(
                machineSettlementService, machineSettlementMapper, machineSettlementItemMapper, allocationWriter);

        ErpMachineSettlementDO settlement = ErpMachineSettlementDO.builder()
                .id(950L).no("JXJS-950").supplierId(SUPPLIER_ID).projectId(null)
                .payableAmount(new BigDecimal("500")).paidAmount(BigDecimal.ZERO)
                .status(MachineSettlementStatusEnum.CONFIRMED.getStatus()).build();
        when(machineSettlementService.getSettlementForUpdate(950L)).thenReturn(settlement);
        when(machineSettlementService.getSettlementItemList(950L)).thenReturn(List.of(
                ErpMachineSettlementItemDO.builder().projectId(1L).amount(new BigDecimal("700")).build(),
                ErpMachineSettlementItemDO.builder().projectId(2L).amount(new BigDecimal("-200")).build()));

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder()
                .id(PAYMENT_ID).payeeType(PayeeTypeEnum.SUPPLIER.getType()).payeeId(SUPPLIER_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(5L).bizType("MACHINE_SETTLEMENT").bizId(950L).amount(new BigDecimal("500")).build();
        source.post(payment, item);
        verify(machineSettlementService).applyPayment(950L, new BigDecimal("500"), PAYMENT_ID);

        // 无项目权重且无兜底项目时，月结过账必须拒绝
        when(machineSettlementService.getSettlementItemList(950L)).thenReturn(List.of());
        assertThatThrownBy(() -> source.post(payment, item))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ALLOCATION_AMOUNT_INVALID.getCode());

        // 应付池按正权重归集：负数调整不生成负应付行
        when(machineSettlementMapper.selectListByStatuses(org.mockito.ArgumentMatchers.anyCollection()))
                .thenReturn(List.of(settlement));
        when(machineSettlementItemMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(
                ErpMachineSettlementItemDO.builder().settlementId(950L).projectId(1L)
                        .amount(new BigDecimal("700")).build(),
                ErpMachineSettlementItemDO.builder().settlementId(950L).projectId(2L)
                        .amount(new BigDecimal("-200")).build()));
        Map<Long, BigDecimal> byProject = new LinkedHashMap<>();
        byProject.put(1L, BigDecimal.ZERO);
        byProject.put(2L, BigDecimal.ZERO);
        Set<Long> estimated = new LinkedHashSet<>();
        source.accumulateUnpaidByProject(List.of(1L, 2L), byProject, estimated);
        assertThat(byProject.get(1L)).isEqualByComparingTo("500.000000");
        assertThat(byProject.get(2L)).isEqualByComparingTo("0.000000");
    }

    @Test
    void machineShiftAndMealRecordSources_coverLifecycleAndLabels() {
        MachineShiftPayableSource shiftSource = new MachineShiftPayableSource(
                machineShiftService, machineShiftMapper, allocationWriter);
        ErpMachineShiftDO shift = ErpMachineShiftDO.builder()
                .id(960L).no("JXTB-960").projectId(1L).supplierId(SUPPLIER_ID)
                .amount(new BigDecimal("800")).paidAmount(BigDecimal.ZERO)
                .status(MachineShiftStatusEnum.CONFIRMED.getStatus()).build();
        when(machineShiftService.getShiftForUpdate(960L)).thenReturn(shift);
        ErpFinPaymentDO shiftPay = ErpFinPaymentDO.builder()
                .id(PAYMENT_ID).payeeType(PayeeTypeEnum.SUPPLIER.getType()).payeeId(SUPPLIER_ID).build();
        ErpFinPaymentItemDO shiftItem = ErpFinPaymentItemDO.builder()
                .id(6L).bizType("MACHINE_SHIFT").bizId(960L).amount(new BigDecimal("800")).build();
        shiftSource.post(shiftPay, shiftItem);
        verify(machineShiftService).applyPayment(960L, new BigDecimal("800"), PAYMENT_ID);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> shiftAllocCaptor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper).insert(shiftAllocCaptor.capture());
        assertThat(shiftAllocCaptor.getValue().getProjectId()).isEqualTo(1L);
        assertThat(shiftAllocCaptor.getValue().getAmount()).isEqualByComparingTo("800.000000");

        MealRecordPayableSource mealSource = new MealRecordPayableSource(
                mealRecordService, mealRecordMapper, allocationWriter);
        ErpMealRecordDO meal = ErpMealRecordDO.builder()
                .id(301L).no("CF-301").projectId(1L).mealDate(LocalDate.of(2026, 12, 15))
                .mealType(MealTypeEnum.LUNCH.getType()).totalAmount(new BigDecimal("360"))
                .paidAmount(BigDecimal.ZERO).payeeName("").build();
        when(mealRecordMapper.selectPayableList(null)).thenReturn(List.of(meal));
        List<PayableRespVO> mealRows = mealSource.loadPayableRows(null);
        assertThat(mealRows).hasSize(1);
        assertThat(mealRows.get(0).getSourceTypeName()).isEqualTo("餐费统计（中餐）");
        assertThat(mealRows.get(0).getPayeeName()).isEqualTo("餐费");

        when(mealRecordMapper.selectListConfirmedByProjectIds(List.of(1L))).thenReturn(List.of(meal));
        Map<Long, BigDecimal> mealByProject = new LinkedHashMap<>();
        mealByProject.put(1L, BigDecimal.ZERO);
        mealSource.accumulateUnpaidByProject(List.of(1L), mealByProject, new LinkedHashSet<>());
        assertThat(mealByProject.get(1L)).isEqualByComparingTo("360.000000");

        // 已归入汇总单的餐费记录禁止走单条直进应付
        when(mealRecordService.getMealRecordForUpdate(302L)).thenReturn(ErpMealRecordDO.builder()
                .id(302L).settlementId(700L).status(MealRecordStatusEnum.CONFIRMED.getStatus())
                .totalAmount(new BigDecimal("100")).paidAmount(BigDecimal.ZERO).build());
        assertThatThrownBy(() -> mealSource.resolveSnapshot(302L, new BigDecimal("100")))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void mealSettlementSource_coversSnapshotPostReverseLedgerAndAccumulate() {
        MealSettlementPayableSource source = new MealSettlementPayableSource(
                mealRecordService, mealSettlementMapper, allocationWriter);
        ErpMealSettlementDO settlement = ErpMealSettlementDO.builder()
                .id(700L).no("CFHZ-700").projectId(1L)
                .startDate(LocalDate.of(2026, 12, 1)).endDate(LocalDate.of(2026, 12, 15))
                .recordCount(10).mealCount(120)
                .totalAmount(new BigDecimal("2400")).paidAmount(BigDecimal.ZERO)
                .payeeName("").status(MealRecordStatusEnum.CONFIRMED.getStatus()).build();
        when(mealRecordService.getMealSettlementForUpdate(700L)).thenReturn(settlement);

        PayableSourceSnapshot snapshot = source.resolveSnapshot(700L, new BigDecimal("2400"));
        assertThat(snapshot.payableAmount()).isEqualByComparingTo("2400.000000");
        assertThat(snapshot.bizNo()).isEqualTo("CFHZ-700");

        ErpFinPaymentDO pay = ErpFinPaymentDO.builder().id(PAYMENT_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(9L).bizType("MEAL_SETTLEMENT").bizId(700L).amount(new BigDecimal("2400")).build();
        source.post(pay, item);
        verify(mealRecordService).applySettlementPayment(700L, new BigDecimal("2400"), PAYMENT_ID);
        verify(paymentItemProjectMapper).insert(org.mockito.ArgumentMatchers.any(ErpFinPaymentItemProjectDO.class));

        source.reverse(pay, item);
        verify(mealRecordService).reverseSettlementPayment(700L, new BigDecimal("2400"), PAYMENT_ID);

        when(mealSettlementMapper.selectPayableList(null)).thenReturn(List.of(settlement));
        List<PayableRespVO> rows = source.loadPayableRows(null);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getSourceType()).isEqualTo("MEAL_SETTLEMENT");
        assertThat(rows.get(0).getSourceTypeName()).isEqualTo("餐费汇总（2026-12-01~2026-12-15，120餐）");
        assertThat(rows.get(0).getPayeeName()).isEqualTo("餐费");

        when(mealSettlementMapper.selectListConfirmedByProjectIds(List.of(1L))).thenReturn(List.of(settlement));
        Map<Long, BigDecimal> byProject = new LinkedHashMap<>();
        byProject.put(1L, BigDecimal.ZERO);
        source.accumulateUnpaidByProject(List.of(1L), byProject, new LinkedHashSet<>());
        assertThat(byProject.get(1L)).isEqualByComparingTo("2400.000000");
    }

}
