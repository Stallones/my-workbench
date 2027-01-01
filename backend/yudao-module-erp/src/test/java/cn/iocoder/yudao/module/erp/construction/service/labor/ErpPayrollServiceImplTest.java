package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemAllocUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemAllocDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemAllocMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_ALLOC_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_ALLOC_NOT_EDITABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_DELETE_FAIL_NOT_DRAFT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_DRAFT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_LOAN_OFFSET_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_NO_WORK_LOG;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_SCOPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_UPDATE_FAIL_NOT_DRAFT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_VOID_FAIL_PAID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_WORK_LOG_CHANGED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYROLL_WORK_LOG_PAYROLL_LOCKED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPayrollServiceImpl} 单元测试（公司月度统一合并工资单 + 固定月薪人员 + 项目拆解）
 */
@ExtendWith(MockitoExtension.class)
class ErpPayrollServiceImplTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpPayrollDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPayrollItemDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPayrollItemAllocDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpWorkLogItemDO.class);
    }

    private static final Long PAYROLL_ID = 500L;
    private static final Long WORKER_ID = 11L;
    private static final Long MONTHLY_WORKER_ID = 22L;
    private static final Long WORK_TYPE_ID = 33L;
    private static final Long PROJECT_A = 1L;
    private static final Long PROJECT_B = 2L;
    private static final Long OVERHEAD_PROJECT_ID = 99L;
    private static final LocalDate PERIOD_BEGIN = LocalDate.of(2026, 11, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpPayrollItemAllocMapper payrollItemAllocMapper;
    @Mock
    private PaymentReservationQuery paymentReservationQuery;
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
    void setUpDefaults() {
        lenient().when(reimburseService.getApprovedSalaryReimburseList(
                any(LocalDate.class), any(), any())).thenReturn(List.of());
        lenient().when(reimburseService.getReimburseItemList(anyCollection())).thenReturn(List.of());
        lenient().when(workerService.getActiveMonthlyWorkerList()).thenReturn(List.of());
        lenient().when(projectService.getOverheadProject()).thenReturn(overheadProject());
        lenient().when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                project(PROJECT_A, "项目A", "PROJECT"),
                project(PROJECT_B, "项目B", "PROJECT"),
                overheadProject()));
        AtomicLong itemSeq = new AtomicLong(1000L);
        lenient().doAnswer(inv -> {
            ErpPayrollItemDO item = inv.getArgument(0);
            if (item.getId() == null) {
                item.setId(itemSeq.incrementAndGet());
            }
            return 1;
        }).when(payrollItemMapper).insert(any(ErpPayrollItemDO.class));
        AtomicLong allocSeq = new AtomicLong(2000L);
        lenient().doAnswer(inv -> {
            ErpPayrollItemAllocDO alloc = inv.getArgument(0);
            if (alloc.getId() == null) {
                alloc.setId(allocSeq.incrementAndGet());
            }
            return 1;
        }).when(payrollItemAllocMapper).insert(any(ErpPayrollItemAllocDO.class));
    }

    // ========== 场景 1：跨项目合并 1 人 1 行且个税只算 1 次 ==========

    @Test
    void createPayroll_sameWorkerTwoProjects_mergesToOneRowAndComputesTaxOnce() {
        stubCreate(List.of(workLog(100L, PROJECT_A), workLog(101L, PROJECT_B)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "4000.000000"),
                        workLogItem(2L, 101L, WORKER_ID, 3L, "6000.000000")),
                worker(WORKER_ID, "SALARY", "DAILY", null));

        payrollService.createPayroll(generateReq(true));

        // 单头：应发 10000，应纳税所得额 5000 -> 5000 * 10% - 210 = 290（算 1 次！）
        ArgumentCaptor<ErpPayrollDO> payrollCaptor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).insert(payrollCaptor.capture());
        assertThat(payrollCaptor.getValue().getScopeType()).isEqualTo("ALL");
        assertThat(payrollCaptor.getValue().getScopeId()).isNull();
        assertThat(payrollCaptor.getValue().getTotalGrossAmount()).isEqualByComparingTo("10000.000000");
        assertThat(payrollCaptor.getValue().getTotalTaxAmount()).isEqualByComparingTo("290.00");
        assertThat(payrollCaptor.getValue().getTotalNetAmount()).isEqualByComparingTo("9710.000000");

        // 1 人 1 行（project_id = NULL）
        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper, times(1)).insert(itemCaptor.capture());
        ErpPayrollItemDO item = itemCaptor.getValue();
        assertThat(item.getWorkerId()).isEqualTo(WORKER_ID);
        assertThat(item.getProjectId()).isNull();
        assertThat(item.getProjectWorkAmount()).isEqualByComparingTo("10000.000000");
        assertThat(item.getOverheadWorkAmount()).isEqualByComparingTo("0.000000");
        assertThat(item.getTaxAmount()).isEqualByComparingTo("290.00");
        assertThat(item.getNetAmount()).isEqualByComparingTo("9710.000000");

        // 2 条 alloc（分别挂在项目 A 和项目 B）
        ArgumentCaptor<ErpPayrollItemAllocDO> allocCaptor = ArgumentCaptor.forClass(ErpPayrollItemAllocDO.class);
        verify(payrollItemAllocMapper, times(2)).insert(allocCaptor.capture());
        assertThat(allocCaptor.getAllValues())
                .extracting(ErpPayrollItemAllocDO::getProjectId,
                        ErpPayrollItemAllocDO::getSourceKind,
                        ErpPayrollItemAllocDO::getWorkAmount)
                .containsExactlyInAnyOrder(
                        tuple(PROJECT_A, "WORK_LOG", new BigDecimal("4000.000000")),
                        tuple(PROJECT_B, "WORK_LOG", new BigDecimal("6000.000000")));
    }

    // ========== 场景 2：固定月薪自动带入 OVERHEAD，可调月薪、禁改 WORK_LOG ==========

    @Test
    void createPayroll_onlyMonthlyWorkers_noWorkLogStillCreatesAllDraft() {
        when(workLogMapper.selectListConfirmedByPeriod(PERIOD_BEGIN, PERIOD_END, null, null))
                .thenReturn(List.of());
        ErpWorkerDO manager = worker(MONTHLY_WORKER_ID, "NONE", "MONTHLY", new BigDecimal("12000"));
        when(workerService.getActiveMonthlyWorkerList()).thenReturn(List.of(manager));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(manager));
        when(noRedisDAO.generate(anyString())).thenReturn("GZ20261100000001");
        doAnswer(inv -> {
            ErpPayrollDO p = inv.getArgument(0);
            p.setId(PAYROLL_ID);
            return 1;
        }).when(payrollMapper).insert(any(ErpPayrollDO.class));

        payrollService.createPayroll(generateReq(false));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPayMode()).isEqualTo("MONTHLY");
        assertThat(itemCaptor.getValue().getProjectWorkAmount()).isEqualByComparingTo("0.000000");
        assertThat(itemCaptor.getValue().getOverheadWorkAmount()).isEqualByComparingTo("12000.000000");
        assertThat(itemCaptor.getValue().getGrossAmount()).isEqualByComparingTo("12000.000000");

        ArgumentCaptor<ErpPayrollItemAllocDO> allocCaptor = ArgumentCaptor.forClass(ErpPayrollItemAllocDO.class);
        verify(payrollItemAllocMapper).insert(allocCaptor.capture());
        assertThat(allocCaptor.getValue().getProjectId()).isEqualTo(OVERHEAD_PROJECT_ID);
        assertThat(allocCaptor.getValue().getSourceKind()).isEqualTo("MONTHLY_SALARY");
        assertThat(allocCaptor.getValue().getWorkAmount()).isEqualByComparingTo("12000.000000");
    }

    @Test
    void updatePayroll_monthlyAllocEditableAndRecomputes_workLogAllocRejected() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpPayrollItemDO item = mergedItem(10L, MONTHLY_WORKER_ID, "MONTHLY", "3000.000000", "12000.000000");
        ErpPayrollItemAllocDO workAlloc = alloc(101L, 10L, MONTHLY_WORKER_ID, PROJECT_A, "WORK_LOG", "3000.000000");
        ErpPayrollItemAllocDO monthlyAlloc = alloc(102L, 10L, MONTHLY_WORKER_ID, OVERHEAD_PROJECT_ID,
                "MONTHLY_SALARY", "12000.000000");
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(payrollItemAllocMapper.selectListByPayrollId(PAYROLL_ID))
                .thenReturn(List.of(workAlloc, monthlyAlloc));
        when(payrollMapper.update(any(ErpPayrollDO.class), any())).thenReturn(1);

        // 1. 允许修改 MONTHLY_SALARY（调为 15000）
        PayrollItemAllocUpdateReqVO editMonthly = new PayrollItemAllocUpdateReqVO();
        editMonthly.setId(102L);
        editMonthly.setWorkAmount(new BigDecimal("15000"));
        PayrollItemUpdateReqVO itemReq = new PayrollItemUpdateReqVO();
        itemReq.setId(10L);
        itemReq.setAllocs(List.of(editMonthly));
        PayrollUpdateReqVO updateReq = new PayrollUpdateReqVO();
        updateReq.setId(PAYROLL_ID);
        updateReq.setItems(List.of(itemReq));

        payrollService.updatePayroll(updateReq);

        verify(payrollItemAllocMapper).updateById(monthlyAlloc);
        assertThat(monthlyAlloc.getWorkAmount()).isEqualByComparingTo("15000.000000");
        assertThat(item.getProjectWorkAmount()).isEqualByComparingTo("3000.000000");
        assertThat(item.getOverheadWorkAmount()).isEqualByComparingTo("15000.000000");
        assertThat(item.getGrossAmount()).isEqualByComparingTo("18000.000000");
        assertThat(item.getNetAmount()).isEqualByComparingTo("18000.000000");

        // 2. 禁止修改 WORK_LOG
        PayrollItemAllocUpdateReqVO editWorkLog = new PayrollItemAllocUpdateReqVO();
        editWorkLog.setId(101L);
        editWorkLog.setWorkAmount(new BigDecimal("5000"));
        itemReq.setAllocs(List.of(editWorkLog));
        assertThatThrownBy(() -> payrollService.updatePayroll(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_ALLOC_NOT_EDITABLE.getCode());

        // 3. 负数月薪拒绝
        editMonthly.setWorkAmount(new BigDecimal("-100"));
        itemReq.setAllocs(List.of(editMonthly));
        assertThatThrownBy(() -> payrollService.updatePayroll(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_ALLOC_AMOUNT_INVALID.getCode());
    }

    @Test
    void syncMonthlyWorkers_idempotentDoesNotOverwriteExisting() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpWorkerDO existingMonthly = worker(21L, "NONE", "MONTHLY", new BigDecimal("12000"));
        ErpWorkerDO newMonthly = worker(22L, "NONE", "MONTHLY", new BigDecimal("8000"));
        ErpPayrollItemAllocDO existingAlloc = alloc(201L, 10L, 21L, OVERHEAD_PROJECT_ID,
                "MONTHLY_SALARY", "15000.000000"); // 已被手工调为 15000
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        when(workerService.getActiveMonthlyWorkerList()).thenReturn(List.of(existingMonthly, newMonthly));
        when(payrollItemAllocMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(existingAlloc));
        when(payrollItemMapper.selectByPayrollIdAndWorkerId(PAYROLL_ID, 22L)).thenReturn(null);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of());
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.syncMonthlyWorkers(PAYROLL_ID);

        // 只为新员工 22 插入，不碰员工 21 的 15000
        ArgumentCaptor<ErpPayrollItemAllocDO> allocCaptor = ArgumentCaptor.forClass(ErpPayrollItemAllocDO.class);
        verify(payrollItemAllocMapper, times(1)).insert(allocCaptor.capture());
        assertThat(allocCaptor.getValue().getWorkerId()).isEqualTo(22L);
        assertThat(allocCaptor.getValue().getProjectId()).isEqualTo(OVERHEAD_PROJECT_ID);
        assertThat(allocCaptor.getValue().getWorkAmount()).isEqualByComparingTo("8000.000000");
        verify(payrollItemAllocMapper, never()).updateById(any(ErpPayrollItemAllocDO.class));
    }

    // ========== 场景 3：确认过账精准双项目隔离与退回红冲（防双计） ==========

    @Test
    void confirmPayroll_postsPerAllocNoDoubleCounting_andReturnReverses() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpPayrollItemAllocDO allocA = alloc(101L, 10L, WORKER_ID, PROJECT_A, "WORK_LOG", "4000.000000");
        ErpPayrollItemAllocDO allocOverhead = alloc(102L, 10L, WORKER_ID, OVERHEAD_PROJECT_ID,
                "MONTHLY_SALARY", "12000.000000");
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);
        when(payrollItemAllocMapper.selectListByPayrollId(PAYROLL_ID))
                .thenReturn(List.of(allocA, allocOverhead));

        payrollService.confirmPayroll(PAYROLL_ID);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(2)).repostCost(costCaptor.capture());
        assertThat(costCaptor.getAllValues())
                .extracting(ProjectCostSaveReqVO::getProjectId,
                        ProjectCostSaveReqVO::getSourceItemId,
                        ProjectCostSaveReqVO::getAmount)
                .containsExactlyInAnyOrder(
                        tuple(PROJECT_A, 101L, new BigDecimal("4000.000000")),
                        tuple(OVERHEAD_PROJECT_ID, 102L, new BigDecimal("12000.000000")));

        // 退回时反冲
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(BigDecimal.ZERO);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        payrollService.returnPayroll(PAYROLL_ID);
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PAYROLL, PAYROLL_ID);
        verify(reimburseService).releasePayroll(PAYROLL_ID);
    }

    // ========== 场景 5：记工作废精准扣减 alloc，不影响其他项目或月薪行 ==========

    @Test
    void withdrawConfirmedWorkLog_onlyDecrementsTargetAlloc_keepsOtherProjectAndMonthly() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpPayrollItemDO item = mergedItem(10L, WORKER_ID, "MONTHLY", "10000.000000", "12000.000000");
        ErpPayrollItemAllocDO allocA = alloc(101L, 10L, WORKER_ID, PROJECT_A, "WORK_LOG", "4000.000000");
        ErpPayrollItemAllocDO allocB = alloc(102L, 10L, WORKER_ID, PROJECT_B, "WORK_LOG", "6000.000000");
        ErpPayrollItemAllocDO allocMonthly = alloc(103L, 10L, WORKER_ID, OVERHEAD_PROJECT_ID,
                "MONTHLY_SALARY", "12000.000000");
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        when(payrollItemMapper.selectByPayrollIdAndWorkerId(PAYROLL_ID, WORKER_ID)).thenReturn(item);
        when(payrollItemAllocMapper.selectListByPayrollId(PAYROLL_ID))
                .thenReturn(List.of(allocA, allocB, allocMonthly));
        when(payrollItemAllocMapper.selectOneByKey(10L, PROJECT_A, "WORK_LOG")).thenReturn(allocA);
        when(payrollItemAllocMapper.selectListByPayrollItemId(10L))
                .thenReturn(List.of(allocB, allocMonthly));
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        ErpWorkLogItemDO workLogItem = workLogItem(1L, 100L, WORKER_ID, 2L, "4000.000000");
        workLogItem.setPayrollId(PAYROLL_ID);

        payrollService.withdrawConfirmedWorkLog(workLog(100L, PROJECT_A), List.of(workLogItem));

        // 仅删除项目 A 的 WORK_LOG alloc，保留项目 B 与 MONTHLY_SALARY
        verify(payrollItemAllocMapper).deleteById(101L);
        verify(payrollItemAllocMapper, never()).deleteById(102L);
        verify(payrollItemAllocMapper, never()).deleteById(103L);
        verify(payrollItemMapper, never()).deleteById(10L);
        assertThat(item.getProjectWorkAmount()).isEqualByComparingTo("6000.000000");
        assertThat(item.getOverheadWorkAmount()).isEqualByComparingTo("12000.000000");
        assertThat(item.getWorkAmount()).isEqualByComparingTo("18000.000000");
        assertThat(item.getNetAmount()).isEqualByComparingTo("18000.000000");
    }

    // ========== 其他核心契约与边界 ==========

    @Test
    void createPayroll_allDraftExists_throws() {
        when(payrollMapper.selectAllDraftForUpdate("2026-11"))
                .thenReturn(ErpPayrollDO.builder().id(PAYROLL_ID).no("GZ20261100000001").build());

        assertThatThrownBy(() -> payrollService.createPayroll(generateReq(false)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_DRAFT_EXISTS.getCode());
        verify(payrollMapper, never()).insert(any(ErpPayrollDO.class));
    }

    @Test
    void createPayroll_nonAllScopeRejected() {
        PayrollGenerateReqVO req = generateReq(false);
        req.setScopeType("PROJECT");
        req.setScopeId(PROJECT_A);

        assertThatThrownBy(() -> payrollService.createPayroll(req))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_SCOPE_INVALID.getCode());
    }

    @Test
    void createPayroll_allSourcesEmpty_throwsNoWorkLog() {
        when(workLogMapper.selectListConfirmedByPeriod(PERIOD_BEGIN, PERIOD_END, null, null))
                .thenReturn(List.of());

        assertThatThrownBy(() -> payrollService.createPayroll(generateReq(false)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_NO_WORK_LOG.getCode());
    }

    @Test
    void createPayroll_workLogClaimedConcurrently_throws() {
        stubCreate(List.of(workLog(100L, PROJECT_A)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker(WORKER_ID, "NONE", "DAILY", null));
        when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID))).thenReturn(0);

        assertThatThrownBy(() -> payrollService.createPayroll(generateReq(false)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_WORK_LOG_CHANGED.getCode());
    }

    @Test
    void createPayroll_withSalaryReimburse_mergesIntoSameWorkerRow() {
        stubCreate(List.of(workLog(100L, PROJECT_A)),
                List.of(workLogItem(1L, 100L, WORKER_ID, 2L, "270.000000")),
                worker(WORKER_ID, "NONE", "DAILY", null));
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(900L).no("BX-900").projectId(PROJECT_A).claimantType("WORKER")
                .claimantId(WORKER_ID).status(10).payWithSalary(true)
                .approvedAmount(new BigDecimal("200.000000")).build();
        when(reimburseService.getApprovedSalaryReimburseList(PERIOD_END, null, null))
                .thenReturn(List.of(reimburse));
        when(reimburseService.getReimburseItemList(anyCollection()))
                .thenReturn(List.of(reimburseItem(1L, 900L, WORKER_ID, PROJECT_A, "200.000000")));

        payrollService.createPayroll(generateReq(false));

        ArgumentCaptor<ErpPayrollItemDO> itemCaptor = ArgumentCaptor.forClass(ErpPayrollItemDO.class);
        verify(payrollItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkAmount()).isEqualByComparingTo("270.000000");
        assertThat(itemCaptor.getValue().getReimburseAmount()).isEqualByComparingTo("200.000000");
        assertThat(itemCaptor.getValue().getGrossAmount()).isEqualByComparingTo("470.000000");
        verify(reimburseService).linkPayroll(eq(Set.of(900L)), eq(PAYROLL_ID));
    }

    @Test
    void mergeConfirmedWorkLog_createsAllDraftAndAutoBringsMonthlyWorkers() {
        ErpWorkLogDO wl = workLog(100L, PROJECT_A);
        ErpWorkLogItemDO wli = workLogItem(1L, 100L, WORKER_ID, 2L, "500.000000");
        ErpWorkerDO monthly = worker(MONTHLY_WORKER_ID, "NONE", "MONTHLY", new BigDecimal("12000"));
        when(payrollMapper.selectAllDraftForUpdate("2026-11")).thenReturn(null);
        when(noRedisDAO.generate(anyString())).thenReturn("GZ20261100000001");
        doAnswer(inv -> {
            ErpPayrollDO p = inv.getArgument(0);
            p.setId(PAYROLL_ID);
            return 1;
        }).when(payrollMapper).insert(any(ErpPayrollDO.class));
        when(workerService.getActiveMonthlyWorkerList()).thenReturn(List.of(monthly));
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(worker(WORKER_ID, "NONE", "DAILY", null)));
        when(payrollItemMapper.selectByPayrollIdAndWorkerId(PAYROLL_ID, MONTHLY_WORKER_ID)).thenReturn(null);
        when(payrollItemMapper.selectByPayrollIdAndWorkerId(PAYROLL_ID, WORKER_ID)).thenReturn(null);
        when(payrollItemAllocMapper.selectOneByKey(any(), eq(PROJECT_A), eq("WORK_LOG"))).thenReturn(null);
        when(workLogItemMapper.updatePayrollId(anyCollection(), eq(PAYROLL_ID))).thenReturn(1);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.mergeConfirmedWorkLog(wl, List.of(wli));

        ArgumentCaptor<ErpPayrollDO> payrollCaptor = ArgumentCaptor.forClass(ErpPayrollDO.class);
        verify(payrollMapper).insert(payrollCaptor.capture());
        assertThat(payrollCaptor.getValue().getScopeType()).isEqualTo("ALL");
        assertThat(payrollCaptor.getValue().getScopeId()).isNull();

        ArgumentCaptor<ErpPayrollItemAllocDO> allocCaptor = ArgumentCaptor.forClass(ErpPayrollItemAllocDO.class);
        verify(payrollItemAllocMapper, times(2)).insert(allocCaptor.capture());
        assertThat(allocCaptor.getAllValues())
                .extracting(ErpPayrollItemAllocDO::getWorkerId,
                        ErpPayrollItemAllocDO::getProjectId,
                        ErpPayrollItemAllocDO::getSourceKind,
                        ErpPayrollItemAllocDO::getWorkAmount)
                .containsExactlyInAnyOrder(
                        tuple(MONTHLY_WORKER_ID, OVERHEAD_PROJECT_ID, "MONTHLY_SALARY", new BigDecimal("12000.000000")),
                        tuple(WORKER_ID, PROJECT_A, "WORK_LOG", new BigDecimal("500.000000")));
    }

    @Test
    void deletePayroll_respectsV74ForeignKeyDeleteOrder() {
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        when(payrollMapper.delete(any())).thenReturn(1);

        payrollService.deletePayroll(PAYROLL_ID);

        InOrder order = inOrder(workLogItemMapper, payrollItemAllocMapper,
                payrollItemMapper, reimburseService, payrollMapper);
        order.verify(workLogItemMapper).clearPayrollId(PAYROLL_ID);
        order.verify(payrollItemAllocMapper).deleteByPayrollId(PAYROLL_ID);
        order.verify(payrollItemMapper).deleteByPayrollId(PAYROLL_ID);
        order.verify(reimburseService).releasePayroll(PAYROLL_ID);
        order.verify(payrollMapper).delete(any());
    }

    @Test
    void deletePayroll_notDraft_throws() {
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false));

        assertThatThrownBy(() -> payrollService.deletePayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_DELETE_FAIL_NOT_DRAFT.getCode());
        verifyNoInteractions(workLogItemMapper, payrollItemAllocMapper, payrollItemMapper);
    }

    @Test
    void updatePayroll_nonZeroLoanOffset_rejected() {
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        ErpPayrollItemDO item = mergedItem(10L, WORKER_ID, "DAILY", "1000.000000", "0.000000");
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(draft);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        PayrollItemUpdateReqVO itemReq = new PayrollItemUpdateReqVO();
        itemReq.setId(10L);
        itemReq.setLoanOffsetAmount(new BigDecimal("100"));
        PayrollUpdateReqVO req = new PayrollUpdateReqVO();
        req.setId(PAYROLL_ID);
        req.setItems(List.of(itemReq));

        assertThatThrownBy(() -> payrollService.updatePayroll(req))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_LOAN_OFFSET_INVALID.getCode());
    }

    @Test
    void updatePayroll_concurrentConfirmed_throwsBeforeWrites() {
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID))
                .thenReturn(payroll(PayrollStatusEnum.DRAFT.getStatus(), false));
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID))
                .thenReturn(List.of(mergedItem(10L, WORKER_ID, "DAILY", "270.000000", "0.000000")));
        when(payrollMapper.update(any(ErpPayrollDO.class), any())).thenReturn(0);
        PayrollUpdateReqVO req = new PayrollUpdateReqVO();
        req.setId(PAYROLL_ID);

        assertThatThrownBy(() -> payrollService.updatePayroll(req))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(payrollItemMapper, never()).updateById(any(ErpPayrollItemDO.class));
    }

    @Test
    void applyPayment_fullAndPartialAndExceed() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setTotalNetAmount(new BigDecimal("1000.000000"));
        confirmed.setPaidAmount(BigDecimal.ZERO);
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        when(payrollMapper.update(isNull(), any())).thenReturn(1);

        payrollService.applyPayment(PAYROLL_ID, new BigDecimal("1000.000000"), 77L);
        verify(reimburseService).markPaidByPayroll(PAYROLL_ID);

        confirmed.setPaidAmount(new BigDecimal("800.000000"));
        assertThatThrownBy(() -> payrollService.applyPayment(PAYROLL_ID, new BigDecimal("300.000000"), 77L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
    }

    @Test
    void voidAndReturn_paidPayrollThrows() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);

        assertThatThrownBy(() -> payrollService.voidPayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_VOID_FAIL_PAID.getCode());
        assertThatThrownBy(() -> payrollService.returnPayroll(PAYROLL_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_VOID_FAIL_PAID.getCode());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void withdrawConfirmedWorkLog_paidPayrollThrows() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        confirmed.setPaidAmount(new BigDecimal("100.000000"));
        when(payrollMapper.selectByIdForUpdate(PAYROLL_ID)).thenReturn(confirmed);
        ErpWorkLogItemDO wli = workLogItem(1L, 100L, WORKER_ID, 2L, "500.000000");
        wli.setPayrollId(PAYROLL_ID);

        assertThatThrownBy(() -> payrollService.withdrawConfirmedWorkLog(workLog(100L, PROJECT_A), List.of(wli)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_WORK_LOG_PAYROLL_LOCKED.getCode());
    }

    @Test
    void getPayroll_assemblesAllocsAndMasksBankAccountAndProjectSummary() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        ErpPayrollItemDO item = mergedItem(10L, WORKER_ID, "MONTHLY", "4000.000000", "12000.000000");
        item.setBankAccount("6222021234567890");
        when(payrollMapper.selectById(PAYROLL_ID)).thenReturn(confirmed);
        when(payrollItemMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(item));
        when(payrollItemAllocMapper.selectListByPayrollId(PAYROLL_ID)).thenReturn(List.of(
                alloc(101L, 10L, WORKER_ID, PROJECT_A, "WORK_LOG", "4000.000000"),
                alloc(102L, 10L, WORKER_ID, OVERHEAD_PROJECT_ID, "MONTHLY_SALARY", "12000.000000")));
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(worker(WORKER_ID, "NONE", "MONTHLY", new BigDecimal("12000"))));
        when(teamService.getTeamList(anyCollection())).thenReturn(List.of());
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of());

        var result = payrollService.getPayroll(PAYROLL_ID);

        assertThat(result.getScopeName()).isEqualTo("全公司（月度合并）");
        assertThat(result.getItems()).hasSize(1);
        var itemVO = result.getItems().get(0);
        assertThat(itemVO.getBankAccount()).isEqualTo("************7890");
        assertThat(itemVO.getAllocs()).hasSize(2);
        assertThat(itemVO.getProjectSummary()).isEqualTo("项目A 4,000.00 / 公司（公共费用） 12,000.00");
    }

    @Test
    void getPayrollPage_populatesPendingPaymentReservations() {
        ErpPayrollDO confirmed = payroll(PayrollStatusEnum.CONFIRMED.getStatus(), false);
        ErpPayrollDO draft = payroll(PayrollStatusEnum.DRAFT.getStatus(), false);
        draft.setId(501L);
        draft.setNo("GZ20261118000002");
        PayrollPageReqVO reqVO = new PayrollPageReqVO();
        when(payrollMapper.selectPage(reqVO)).thenReturn(new PageResult<>(List.of(confirmed, draft), 2L));
        when(paymentReservationQuery.getPendingReservations(
                PaymentItemBizTypeEnum.PAYROLL.getBizType(), Set.of(PAYROLL_ID)))
                .thenReturn(Map.of(PAYROLL_ID, new PendingPaymentReservation(
                        new BigDecimal("540.00"), new BigDecimal("540.00"),
                        List.of("FK20261119000001"))));

        var pageResult = payrollService.getPayrollPage(reqVO);

        assertThat(pageResult.getList()).hasSize(2);
        assertThat(pageResult.getList().get(0).getPendingPaymentAmount()).isEqualByComparingTo("540.00");
        assertThat(pageResult.getList().get(0).getPendingPaymentNos()).containsExactly("FK20261119000001");
        assertThat(pageResult.getList().get(1).getPendingPaymentAmount()).isEqualByComparingTo("0");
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
                .thenAnswer(inv -> ((java.util.Collection<?>) inv.getArgument(0)).size());
        lenient().doAnswer(inv -> {
            ErpPayrollDO payroll = inv.getArgument(0);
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

    private static ErpWorkLogDO workLog(Long id, Long projectId) {
        return ErpWorkLogDO.builder().id(id).no("WG" + id).projectId(projectId).teamId(2L)
                .workDate(LocalDate.of(2026, 11, 5)).status(10).totalAmount(new BigDecimal("270.000000")).build();
    }

    private static ErpWorkLogItemDO workLogItem(Long id, Long logId, Long workerId,
                                                Long teamId, String amount) {
        return ErpWorkLogItemDO.builder().id(id).logId(logId).workerId(workerId).teamId(teamId)
                .workTypeId(WORK_TYPE_ID).workDate(LocalDate.of(2026, 11, 5)).attendanceType("FULL")
                .normalHours(new BigDecimal("9.00")).overtimeHours(BigDecimal.ZERO)
                .unitPrice(new BigDecimal("30")).overtimeMultiplier(BigDecimal.ONE)
                .amount(new BigDecimal(amount)).build();
    }

    private static ErpWorkerDO worker(Long id, String taxType, String payMode, BigDecimal monthlySalary) {
        return ErpWorkerDO.builder().id(id).name("工人" + id).workTypeId(WORK_TYPE_ID)
                .bankName("工商银行").bankAccount("6222021234567890").bankAccountName("张三")
                .taxType(taxType).payMode(payMode).defaultMonthlySalary(monthlySalary).status(0).build();
    }

    private static ErpPayrollDO payroll(Integer status, Boolean taxEnabled) {
        return ErpPayrollDO.builder().id(PAYROLL_ID).no("GZ20261118000001").periodYm("2026-11")
                .scopeType("ALL").status(status).taxEnabled(taxEnabled)
                .totalNormalHours(new BigDecimal("18.00")).totalOvertimeHours(BigDecimal.ZERO)
                .totalGrossAmount(new BigDecimal("540.000000")).totalTaxAmount(BigDecimal.ZERO)
                .totalLoanOffsetAmount(BigDecimal.ZERO).totalDeductionAmount(BigDecimal.ZERO)
                .totalNetAmount(new BigDecimal("540.000000")).paidAmount(BigDecimal.ZERO).build();
    }

    private static ErpPayrollItemDO mergedItem(Long id, Long workerId, String payMode,
                                               String projectWork, String overheadWork) {
        BigDecimal pw = new BigDecimal(projectWork);
        BigDecimal ow = new BigDecimal(overheadWork);
        BigDecimal total = pw.add(ow);
        return ErpPayrollItemDO.builder().id(id).payrollId(PAYROLL_ID).workerId(workerId)
                .teamId(2L).projectId(null).workTypeId(WORK_TYPE_ID).payMode(payMode)
                .normalHours(new BigDecimal("9.00")).overtimeHours(BigDecimal.ZERO)
                .projectWorkAmount(pw).overheadWorkAmount(ow).workAmount(total)
                .reimburseAmount(BigDecimal.ZERO).grossAmount(total)
                .loanOffsetAmount(BigDecimal.ZERO).deductionAmount(BigDecimal.ZERO)
                .taxType("NONE").taxableAmount(total).taxAmount(BigDecimal.ZERO).netAmount(total).build();
    }

    private static ErpPayrollItemAllocDO alloc(Long id, Long itemId, Long workerId, Long projectId,
                                               String sourceKind, String amount) {
        return ErpPayrollItemAllocDO.builder().id(id).payrollId(PAYROLL_ID).payrollItemId(itemId)
                .workerId(workerId).projectId(projectId).sourceKind(sourceKind)
                .normalHours(BigDecimal.ZERO).overtimeHours(BigDecimal.ZERO)
                .workAmount(new BigDecimal(amount)).build();
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, Long reimburseId, Long workerId,
                                                       Long projectId, String amount) {
        return ErpFinReimburseItemDO.builder().id(id).reimburseId(reimburseId).workerId(workerId)
                .projectId(projectId).expenseCategory("WORKER_TRAVEL")
                .amount(new BigDecimal(amount)).taxAmount(BigDecimal.ZERO).build();
    }

    private static ErpProjectDO project(Long id, String name, String projectType) {
        return ErpProjectDO.builder().id(id).name(name).projectType(projectType).build();
    }

    private static ErpProjectDO overheadProject() {
        return project(OVERHEAD_PROJECT_ID, "公司（公共费用）", "OVERHEAD");
    }

}
