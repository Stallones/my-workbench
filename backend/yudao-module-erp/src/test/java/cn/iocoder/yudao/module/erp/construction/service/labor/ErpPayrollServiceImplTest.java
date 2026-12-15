package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinLoanService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_DRAFT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_LOAN_OFFSET_EXCEED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_VOID_FAIL_PAID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_WORK_LOG_CHANGED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPayrollServiceImpl} 的单元测试
 *
 * 覆盖：同工人两项目汇总、税额开关、借支冲销超额、确认写成本、作废反冲、删除草稿释放工时。
 */
@ExtendWith(MockitoExtension.class)
class ErpPayrollServiceImplTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaUpdateWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpPayrollDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpWorkLogItemDO.class);
    }

    private static final Long PAYROLL_ID = 500L;
    private static final Long WORKER_ID = 11L;
    private static final Long WORK_TYPE_ID = 33L;
    private static final LocalDate PERIOD_BEGIN = LocalDate.of(2026, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpWorkLogMapper workLogMapper;
    @Mock
    private ErpWorkLogItemMapper workLogItemMapper;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpWorkTypeService workTypeService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpFinLoanService finLoanService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpPayrollServiceImpl payrollService;

    @BeforeEach
    void setUpReimburseDefaults() {
        // 默认没有随工资发放的报销，保持既有用例语义
        lenient().when(reimburseService.getApprovedSalaryReimburseList(
                any(LocalDate.class), any(), any())).thenReturn(List.of());
        lenient().when(reimburseService.getReimburseItemList(anyCollection())).thenReturn(List.of());
    }

    @Test
    void createPayroll_sameWorkerTwoProjects_aggregatesToTwoRows540() {
        stubCreate(List.of(workLog(100L, 1L), workLog(101L, 2L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000"),
                        workLogItem(2L, 101L, WORKER_ID, 3L, "270.000000")),
                worker("NONE"));

        payrollService.createPayroll(generateReq(false));

        // 单头合计 540
        ArgumentCaptor<ErpPayrollDO> payrollCaptor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).insert(payrollCaptor.capture());
        assertThat(payrollCaptor.getValue().getTotalGrossAmount()).isEqualByComparingTo("540.000000");
        assertThat(payrollCaptor.getValue().getTotalNetAmount()).isEqualByComparingTo("540.000000");
        // 同工人两个项目 -> 两行工资明细，各 270
        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper, times(2)).insert(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues()).hasSize(2);
        assertThat(itemCaptor.getAllValues())
                .allSatisfy(item -> {
                    assertThat(item.getWorkerId()).isEqualTo(WORKER_ID);
                    assertThat(item.getWorkAmount()).isEqualByComparingTo("270.000000");
                    assertThat(item.getGrossAmount()).isEqualByComparingTo("270.000000");
                });
        // 回填两组记工明细
        verify(workLogItemMapper).updatePayrollId(eq(List.of(1L)), eq(PAYROLL_ID));
        verify(workLogItemMapper).updatePayrollId(eq(List.of(2L)), eq(PAYROLL_ID));
        // CREATE 事件
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYROLL), eq(PAYROLL_ID),
                eq("CREATE"), isNull(), eq(PayrollStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull());
    }

    @Test
    void createPayroll_taxDisabled_taxZeroAndKeepWorkerTaxType() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "5000.000000")),
                worker("SALARY"));

        payrollService.createPayroll(generateReq(false));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        // 不扣税时税额为 0，但保留工人个税口径，便于草稿内重新勾选扣税
        assertThat(itemCaptor.getValue().getTaxType()).isEqualTo("SALARY");
        assertThat(itemCaptor.getValue().getTaxAmount()).isEqualByComparingTo("0.00");
        assertThat(itemCaptor.getValue().getNetAmount()).isEqualByComparingTo("5000.000000");
    }

    @Test
    void createPayroll_taxEnabledSalary_computesTax() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "10000.000000")),
                worker("SALARY"));

        payrollService.createPayroll(generateReq(true));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        // 应纳税所得额 5000：5000 × 10% - 210 = 290
        assertThat(itemCaptor.getValue().getTaxType()).isEqualTo("SALARY");
        assertThat(itemCaptor.getValue().getTaxAmount()).isEqualByComparingTo("290.00");
        assertThat(itemCaptor.getValue().getTaxableAmount()).isEqualByComparingTo("10000.000000");
        assertThat(itemCaptor.getValue().getNetAmount()).isEqualByComparingTo("9710.000000");
    }

    @Test
    void createPayroll_taxEnabledNone_taxZero() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "5000.000000")),
                worker("NONE"));

        payrollService.createPayroll(generateReq(true));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getTaxType()).isEqualTo("NONE");
        assertThat(itemCaptor.getValue().getTaxAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void createPayroll_projectDraftExists_throwsFriendly() {
        ErpWorkLogDO workLog = workLog(100L, 1L);
        List<ErpWorkLogItemDO> items = List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000"));
        when(workLogMapper.selectListConfirmedByPeriod(PERIOD_BEGIN, PERIOD_END, 1L, null))
                .thenReturn(List.of(workLog));
        when(workLogMapper.selectListByIdsForUpdate(anyCollection())).thenReturn(List.of(workLog));
        when(workLogItemMapper.selectListByLogIdsAndPayrollIdIsNull(anyCollection()))
                .thenReturn(items);
        when(payrollMapper.selectDraftForUpdate("2026-11", 1L))
                .thenReturn(ErpPayrollDO.builder().id(PAYROLL_ID).no("GZ20261100000001").build());
        PayrollGenerateReqVO reqVO = generateReq(false);
        reqVO.setScopeType("PROJECT");
        reqVO.setScopeId(1L);

        assertThatThrownBy(() -> payrollService.createPayroll(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_DRAFT_EXISTS.getCode());
        verify(payrollMapper, never()).insert(any(ErpPayrollDO.class));
    }

    @Test
    void createPayroll_workLogClaimedConcurrently_throws() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker("NONE"));
        // 模拟明细已被其他工资单抢占：更新行数为 0
        when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID))).thenReturn(0);

        assertThatThrownBy(() -> payrollService.createPayroll(generateReq(false)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_WORK_LOG_CHANGED.getCode());
    }

    @Test
    void createPayroll_withSalaryReimburse_addsReimburseAndGross() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker("NONE"));
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(900L)
                .no("BX20261118000001")
                .projectId(1L)
                .applicantType("WORKER")
                .applicantId(WORKER_ID)
                .status(10)
                .payWithSalary(true)
                .totalAmount(new BigDecimal("200.000000"))
                .approvedAmount(new BigDecimal("200.000000"))
                .build();
        when(reimburseService.getApprovedSalaryReimburseList(PERIOD_END, null, null))
                .thenReturn(List.of(reimburse));
        when(reimburseService.getReimburseItemList(anyCollection()))
                .thenReturn(List.of(reimburseItem(1L, 900L, WORKER_ID, 1L, "200.000000")));

        payrollService.createPayroll(generateReq(false));

        // gross = 工时 270 + 报销 200
        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkAmount()).isEqualByComparingTo("270.000000");
        assertThat(itemCaptor.getValue().getReimburseAmount()).isEqualByComparingTo("200.000000");
        assertThat(itemCaptor.getValue().getGrossAmount()).isEqualByComparingTo("470.000000");
        assertThat(itemCaptor.getValue().getNetAmount()).isEqualByComparingTo("470.000000");
        // 工资单头合计同步
        ArgumentCaptor<ErpPayrollDO> payrollCaptor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).insert(payrollCaptor.capture());
        assertThat(payrollCaptor.getValue().getTotalGrossAmount()).isEqualByComparingTo("470.000000");
        // 报销回写工资单编号
        verify(reimburseService).linkPayroll(eq(Set.of(900L)), eq(PAYROLL_ID));
    }

    @Test
    void createPayroll_salaryReimburseWorkerWithoutWorkLog_addsZeroHourItem() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker("NONE"));
        ErpWorkerDO extraWorker = worker(99L, "NONE");
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(worker("NONE"), extraWorker));
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(900L)
                .no("BX20261118000001")
                .projectId(2L)
                .status(10)
                .payWithSalary(true)
                .approvedAmount(new BigDecimal("200.000000"))
                .build();
        when(reimburseService.getApprovedSalaryReimburseList(PERIOD_END, null, null))
                .thenReturn(List.of(reimburse));
        // 报销明细的工人/项目不在本次工资明细中
        when(reimburseService.getReimburseItemList(anyCollection()))
                .thenReturn(List.of(reimburseItem(1L, 900L, 99L, 2L, "200.000000")));

        payrollService.createPayroll(generateReq(false));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper, times(2)).insert(itemCaptor.capture());
        assertThat(itemCaptor.getAllValues())
                .anySatisfy(item -> {
                    assertThat(item.getWorkerId()).isEqualTo(99L);
                    assertThat(item.getProjectId()).isEqualTo(2L);
                    assertThat(item.getWorkAmount()).isEqualByComparingTo("0.000000");
                    assertThat(item.getReimburseAmount()).isEqualByComparingTo("200.000000");
                    assertThat(item.getGrossAmount()).isEqualByComparingTo("200.000000");
                });
        verify(reimburseService).linkPayroll(eq(Set.of(900L)), eq(PAYROLL_ID));
    }

    @Test
    void applyPayment_fullPayroll_marksPaidAndReimburses() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        payroll.setTotalNetAmount(new BigDecimal("1000.000000"));
        payroll.setPaidAmount(new BigDecimal("0.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.applyPayment(PAYROLL_ID, new BigDecimal("1000.000000"), 77L);

        verify(payrollMapper).update(isNull(), any());
        verify(reimburseService).markPaidByPayroll(PAYROLL_ID);
    }

    @Test
    void applyPayment_partialPayroll_keepsConfirmedAndNoReimburseWrite() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        payroll.setTotalNetAmount(new BigDecimal("1000.000000"));
        payroll.setPaidAmount(new BigDecimal("0.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.applyPayment(PAYROLL_ID, new BigDecimal("400.000000"), 77L);

        verify(payrollMapper).update(isNull(), any());
        verify(reimburseService, never()).markPaidByPayroll(PAYROLL_ID);
    }

    @Test
    void applyPayment_exceedRemaining_throws() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        payroll.setTotalNetAmount(new BigDecimal("1000.000000"));
        payroll.setPaidAmount(new BigDecimal("800.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);

        assertThatThrownBy(() -> payrollService.applyPayment(PAYROLL_ID,
                new BigDecimal("300.000000"), 77L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(payrollMapper, never()).update(isNull(), any());
    }

    @Test
    void reversePayment_paidBackToConfirmed_revertsReimbursePaid() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.PAID.getStatus(), false);
        payroll.setTotalNetAmount(new BigDecimal("1000.000000"));
        payroll.setPaidAmount(new BigDecimal("1000.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);

        payrollService.reversePayment(PAYROLL_ID, new BigDecimal("1000.000000"), 77L);

        ArgumentCaptor<ErpPayrollDO> captor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(PayrollStatusEnum.CONFIRMED.getStatus());
        assertThat(captor.getValue().getPaidAmount()).isEqualByComparingTo("0.000000");
        verify(reimburseService).revertPaidByPayroll(PAYROLL_ID);
    }

    @Test
    void voidPayroll_paidAmountPositive_throws() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        payroll.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);

        assertThatThrownBy(() -> payrollService.voidPayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_VOID_FAIL_PAID.getCode());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void createPayroll_noWorkLog_throws() {
        when(workLogMapper.selectListConfirmedByPeriod(PERIOD_BEGIN, PERIOD_END, null, null))
                .thenReturn(List.of());

        assertThatThrownBy(() -> payrollService.createPayroll(generateReq(false)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_NO_WORK_LOG.getCode());
    }

    @Test
    void updatePayroll_loanOffsetExceed_throws() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpPayrollItemDO item = payrollItem(1L, WORKER_ID, 1L, "1000.000000");
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(finLoanService.getOutstandingBalance(WORKER_ID)).thenReturn(new BigDecimal("100.000000"));
        PayrollUpdateReqVO reqVO = new PayrollUpdateReqVO();
        reqVO.setId(PAYROLL_ID);
        reqVO.setTaxEnabled(false);
        reqVO.setItems(List.of(updateItem(1L, "500.000000", "0.00", "0.00")));

        assertThatThrownBy(() -> payrollService.updatePayroll(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_LOAN_OFFSET_EXCEED.getCode());
        verify(payrollItemMapper, never()).updateById(any(ErpPayrollItemDO.class));
        verify(payrollMapper, never()).updateById(any(ErpPayrollDO.class));
    }

    @Test
    void confirmPayroll_writesTwoCostRows540() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(
                payrollItem(1L, WORKER_ID, 1L, "270.000000"),
                payrollItem(2L, 12L, 2L, "270.000000")));

        payrollService.confirmPayroll(PAYROLL_ID);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(2)).repostCost(costCaptor.capture());
        assertThat(costCaptor.getAllValues())
                .allSatisfy(cost -> {
                    assertThat(cost.getSourceType()).isEqualTo(DocumentBizTypeConstants.PAYROLL);
                    assertThat(cost.getSourceId()).isEqualTo(PAYROLL_ID);
                    assertThat(cost.getCostType()).isEqualTo("LABOR");
                    assertThat(cost.getAmount()).isEqualByComparingTo("270.000000");
                    assertThat(cost.getBusinessDate()).isEqualTo(LocalDate.of(2026, 11, 30));
                });
        assertThat(costCaptor.getAllValues().get(0).getSourceItemId()).isEqualTo(1L);
        assertThat(costCaptor.getAllValues().get(1).getSourceItemId()).isEqualTo(2L);
        verifyNoInteractions(finLoanService);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYROLL), eq(PAYROLL_ID),
                eq("CONFIRM"), eq(PayrollStatusEnum.DRAFT.getStatus()),
                eq(PayrollStatusEnum.CONFIRMED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void voidPayroll_reversesCostAndLoanOffset() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.voidPayroll(PAYROLL_ID);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(finLoanService).reverseOffset(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(workLogItemMapper).clearPayrollId(PAYROLL_ID);
        verify(reimburseService).releasePayroll(PAYROLL_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYROLL), eq(PAYROLL_ID),
                eq("VOID"), eq(PayrollStatusEnum.CONFIRMED.getStatus()),
                eq(PayrollStatusEnum.VOIDED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void deletePayroll_clearsWorkLogItemPayrollId() {
        when(payrollMapper.selectById(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        when(payrollMapper.delete(any())).thenReturn(1);

        payrollService.deletePayroll(PAYROLL_ID);

        verify(workLogItemMapper).clearPayrollId(PAYROLL_ID);
        verify(payrollItemMapper).deleteByPayrollId(PAYROLL_ID);
        verify(payrollMapper).delete(any());
    }

    @Test
    void deletePayroll_concurrentConfirmed_throwsAndKeepsWorkLog() {
        when(payrollMapper.selectById(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        when(payrollMapper.delete(any())).thenReturn(0);

        assertThatThrownBy(() -> payrollService.deletePayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants
                                .PAYROLL_DELETE_FAIL_NOT_DRAFT.getCode());
        verifyNoInteractions(workLogItemMapper, payrollItemMapper);
    }

    @Test
    void updatePayroll_concurrentConfirmed_throwsBeforeItemWrite() {
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        ErpPayrollItemDO item = ErpPayrollItemDO.builder()
                .id(1L)
                .payrollId(PAYROLL_ID)
                .workerId(WORKER_ID)
                .grossAmount(new BigDecimal("270.000000"))
                .taxType("NONE")
                .taxAmount(BigDecimal.ZERO)
                .loanOffsetAmount(BigDecimal.ZERO)
                .deductionAmount(BigDecimal.ZERO)
                .netAmount(new BigDecimal("270.000000"))
                .build();
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(payrollMapper.update(any(ErpPayrollDO.class), any())).thenReturn(0);
        PayrollUpdateReqVO reqVO = new PayrollUpdateReqVO();
        reqVO.setId(PAYROLL_ID);
        reqVO.setTaxEnabled(false);

        assertThatThrownBy(() -> payrollService.updatePayroll(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants
                                .PAYROLL_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(payrollItemMapper, never()).updateById(any(ErpPayrollItemDO.class));
    }

    @Test
    void updatePayroll_taxTypeNone_ignoresManualTax() {
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), true));
        ErpPayrollItemDO item = payrollItem(1L, WORKER_ID, 1L, "270.000000");
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(payrollMapper.update(any(ErpPayrollDO.class), any())).thenReturn(1);
        PayrollUpdateReqVO reqVO = new PayrollUpdateReqVO();
        reqVO.setId(PAYROLL_ID);
        reqVO.setTaxEnabled(true);
        reqVO.setItems(List.of(updateItem(1L, "0", "0", "100")));

        payrollService.updatePayroll(reqVO);

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getTaxType()).isEqualTo("NONE");
        assertThat(itemCaptor.getValue().getTaxAmount()).isEqualByComparingTo("0.00");
        assertThat(itemCaptor.getValue().getNetAmount()).isEqualByComparingTo("270.000000");
    }

    @Test
    void getPayroll_withoutSensitivePermission_masksBankAccount() {
        when(payrollMapper.selectById(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false));
        ErpPayrollItemDO item = ErpPayrollItemDO.builder()
                .id(1L)
                .payrollId(PAYROLL_ID)
                .workerId(WORKER_ID)
                .teamId(2L)
                .projectId(1L)
                .workTypeId(WORK_TYPE_ID)
                .bankAccount("6222021234567890")
                .build();
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(teamService.getTeamList(anyCollection())).thenReturn(List.of());
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(worker("NONE")));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of());

        var result = payrollService.getPayroll(PAYROLL_ID);

        assertThat(result.getItems()).hasSize(1);
        assertThat(result.getItems().get(0).getBankAccount()).isEqualTo("************7890");
    }

    @Test
    void createPayroll_withSalaryReimburseUsesPayableAndHeaderProject() {
        stubCreate(List.of(workLog(100L, 1L)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker("NONE"));
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(900L)
                .no("BX20261118000001")
                .projectId(1L)
                .applicantType("WORKER")
                .applicantId(WORKER_ID)
                .status(10)
                .payWithSalary(true)
                .totalAmount(new BigDecimal("1000.000000"))
                .approvedAmount(new BigDecimal("1000.000000"))
                .loanOffsetAmount(new BigDecimal("300.000000"))
                .build();
        when(reimburseService.getApprovedSalaryReimburseList(PERIOD_END, null, null))
                .thenReturn(List.of(reimburse));
        // 明细项目为空，工资归集回退到单头项目
        when(reimburseService.getReimburseItemList(anyCollection()))
                .thenReturn(List.of(reimburseItem(1L, 900L, WORKER_ID, null, "1000.000000")));

        payrollService.createPayroll(generateReq(false));

        // 可并入金额 = 1000 - 300 = 700；gross = 270 + 700
        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getReimburseAmount()).isEqualByComparingTo("700.000000");
        assertThat(itemCaptor.getValue().getGrossAmount()).isEqualByComparingTo("970.000000");
        verify(reimburseService).linkPayroll(eq(Set.of(900L)), eq(PAYROLL_ID));
    }

    @Test
    void deletePayroll_releasesReimbursePayrollId() {
        when(payrollMapper.selectById(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        when(payrollMapper.delete(any())).thenReturn(1);

        payrollService.deletePayroll(PAYROLL_ID);

        verify(workLogItemMapper).clearPayrollId(PAYROLL_ID);
        verify(reimburseService).releasePayroll(PAYROLL_ID);
    }

    @Test
    void voidPayroll_lockedPaid_throwsBeforeCostAndClear() {
        ErpPayrollDO payroll = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        payroll.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(payroll);

        assertThatThrownBy(() -> payrollService.voidPayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_VOID_FAIL_PAID.getCode());
        verify(payrollMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService, finLoanService, workLogItemMapper, reimburseService);
    }

    // ========== 构造辅助 ==========

    private void stubCreate(List<ErpWorkLogDO> workLogs, List<ErpWorkLogItemDO> workLogItems,
                            ErpWorkerDO worker) {
        when(workLogMapper.selectListConfirmedByPeriod(PERIOD_BEGIN, PERIOD_END, null, null))
                .thenReturn(workLogs);
        when(workLogMapper.selectListByIdsForUpdate(anyCollection())).thenReturn(workLogs);
        when(workLogItemMapper.selectListByLogIdsAndPayrollIdIsNull(anyCollection()))
                .thenReturn(workLogItems);
        lenient().when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(worker));
        lenient().when(noRedisDAO.generate(anyString())).thenReturn("GZ20261118000001");
        lenient().when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID)))
                .thenAnswer(invocation -> ((java.util.Collection<?>) invocation.getArgument(0)).size());
        lenient().doAnswer(invocation -> {
            ErpPayrollDO payroll = invocation.getArgument(0);
            payroll.setId(PAYROLL_ID);
            return 1;
        }).when(payrollMapper).insert(any(ErpPayrollDO.class));
    }

    private static PayrollGenerateReqVO generateReq(boolean taxEnabled) {
        PayrollGenerateReqVO reqVO = new PayrollGenerateReqVO();
        reqVO.setPeriodYm("2026-11");
        reqVO.setScopeType("ALL");
        reqVO.setTaxEnabled(taxEnabled);
        return reqVO;
    }

    private static PayrollItemUpdateReqVO updateItem(Long id, String loanOffset,
                                                     String deduction, String tax) {
        PayrollItemUpdateReqVO reqVO = new PayrollItemUpdateReqVO();
        reqVO.setId(id);
        reqVO.setLoanOffsetAmount(new BigDecimal(loanOffset));
        reqVO.setDeductionAmount(new BigDecimal(deduction));
        reqVO.setTaxAmount(new BigDecimal(tax));
        return reqVO;
    }

    private static ErpWorkLogDO workLog(Long id, Long projectId) {
        return ErpWorkLogDO.builder()
                .id(id)
                .no("WG" + id)
                .projectId(projectId)
                .teamId(2L)
                .workDate(LocalDate.of(2026, 11, 5))
                .status(10)
                .totalAmount(new BigDecimal("270.000000"))
                .build();
    }

    private static ErpWorkLogItemDO workLogItem(Long id, Long logId, Long workerId,
                                                      Long teamId, String amount) {
        return ErpWorkLogItemDO.builder()
                .id(id)
                .logId(logId)
                .workerId(workerId)
                .teamId(teamId)
                .workTypeId(WORK_TYPE_ID)
                .workDate(LocalDate.of(2026, 11, 5))
                .attendanceType("FULL")
                .normalHours(new BigDecimal("9.00"))
                .overtimeHours(BigDecimal.ZERO)
                .unitPrice(new BigDecimal("30"))
                .overtimeMultiplier(BigDecimal.ONE)
                .amount(new BigDecimal(amount))
                .build();
    }

    private static ErpWorkerDO worker(String taxType) {
        return worker(WORKER_ID, taxType);
    }

    private static ErpWorkerDO worker(Long id, String taxType) {
        return ErpWorkerDO.builder()
                .id(id)
                .name("工人" + id)
                .workTypeId(WORK_TYPE_ID)
                .bankName("工商银行")
                .bankAccount("6222021234567890")
                .bankAccountName("张三")
                .taxType(taxType)
                .status(0)
                .build();
    }

    // ========== 记工确认自动归集 / 作废退出 ==========

    @Test
    void mergeConfirmedWorkLog_noDraft_createsAndBackfills() {
        ErpWorkLogDO workLog = workLog(100L, 1L);
        List<ErpWorkLogItemDO> items = List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000"));
        when(payrollMapper.selectDraftForUpdate("2026-11", 1L)).thenReturn(null);
        when(noRedisDAO.generate(anyString())).thenReturn("GZ20261118000001");
        doAnswer(invocation -> {
            ErpPayrollDO inserted = invocation.getArgument(0);
            inserted.setId(PAYROLL_ID);
            return 1;
        }).when(payrollMapper).insert(any(ErpPayrollDO.class));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(worker("NONE")));
        when(payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(PAYROLL_ID, WORKER_ID, 1L))
                .thenReturn(null);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID))
                .thenReturn(List.of(payrollItem(1L, WORKER_ID, 1L, "270.000000")));
        when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID))).thenReturn(1);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.mergeConfirmedWorkLog(workLog, items);

        ArgumentCaptor<ErpPayrollDO> payrollCaptor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).insert(payrollCaptor.capture());
        assertThat(payrollCaptor.getValue().getScopeType()).isEqualTo("PROJECT");
        assertThat(payrollCaptor.getValue().getScopeId()).isEqualTo(1L);
        assertThat(payrollCaptor.getValue().getStatus()).isEqualTo(PayrollStatusEnum.DRAFT.getStatus());
        ArgumentCaptor<ErpPayrollItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkAmount()).isEqualByComparingTo("270.000000");
        assertThat(itemCaptor.getValue().getGrossAmount()).isEqualByComparingTo("270.000000");
        verify(workLogItemMapper).updatePayrollId(anyCollection(), eq(PAYROLL_ID));
        ArgumentCaptor<LambdaUpdateWrapper<ErpPayrollDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(payrollMapper).update(isNull(), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> value instanceof BigDecimal amount
                        && amount.compareTo(new BigDecimal("270.000000")) == 0);
    }

    @Test
    void mergeConfirmedWorkLog_existingItem_addsContribution() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        draft.setScopeType("PROJECT");
        draft.setScopeId(1L);
        when(payrollMapper.selectDraftForUpdate("2026-11", 1L)).thenReturn(draft);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(worker("NONE")));
        ErpPayrollItemDO existing = payrollItem(9L, WORKER_ID, 1L, "270.000000");
        when(payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(PAYROLL_ID, WORKER_ID, 1L))
                .thenReturn(existing);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(existing));
        ErpWorkLogItemDO workLogItem = workLogItem(2L, 100L, WORKER_ID, 2L, "300.000000");
        when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID))).thenReturn(1);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.mergeConfirmedWorkLog(workLog(100L, 1L), List.of(workLogItem));

        ArgumentCaptor<ErpPayrollItemDO> captor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getWorkAmount()).isEqualByComparingTo("570.000000");
        assertThat(captor.getValue().getNormalHours()).isEqualByComparingTo("18.00");
        assertThat(captor.getValue().getGrossAmount()).isEqualByComparingTo("570.000000");
        verify(payrollItemMapper, never()).insert(any(ErpPayrollItemDO.class));
    }

    @Test
    void withdrawConfirmedWorkLog_draft_deletesEmptyPayrollAndReleases() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        draft.setScopeType("PROJECT");
        draft.setScopeId(1L);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        ErpPayrollItemDO existing = payrollItem(9L, WORKER_ID, 1L, "270.000000");
        when(payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(PAYROLL_ID, WORKER_ID, 1L))
                .thenReturn(existing);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of());
        when(payrollMapper.delete(any())).thenReturn(1);
        ErpWorkLogItemDO workLogItem = workLogItem(2L, 100L, WORKER_ID, 2L, "270.000000");
        workLogItem.setPayrollId(PAYROLL_ID);

        payrollService.withdrawConfirmedWorkLog(workLog(100L, 1L), List.of(workLogItem));

        verify(payrollItemMapper).deleteById(9L);
        verify(payrollMapper).delete(any());
        verify(reimburseService).releasePayroll(PAYROLL_ID);
        verify(projectCostService, never()).reverseCost(anyString(), any());
    }

    @Test
    void withdrawConfirmedWorkLog_confirmed_reversesAndDowngrades() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setScopeType("PROJECT");
        confirmed.setScopeId(1L);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        when(payrollMapper.update(any(), any())).thenReturn(1);
        ErpPayrollItemDO existing = payrollItem(9L, WORKER_ID, 1L, "270.000000");
        when(payrollItemMapper.selectByPayrollIdAndWorkerIdAndProjectId(PAYROLL_ID, WORKER_ID, 1L))
                .thenReturn(existing);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of());
        when(payrollMapper.delete(any())).thenReturn(1);
        ErpWorkLogItemDO workLogItem = workLogItem(2L, 100L, WORKER_ID, 2L, "270.000000");
        workLogItem.setPayrollId(PAYROLL_ID);

        payrollService.withdrawConfirmedWorkLog(workLog(100L, 1L), List.of(workLogItem));

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(finLoanService).reverseOffset(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        ArgumentCaptor<LambdaUpdateWrapper<ErpPayrollDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(payrollMapper).update(isNull(), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values())
                .contains(PayrollStatusEnum.DRAFT.getStatus());
    }

    @Test
    void withdrawConfirmedWorkLog_paidPayroll_throws() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        ErpWorkLogItemDO workLogItem = workLogItem(2L, 100L, WORKER_ID, 2L, "270.000000");
        workLogItem.setPayrollId(PAYROLL_ID);

        assertThatThrownBy(() -> payrollService.withdrawConfirmedWorkLog(
                workLog(100L, 1L), List.of(workLogItem)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants
                                .PAYROLL_WORK_LOG_PAYROLL_LOCKED.getCode());
        verifyNoInteractions(projectCostService, finLoanService);
    }

    @Test
    void returnPayroll_confirmedUnpaid_revertsToDraftAndReverses() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(BigDecimal.ZERO);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.returnPayroll(PAYROLL_ID);

        verify(payrollMapper).update(isNull(), any());
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(finLoanService).reverseOffset(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(reimburseService).releasePayroll(PAYROLL_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYROLL), eq(PAYROLL_ID),
                eq("RETURN"), eq(PayrollStatusEnum.CONFIRMED.getStatus()),
                eq(PayrollStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void returnPayroll_paid_throws() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);

        assertThatThrownBy(() -> payrollService.returnPayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_VOID_FAIL_PAID.getCode());
        verify(payrollMapper, never()).update(any(), any());
        verifyNoInteractions(projectCostService, finLoanService);
    }

    @Test
    void getPayrollPage_populatesPendingPaymentReservations() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        draft.setId(501L);
        draft.setNo("GZ20261118000002");
        PayrollPageReqVO reqVO = new PayrollPageReqVO();
        when(payrollMapper.selectPage(reqVO)).thenReturn(new PageResult<>(List.of(confirmed, draft), 2L));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(teamService.getTeamList(anyCollection())).thenReturn(List.of());
        ErpFinPaymentDO pendingPayment = ErpFinPaymentDO.builder()
                .id(700L)
                .no("FK20261119000001")
                .status(PaymentStatusEnum.DRAFT.getStatus())
                .build();
        when(paymentMapper.selectListPendingConfirm()).thenReturn(List.of(pendingPayment));
        ErpFinPaymentItemDO payrollItem = ErpFinPaymentItemDO.builder()
                .id(800L)
                .paymentId(700L)
                .bizType(PaymentItemBizTypeEnum.PAYROLL.getBizType())
                .bizId(PAYROLL_ID)
                .amount(new BigDecimal("540.00"))
                .build();
        ErpFinPaymentItemDO otherBizItem = ErpFinPaymentItemDO.builder()
                .id(801L)
                .paymentId(700L)
                .bizType(PaymentItemBizTypeEnum.REIMBURSE.getBizType())
                .bizId(PAYROLL_ID)
                .amount(new BigDecimal("200.00"))
                .build();
        when(paymentItemMapper.selectListByPaymentIds(Set.of(700L)))
                .thenReturn(List.of(payrollItem, otherBizItem));

        var pageResult = payrollService.getPayrollPage(reqVO);

        assertThat(pageResult.getList()).hasSize(2);
        var confirmedVO = pageResult.getList().get(0);
        assertThat(confirmedVO.getPendingPaymentAmount()).isEqualByComparingTo("540.00");
        assertThat(confirmedVO.getPendingPaymentNos()).containsExactly("FK20261119000001");
        var draftVO = pageResult.getList().get(1);
        assertThat(draftVO.getPendingPaymentAmount()).isEqualByComparingTo("0");
        assertThat(draftVO.getPendingPaymentNos()).isEmpty();
    }

    private static ErpPayrollDO payroll(Integer status, Boolean taxEnabled) {
        return ErpPayrollDO.builder()
                .id(PAYROLL_ID)
                .no("GZ20261118000001")
                .periodYm("2026-11")
                .scopeType("ALL")
                .status(status)
                .taxEnabled(taxEnabled)
                .totalNormalHours(new BigDecimal("18.00"))
                .totalOvertimeHours(new BigDecimal("0.00"))
                .totalGrossAmount(new BigDecimal("540.000000"))
                .totalTaxAmount(new BigDecimal("0.000000"))
                .totalLoanOffsetAmount(new BigDecimal("0.000000"))
                .totalDeductionAmount(new BigDecimal("0.000000"))
                .totalNetAmount(new BigDecimal("540.000000"))
                .paidAmount(new BigDecimal("0.000000"))
                .build();
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, Long reimburseId, Long workerId,
                                                              Long projectId, String amount) {
        return ErpFinReimburseItemDO.builder()
                .id(id)
                .reimburseId(reimburseId)
                .workerId(workerId)
                .projectId(projectId)
                .expenseCategory("WORKER_TRAVEL")
                .amount(new BigDecimal(amount))
                .taxAmount(BigDecimal.ZERO)
                .build();
    }

    private static ErpPayrollItemDO payrollItem(Long id, Long workerId, Long projectId,
                                                      String workAmount) {        BigDecimal amount = new BigDecimal(workAmount);
        return ErpPayrollItemDO.builder()
                .id(id)
                .payrollId(PAYROLL_ID)
                .workerId(workerId)
                .teamId(2L)
                .projectId(projectId)
                .workTypeId(WORK_TYPE_ID)
                .normalHours(new BigDecimal("9.00"))
                .overtimeHours(BigDecimal.ZERO)
                .workAmount(amount)
                .reimburseAmount(new BigDecimal("0.000000"))
                .grossAmount(amount)
                .loanOffsetAmount(new BigDecimal("0.000000"))
                .deductionAmount(new BigDecimal("0.000000"))
                .taxType("NONE")
                .taxableAmount(new BigDecimal("0.000000"))
                .taxAmount(new BigDecimal("0.00"))
                .netAmount(amount)
                .build();
    }

}
