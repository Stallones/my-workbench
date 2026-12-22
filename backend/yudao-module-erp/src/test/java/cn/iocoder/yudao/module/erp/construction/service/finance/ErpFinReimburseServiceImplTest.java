package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.ReimbursePurchaseAdvanceService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_REIMBURSE_PAY_WITH_SALARY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPROVE_ATTACHMENT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_BATCH_APPROVE_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_CLAIMANT_NAME_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_MACHINE_OVERRIDE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPROVE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_ATTACHMENT_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPROVED_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_LOAN_OFFSET_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PAY_WITH_SALARY_APPLICANT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PAY_WITH_SALARY_PROJECT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_VOID_FAIL_PAID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_VOID_FAIL_PAYROLL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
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
 * {@link ErpFinReimburseServiceImpl} 的单元测试
 *
 * 覆盖：草稿创建、审批金额校验、随工资校验、按明细分摊写成本、冲借支、重复审批、作废反冲与付款/工资限制。
 */
@ExtendWith(MockitoExtension.class)
class ErpFinReimburseServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinReimburseDO.class);
    }

    private static final Long REIMBURSE_ID = 700L;
    private static final Long WORKER_ID = 11L;
    private static final LocalDate REIMBURSE_DATE = LocalDate.of(2026, 11, 18);

    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Mock
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Mock
    private ErpDocumentAttachmentService documentAttachmentService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpCostCodeService costCodeService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ReimbursePurchaseAdvanceService purchaseAdvanceService;
    @Mock
    private PaymentReservationQuery paymentReservationQuery;
    @Mock
    private ErpFinPaymentService paymentService;
    @Mock
    private ErpPayrollMapper payrollMapper;

    @InjectMocks
    private ErpFinReimburseServiceImpl reimburseService;

    @BeforeEach
    void stubDefaultAttachment() {
        ReflectionTestUtils.setField(reimburseService, "claimantResolver",
                new ReimburseClaimantResolver(archiveLookupMapper, workerService, teamService, adminUserService));
        // 审批默认已有付款截图凭证；无图拦截用例单独覆盖为 false
        lenient().when(documentAttachmentService.hasAttachments(anyString(), any()))
                .thenReturn(true);
        // 默认不关联采购垫付；采购联动用例单独覆盖
        lenient().when(purchaseAdvanceService.hasLinks(any())).thenReturn(false);
        lenient().when(purchaseAdvanceService.settleLinksIfPresent(any())).thenReturn(false);
        lenient().when(purchaseAdvanceService.buildPurchaseInRespVOMap(any())).thenReturn(Map.of());
        lenient().when(payrollMapper.selectListByPeriod(anyString()))
                .thenReturn(List.of());
    }

    @Test
    void createReimburse_draftWithTotalAndEvent() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = buildSaveReqVO(false);
        reqVO.setItems(List.of(item("TRAVEL", "100.00", null, null),
                item("MEAL", "200.00", null, null)));

        Long id = reimburseService.createReimburse(reqVO);

        assertThat(id).isEqualTo(REIMBURSE_ID);
        ArgumentCaptor<ErpFinReimburseDO> captor = ArgumentCaptor.forClass(ErpFinReimburseDO.class);
        verify(reimburseMapper).insert(captor.capture());
        assertThat(captor.getValue().getTotalAmount()).isEqualByComparingTo("300.000000");
        assertThat(captor.getValue().getApprovedAmount()).isEqualByComparingTo("0.000000");
        assertThat(captor.getValue().getPaidAmount()).isEqualByComparingTo("0.000000");
        assertThat(captor.getValue().getStatus()).isEqualTo(ReimburseStatusEnum.DRAFT.getStatus());
        verify(reimburseItemMapper, times(2)).insert(any(ErpFinReimburseItemDO.class));
        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("CREATE"), isNull(), eq(ReimburseStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull());
    }

    @Test
    void createReimburse_withAttachments_savesAfterHeader() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = buildSaveReqVO(false);
        reqVO.setItems(List.of(item("TRAVEL", "100.00", null, null)));
        reqVO.setAttachments(List.of(attachmentReq("https://example.com/pay.png")));

        reimburseService.createReimburse(reqVO);

        ArgumentCaptor<List<DocumentAttachmentCreateReq>> reqsCaptor = ArgumentCaptor.forClass(List.class);
        verify(documentAttachmentService).appendAll(
                eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID), reqsCaptor.capture());
        assertThat(reqsCaptor.getValue()).singleElement()
                .satisfies(req -> assertThat(req.fileUrl()).isEqualTo("https://example.com/pay.png"));
    }

    @Test
    void createReimburse_payWithSalaryNonWorker_throws() {
        ReimburseSaveReqVO reqVO = buildSaveReqVO(true);
        reqVO.setClaimantType("TEAM");
        reqVO.setItems(List.of(item("WORKER_TRAVEL", "100.00", WORKER_ID, 1L)));

        assertThatThrownBy(() -> reimburseService.createReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_PAY_WITH_SALARY_APPLICANT_INVALID.getCode());
        verifyNoInteractions(reimburseMapper, reimburseItemMapper);
    }

    @Test
    void createReimburse_payWithSalaryHeaderProjectMissing_throws() {
        ReimburseSaveReqVO reqVO = buildSaveReqVO(true);
        reqVO.setProjectId(null);
        reqVO.setItems(List.of(item("WORKER_TRAVEL", "100.00", WORKER_ID, 1L)));

        assertThatThrownBy(() -> reimburseService.createReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_PAY_WITH_SALARY_PROJECT_REQUIRED.getCode());
        verifyNoInteractions(reimburseMapper, reimburseItemMapper);
    }

    @Test
    void approveReimburse_allocatesCostsOnPaid() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("300.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("200.000000"));
        approved.setLoanOffsetAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse, approved);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of(
                reimburseItem(1L, "100.000000", 1L),
                reimburseItem(2L, "200.000000", 2L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);
        ReimburseApproveReqVO reqVO = approveReq("200.00", "0");

        reimburseService.approveReimburse(reqVO);

        // 审批阶段只确认金额，不提前写项目成本
        verifyNoInteractions(projectCostService);

        // 付清后才按审批金额分摊写成本
        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("200.000000"), 88L);

        // 按占比分摊：100/300 -> 66.666667，尾差落最后一条 -> 133.333333
        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(2)).repostCost(costCaptor.capture());
        assertThat(costCaptor.getAllValues().get(0).getAmount()).isEqualByComparingTo("66.666667");
        assertThat(costCaptor.getAllValues().get(1).getAmount()).isEqualByComparingTo("133.333333");
        assertThat(costCaptor.getAllValues()).allSatisfy(cost -> {
            assertThat(cost.getCostType()).isEqualTo("EXPENSE");
            assertThat(cost.getSourceType()).isEqualTo(DocumentBizTypeConstants.REIMBURSE);
            assertThat(cost.getSourceId()).isEqualTo(REIMBURSE_ID);
            assertThat(cost.getBusinessDate()).isEqualTo(REIMBURSE_DATE);
        });
        assertThat(costCaptor.getAllValues().get(0).getSourceItemId()).isEqualTo(1L);
        assertThat(costCaptor.getAllValues().get(1).getSourceItemId()).isEqualTo(2L);
        // 事件
        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("APPROVE"), eq(ReimburseStatusEnum.DRAFT.getStatus()),
                eq(ReimburseStatusEnum.APPROVED.getStatus()), isNull(), eq("同意"), isNull());
    }

    @Test
    void approveReimburse_mapsExpenseCategoryToCostType() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("200.000000"));
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("200.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("200.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse, approved);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of(
                reimburseItem(1L, "MACHINE_FUEL", "100.000000", 1L),
                reimburseItem(2L, "MACHINE_REPAIR", "50.000000", 2L),
                reimburseItem(3L, "MATERIAL_MISC", "30.000000", null),
                reimburseItem(4L, "MEAL", "20.000000", null)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.approveReimburse(approveReq("200.00", "0"));
        verifyNoInteractions(projectCostService);

        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("200.000000"), 88L);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(4)).repostCost(costCaptor.capture());
        assertThat(costCaptor.getAllValues())
                .extracting(ProjectCostSaveReqVO::getCostType)
                .containsExactly("MACHINE", "MACHINE", "MATERIAL", "EXPENSE");
        // 明细项目优先、单头项目兜底
        assertThat(costCaptor.getAllValues())
                .extracting(ProjectCostSaveReqVO::getProjectId)
                .containsExactly(1L, 2L, 1L, 1L);
    }

    @Test
    void approveReimburse_withoutAttachment_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(documentAttachmentService.hasAttachments(anyString(), any())).thenReturn(false);

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("200.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_APPROVE_ATTACHMENT_REQUIRED.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void approveReimburse_attachmentOnly_draftToApproved() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of(
                reimburseItem(1L, "100.000000", 1L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.approveReimburse(approveReq("100.00", "0"));

        verifyNoInteractions(projectCostService);
    }

    @Test
    void updateReimburse_attachmentsNull_keepsExisting() {
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburseDraft(new BigDecimal("100")));
        when(reimburseMapper.update(any(ErpFinReimburseDO.class), any(LambdaUpdateWrapper.class)))
                .thenReturn(1);
        ReimburseSaveReqVO reqVO = buildSaveReqVO(false);
        reqVO.setId(REIMBURSE_ID);
        reqVO.setItems(List.of(item("TRAVEL", "100.00", null, null)));

        reimburseService.updateReimburse(reqVO);

        verify(documentAttachmentService, never()).replaceAll(anyString(), any(), any());
    }

    @Test
    void updateReimburse_attachmentsProvided_replacesExisting() {
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburseDraft(new BigDecimal("100")));
        when(reimburseMapper.update(any(ErpFinReimburseDO.class), any(LambdaUpdateWrapper.class)))
                .thenReturn(1);
        ReimburseSaveReqVO reqVO = buildSaveReqVO(false);
        reqVO.setId(REIMBURSE_ID);
        reqVO.setItems(List.of(item("TRAVEL", "100.00", null, null)));
        reqVO.setAttachments(List.of(attachmentReq("https://example.com/new.png")));

        reimburseService.updateReimburse(reqVO);

        verify(documentAttachmentService).replaceAll(
                eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID), any());
    }

    @Test
    void deleteReimburseAttachment_approved_throws() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("100"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        when(documentAttachmentService.getOwnedAttachment(DocumentBizTypeConstants.REIMBURSE, 1L))
                .thenReturn(ErpFinAttachmentDO.builder()
                        .id(1L).bizType(DocumentBizTypeConstants.REIMBURSE).bizId(REIMBURSE_ID).build());
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(approved);

        assertThatThrownBy(() -> reimburseService.deleteReimburseAttachment(1L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_ATTACHMENT_STATUS_INVALID.getCode());
        verify(documentAttachmentService, never()).deleteById(any(Long.class));
    }

    @Test
    void createReimburseAttachment_voided_throws() {
        ErpFinReimburseDO voided = reimburseDraft(new BigDecimal("100"));
        voided.setStatus(ReimburseStatusEnum.VOIDED.getStatus());
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(voided);
        ReimburseAttachmentSaveReqVO reqVO = attachmentReq("https://example.com/x.png");
        reqVO.setBizId(REIMBURSE_ID);

        assertThatThrownBy(() -> reimburseService.createReimburseAttachment(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_ATTACHMENT_STATUS_INVALID.getCode());
        verify(documentAttachmentService, never()).create(anyString(), any(), any());
    }

    @Test
    void approveReimburse_approvedExceedsTotal_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.01", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_APPROVED_AMOUNT_INVALID.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void approveReimburse_machineIncludedFuelWithoutOverride_throwsConflict() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        ErpFinReimburseItemDO fuelItem = reimburseItem(1L, "MACHINE_FUEL", "300.000000", 1L);
        fuelItem.setMachineId(88L);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(fuelItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void approveReimburse_machineIncludedRepairOverrideWithoutReason_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        ErpFinReimburseItemDO repairItem = reimburseItem(1L, "MACHINE_REPAIR", "300.000000", 1L);
        repairItem.setMachineId(88L);
        repairItem.setAllowIncludedOverride(true);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(repairItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", false, true)));

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_OVERRIDE_REASON_REQUIRED.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void approveReimburse_machineIncludedOverrideWithReason_passes() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        ErpFinReimburseItemDO fuelItem = reimburseItem(1L, "MACHINE_FUEL", "300.000000", 1L);
        fuelItem.setMachineId(88L);
        fuelItem.setAllowIncludedOverride(true);
        fuelItem.setRemark("临时租用不包油，按实际油费报销");
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(fuelItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.approveReimburse(approveReq("300.00", "0"));

        verifyNoInteractions(projectCostService);
        verify(reimburseMapper).update(isNull(), any());
    }

    @Test
    void approveReimburse_duplicateApproval_throwsBeforeCostWrite() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "300.000000", 1L)));
        // 状态条件更新被并发审批挡住
        when(reimburseMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_APPROVE_FAIL_STATUS.getCode());
        verifyNoInteractions(projectCostService);
        verify(documentEventService, never()).record(anyString(), any(), anyString(), any(), any(),
                any(), any(), any());
    }

    @Test
    void voidReimburse_reversesCostAndLoanOffset() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.voidReimburse(REIMBURSE_ID);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.REIMBURSE, REIMBURSE_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("VOID"), eq(ReimburseStatusEnum.APPROVED.getStatus()),
                eq(ReimburseStatusEnum.VOIDED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void voidReimburse_paid_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPaidAmount(new BigDecimal("100.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.voidReimburse(REIMBURSE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_VOID_FAIL_PAID.getCode());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void voidReimburse_linkedPayroll_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPayrollId(500L);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.voidReimburse(REIMBURSE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_VOID_FAIL_PAYROLL.getCode());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void applyPayment_partial_updatesPaidAndKeepsApproved() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setPaidAmount(new BigDecimal("0.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("400.000000"), 88L);

        verify(reimburseMapper).update(isNull(), any());
    }

    @Test
    void applyPayment_vehicleFuelUsesMachineAssociationForCostType() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of(
                reimburseItem(1L, "FUEL", "100.000000", 1L, null),
                reimburseItem(2L, "FUEL", "200.000000", 1L, 88L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("300.000000"), 88L);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService, times(2)).repostCost(costCaptor.capture());
        assertThat(costCaptor.getAllValues())
                .extracting(ProjectCostSaveReqVO::getCostType)
                .containsExactly("EXPENSE", "MACHINE");
    }

    @Test
    void applyPayment_payWithSalary_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPayWithSalary(true);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.applyPayment(REIMBURSE_ID,
                new BigDecimal("400.000000"), 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        PAYMENT_REIMBURSE_PAY_WITH_SALARY.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void applyPayment_nonPositive_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.applyPayment(REIMBURSE_ID,
                BigDecimal.ZERO, 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_AMOUNT_INVALID.getCode());
    }

    @Test
    void reversePayment_paidToApproved_restoresPaidAmount() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.PAID.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setPaidAmount(new BigDecimal("1000.000000"));
        reimburse.setPaymentId(88L);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.reversePayment(REIMBURSE_ID, new BigDecimal("400.000000"), 88L);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reimburseMapper).update(isNull(), captor.capture());
        assertThat(captor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> value instanceof BigDecimal amount
                        && amount.compareTo(new BigDecimal("600.000000")) == 0)
                .contains(ReimburseStatusEnum.APPROVED.getStatus());
        // 未付清时不能误清 payment_id
        assertThat(captor.getValue().getSqlSet()).doesNotContain("payment_id");
    }

    @Test
    void createReimburse_payWithSalaryItemProjectOptional_allowed() {
        ErpWorkerDO worker = ErpWorkerDO.builder()
                .id(WORKER_ID)
                .name("张三")
                .build();
        when(workerService.getWorkerList(any())).thenReturn(List.of(worker));
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = buildSaveReqVO(true);
        reqVO.setItems(List.of(item("WORKER_TRAVEL", "100.00", WORKER_ID, null)));

        reimburseService.createReimburse(reqVO);

        ArgumentCaptor<ErpFinReimburseItemDO> captor =
                ArgumentCaptor.forClass(ErpFinReimburseItemDO.class);
        verify(reimburseItemMapper).insert(captor.capture());
        assertThat(captor.getValue().getProjectId()).isNull();
        assertThat(captor.getValue().getWorkerId()).isEqualTo(WORKER_ID);
    }

    @Test
    void approveReimburse_nonZeroLoanOffset_rejectedBecauseLoanRetired() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "50.00")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_LOAN_OFFSET_INVALID.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void applyPayment_fullyOffsetPaid_rejected() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.PAID.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("300.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        reimburse.setPaidAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.applyPayment(REIMBURSE_ID,
                new BigDecimal("1.000000"), 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_NOT_PAYABLE.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void approveReimburse_lockedStatusChanged_throwsBeforeCost() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_APPROVE_FAIL_STATUS.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void applyPayment_withLoanOffset_exceedPayable_throws() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        reimburse.setPaidAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        // 可付 700，800 必须拒绝
        assertThatThrownBy(() -> reimburseService.applyPayment(REIMBURSE_ID,
                new BigDecimal("800.000000"), 88L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ITEM_EXCEED_PAYABLE.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void applyPayment_withLoanOffset_paysPayableAndSetsPaid() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        reimburse.setPaidAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("700.000000"), 88L);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        // 第一次更新报销已付金额，第二次由 settleOnPaid 抢占 settled_time
        verify(reimburseMapper, times(2)).update(isNull(), captor.capture());
        assertThat(captor.getAllValues()).anySatisfy(wrapper -> {
            assertThat(wrapper.getParamNameValuePairs().values())
                    .anyMatch(value -> value instanceof BigDecimal amount
                            && amount.compareTo(new BigDecimal("700")) == 0)
                    .contains(ReimburseStatusEnum.PAID.getStatus());
        });
    }

    @Test
    void reversePayment_withLoanOffset_usesPayableForStatus() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.PAID.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        reimburse.setPaidAmount(new BigDecimal("700.000000"));
        reimburse.setPaymentId(88L);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.reversePayment(REIMBURSE_ID, new BigDecimal("200.000000"), 88L);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reimburseMapper).update(isNull(), captor.capture());
        assertThat(captor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> value instanceof BigDecimal amount
                        && amount.compareTo(new BigDecimal("500.000000")) == 0)
                .contains(ReimburseStatusEnum.APPROVED.getStatus());
        assertThat(captor.getValue().getSqlSet()).doesNotContain("payment_id");
    }

    @Test
    void reversePayment_toZero_clearsPaymentId() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("1000.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("1000.000000"));
        reimburse.setPaidAmount(new BigDecimal("500.000000"));
        reimburse.setPaymentId(99L);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.reversePayment(REIMBURSE_ID, new BigDecimal("500.000000"), 88L);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reimburseMapper).update(isNull(), captor.capture());
        assertThat(captor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> value instanceof BigDecimal amount
                        && amount.compareTo(BigDecimal.ZERO) == 0)
                .contains(ReimburseStatusEnum.APPROVED.getStatus());
        // 必须显式 SET payment_id=NULL，否则 MyBatis-Plus NOT_NULL 策略会保留失效付款单号
        assertThat(captor.getValue().getSqlSet()).contains("payment_id");
        assertThat(captor.getValue().getSqlSet()).contains("paid_amount");
    }

    @Test
    void voidReimburse_fullOffsetPaid_allowed() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.PAID.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("300.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("300.000000"));
        reimburse.setPaidAmount(BigDecimal.ZERO);
        reimburse.setSettledTime(LocalDateTime.now());
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.voidReimburse(REIMBURSE_ID);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.REIMBURSE, REIMBURSE_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("VOID"), eq(ReimburseStatusEnum.PAID.getStatus()),
                eq(ReimburseStatusEnum.VOIDED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void voidReimburse_lockedPaid_doesNotReverse() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPaidAmount(new BigDecimal("100.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);

        assertThatThrownBy(() -> reimburseService.voidReimburse(REIMBURSE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_VOID_FAIL_PAID.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    // ========== 批量审批 ==========

    @Test
    void batchApproveReimburse_crossApplicant_success() {
        ErpFinReimburseDO first = reimburseDraft(new BigDecimal("300.000000"));
        ErpFinReimburseDO second = reimburseDraft(new BigDecimal("200.000000"));
        second.setId(REIMBURSE_ID + 1);
        second.setNo("BX20261118000002");
        second.setClaimantType("TEAM");
        second.setClaimantId(22L);
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(first);
        when(reimburseMapper.selectById(REIMBURSE_ID + 1)).thenReturn(second);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(first);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID + 1)).thenReturn(second);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "100.000000", 1L)));
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID + 1))
                .thenReturn(List.of(reimburseItem(2L, "200.000000", 2L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);
        ReimburseBatchApproveReqVO reqVO = new ReimburseBatchApproveReqVO();
        reqVO.setIds(List.of(REIMBURSE_ID, REIMBURSE_ID + 1));

        reimburseService.batchApproveReimburse(reqVO);

        verify(reimburseMapper, times(2)).update(isNull(), any());
        verify(documentEventService, times(2)).record(eq(DocumentBizTypeConstants.REIMBURSE), any(),
                eq("APPROVE"), eq(ReimburseStatusEnum.DRAFT.getStatus()),
                eq(ReimburseStatusEnum.APPROVED.getStatus()), isNull(), eq("批量审批"), isNull());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void batchApproveReimburse_ignoresRetiredDraftLoanOffsetColumn() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        reimburse.setLoanOffsetAmount(new BigDecimal("100.000000"));
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "300.000000", 1L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);
        ReimburseBatchApproveReqVO reqVO = new ReimburseBatchApproveReqVO();
        reqVO.setIds(List.of(REIMBURSE_ID));

        reimburseService.batchApproveReimburse(reqVO);

        verify(reimburseMapper).update(isNull(), any());
    }

    @Test
    void batchApproveReimburse_nonDraft_throws() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("300.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(approved);
        ReimburseBatchApproveReqVO reqVO = new ReimburseBatchApproveReqVO();
        reqVO.setIds(List.of(REIMBURSE_ID));

        assertThatThrownBy(() -> reimburseService.batchApproveReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_BATCH_APPROVE_STATUS.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void batchApproveReimburse_machineIncludedFuelWithoutOverride_throwsConflict() {
        ErpFinReimburseDO draft = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(draft);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(draft);
        ErpFinReimburseItemDO fuelItem = reimburseItem(1L, "MACHINE_FUEL",
                "300.000000", 1L);
        fuelItem.setMachineId(88L);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(fuelItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));
        ReimburseBatchApproveReqVO reqVO = new ReimburseBatchApproveReqVO();
        reqVO.setIds(List.of(REIMBURSE_ID));

        assertThatThrownBy(() -> reimburseService.batchApproveReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void createReimburse_fuelAliasWithIncludedMachineWithoutOverride_throwsConflict() {
        ReimburseSaveReqVO reqVO = buildSaveReqVO(false);
        ReimburseItemSaveReqVO fuelItem = item("FUEL", "100.00", null, null);
        fuelItem.setMachineId(88L);
        reqVO.setItems(List.of(fuelItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));

        assertThatThrownBy(() -> reimburseService.createReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT.getCode());
        verifyNoInteractions(reimburseMapper, reimburseItemMapper);
    }

    @Test
    void approveReimburse_repairAliasWithIncludedMachineWithoutOverride_throwsConflict() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("300.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        ErpFinReimburseItemDO repairItem = reimburseItem(1L, "REPAIR", "300.000000", 1L);
        repairItem.setMachineId(88L);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(repairItem));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", false, true)));

        assertThatThrownBy(() -> reimburseService.approveReimburse(approveReq("300.00", "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
        verifyNoInteractions(projectCostService);
    }

    @Test
    void createReimburse_purchaseAdvance_ignoresPurchaseInLinksAndWritesMaterialCostOnPay() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000002");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantName("王五");
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("PURCHASE_ADVANCE");
        reqVO.setSummary("现场零星五金采购");
        reqVO.setAmount(new BigDecimal("180.00"));
        reqVO.setPurchaseInIds(List.of(88L));

        Long id = reimburseService.createReimburse(reqVO);

        assertThat(id).isEqualTo(REIMBURSE_ID);
        verifyNoInteractions(purchaseAdvanceService);

        // 审批并付款后按 MATERIAL 计入项目成本
        ErpFinReimburseDO draft = reimburseDraft(new BigDecimal("180.000000"));
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("180.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("180.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(draft, approved);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "PURCHASE_ADVANCE", "180.000000", 1L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.approveReimburse(approveReq("180.00", "0"));
        reimburseService.applyPayment(REIMBURSE_ID, new BigDecimal("180.000000"), 88L);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).repostCost(costCaptor.capture());
        assertThat(costCaptor.getValue().getCostType()).isEqualTo("MATERIAL");
        assertThat(costCaptor.getValue().getAmount()).isEqualByComparingTo("180.000000");
    }

    @Test
    void returnReimburseFromUpstream_regularPayable_throws() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("180.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setPayWithSalary(false);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(approved);

        assertThatThrownBy(() -> reimburseService.returnReimburseFromUpstream(REIMBURSE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE.getCode());
        verify(reimburseMapper, never()).update(isNull(), any());
    }

    @Test
    void returnReimburseFromUpstream_payWithSalary_allowsAndWithReasonRecordsComment() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("180.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setPayWithSalary(true);
        approved.setApprovedAmount(new BigDecimal("180.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(approved);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.returnReimburseFromUpstream(REIMBURSE_ID);
        reimburseService.returnReimburse(REIMBURSE_ID, "发票不清");

        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("RETURN"), eq(ReimburseStatusEnum.APPROVED.getStatus()),
                eq(ReimburseStatusEnum.DRAFT.getStatus()), isNull(), eq("发票不清"), isNull());
    }

    // ========== 构造辅助 ==========

    private static ReimburseAttachmentSaveReqVO attachmentReq(String fileUrl) {
        ReimburseAttachmentSaveReqVO reqVO = new ReimburseAttachmentSaveReqVO();
        reqVO.setFileId(9L);
        reqVO.setFileUrl(fileUrl);
        reqVO.setFileName("pay.png");
        reqVO.setFileSize(1024L);
        return reqVO;
    }

    // ========== V52 快捷报销 / 采购垫付联动 / 批量核销 ==========

    @Test
    void createReimburse_quickEntry_autoCreatesItemAndProofAttachment() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantName("李四");
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("FUEL");
        reqVO.setSummary("工程车加油");
        reqVO.setAmount(new BigDecimal("200.00"));
        reqVO.setOriginalPayChannel("WECHAT");
        reqVO.setProofImages(List.of("https://example.com/fuel.png"));

        Long id = reimburseService.createReimburse(reqVO);

        assertThat(id).isEqualTo(REIMBURSE_ID);
        ArgumentCaptor<ErpFinReimburseDO> headerCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseDO.class);
        verify(reimburseMapper).insert(headerCaptor.capture());
        ErpFinReimburseDO header = headerCaptor.getValue();
        assertThat(header.getClaimantType()).isEqualTo("OTHER");
        assertThat(header.getClaimantId()).isNull();
        assertThat(header.getClaimantName()).isEqualTo("李四");
        assertThat(header.getExpenseCategory()).isEqualTo("FUEL");
        assertThat(header.getReimburseDate()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(header.getTotalAmount()).isEqualByComparingTo("200.000000");
        ArgumentCaptor<ErpFinReimburseItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseItemDO.class);
        verify(reimburseItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getExpenseCategory()).isEqualTo("FUEL");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("200.000000");
        ArgumentCaptor<List<DocumentAttachmentCreateReq>> attachmentCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(documentAttachmentService).appendAll(
                eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID), attachmentCaptor.capture());
        assertThat(attachmentCaptor.getValue()).singleElement()
                .satisfies(att -> assertThat(att.fileUrl()).isEqualTo("https://example.com/fuel.png"));
    }

    @Test
    void createReimburse_quickEntryWithMachineIdAndOverride_persistsMachineFields() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantName("李四");
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("FUEL");
        reqVO.setMachineId(88L);
        reqVO.setAllowIncludedOverride(true);
        reqVO.setSummary("挖掘机加油");
        reqVO.setRemark("租赁合同约定油费另计");
        reqVO.setAmount(new BigDecimal("200.00"));

        Long id = reimburseService.createReimburse(reqVO);

        assertThat(id).isEqualTo(REIMBURSE_ID);
        ArgumentCaptor<ErpFinReimburseItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseItemDO.class);
        verify(reimburseItemMapper).insert(itemCaptor.capture());
        ErpFinReimburseItemDO savedItem = itemCaptor.getValue();
        assertThat(savedItem.getMachineId()).isEqualTo(88L);
        assertThat(savedItem.getAllowIncludedOverride()).isTrue();
        assertThat(savedItem.getRemark()).isEqualTo("租赁合同约定油费另计");
    }

    @Test
    void createReimburse_quickEntryWithIncludedMachineWithoutOverride_throwsConflict() {
        when(machineService.getMachineList(any())).thenReturn(List.of(
                machine(88L, "挖掘机", true, false)));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantName("李四");
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("FUEL");
        reqVO.setMachineId(88L);
        reqVO.setSummary("挖掘机加油");
        reqVO.setAmount(new BigDecimal("200.00"));

        assertThatThrownBy(() -> reimburseService.createReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT.getCode());
        verifyNoInteractions(reimburseMapper, reimburseItemMapper);
    }

    @Test
    void createReimburse_workerClaimantNameMismatch_throws() {
        when(workerService.validateWorkerExists(WORKER_ID)).thenReturn(
                ErpWorkerDO.builder().id(WORKER_ID).name("张三").build());
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("WORKER");
        reqVO.setClaimantId(WORKER_ID);
        reqVO.setClaimantName("李四");
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("TRAVEL");
        reqVO.setSummary("返程车费");
        reqVO.setAmount(new BigDecimal("120.00"));

        assertThatThrownBy(() -> reimburseService.createReimburse(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REIMBURSE_CLAIMANT_NAME_MISMATCH.getCode());
        verifyNoInteractions(reimburseMapper, reimburseItemMapper);
    }

    @Test
    void createReimburse_workerClaimantBlankName_backfillsArchiveName() {
        when(workerService.validateWorkerExists(WORKER_ID)).thenReturn(
                ErpWorkerDO.builder().id(WORKER_ID).name("张三").build());
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("WORKER");
        reqVO.setClaimantId(WORKER_ID);
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("TRAVEL");
        reqVO.setSummary("返程车费");
        reqVO.setAmount(new BigDecimal("120.00"));

        reimburseService.createReimburse(reqVO);

        ArgumentCaptor<ErpFinReimburseDO> headerCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseDO.class);
        verify(reimburseMapper).insert(headerCaptor.capture());
        assertThat(headerCaptor.getValue().getClaimantName()).isEqualTo("张三");
        assertThat(headerCaptor.getValue().getClaimantId()).isEqualTo(WORKER_ID);
        ArgumentCaptor<ErpFinReimburseItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseItemDO.class);
        verify(reimburseItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getWorkerId()).isEqualTo(WORKER_ID);
    }

    @Test
    void createReimburse_otherClaimantIdZero_ignoresNonPositiveId() {
        when(noRedisDAO.generate(anyString())).thenReturn("BX20261118000001");
        doAnswer(invocation -> {
            ErpFinReimburseDO reimburse = invocation.getArgument(0);
            reimburse.setId(REIMBURSE_ID);
            return 1;
        }).when(reimburseMapper).insert(any(ErpFinReimburseDO.class));
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantId(0L);
        reqVO.setClaimantName("外部人员");
        reqVO.setProjectId(1L);
        reqVO.setExpenseDate(LocalDate.of(2026, 11, 10));
        reqVO.setExpenseCategory("MEAL");
        reqVO.setSummary("临时用餐");
        reqVO.setAmount(new BigDecimal("50.00"));

        reimburseService.createReimburse(reqVO);

        ArgumentCaptor<ErpFinReimburseDO> headerCaptor =
                ArgumentCaptor.forClass(ErpFinReimburseDO.class);
        verify(reimburseMapper).insert(headerCaptor.capture());
        ErpFinReimburseDO header = headerCaptor.getValue();
        assertThat(header.getClaimantType()).isEqualTo("OTHER");
        assertThat(header.getClaimantId()).isNull();
        assertThat(header.getClaimantId()).isNull();
        assertThat(header.getClaimantName()).isEqualTo("外部人员");
        verifyNoInteractions(workerService, teamService, adminUserService);
    }

    @Test
    void approveReimburse_linkedPurchaseIn_delegatesValidationAndSkipsProjectCost() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("800.000000"));
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "800.000000", 1L)));
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);

        reimburseService.approveReimburse(approveReq("800.00", "0"));

        verify(purchaseAdvanceService).validateAvailabilityForApproval(
                REIMBURSE_ID, new BigDecimal("800.000000"));
        verifyNoInteractions(projectCostService);
    }

    @Test
    void batchSettle_account_writesPurchaseInAndNoProjectCost() {
        ErpFinReimburseDO draft = reimburseDraft(new BigDecimal("800.000000"));
        draft.setClaimantType("WORKER");
        draft.setClaimantId(WORKER_ID);
        draft.setClaimantName("张三");
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(draft);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID))
                .thenReturn(List.of(reimburseItem(1L, "800.000000", 1L)));
        when(purchaseAdvanceService.settleLinksIfPresent(any())).thenReturn(true);
        when(reimburseMapper.update(any(), any())).thenReturn(1);
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("800.000000"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("800.000000"));
        ErpFinReimburseDO paid = reimburseDraft(new BigDecimal("800.000000"));
        paid.setStatus(ReimburseStatusEnum.PAID.getStatus());
        paid.setApprovedAmount(new BigDecimal("800.000000"));
        paid.setPaidAmount(new BigDecimal("800.000000"));
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(approved, paid);
        ReimburseBatchSettleReqVO settleReqVO = new ReimburseBatchSettleReqVO();
        settleReqVO.setIds(List.of(REIMBURSE_ID));
        settleReqVO.setSettlementMode("ACCOUNT");
        settleReqVO.setAccountId(9L);
        settleReqVO.setSettleDate(LocalDate.of(2026, 11, 20));

        reimburseService.batchSettleReimburse(settleReqVO);

        verify(purchaseAdvanceService).settleLinksIfPresent(any(ErpFinReimburseDO.class));
        ArgumentCaptor<cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO>
                paymentCaptor = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO.class);
        verify(paymentService).createAndPostPayment(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getAccountId()).isEqualTo(9L);
        assertThat(paymentCaptor.getValue().getPaymentType()).isEqualTo("REIMBURSE");
        assertThat(paymentCaptor.getValue().getItems()).hasSize(1);
        assertThat(paymentCaptor.getValue().getItems().get(0).getAmount())
                .isEqualByComparingTo("800.000000");
        verifyNoInteractions(projectCostService);
    }

    @Test
    void unsettle_linkedPurchaseIn_revertsPurchaseInWithoutCost() {
        ErpFinReimburseDO paid = reimburseDraft(new BigDecimal("800.000000"));
        paid.setStatus(ReimburseStatusEnum.PAID.getStatus());
        paid.setApprovedAmount(new BigDecimal("800.000000"));
        paid.setPaidAmount(BigDecimal.ZERO);
        paid.setSettledTime(LocalDateTime.now());
        paid.setClaimantType("WORKER");
        paid.setClaimantId(WORKER_ID);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(paid);
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(paid);
        when(purchaseAdvanceService.hasLinks(REIMBURSE_ID)).thenReturn(true);
        when(reimburseMapper.update(any(), any())).thenReturn(1);

        reimburseService.unsettleReimburse(REIMBURSE_ID);

        verify(purchaseAdvanceService).revertLinks(paid);
        verify(projectCostService, never()).reverseCost(anyString(), any());
    }

    @Test
    void getReimburseTree_groupsByProjectAndClaimantWithUnassignedPublicCosts() {
        ErpProjectDO p1 = new ErpProjectDO();
        p1.setId(1L);
        p1.setName("一号项目");
        ErpProjectDO p2 = new ErpProjectDO();
        p2.setId(2L);
        p2.setName("二号项目");
        when(projectService.getProjectSimpleList()).thenReturn(List.of(p1, p2));

        ErpFinReimburseDO r1 = ErpFinReimburseDO.builder()
                .id(1L).projectId(1L).claimantName("张三").totalAmount(new BigDecimal("100.00")).build();
        ErpFinReimburseDO r2 = ErpFinReimburseDO.builder()
                .id(2L).projectId(1L).claimantName("张三").totalAmount(new BigDecimal("50.50")).build();
        ErpFinReimburseDO r3 = ErpFinReimburseDO.builder()
                .id(3L).projectId(1L).claimantType("WORKER").claimantId(WORKER_ID)
                .totalAmount(new BigDecimal("200.00")).build();
        ErpFinReimburseDO r4 = ErpFinReimburseDO.builder()
                .id(4L).projectId(null).claimantName("王五").totalAmount(new BigDecimal("80.00")).build();
        when(reimburseMapper.selectListForTree()).thenReturn(List.of(r1, r2, r3, r4));
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection()))
                .thenReturn(List.of(archiveRow(WORKER_ID, "李四")));

        List<ReimburseTreeRespVO> tree = reimburseService.getReimburseTree();
        assertThat(tree).hasSize(3);
        ReimburseTreeRespVO node1 = tree.get(0);
        assertThat(node1.getProjectId()).isEqualTo(1L);
        assertThat(node1.getCount()).isEqualTo(3L);
        assertThat(node1.getTotalAmount()).isEqualByComparingTo("350.50");
        assertThat(node1.getChildren()).hasSize(2);
        assertThat(node1.getChildren().get(0).getClaimantName()).isEqualTo("张三");
        assertThat(node1.getChildren().get(0).getCount()).isEqualTo(2L);
        assertThat(node1.getChildren().get(1).getClaimantName()).isEqualTo("李四");

        ReimburseTreeRespVO node2 = tree.get(1);
        assertThat(node2.getProjectId()).isEqualTo(2L);
        assertThat(node2.getCount()).isEqualTo(0L);

        ReimburseTreeRespVO pubNode = tree.get(2);
        assertThat(pubNode.getUnassignedProject()).isTrue();
        assertThat(pubNode.getProjectName()).isEqualTo("公司公共费用");
        assertThat(pubNode.getCount()).isEqualTo(1L);
        assertThat(pubNode.getTotalAmount()).isEqualByComparingTo("80.00");
    }

    @Test
    void getReimburseTree_archiveRenameAndDuplicateNames_usesCurrentNameAndStableIdentity() {
        ErpProjectDO project = new ErpProjectDO();
        project.setId(1L);
        project.setName("一号项目");
        when(projectService.getProjectSimpleList()).thenReturn(List.of(project));

        ErpFinReimburseDO first = ErpFinReimburseDO.builder()
                .id(1L).projectId(1L)
                .claimantType("WORKER").claimantId(11L).claimantName("张三")
                .totalAmount(new BigDecimal("100.00")).build();
        ErpFinReimburseDO sameWorkerAfterRename = ErpFinReimburseDO.builder()
                .id(2L).projectId(1L)
                .claimantType("WORKER").claimantId(11L).claimantName("张三丰")
                .totalAmount(new BigDecimal("50.00")).build();
        ErpFinReimburseDO sameNameDifferentWorker = ErpFinReimburseDO.builder()
                .id(3L).projectId(1L)
                .claimantType("WORKER").claimantId(12L).claimantName("王五")
                .totalAmount(new BigDecimal("80.00")).build();
        when(reimburseMapper.selectListForTree())
                .thenReturn(List.of(first, sameWorkerAfterRename, sameNameDifferentWorker));
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(11L, "王五"), archiveRow(12L, "王五")));

        List<ReimburseTreeRespVO> tree = reimburseService.getReimburseTree();

        List<ReimburseTreeRespVO.ClaimantNode> claimants = tree.get(0).getChildren();
        assertThat(claimants).hasSize(2);
        assertThat(claimants.get(0).getClaimantName()).isEqualTo("王五");
        assertThat(claimants.get(0).getClaimantType()).isEqualTo("WORKER");
        assertThat(claimants.get(0).getClaimantId()).isEqualTo(11L);
        assertThat(claimants.get(0).getCount()).isEqualTo(2L);
        assertThat(claimants.get(1).getClaimantName()).isEqualTo("王五");
        assertThat(claimants.get(1).getClaimantId()).isEqualTo(12L);
        assertThat(claimants.get(1).getCount()).isEqualTo(1L);
    }

    @Test
    void returnReimburse_approvedUnpaid_revertsToDraftAndReverses() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("200.00"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("200.00"));
        approved.setPayrollId(null);
        approved.setPaymentId(null);
        approved.setPaidAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(approved);
        when(reimburseMapper.update(isNull(), any())).thenReturn(1);
        when(purchaseAdvanceService.hasLinks(REIMBURSE_ID)).thenReturn(false);

        reimburseService.returnReimburse(REIMBURSE_ID);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.REIMBURSE, REIMBURSE_ID);
        verify(reimburseMapper).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                eq("RETURN"), eq(ReimburseStatusEnum.APPROVED.getStatus()),
                eq(ReimburseStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    private static ReimburseSaveReqVO buildSaveReqVO(boolean payWithSalary) {
        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setClaimantType("WORKER");
        reqVO.setClaimantId(WORKER_ID);
        reqVO.setProjectId(1L);
        reqVO.setReimburseDate(REIMBURSE_DATE);
        reqVO.setPayWithSalary(payWithSalary);
        return reqVO;
    }

    private static ReimburseItemSaveReqVO item(String category, String amount, Long workerId, Long projectId) {
        ReimburseItemSaveReqVO reqVO = new ReimburseItemSaveReqVO();
        reqVO.setExpenseCategory(category);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setWorkerId(workerId);
        reqVO.setProjectId(projectId);
        return reqVO;
    }

    private static ReimburseApproveReqVO approveReq(String approvedAmount, String loanOffsetAmount) {
        ReimburseApproveReqVO reqVO = new ReimburseApproveReqVO();
        reqVO.setId(REIMBURSE_ID);
        reqVO.setApprovedAmount(new BigDecimal(approvedAmount));
        reqVO.setLoanOffsetAmount(new BigDecimal(loanOffsetAmount));
        reqVO.setComment("同意");
        return reqVO;
    }

    private static ErpFinReimburseDO reimburseDraft(BigDecimal totalAmount) {
        return ErpFinReimburseDO.builder()
                .id(REIMBURSE_ID)
                .no("BX20261118000001")
                .projectId(1L)
                .claimantType("WORKER")
                .claimantId(WORKER_ID)
                .reimburseDate(REIMBURSE_DATE)
                .totalAmount(totalAmount)
                .approvedAmount(BigDecimal.ZERO)
                .loanOffsetAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO)
                .payWithSalary(false)
                .status(ReimburseStatusEnum.DRAFT.getStatus())
                .build();
    }

    private static ErpFinReimburseDO approvedReimburse(Long id, String claimantName) {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("100.00"));
        reimburse.setId(id);
        reimburse.setClaimantName(claimantName);
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setApprovedAmount(new BigDecimal("100.000000"));
        return reimburse;
    }

    private static ErpFinReimburseDO paidReimburse(Long id, String claimantName) {
        ErpFinReimburseDO reimburse = approvedReimburse(id, claimantName);
        reimburse.setStatus(ReimburseStatusEnum.PAID.getStatus());
        reimburse.setPaidAmount(new BigDecimal("100.000000"));
        reimburse.setSettledTime(LocalDateTime.of(2026, 11, 20, 10, 0));
        return reimburse;
    }

    private static ErpArchiveLookupMapper.ArchiveNameRow archiveRow(Long id, String name) {
        return archiveRow(id, name, 0);
    }

    private static ErpArchiveLookupMapper.ArchiveNameRow archiveRow(Long id, String name, int deleted) {
        ErpArchiveLookupMapper.ArchiveNameRow row = new ErpArchiveLookupMapper.ArchiveNameRow();
        row.setId(id);
        row.setName(name);
        row.setDeleted(deleted);
        return row;
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, String amount, Long projectId) {
        return reimburseItem(id, "TRAVEL", amount, projectId);
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, String category, String amount,
                                                       Long projectId) {
        return reimburseItem(id, category, amount, projectId, null);
    }

    private static ErpFinReimburseItemDO reimburseItem(Long id, String category, String amount,
                                                       Long projectId, Long machineId) {
        return ErpFinReimburseItemDO.builder()
                .id(id)
                .reimburseId(REIMBURSE_ID)
                .projectId(projectId)
                .machineId(machineId)
                .costCodeId(0L)
                .expenseCategory(category)
                .amount(new BigDecimal(amount))
                .taxAmount(BigDecimal.ZERO)
                .build();
    }

    private static ErpMachineDO machine(Long id, String name,
                                        boolean fuelIncluded, boolean repairIncluded) {
        return ErpMachineDO.builder()
                .id(id)
                .name(name)
                .fuelIncluded(fuelIncluded)
                .repairIncluded(repairIncluded)
                .build();
    }

    @Test
    void testExtractFileNameFromUrl_presignedAndProxyChineseAndLongNames() {
        String presignedUrl = "http://127.0.0.1:29000/my-workbench/ai-vision/reimburse/20261213/"
                + "2fbe3eb2535a069d124895722f6ab681.jpg"
                + "?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261213T015036Z"
                + "&X-Amz-SignedHeaders=host&X-Amz-Credential=ak_workbench%2F20261213%2Fus-east-1%2Fs3%2Faws4_request"
                + "&X-Amz-Expires=86400&X-Amz-Signature=2b90d9b86126a08783209e6fb11e355c5cb6337d2daaef73f6f8da2f9213019f";
        assertThat(ErpDocumentAttachmentService.extractFileNameFromUrl(presignedUrl))
                .isEqualTo("2fbe3eb2535a069d124895722f6ab681.jpg");

        String proxyUrl = "/admin-api/infra/file/36/get/20261213/%E5%8F%91%E7%A5%A8.jpg";
        assertThat(ErpDocumentAttachmentService.extractFileNameFromUrl(proxyUrl))
                .isEqualTo("发票.jpg");

        String longName = "a".repeat(300) + ".png";
        String normalized = ErpDocumentAttachmentService.normalizeFileName(longName, proxyUrl);
        assertThat(normalized.length()).isEqualTo(255);
        assertThat(normalized).endsWith(".png");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateReimburse_quickModeNonNullFields_noDuplicateSqlSet() {
        ErpFinReimburseDO draft = reimburseDraft(new BigDecimal("100"));
        draft.setClaimantType("OTHER");
        draft.setClaimantId(null);
        draft.setClaimantName("swj");
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(draft);
        when(reimburseMapper.update(any(ErpFinReimburseDO.class), any(LambdaUpdateWrapper.class)))
                .thenReturn(1);
        ErpWorkerDO worker = new ErpWorkerDO();
        worker.setId(WORKER_ID);
        worker.setName("史文俊");
        when(workerService.validateWorkerExists(WORKER_ID)).thenReturn(worker);

        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setId(REIMBURSE_ID);
        reqVO.setProjectId(1L);
        reqVO.setClaimantType("WORKER");
        reqVO.setClaimantId(WORKER_ID);
        reqVO.setClaimantName("史文俊");
        reqVO.setExpenseDate(REIMBURSE_DATE);
        reqVO.setReimburseDate(REIMBURSE_DATE);
        reqVO.setExpenseCategory("TRAVEL");
        reqVO.setSummary("晚饭");
        reqVO.setOriginalPayChannel("WECHAT");
        reqVO.setAmount(new BigDecimal("100.00"));
        reqVO.setProofImages(List.of("/admin-api/infra/file/36/get/20261213/a.jpg"));
        reqVO.setRemark("备注");
        reqVO.setPayWithSalary(false);

        reimburseService.updateReimburse(reqVO);

        ArgumentCaptor<ErpFinReimburseDO> entityCaptor = ArgumentCaptor.forClass(ErpFinReimburseDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reimburseMapper).update(entityCaptor.capture(), wrapperCaptor.capture());

        ErpFinReimburseDO updateObj = entityCaptor.getValue();
        assertThat(updateObj.getClaimantType()).isEqualTo("WORKER");
        assertThat(updateObj.getClaimantId()).isEqualTo(WORKER_ID);
        assertThat(updateObj.getClaimantName()).isEqualTo("史文俊");
        assertThat(updateObj.getSummary()).isEqualTo("晚饭");
        assertThat(updateObj.getOriginalPayChannel()).isEqualTo("WECHAT");
        assertThat(updateObj.getRemark()).isEqualTo("备注");
        assertThat(wrapperCaptor.getValue().getSqlSet()).isNullOrEmpty();
        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                argThat(list -> list.size() == 1 && list.get(0).fileUrl().contains("/20261213/a.jpg")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateReimburse_clearNullableFields_setsNullOnlyForNullEntityFields() {
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburseDraft(new BigDecimal("100")));
        when(reimburseMapper.update(any(ErpFinReimburseDO.class), any(LambdaUpdateWrapper.class)))
                .thenReturn(1);

        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setId(REIMBURSE_ID);
        reqVO.setProjectId(null);
        reqVO.setClaimantType("OTHER");
        reqVO.setClaimantId(null);
        reqVO.setClaimantName("swj");
        reqVO.setExpenseDate(REIMBURSE_DATE);
        reqVO.setReimburseDate(REIMBURSE_DATE);
        reqVO.setExpenseCategory("TRAVEL");
        reqVO.setSummary("晚饭");
        reqVO.setOriginalPayChannel(null);
        reqVO.setAmount(new BigDecimal("100.00"));
        reqVO.setProofImages(List.of());
        reqVO.setRemark(null);
        reqVO.setPayWithSalary(false);

        reimburseService.updateReimburse(reqVO);

        ArgumentCaptor<LambdaUpdateWrapper<ErpFinReimburseDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reimburseMapper).update(any(ErpFinReimburseDO.class), wrapperCaptor.capture());

        String sqlSet = wrapperCaptor.getValue().getSqlSet();
        assertThat(sqlSet).contains("project_id=", "claimant_id=", "original_pay_channel=", "remark=");
        assertThat(sqlSet).doesNotContain("summary=", "proof_images=");
        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.REIMBURSE), eq(REIMBURSE_ID),
                argThat(List::isEmpty));
    }

    @Test
    void getReimburseTree_withStatusFilter_usesFilteredMapperAndReflectsOnlyMatchingRows() {
        ErpProjectDO p1 = new ErpProjectDO();
        p1.setId(1L);
        p1.setName("一号项目");
        when(projectService.getProjectSimpleList()).thenReturn(List.of(p1));

        ErpFinReimburseDO draft = ErpFinReimburseDO.builder()
                .id(10L).projectId(1L).claimantName("胡永斌").totalAmount(new BigDecimal("230.00")).build();
        ReimburseTreeReqVO filter = new ReimburseTreeReqVO();
        filter.setStatus(ReimburseStatusEnum.DRAFT.getStatus());
        when(reimburseMapper.selectListForTree(filter)).thenReturn(List.of(draft));

        List<ReimburseTreeRespVO> tree = reimburseService.getReimburseTree(filter);
        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).getCount()).isEqualTo(1L);
        assertThat(tree.get(0).getChildren().get(0).getClaimantName()).isEqualTo("胡永斌");
    }

    @Test
    void getReimbursePage_approvedWithDraftPayment_fillsPendingPaymentFields() {
        ErpFinReimburseDO approved = reimburseDraft(new BigDecimal("230.00"));
        approved.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        approved.setApprovedAmount(new BigDecimal("230.00"));
        approved.setClaimantName("胡永斌");
        when(reimburseMapper.selectPage(any(ReimbursePageReqVO.class),
                any(ErpFinReimburseMapper.ClaimantSearch.class)))
                .thenReturn(new PageResult<>(List.of(approved), 1L));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(purchaseAdvanceService.buildPurchaseInRespVOMap(any())).thenReturn(Map.of());
        when(paymentReservationQuery.getPendingReservations(
                eq(DocumentBizTypeConstants.REIMBURSE), eq(Set.of(REIMBURSE_ID))))
                .thenReturn(Map.of(REIMBURSE_ID, new PendingPaymentReservation(
                        new BigDecimal("230.00"), new BigDecimal("230.00"),
                        List.of("FK20261214000001"))));

        PageResult<ReimburseRespVO> page = reimburseService.getReimbursePage(new ReimbursePageReqVO());
        assertThat(page.getList()).hasSize(1);
        ReimburseRespVO vo = page.getList().get(0);
        assertThat(vo.getPendingPaymentAmount()).isEqualByComparingTo("230.000000");
        assertThat(vo.getPendingPaymentNos()).containsExactly("FK20261214000001");
    }

    @Test
    void getReimburse_archiveRename_usesCurrentClaimantName() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("230.00"));
        reimburse.setClaimantType("WORKER");
        reimburse.setClaimantId(WORKER_ID);
        reimburse.setClaimantName("张三");
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of());
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection()))
                .thenReturn(List.of(archiveRow(WORKER_ID, "张三丰")));

        ReimburseRespVO result = reimburseService.getReimburse(REIMBURSE_ID);

        assertThat(result.getClaimantName()).isEqualTo("张三丰");
        assertThat(result.getApplicantName()).isEqualTo("张三丰");
    }

    @Test
    void getReimburse_deletedEmployee_usesLastArchiveNickname() {
        ErpFinReimburseDO reimburse = reimburseDraft(new BigDecimal("230.00"));
        reimburse.setClaimantType("EMPLOYEE");
        reimburse.setClaimantId(3L);
        reimburse.setClaimantName("旧昵称");
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(reimburse);
        when(reimburseItemMapper.selectListByReimburseId(REIMBURSE_ID)).thenReturn(List.of());
        when(archiveLookupMapper.selectSystemUsersIncludingDeleted(anyCollection()))
                .thenReturn(List.of(archiveRow(3L, "最后昵称", 1)));

        ReimburseRespVO result = reimburseService.getReimburse(REIMBURSE_ID);

        assertThat(result.getClaimantName()).isEqualTo("最后昵称");
        assertThat(result.getApplicantName()).isEqualTo("最后昵称");
    }

    @Test
    void getReimbursePage_claimantName_resolvesArchiveIdsIncludingDeleted() {
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setClaimantName(" 张 ");
        when(archiveLookupMapper.selectWorkerIdsByNameLikeIncludingDeleted("张"))
                .thenReturn(List.of(11L));
        when(archiveLookupMapper.selectTeamIdsByNameLikeIncludingDeleted("张"))
                .thenReturn(List.of(21L));
        when(archiveLookupMapper.selectSystemUserIdsByNicknameLikeIncludingDeleted("张"))
                .thenReturn(List.of(31L));
        when(reimburseMapper.selectPage(eq(reqVO), any(ErpFinReimburseMapper.ClaimantSearch.class)))
                .thenReturn(new PageResult<ErpFinReimburseDO>(List.of(), 0L));

        reimburseService.getReimbursePage(reqVO);

        ArgumentCaptor<ErpFinReimburseMapper.ClaimantSearch> captor =
                ArgumentCaptor.forClass(ErpFinReimburseMapper.ClaimantSearch.class);
        verify(reimburseMapper).selectPage(eq(reqVO), captor.capture());
        assertThat(captor.getValue().workerIds()).containsExactly(11L);
        assertThat(captor.getValue().teamIds()).containsExactly(21L);
        assertThat(captor.getValue().employeeIds()).containsExactly(31L);
        assertThat(captor.getValue().overflow()).isFalse();
    }

    @Test
    void getReimbursePage_claimantNameOverLimit_usesOverflowExistsSearch() {
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setClaimantName("张");
        when(archiveLookupMapper.selectWorkerIdsByNameLikeIncludingDeleted("张"))
                .thenReturn(java.util.Collections.nCopies(2001, 11L));
        when(reimburseMapper.selectPage(eq(reqVO), any(ErpFinReimburseMapper.ClaimantSearch.class)))
                .thenReturn(new PageResult<ErpFinReimburseDO>(List.of(), 0L));

        reimburseService.getReimbursePage(reqVO);

        ArgumentCaptor<ErpFinReimburseMapper.ClaimantSearch> captor =
                ArgumentCaptor.forClass(ErpFinReimburseMapper.ClaimantSearch.class);
        verify(reimburseMapper).selectPage(eq(reqVO), captor.capture());
        assertThat(captor.getValue().overflow()).isTrue();
        assertThat(captor.getValue().workerIds()).isEmpty();
    }

    @Test
    void sameClaimant_sameWorkerIdAfterRename_returnsTrue() {
        ErpFinReimburseDO first = reimburseDraft(new BigDecimal("100.00"));
        first.setClaimantName("张三");
        ErpFinReimburseDO renamed = reimburseDraft(new BigDecimal("200.00"));
        renamed.setClaimantName("张三丰");

        assertThat(ErpFinReimburseServiceImpl.sameClaimant(first, renamed)).isTrue();
    }

    @Test
    void buildPageQuery_claimantName_onlyMatchesCurrentArchiveIdsAndFreeTextRows() {
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setClaimantName("新名字");
        ErpFinReimburseMapper.ClaimantSearch search =
                new ErpFinReimburseMapper.ClaimantSearch(List.of(11L), List.of(), List.of(), false);

        var wrapper = ErpFinReimburseMapper.buildPageQuery(reqVO, search);

        assertThat(wrapper.getSqlSegment())
                .contains("claimant_type")
                .contains("claimant_id")
                .contains("claimant_id IS NULL")
                .contains("claimant_name");
        assertThat(wrapper.getParamNameValuePairs().values())
                .anySatisfy(value -> assertThat(value).isEqualTo("%新名字%"));
    }

    @Test
    void buildPageQuery_claimantNameOverflow_neverFallsBackToStoredIdRowName() {
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setClaimantName("张");
        ErpFinReimburseMapper.ClaimantSearch search =
                new ErpFinReimburseMapper.ClaimantSearch(
                        List.of(), List.of(), List.of(), true);

        String sql = ErpFinReimburseMapper.buildPageQuery(reqVO, search).getSqlSegment();

        assertThat(sql)
                .contains("EXISTS")
                .contains("erp_worker")
                .contains("erp_team")
                .contains("system_users")
                .contains("claimant_id IS NULL");
    }

    @Test
    void buildPageQuery_claimantNameExact_appliesOnlyToFreeTextRows() {
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setClaimantNameExact("外部人员");

        String sql = ErpFinReimburseMapper.buildPageQuery(
                reqVO, ErpFinReimburseMapper.ClaimantSearch.empty()).getSqlSegment();

        assertThat(sql)
                .contains("claimant_id IS NULL")
                .contains("claimant_name =");
    }

    @Test
    void batchSettle_sameWorkerAfterRename_succeeds() {
        long secondId = REIMBURSE_ID + 1;
        ErpFinReimburseDO first = approvedReimburse(REIMBURSE_ID, "张三");
        ErpFinReimburseDO second = approvedReimburse(secondId, "张三丰");
        ErpFinReimburseDO firstPaid = paidReimburse(REIMBURSE_ID, "张三");
        ErpFinReimburseDO secondPaid = paidReimburse(secondId, "张三丰");
        when(reimburseMapper.selectByIdForUpdate(REIMBURSE_ID)).thenReturn(first);
        when(reimburseMapper.selectByIdForUpdate(secondId)).thenReturn(second);
        when(reimburseMapper.selectById(REIMBURSE_ID)).thenReturn(first, firstPaid);
        when(reimburseMapper.selectById(secondId)).thenReturn(second, secondPaid);

        ReimburseBatchSettleReqVO reqVO = new ReimburseBatchSettleReqVO();
        reqVO.setIds(List.of(REIMBURSE_ID, secondId));
        reqVO.setSettlementMode("ACCOUNT");
        reqVO.setAccountId(9L);
        reqVO.setSettleDate(LocalDate.of(2026, 11, 20));

        reimburseService.batchSettleReimburse(reqVO);

        ArgumentCaptor<cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO>
                paymentCaptor = ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO.class);
        verify(paymentService).createAndPostPayment(paymentCaptor.capture());
        assertThat(paymentCaptor.getValue().getItems()).hasSize(2);
    }

}
