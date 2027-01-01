package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.DocumentAttachmentCreateReq;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpWorkLogServiceImpl} 的单元测试
 *
 * 覆盖：日工价回退与金额计算、请假、重复工人、每日签到（新建/跳过/已确认拦截/作废后重生成）、
 * 记录内改价重算、工资单占用拦截、工人记工明细分页、草稿锁、确认/作废。
 */
@ExtendWith(MockitoExtension.class)
class ErpWorkLogServiceImplTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaUpdateWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpWorkLogDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long WORK_TYPE_ID = 33L;
    private static final Long WORK_LOG_ID = 100L;
    private static final LocalDate WORK_DATE = LocalDate.of(2026, 4, 1);

    @Mock
    private ErpWorkLogMapper workLogMapper;
    @Mock
    private ErpWorkLogItemMapper workLogItemMapper;
    @Mock
    private ErpDocumentAttachmentService documentAttachmentService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpWorkTypeService workTypeService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpPayrollService payrollService;

    @InjectMocks
    private ErpWorkLogServiceImpl workLogService;

    // ========== 创建：日工价与金额 ==========

    @Test
    void createWorkLog_dailyWageAndAmounts_300_366And667_400() {
        // 三个工人日工价 300：默认 9 小时=300；11 小时=366.666667；9 + 2 小时加班 ×1.5=400
        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", null, null),
                buildItemReq(12L, "FULL", new BigDecimal("11"), null),
                buildItemReq(13L, "FULL", new BigDecimal("9"), new BigDecimal("2")));
        reqVO.getItems().get(2).setOvertimeMultiplier(new BigDecimal("1.5"));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "300", WORK_TYPE_ID),
                buildWorker(12L, "300", WORK_TYPE_ID),
                buildWorker(13L, "300", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");
        doAnswer(inv -> {
            inv.<ErpWorkLogDO>getArgument(0).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        workLogService.createWorkLog(reqVO);

        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper, times(3)).insert(itemCaptor.capture());
        Map<Long, ErpWorkLogItemDO> itemMap = itemCaptor.getAllValues().stream()
                .collect(Collectors.toMap(ErpWorkLogItemDO::getWorkerId, Function.identity()));
        assertThat(itemMap.get(11L).getNormalHours()).isEqualByComparingTo("9.00");
        assertThat(itemMap.get(11L).getDailyWage()).isEqualByComparingTo("300.000000");
        assertThat(itemMap.get(11L).getUnitPrice()).isEqualByComparingTo("33.333333");
        assertThat(itemMap.get(11L).getAmount()).isEqualByComparingTo("300.000000");
        assertThat(itemMap.get(12L).getNormalHours()).isEqualByComparingTo("11.00");
        assertThat(itemMap.get(12L).getAmount()).isEqualByComparingTo("366.666667");
        assertThat(itemMap.get(13L).getOvertimeHours()).isEqualByComparingTo("2.00");
        assertThat(itemMap.get(13L).getOvertimePay()).isEqualByComparingTo("100.000000");
        assertThat(itemMap.get(13L).getAmount()).isEqualByComparingTo("400.000000");
        // 记工不再使用班组、不再写工价版本
        assertThat(itemCaptor.getAllValues()).allSatisfy(item -> {
            assertThat(item.getTeamId()).isNull();
            assertThat(item.getRateId()).isNull();
        });
        // 单头：team 为空，合计 1066.666667
        ArgumentCaptor<ErpWorkLogDO> logCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getTotalAmount()).isEqualByComparingTo("1066.666667");
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(WorkLogStatusEnum.DRAFT.getStatus());
        assertThat(logCaptor.getValue().getTeamId()).isNull();
    }

    @Test
    void createWorkLog_nonPositiveOvertimeMultiplier_throws() {
        for (BigDecimal multiplier : List.of(BigDecimal.ZERO, new BigDecimal("-1.5"))) {
            WorkLogSaveReqVO reqVO = buildCreateReqVO(buildItemReq(11L, "FULL", null,
                    new BigDecimal("2")));
            reqVO.getItems().get(0).setOvertimeMultiplier(multiplier);
            when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                    buildWorker(11L, "300", WORK_TYPE_ID)));
            when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));

            assertThatThrownBy(() -> workLogService.createWorkLog(reqVO))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue(
                            "code", WORK_LOG_ITEM_OVERTIME_MULTIPLIER_INVALID.getCode());
            verify(workLogItemMapper, never()).insert(any(ErpWorkLogItemDO.class));
        }
    }

    @Test
    void createWorkLog_noWorkerDailyWage_fallsBackToWorkTypeDefault350() {
        WorkLogSaveReqVO reqVO = buildCreateReqVO(buildItemReq(11L, "FULL", null, null));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, null, WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");
        doAnswer(inv -> {
            inv.<ErpWorkLogDO>getArgument(0).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        workLogService.createWorkLog(reqVO);

        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getDailyWage()).isEqualByComparingTo("350.000000");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("350.000000");
    }

    @Test
    void createWorkLog_requestDailyWage_overridesDefaults() {
        WorkLogItemSaveReqVO itemReq = buildItemReq(11L, "FULL", null, null);
        itemReq.setDailyWage(new BigDecimal("380"));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "300", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");
        doAnswer(inv -> {
            inv.<ErpWorkLogDO>getArgument(0).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        workLogService.createWorkLog(buildCreateReqVO(itemReq));

        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getDailyWage()).isEqualByComparingTo("380.000000");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("380.000000");
    }

    @Test
    void createWorkLog_noDailyWageAnywhere_throws() {
        // 工人无个人工价，工种默认也未配置（历史/未配置场景为 null）
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, null, WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(null));

        assertThatThrownBy(() -> workLogService.createWorkLog(
                buildCreateReqVO(buildItemReq(11L, "FULL", null, null))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
        verify(workLogMapper, never()).insert(any(ErpWorkLogDO.class));
    }

    @Test
    void createWorkLog_zeroDailyWageAnywhere_throws() {
        // 0 视为未配置，不能作为有效日工价
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "0", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(0));

        assertThatThrownBy(() -> workLogService.createWorkLog(
                buildCreateReqVO(buildItemReq(11L, "FULL", null, null))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
        verify(workLogMapper, never()).insert(any(ErpWorkLogDO.class));
    }

    @Test
    void createWorkLog_zeroRequestedDailyWage_throws() {
        WorkLogItemSaveReqVO itemReq = buildItemReq(11L, "FULL", null, null);
        itemReq.setDailyWage(BigDecimal.ZERO);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "300", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));

        assertThatThrownBy(() -> workLogService.createWorkLog(buildCreateReqVO(itemReq)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
    }

    @Test
    void createWorkLog_negativeDailyWage_throws() {
        WorkLogItemSaveReqVO itemReq = buildItemReq(11L, "FULL", null, null);
        itemReq.setDailyWage(new BigDecimal("-1"));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "300", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(350));

        assertThatThrownBy(() -> workLogService.createWorkLog(buildCreateReqVO(itemReq)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
    }

    @Test
    void createWorkLog_leave_allZeroWithoutWageLookup() {
        WorkLogSaveReqVO reqVO = buildCreateReqVO(buildItemReq(11L, "LEAVE", null, null));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, null, null)));
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");
        doAnswer(inv -> {
            inv.<ErpWorkLogDO>getArgument(0).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        workLogService.createWorkLog(reqVO);

        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getDailyWage()).isEqualByComparingTo("0.000000");
        assertThat(itemCaptor.getValue().getUnitPrice()).isEqualByComparingTo("0.000000");
        assertThat(itemCaptor.getValue().getOvertimePay()).isEqualByComparingTo("0.000000");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("0.000000");
        assertThat(itemCaptor.getValue().getRateId()).isNull();
        // 请假不校验、不读取工种
        verifyNoInteractions(workTypeService);
    }

    @Test
    void createWorkLog_duplicateWorker_throws() {
        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", null, null),
                buildItemReq(11L, "HALF", null, null));

        assertThatThrownBy(() -> workLogService.createWorkLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_WORKER_DUPLICATE.getCode());
    }

    @Test
    void createWorkLog_emptyItems_throws() {
        WorkLogSaveReqVO reqVO = buildCreateReqVO();

        assertThatThrownBy(() -> workLogService.createWorkLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_EMPTY.getCode());
    }

    @Test
    void createWorkLog_validatesWorkTypeExists() {
        WorkLogItemSaveReqVO itemReq = buildItemReq(11L, "LEAVE", BigDecimal.ZERO, BigDecimal.ZERO);
        itemReq.setWorkTypeId(999L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, null, null)));
        when(workTypeService.validateWorkTypeExists(999L)).thenReturn(buildWorkType(350));
        when(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX)).thenReturn("WG20261118000099");
        doAnswer(inv -> {
            inv.<ErpWorkLogDO>getArgument(0).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        workLogService.createWorkLog(buildCreateReqVO(itemReq));

        verify(workTypeService).validateWorkTypeExists(999L);
    }

    @Test
    void createWorkLog_leaveWithHours_throws() {
        WorkLogItemSaveReqVO itemReq = buildItemReq(11L, "LEAVE", new BigDecimal("5"), BigDecimal.ZERO);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, "300", null)));

        assertThatThrownBy(() -> workLogService.createWorkLog(buildCreateReqVO(itemReq)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_HOURS_INVALID.getCode());
    }

    // ========== 每日唯一：已存在有效单 ==========

    @Test
    void createWorkLog_existingDraft_throwsExistsAndWritesNothing() {
        // 每日只有一个有效单：草稿单已占用项目日期时，不允许再创建
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));

        assertThatThrownBy(() -> workLogService.createWorkLog(
                buildCreateReqVO(buildItemReq(11L, "FULL", null, null))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_EXISTS.getCode());
        verify(workLogMapper, never()).insert(any(ErpWorkLogDO.class));
        verify(workLogItemMapper, never()).insert(any(ErpWorkLogItemDO.class));
    }

    @Test
    void createWorkLog_existingConfirmed_throwsExistsAndWritesNothing() {
        // 已确认单同样占用项目日期，且不会被新草稿覆盖
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));

        assertThatThrownBy(() -> workLogService.createWorkLog(
                buildCreateReqVO(buildItemReq(11L, "FULL", null, null))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_EXISTS.getCode());
        verify(workLogMapper, never()).insert(any(ErpWorkLogDO.class));
        verify(workLogItemMapper, never()).insert(any(ErpWorkLogItemDO.class));
    }

    // ========== 分页查询条件 ==========

    @Test
    void buildPageQuery_workDateRangeAndStatus_appliesConditions() {
        LocalDate begin = LocalDate.of(2026, 4, 1);
        LocalDate end = LocalDate.of(2026, 4, 30);
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setStatus(WorkLogStatusEnum.CONFIRMED.getStatus());
        reqVO.setWorkDateRange(new LocalDate[]{begin, end});

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("project_id")
                .containsIgnoringCase("work_date")
                .containsIgnoringCase("between")
                .contains("status");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(PROJECT_ID)
                .containsValue(WorkLogStatusEnum.CONFIRMED.getStatus())
                .containsValue(begin)
                .containsValue(end);
    }

    @Test
    void buildPageQuery_openEndedWorkDateRange_usesGeOrLe() {
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();

        reqVO.setWorkDateRange(new LocalDate[]{WORK_DATE});
        assertThat(ErpWorkLogMapper.buildPageQuery(reqVO).getSqlSegment())
                .containsIgnoringCase(">=")
                .doesNotContainIgnoringCase("between");

        reqVO.setWorkDateRange(new LocalDate[]{null, WORK_DATE});
        assertThat(ErpWorkLogMapper.buildPageQuery(reqVO).getSqlSegment())
                .containsIgnoringCase("<=")
                .doesNotContainIgnoringCase("between");
    }

    @Test
    void buildPageQuery_singleDayWithEmptyRange_keepsEqualityOnly() {
        // 既有每日签到页仍用单日 workDate；空区间数组不应追加范围条件
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setWorkDate(WORK_DATE);
        reqVO.setWorkDateRange(new LocalDate[]{});

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .containsIgnoringCase("work_date =")
                .doesNotContainIgnoringCase("between")
                .doesNotContainIgnoringCase(">=")
                .doesNotContainIgnoringCase("<=");
        assertThat(wrapper.getParamNameValuePairs()).containsValue(WORK_DATE);
    }

    @Test
    void buildPageQuery_singleDayAndRange_rangeTakesPrecedence() {
        // 同时传单日与区间时区间优先，避免两个日期条件 AND 后静默返回空列表
        LocalDate begin = LocalDate.of(2026, 4, 1);
        LocalDate end = LocalDate.of(2026, 4, 30);
        LocalDate singleDay = LocalDate.of(2026, 4, 15);
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setWorkDate(singleDay);
        reqVO.setWorkDateRange(new LocalDate[]{begin, end});

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .containsIgnoringCase("between")
                .doesNotContainIgnoringCase("work_date =");
        assertThat(wrapper.getParamNameValuePairs())
                .containsValue(begin)
                .containsValue(end)
                .doesNotContainValue(singleDay);
    }

    @Test
    void buildPageQuery_withoutConditions_keepsSorting() {
        // 既有行为：不传筛选条件时仍按 work_date desc, id desc 排序
        LambdaQueryWrapper<ErpWorkLogDO> wrapper =
                ErpWorkLogMapper.buildPageQuery(new WorkLogPageReqVO());

        String sql = wrapper.getSqlSegment();
        assertThat(sql).doesNotContainIgnoringCase("where");
        assertThat(wrapper.getExpression().getOrderBy().getSqlSegment())
                .containsIgnoringCase("work_date DESC")
                .containsIgnoringCase("id DESC");
    }

    @Test
    void buildPageQuery_stagePendingConfirm_filtersDraftAndSubmitted() {
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setStage("PENDING_CONFIRM");
        reqVO.setStatus(WorkLogStatusEnum.CONFIRMED.getStatus());

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("status")
                .containsIgnoringCase("in");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(WorkLogStatusEnum.DRAFT.getStatus(), WorkLogStatusEnum.SUBMITTED.getStatus())
                .doesNotContain(WorkLogStatusEnum.CONFIRMED.getStatus());
    }

    @Test
    void buildPageQuery_stageWaitPayroll_filtersConfirmedWithoutPayrollItem() {
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setStage("WAIT_PAYROLL");

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("status")
                .containsIgnoringCase("NOT EXISTS")
                .contains("erp_work_log_item wi")
                .contains("wi.log_id = erp_work_log.id")
                .contains("wi.payroll_id IS NOT NULL");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(WorkLogStatusEnum.CONFIRMED.getStatus());
    }

    @Test
    void buildPageQuery_stageInPayroll_filtersConfirmedWithPayrollItem() {
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setStage("IN_PAYROLL");

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("status")
                .containsIgnoringCase("EXISTS")
                .doesNotContainIgnoringCase("NOT EXISTS")
                .contains("erp_work_log_item wi")
                .contains("wi.log_id = erp_work_log.id")
                .contains("wi.payroll_id IS NOT NULL");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(WorkLogStatusEnum.CONFIRMED.getStatus());
    }

    @Test
    void buildPageQuery_stageAll_fallsBackToStatusFilter() {
        WorkLogPageReqVO reqVO = new WorkLogPageReqVO();
        reqVO.setStage("ALL");
        reqVO.setStatus(WorkLogStatusEnum.CONFIRMED.getStatus());

        LambdaQueryWrapper<ErpWorkLogDO> wrapper = ErpWorkLogMapper.buildPageQuery(reqVO);

        assertThat(wrapper.getSqlSegment())
                .contains("status =")
                .doesNotContainIgnoringCase("EXISTS");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(WorkLogStatusEnum.CONFIRMED.getStatus());
    }

    // ========== 更新 / 删除 / 确认 / 作废 ==========

    @Test
    void updateWorkLog_notDraft_throws() {
        when(workLogMapper.selectById(WORK_LOG_ID)).thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));
        WorkLogSaveReqVO reqVO = buildCreateReqVO(buildItemReq(11L, "FULL", null, null));
        reqVO.setId(WORK_LOG_ID);

        assertThatThrownBy(() -> workLogService.updateWorkLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_UPDATE_FAIL_NOT_DRAFT.getCode());
    }

    @Test
    void deleteWorkLog_notDraft_throws() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID)).thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));

        assertThatThrownBy(() -> workLogService.deleteWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_DELETE_FAIL_NOT_DRAFT.getCode());
    }

    @Test
    void updateWorkLog_concurrentConfirmed_throwsBeforeItemReplace() {
        when(workLogMapper.selectById(WORK_LOG_ID)).thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, "300", null)));
        when(workLogMapper.update(any(ErpWorkLogDO.class), any())).thenReturn(0);
        WorkLogSaveReqVO reqVO = buildCreateReqVO(buildItemReq(11L, "FULL", null, null));
        reqVO.setId(WORK_LOG_ID);

        assertThatThrownBy(() -> workLogService.updateWorkLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(workLogItemMapper, never()).deleteByLogId(any());
    }

    @Test
    void deleteWorkLog_concurrentConfirmed_throwsAndKeepsItems() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));

        assertThatThrownBy(() -> workLogService.deleteWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_DELETE_FAIL_NOT_DRAFT.getCode());
        verify(workLogItemMapper, never()).deleteByLogId(any());
    }

    @Test
    void deleteWorkLog_deletesItemsBeforeHeaderAndThrowsWhenDeleteReturnsZero() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogMapper.delete(any())).thenReturn(0);

        assertThatThrownBy(() -> workLogService.deleteWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_DELETE_FAIL_NOT_DRAFT.getCode());
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(workLogItemMapper, documentAttachmentService, workLogMapper);
        order.verify(workLogItemMapper).deleteByLogId(WORK_LOG_ID);
        order.verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.WORK_LOG, WORK_LOG_ID);
        order.verify(workLogMapper).delete(any());
    }

    @Test
    void confirmWorkLog_writesEvent() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(
                buildItem(1L, 11L, "300.000000"), buildItem(2L, 12L, "350.000000")));
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        workLogService.confirmWorkLog(WORK_LOG_ID);

        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("CONFIRM"), eq(WorkLogStatusEnum.DRAFT.getStatus()),
                eq(WorkLogStatusEnum.CONFIRMED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void confirmWorkLog_concurrentUpdateZero_throws() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(
                buildItem(1L, 11L, "300.000000")));
        when(workLogMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> workLogService.confirmWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_CONFIRM_FAIL_STATUS.getCode());
        verify(documentEventService, never()).record(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void voidWorkLog_payrollPaid_throws() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));
        ErpWorkLogItemDO item = buildItem(1L, 11L, "300.000000");
        item.setPayrollId(999L);
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(item));
        doThrow(new ServiceException(PAYROLL_WORK_LOG_PAYROLL_LOCKED.getCode(), "locked"))
                .when(payrollService).withdrawConfirmedWorkLog(any(), any());

        assertThatThrownBy(() -> workLogService.voidWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYROLL_WORK_LOG_PAYROLL_LOCKED.getCode());
        verify(workLogMapper, never()).update(any(), any());
        verify(documentEventService, never()).record(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void confirmWorkLog_mergesIntoPayroll() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        List<ErpWorkLogItemDO> items = List.of(
                buildItem(1L, 11L, "300.000000"), buildItem(2L, 12L, "350.000000"));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(items);
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        workLogService.confirmWorkLog(WORK_LOG_ID);

        verify(payrollService).mergeConfirmedWorkLog(any(ErpWorkLogDO.class), eq(items));
    }

    // ========== 每日签到 ==========

    @Test
    void selectByUnique_excludesVoidedLogs() {
        // 锁定「作废单不参与唯一性查询」的 SQL 条件
        var wrapper = ErpWorkLogMapper.buildUniqueQuery(PROJECT_ID, WORK_DATE);

        assertThat(wrapper.getSqlSegment())
                .contains("project_id")
                .contains("work_date")
                .contains("team_id")
                .contains("status")
                .contains("<>");
        assertThat(wrapper.getParamNameValuePairs()).containsValue(WorkLogStatusEnum.VOIDED.getStatus());
    }

    @Test
    void getCheckInCandidates_marksCheckedAndUsesEffectiveDailyWage() {
        ErpWorkerDO workerA = buildWorker(11L, "400", WORK_TYPE_ID);
        ErpWorkerDO workerB = buildWorker(12L, null, WORK_TYPE_ID);
        ErpWorkerDO workerC = buildWorker(13L, null, null);
        when(workerService.getCheckInWorkerList(WORK_DATE)).thenReturn(List.of(workerA, workerB, workerC));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        ErpWorkLogItemDO item = buildItem(5L, 11L, "422.222222");
        item.setDailyWage(new BigDecimal("380"));
        item.setOvertimeHours(BigDecimal.ONE);
        item.setOvertimePay(new BigDecimal("42.222222"));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(item));

        List<WorkLogCheckInCandidateRespVO> candidates =
                workLogService.getCheckInCandidates(PROJECT_ID, WORK_DATE);

        assertThat(candidates).hasSize(3);
        WorkLogCheckInCandidateRespVO checked = candidates.get(0);
        assertThat(checked.getChecked()).isTrue();
        assertThat(checked.getItemId()).isEqualTo(5L);
        assertThat(checked.getDailyWage()).isEqualByComparingTo("380.000000");
        assertThat(checked.getOvertimePay()).isEqualByComparingTo("42.222222");
        assertThat(checked.getAmount()).isEqualByComparingTo("422.222222");
        WorkLogCheckInCandidateRespVO fallback = candidates.get(1);
        assertThat(fallback.getChecked()).isFalse();
        assertThat(fallback.getDailyWage()).isEqualByComparingTo("350.000000");
        assertThat(fallback.getWorkTypeName()).isEqualTo("木工");
        WorkLogCheckInCandidateRespVO noWage = candidates.get(2);
        assertThat(noWage.getChecked()).isFalse();
        assertThat(noWage.getDailyWage()).isNull();
    }

    @Test
    void checkIn_newDraft_createsFullDayItemsWithDefaultWage() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq("晴", 11L, 12L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "400", WORK_TYPE_ID), buildWorker(12L, null, WORK_TYPE_ID)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");
        doAnswer(invocation -> {
            ((ErpWorkLogDO) invocation.getArgument(0)).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        WorkLogCheckInRespVO result = workLogService.checkIn(reqVO);

        assertThat(result.getLogId()).isEqualTo(WORK_LOG_ID);
        assertThat(result.getCreatedCount()).isEqualTo(2);
        assertThat(result.getSkippedCount()).isZero();
        // 单头：草稿、team 为空、合计 750
        ArgumentCaptor<ErpWorkLogDO> logCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getTeamId()).isNull();
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(WorkLogStatusEnum.DRAFT.getStatus());
        assertThat(logCaptor.getValue().getWeather()).isEqualTo("晴");
        ArgumentCaptor<ErpWorkLogDO> updateCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getTotalAmount()).isEqualByComparingTo("750.000000");
        // 明细：全天 9 小时、0 加班、日工价回退工人/工种
        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper, times(2)).insert(itemCaptor.capture());
        Map<Long, ErpWorkLogItemDO> itemMap = itemCaptor.getAllValues().stream()
                .collect(Collectors.toMap(ErpWorkLogItemDO::getWorkerId, Function.identity()));
        assertThat(itemMap.get(11L).getAttendanceType()).isEqualTo("FULL");
        assertThat(itemMap.get(11L).getNormalHours()).isEqualByComparingTo("9.00");
        assertThat(itemMap.get(11L).getOvertimeHours()).isEqualByComparingTo("0.00");
        assertThat(itemMap.get(11L).getDailyWage()).isEqualByComparingTo("400.000000");
        assertThat(itemMap.get(11L).getAmount()).isEqualByComparingTo("400.000000");
        assertThat(itemMap.get(12L).getDailyWage()).isEqualByComparingTo("350.000000");
        assertThat(itemMap.get(12L).getAmount()).isEqualByComparingTo("350.000000");
        assertThat(itemCaptor.getAllValues()).allSatisfy(item -> assertThat(item.getTeamId()).isNull());
    }

    @Test
    void checkIn_existingDraft_skipsAlreadyCheckedWorkers() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null, 11L, 12L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "400", WORK_TYPE_ID), buildWorker(12L, null, WORK_TYPE_ID)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(
                buildItem(5L, 11L, "400.000000")));

        WorkLogCheckInRespVO result = workLogService.checkIn(reqVO);

        assertThat(result.getCreatedCount()).isEqualTo(1);
        assertThat(result.getSkippedCount()).isEqualTo(1);
        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkerId()).isEqualTo(12L);
        ArgumentCaptor<ErpWorkLogDO> updateCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getTotalAmount()).isEqualByComparingTo("750.000000");
    }

    @Test
    void checkIn_confirmedLog_throws() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null, 11L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, "400", null)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of());
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));

        assertThatThrownBy(() -> workLogService.checkIn(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_CHECK_IN_FAIL_STATUS.getCode());
        verify(workLogItemMapper, never()).insert(any(ErpWorkLogItemDO.class));
    }

    @Test
    void checkIn_voidedLogOnly_createsNewDraft() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null, 11L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, "400", null)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of());
        // 作废单不占用项目日期，唯一性查询视为无有效单
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);
        when(noRedisDAO.generate(anyString())).thenReturn("WG20261119000003");
        doAnswer(invocation -> {
            ((ErpWorkLogDO) invocation.getArgument(0)).setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        WorkLogCheckInRespVO result = workLogService.checkIn(reqVO);

        assertThat(result.getLogId()).isEqualTo(WORK_LOG_ID);
        assertThat(result.getCreatedCount()).isEqualTo(1);
        ArgumentCaptor<ErpWorkLogDO> logCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(WorkLogStatusEnum.DRAFT.getStatus());
        verify(workLogMapper, never()).selectByIdForUpdate(WORK_LOG_ID);
    }

    @Test
    void getCheckInCandidates_voidedLogOnly_allUnchecked() {
        when(workerService.getCheckInWorkerList(WORK_DATE))
                .thenReturn(List.of(buildWorker(11L, "400", WORK_TYPE_ID)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        // 作废单不参与签到候选查询，工人应全部回到未签到
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);

        List<WorkLogCheckInCandidateRespVO> candidates =
                workLogService.getCheckInCandidates(PROJECT_ID, WORK_DATE);

        assertThat(candidates).singleElement().satisfies(candidate -> {
            assertThat(candidate.getChecked()).isFalse();
            assertThat(candidate.getItemId()).isNull();
            assertThat(candidate.getDailyWage()).isEqualByComparingTo("400.000000");
        });
        verifyNoInteractions(workLogItemMapper);
    }

    @Test
    void checkIn_emptyWorkers_throws() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null);

        assertThatThrownBy(() -> workLogService.checkIn(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_CHECK_IN_WORKER_EMPTY.getCode());
    }

    @Test
    void checkIn_inactiveWorker_throws() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null, 11L);
        ErpWorkerDO worker = buildWorker(11L, "400", null);
        worker.setStatus(10);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(worker));

        assertThatThrownBy(() -> workLogService.checkIn(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_STATUS_INVALID.getCode());
    }

    @Test
    void checkIn_noDefaultWage_throws() {
        WorkLogCheckInReqVO reqVO = buildCheckInReq(null, 11L);
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, null, null)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of());
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);
        when(noRedisDAO.generate(anyString())).thenReturn("WG20260401000001");

        assertThatThrownBy(() -> workLogService.checkIn(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
        verify(workLogItemMapper, never()).insert(any(ErpWorkLogItemDO.class));
    }

    // ========== 记录内改价 ==========

    @Test
    void updateWorkLogItem_recalculatesHourlyOvertimeAndTotal() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        item.setDailyWage(new BigDecimal("350"));
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(item));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);
        updateReqVO.setDailyWage(new BigDecimal("380"));
        updateReqVO.setAttendanceType("FULL");
        updateReqVO.setOvertimeHours(BigDecimal.ONE);
        updateReqVO.setOvertimeMultiplier(BigDecimal.ONE);

        workLogService.updateWorkLogItem(updateReqVO);

        ArgumentCaptor<ErpWorkLogItemDO> itemCaptor = ArgumentCaptor.forClass(ErpWorkLogItemDO.class);
        verify(workLogItemMapper).updateById(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getDailyWage()).isEqualByComparingTo("380.000000");
        assertThat(itemCaptor.getValue().getUnitPrice()).isEqualByComparingTo("42.222222");
        assertThat(itemCaptor.getValue().getOvertimePay()).isEqualByComparingTo("42.222222");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("422.222222");
        ArgumentCaptor<ErpWorkLogDO> logCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).updateById(logCaptor.capture());
        assertThat(logCaptor.getValue().getTotalAmount()).isEqualByComparingTo("422.222222");
    }

    @Test
    void updateWorkLogItem_leave_zerosAmounts() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        item.setDailyWage(new BigDecimal("350"));
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(item));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);
        updateReqVO.setAttendanceType("LEAVE");

        workLogService.updateWorkLogItem(updateReqVO);

        assertThat(item.getNormalHours()).isEqualByComparingTo("0.00");
        assertThat(item.getOvertimeHours()).isEqualByComparingTo("0.00");
        assertThat(item.getDailyWage()).isEqualByComparingTo("0.000000");
        assertThat(item.getOvertimePay()).isEqualByComparingTo("0.000000");
        assertThat(item.getAmount()).isEqualByComparingTo("0.000000");
    }

    @Test
    void updateWorkLogItem_zeroDailyWage_throws() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        item.setDailyWage(new BigDecimal("350"));
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);
        updateReqVO.setDailyWage(BigDecimal.ZERO);
        updateReqVO.setAttendanceType("FULL");

        assertThatThrownBy(() -> workLogService.updateWorkLogItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_DAILY_WAGE_INVALID.getCode());
        verify(workLogItemMapper, never()).updateById(any(ErpWorkLogItemDO.class));
    }

    @Test
    void updateWorkLogItem_negativeOvertimeMultiplier_throws() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        item.setDailyWage(new BigDecimal("350"));
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);
        updateReqVO.setOvertimeHours(BigDecimal.ONE);
        updateReqVO.setOvertimeMultiplier(new BigDecimal("-0.5"));
        updateReqVO.setAttendanceType("FULL");

        assertThatThrownBy(() -> workLogService.updateWorkLogItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue(
                        "code", WORK_LOG_ITEM_OVERTIME_MULTIPLIER_INVALID.getCode());
        verify(workLogItemMapper, never()).updateById(any(ErpWorkLogItemDO.class));
    }

    @Test
    void updateWorkLogItem_payrollOccupied_throws() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        item.setPayrollId(999L);
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);
        updateReqVO.setDailyWage(new BigDecimal("380"));

        assertThatThrownBy(() -> workLogService.updateWorkLogItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_UPDATE_FAIL_PAYROLL.getCode());
        verify(workLogItemMapper, never()).updateById(any(ErpWorkLogItemDO.class));
    }

    @Test
    void updateWorkLogItem_notDraft_throws() {
        ErpWorkLogItemDO item = buildItem(5L, 11L, "350.000000");
        when(workLogItemMapper.selectById(5L)).thenReturn(item);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);

        assertThatThrownBy(() -> workLogService.updateWorkLogItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_UPDATE_FAIL_NOT_DRAFT.getCode());
    }

    @Test
    void updateWorkLogItem_notExists_throws() {
        when(workLogItemMapper.selectById(5L)).thenReturn(null);
        WorkLogItemUpdateReqVO updateReqVO = new WorkLogItemUpdateReqVO();
        updateReqVO.setId(5L);

        assertThatThrownBy(() -> workLogService.updateWorkLogItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ITEM_NOT_EXISTS.getCode());
    }

    // ========== 工人记工明细分页 ==========

    @Test
    void getWorkLogItemPage_fillsLogInfo() {
        WorkLogItemPageReqVO pageReqVO = new WorkLogItemPageReqVO();
        pageReqVO.setWorkerId(11L);
        pageReqVO.setPageNo(1);
        pageReqVO.setPageSize(10);
        when(workerService.validateWorkerExists(11L)).thenReturn(buildWorker(11L, "400", WORK_TYPE_ID));
        when(workLogItemMapper.selectPageByWorkerId(pageReqVO)).thenReturn(
                new PageResult<>(List.of(buildItem(5L, 11L, "422.222222")), 1L));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(buildWorker(11L, "400", WORK_TYPE_ID)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        ErpWorkLogDO workLog = buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus());
        when(workLogMapper.selectByIds(anyCollection())).thenReturn(List.of(workLog));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));

        PageResult<WorkLogItemRespVO> result = workLogService.getWorkLogItemPage(pageReqVO);

        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getList()).hasSize(1);
        WorkLogItemRespVO itemVO = result.getList().get(0);
        assertThat(itemVO.getWorkerName()).isEqualTo("工人11");
        assertThat(itemVO.getWorkTypeName()).isEqualTo("木工");
        assertThat(itemVO.getLogNo()).isEqualTo("WG20260401000001");
        assertThat(itemVO.getLogStatus()).isEqualTo(WorkLogStatusEnum.DRAFT.getStatus());
        assertThat(itemVO.getProjectName()).isEqualTo("某某工程");
        assertThat(itemVO.getWorkDate()).isEqualTo(WORK_DATE);
    }

    // ========== 保存并锁定 / 待确认流转 / 退回 ==========

    @Test
    void saveAndLockWorkLog_createsSubmittedLog() {
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX)).thenReturn("WG20261124000001");
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(buildWorker(11L, "360", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(300));
        doAnswer(inv -> {
            ErpWorkLogDO doc = inv.getArgument(0);
            doc.setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", new BigDecimal("9"), BigDecimal.ZERO));
        Long logId = workLogService.saveAndLockWorkLog(reqVO);

        assertThat(logId).isEqualTo(WORK_LOG_ID);
        ArgumentCaptor<ErpWorkLogDO> logCaptor = ArgumentCaptor.forClass(ErpWorkLogDO.class);
        verify(workLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(WorkLogStatusEnum.SUBMITTED.getStatus());
        assertThat(logCaptor.getValue().getTotalAmount()).isEqualByComparingTo("360.000000");
        verify(workLogItemMapper).insert(any(ErpWorkLogItemDO.class));
        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("SUBMIT"), eq(WorkLogStatusEnum.DRAFT.getStatus()),
                eq(WorkLogStatusEnum.SUBMITTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void saveAndLockWorkLog_updatesReturnedDraftToSubmitted() {
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(buildWorker(11L, "360", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(300));
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", new BigDecimal("9"), BigDecimal.ZERO));
        Long logId = workLogService.saveAndLockWorkLog(reqVO);

        assertThat(logId).isEqualTo(WORK_LOG_ID);
        verify(workLogItemMapper).deleteByLogId(WORK_LOG_ID);
        verify(workLogItemMapper).insert(any(ErpWorkLogItemDO.class));
        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("SUBMIT"), eq(WorkLogStatusEnum.DRAFT.getStatus()),
                eq(WorkLogStatusEnum.SUBMITTED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void saveAndLockWorkLog_alreadyLocked_throws() {
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus()));
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus()));
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(buildWorker(11L, "360", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(300));

        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", new BigDecimal("9"), BigDecimal.ZERO));

        assertThatThrownBy(() -> workLogService.saveAndLockWorkLog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_UPDATE_FAIL_NOT_DRAFT.getCode());
        verify(workLogMapper, never()).update(any(), any());
    }

    @Test
    void confirmWorkLog_fromSubmitted_confirmsAndMergesPayroll() {
        ErpWorkLogDO submitted = buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus());
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID)).thenReturn(submitted);
        List<ErpWorkLogItemDO> items = List.of(
                buildItem(1L, 11L, "300.000000"));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(items);
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        workLogService.confirmWorkLog(WORK_LOG_ID);

        verify(payrollService).mergeConfirmedWorkLog(submitted, items);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("CONFIRM"), eq(WorkLogStatusEnum.SUBMITTED.getStatus()),
                eq(WorkLogStatusEnum.CONFIRMED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void returnWorkLog_fromSubmitted_returnsToDraftAndWritesEvent() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus()));
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        workLogService.returnWorkLog(WORK_LOG_ID);

        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("RETURN"), eq(WorkLogStatusEnum.SUBMITTED.getStatus()),
                eq(WorkLogStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void returnWorkLog_confirmed_withdrawsPayrollAndRevertsToDraft() {
        ErpWorkLogDO confirmed = buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus());
        ErpWorkLogItemDO item = buildItem(1L, 10L, "270.000000");
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID)).thenReturn(confirmed);
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(item));
        when(workLogMapper.update(isNull(), any())).thenReturn(1);

        workLogService.returnWorkLog(WORK_LOG_ID);

        verify(payrollService).withdrawConfirmedWorkLog(confirmed, List.of(item));
        verify(workLogMapper).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID),
                eq("RETURN"), eq(WorkLogStatusEnum.CONFIRMED.getStatus()),
                eq(WorkLogStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void returnWorkLog_draft_throws() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));

        assertThatThrownBy(() -> workLogService.returnWorkLog(WORK_LOG_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_RETURN_FAIL_STATUS.getCode());
        verifyNoInteractions(payrollService);
        verify(workLogMapper, never()).update(any(), any());
    }

    // ========== 记工单附件 ==========

    @Test
    void createWorkLogAttachment_draftAndSubmittedAllowed_confirmedThrows() {
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus()));
        when(documentAttachmentService.create(eq(DocumentBizTypeConstants.WORK_LOG),
                eq(WORK_LOG_ID), any(DocumentAttachmentCreateReq.class))).thenReturn(501L);
        WorkLogAttachmentSaveReqVO reqVO = buildAttachmentReq("https://example.com/checkin.jpg");
        reqVO.setBizId(WORK_LOG_ID);

        Long attachmentId = workLogService.createWorkLogAttachment(reqVO);

        assertThat(attachmentId).isEqualTo(501L);
        ArgumentCaptor<DocumentAttachmentCreateReq> captor =
                ArgumentCaptor.forClass(DocumentAttachmentCreateReq.class);
        verify(documentAttachmentService).create(
                eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID), captor.capture());
        assertThat(captor.getValue().fileUrl()).isEqualTo("https://example.com/checkin.jpg");

        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));
        assertThatThrownBy(() -> workLogService.createWorkLogAttachment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ATTACHMENT_STATUS_INVALID.getCode());
    }

    @Test
    void deleteWorkLogAttachment_confirmedThrows_submittedAllowed() {
        ErpFinAttachmentDO attachment = ErpFinAttachmentDO.builder()
                .id(501L)
                .bizType(DocumentBizTypeConstants.WORK_LOG)
                .bizId(WORK_LOG_ID)
                .fileUrl("https://example.com/checkin.jpg")
                .build();
        when(documentAttachmentService.getOwnedAttachment(DocumentBizTypeConstants.WORK_LOG, 501L))
                .thenReturn(attachment);
        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.CONFIRMED.getStatus()));

        assertThatThrownBy(() -> workLogService.deleteWorkLogAttachment(501L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_LOG_ATTACHMENT_STATUS_INVALID.getCode());
        verify(documentAttachmentService, never()).deleteById(any(Long.class));

        when(workLogMapper.selectByIdForUpdate(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus()));
        workLogService.deleteWorkLogAttachment(501L);
        verify(documentAttachmentService).deleteById(501L);
    }

    @Test
    void saveAndLockWorkLog_withAttachments_insertsWorkLogAttachments() {
        when(workLogMapper.selectByUnique(PROJECT_ID, WORK_DATE)).thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX)).thenReturn("WG20261127000001");
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(buildWorker(11L, "360", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(300));
        doAnswer(inv -> {
            ErpWorkLogDO doc = inv.getArgument(0);
            doc.setId(WORK_LOG_ID);
            return 1;
        }).when(workLogMapper).insert(any(ErpWorkLogDO.class));

        WorkLogSaveReqVO reqVO = buildCreateReqVO(
                buildItemReq(11L, "FULL", new BigDecimal("9"), BigDecimal.ZERO));
        reqVO.setAttachments(List.of(
                buildAttachmentReq("https://example.com/checkin-1.jpg"),
                buildAttachmentReq("https://example.com/checkin-2.jpg")));

        Long logId = workLogService.saveAndLockWorkLog(reqVO);

        assertThat(logId).isEqualTo(WORK_LOG_ID);
        ArgumentCaptor<List<DocumentAttachmentCreateReq>> reqsCaptor = ArgumentCaptor.forClass(List.class);
        verify(documentAttachmentService).appendAll(
                eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID), reqsCaptor.capture());
        assertThat(reqsCaptor.getValue()).extracting(DocumentAttachmentCreateReq::fileUrl)
                .containsExactly("https://example.com/checkin-1.jpg", "https://example.com/checkin-2.jpg");
    }

    @Test
    void updateWorkLog_nullAttachmentsPreservesExisting_nonNullReplaces() {
        when(workLogMapper.selectById(WORK_LOG_ID))
                .thenReturn(buildWorkLog(WorkLogStatusEnum.DRAFT.getStatus()));
        when(workerService.getWorkerList(anyCollection()))
                .thenReturn(List.of(buildWorker(11L, "360", WORK_TYPE_ID)));
        when(workTypeService.validateWorkTypeExists(WORK_TYPE_ID)).thenReturn(buildWorkType(300));
        when(workLogMapper.update(any(ErpWorkLogDO.class), any())).thenReturn(1);

        WorkLogSaveReqVO keepReq = buildCreateReqVO(buildItemReq(11L, "FULL", null, null));
        keepReq.setId(WORK_LOG_ID);
        keepReq.setAttachments(null);
        workLogService.updateWorkLog(keepReq);
        verify(documentAttachmentService, never()).replaceAll(any(), any(), any());

        WorkLogSaveReqVO replaceReq = buildCreateReqVO(buildItemReq(11L, "FULL", null, null));
        replaceReq.setId(WORK_LOG_ID);
        replaceReq.setAttachments(List.of(buildAttachmentReq("https://example.com/new.jpg")));
        workLogService.updateWorkLog(replaceReq);
        ArgumentCaptor<List<DocumentAttachmentCreateReq>> reqsCaptor = ArgumentCaptor.forClass(List.class);
        verify(documentAttachmentService).replaceAll(
                eq(DocumentBizTypeConstants.WORK_LOG), eq(WORK_LOG_ID), reqsCaptor.capture());
        assertThat(reqsCaptor.getValue()).extracting(DocumentAttachmentCreateReq::fileUrl)
                .containsExactly("https://example.com/new.jpg");
    }

    @Test
    void getWorkLog_returnsAttachments() {
        ErpWorkLogDO workLog = buildWorkLog(WorkLogStatusEnum.SUBMITTED.getStatus());
        when(workLogMapper.selectById(WORK_LOG_ID)).thenReturn(workLog);
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));
        when(workLogItemMapper.selectListByLogId(WORK_LOG_ID)).thenReturn(List.of(
                buildItem(1L, 11L, "300.000000")));
        when(workerService.getWorkerList(anyCollection())).thenReturn(List.of(
                buildWorker(11L, "300", WORK_TYPE_ID)));
        when(workTypeService.getWorkTypeList(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(documentAttachmentService.listByBiz(DocumentBizTypeConstants.WORK_LOG, WORK_LOG_ID))
                .thenReturn(List.of(ErpFinAttachmentDO.builder()
                        .id(501L)
                        .bizType(DocumentBizTypeConstants.WORK_LOG)
                        .bizId(WORK_LOG_ID)
                        .fileId(88L)
                        .fileUrl("https://example.com/checkin.jpg")
                        .fileName("checkin.jpg")
                        .fileSize(2048L)
                        .build()));

        WorkLogRespVO respVO = workLogService.getWorkLog(WORK_LOG_ID);

        assertThat(respVO.getAttachments()).singleElement().satisfies(att -> {
            assertThat(att.getId()).isEqualTo(501L);
            assertThat(att.getBizType()).isEqualTo(DocumentBizTypeConstants.WORK_LOG);
            assertThat(att.getBizId()).isEqualTo(WORK_LOG_ID);
            assertThat(att.getFileId()).isEqualTo(88L);
            assertThat(att.getFileUrl()).isEqualTo("https://example.com/checkin.jpg");
            assertThat(att.getFileName()).isEqualTo("checkin.jpg");
            assertThat(att.getFileSize()).isEqualTo(2048L);
        });
    }

    // ========== 构造辅助 ==========

    private static WorkLogAttachmentSaveReqVO buildAttachmentReq(String fileUrl) {
        WorkLogAttachmentSaveReqVO reqVO = new WorkLogAttachmentSaveReqVO();
        reqVO.setFileId(88L);
        reqVO.setFileUrl(fileUrl);
        reqVO.setFileName("checkin.jpg");
        reqVO.setFileSize(2048L);
        return reqVO;
    }

    private static WorkLogSaveReqVO buildCreateReqVO(WorkLogItemSaveReqVO... items) {
        WorkLogSaveReqVO reqVO = new WorkLogSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWorkDate(WORK_DATE);
        reqVO.setItems(List.of(items));
        return reqVO;
    }

    private static WorkLogCheckInReqVO buildCheckInReq(String weather, Long... workerIds) {
        WorkLogCheckInReqVO reqVO = new WorkLogCheckInReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWorkDate(WORK_DATE);
        reqVO.setWeather(weather);
        reqVO.setWorkerIds(List.of(workerIds));
        return reqVO;
    }

    private static WorkLogItemSaveReqVO buildItemReq(Long workerId, String attendanceType,
                                                     BigDecimal normalHours, BigDecimal overtimeHours) {
        WorkLogItemSaveReqVO reqVO = new WorkLogItemSaveReqVO();
        reqVO.setWorkerId(workerId);
        reqVO.setAttendanceType(attendanceType);
        reqVO.setNormalHours(normalHours);
        reqVO.setOvertimeHours(overtimeHours);
        return reqVO;
    }

    private static ErpWorkerDO buildWorker(Long id, String defaultDailyWage, Long workTypeId) {
        return ErpWorkerDO.builder()
                .id(id)
                .no("GR" + id)
                .name("工人" + id)
                .workTypeId(workTypeId)
                .defaultDailyWage(defaultDailyWage != null ? new BigDecimal(defaultDailyWage) : null)
                .taxType("NONE")
                .status(0)
                .build();
    }

    private static ErpWorkTypeDO buildWorkType(Integer defaultDailyWage) {
        return ErpWorkTypeDO.builder()
                .id(WORK_TYPE_ID)
                .code("GZL001")
                .name("木工")
                .status(0)
                .sort(0)
                .defaultDailyWage(defaultDailyWage != null ? BigDecimal.valueOf(defaultDailyWage) : null)
                .build();
    }

    private static ErpWorkLogDO buildWorkLog(Integer status) {
        return ErpWorkLogDO.builder()
                .id(WORK_LOG_ID)
                .no("WG20260401000001")
                .projectId(PROJECT_ID)
                .teamId(null)
                .workDate(WORK_DATE)
                .status(status)
                .totalAmount(new BigDecimal("0.000000"))
                .build();
    }

    private static ErpWorkLogItemDO buildItem(Long id, Long workerId, String amount) {
        return ErpWorkLogItemDO.builder()
                .id(id)
                .logId(WORK_LOG_ID)
                .workerId(workerId)
                .teamId(null)
                .workTypeId(WORK_TYPE_ID)
                .workDate(WORK_DATE)
                .attendanceType("FULL")
                .normalHours(new BigDecimal("9.00"))
                .overtimeHours(BigDecimal.ZERO)
                .dailyWage(new BigDecimal("30"))
                .unitPrice(new BigDecimal("30"))
                .overtimeMultiplier(BigDecimal.ONE)
                .overtimePay(BigDecimal.ZERO)
                .amount(new BigDecimal(amount))
                .build();
    }

}
