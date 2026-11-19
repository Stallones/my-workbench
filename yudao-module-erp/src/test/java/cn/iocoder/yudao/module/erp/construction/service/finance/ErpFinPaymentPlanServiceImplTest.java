package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentPlanStageEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentPlanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinPaymentPlanServiceImpl} 的单元测试：CRUD、生成应收、重复生成、回置
 */
@ExtendWith(MockitoExtension.class)
class ErpFinPaymentPlanServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long CUSTOMER_ID = 3L;
    private static final Long PLAN_ID = 4L;
    private static final Long RECEIVABLE_ID = 5L;
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 31);

    @Mock
    private ErpFinPaymentPlanMapper paymentPlanMapper;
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
    private ErpFinPaymentPlanServiceImpl paymentPlanService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinPaymentPlanDO.class);
    }

    @Test
    void createPaymentPlan_defaultsPendingAndGeneratesNo() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.PAYMENT_PLAN_NO_PREFIX))
                .thenReturn("FKJH20261118000001");
        org.mockito.Mockito.doAnswer(invocation -> {
            ErpFinPaymentPlanDO inserted = invocation.getArgument(0);
            inserted.setId(PLAN_ID);
            return 1;
        }).when(paymentPlanMapper).insert(any(ErpFinPaymentPlanDO.class));

        Long id = paymentPlanService.createPaymentPlan(planReq(PaymentPlanStageEnum.PROGRESS, "40000", "0.3"));

        ArgumentCaptor<ErpFinPaymentPlanDO> captor =
                ArgumentCaptor.forClass(ErpFinPaymentPlanDO.class);
        verify(paymentPlanMapper).insert(captor.capture());
        ErpFinPaymentPlanDO plan = captor.getValue();
        assertThat(id).isEqualTo(PLAN_ID);
        assertThat(plan.getNo()).isEqualTo("FKJH20261118000001");
        assertThat(plan.getStatus()).isEqualTo(PaymentPlanStatusEnum.PENDING.getStatus());
        assertThat(plan.getReceivableId()).isNull();
        assertThat(plan.getAmount()).isEqualByComparingTo("40000.000000");
        assertThat(plan.getPercent()).isEqualByComparingTo("0.300000");
        assertThat(plan.getSort()).isZero();
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT_PLAN), any(),
                eq("CREATE"), eq(null), eq(PaymentPlanStatusEnum.PENDING.getStatus()),
                eq(null), eq(null), eq(null));
    }

    @Test
    void createPaymentPlan_negativeAmount_throws() {
        assertThatThrownBy(() -> paymentPlanService.createPaymentPlan(
                planReq(PaymentPlanStageEnum.PROGRESS, "-1", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_AMOUNT_INVALID.getCode());
        verify(paymentPlanMapper, never()).insert(any(ErpFinPaymentPlanDO.class));
    }

    @Test
    void createPaymentPlan_percentOutOfRange_throws() {
        assertThatThrownBy(() -> paymentPlanService.createPaymentPlan(
                planReq(PaymentPlanStageEnum.PROGRESS, "100", "1.2")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_AMOUNT_INVALID.getCode());
    }

    @Test
    void createPaymentPlan_contractNotEffective_throws() {
        ErpContractDO contract = effectiveContract();
        contract.setStatus(ContractStatusEnum.DRAFT.getStatus());
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(contract);

        assertThatThrownBy(() -> paymentPlanService.createPaymentPlan(
                planReq(PaymentPlanStageEnum.PROGRESS, "100", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_CONTRACT_INVALID.getCode());
    }

    @Test
    void updatePaymentPlan_generatedPlan_throws() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setStatus(PaymentPlanStatusEnum.GENERATED.getStatus());
        plan.setReceivableId(RECEIVABLE_ID);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);

        assertThatThrownBy(() -> paymentPlanService.updatePaymentPlan(
                planReq(PaymentPlanStageEnum.PROGRESS, "100", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_UPDATE_FAIL_LINKED.getCode());
        verify(paymentPlanMapper, never()).updateById(any(ErpFinPaymentPlanDO.class));
    }

    @Test
    void updatePaymentPlan_voidPlan_throws() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setStatus(PaymentPlanStatusEnum.VOID.getStatus());
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);

        assertThatThrownBy(() -> paymentPlanService.updatePaymentPlan(
                planReq(PaymentPlanStageEnum.PROGRESS, "100", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_STATUS_INVALID.getCode());
    }

    @Test
    void deletePaymentPlan_pending_deletes() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);
        when(paymentPlanMapper.delete(any())).thenReturn(1);

        paymentPlanService.deletePaymentPlan(PLAN_ID);

        verify(paymentPlanMapper).delete(any());
    }

    @Test
    void generateReceivable_advanceStage_createsAdvanceSourceReceivable() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.ADVANCE);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX))
                .thenReturn("YS20261118000001");
        org.mockito.Mockito.doAnswer(invocation -> {
            ErpFinReceivableDO inserted = invocation.getArgument(0);
            inserted.setId(RECEIVABLE_ID);
            return 1;
        }).when(receivableMapper).insert(any(ErpFinReceivableDO.class));

        ErpFinReceivableDO receivable = paymentPlanService.generateReceivable(PLAN_ID);

        assertThat(receivable.getId()).isEqualTo(RECEIVABLE_ID);
        assertThat(receivable.getSourceType()).isEqualTo(ReceivableSourceTypeEnum.ADVANCE.getSourceType());
        // 计划生成应收不写 source_id/source_no，避免与真实源单命名空间冲突
        assertThat(receivable.getSourceId()).isNull();
        assertThat(receivable.getSourceNo()).isNull();
        assertThat(receivable.getPaymentPlanId()).isEqualTo(PLAN_ID);
        assertThat(receivable.getDueDate()).isEqualTo(DUE_DATE);
        assertThat(receivable.getReceivableDate()).isEqualTo(LocalDate.now());
        assertThat(receivable.getDueDateSource()).isEqualTo(DueDateSourceEnum.PLAN.getDueDateSource());
        assertThat(receivable.getAmount()).isEqualByComparingTo("40000.000000");
        assertThat(receivable.getUnreceivedAmount()).isEqualByComparingTo("40000.000000");
        assertThat(receivable.getStatus()).isEqualTo(ReceivableStatusEnum.PENDING.getStatus());
        assertThat(plan.getStatus()).isEqualTo(PaymentPlanStatusEnum.GENERATED.getStatus());
        assertThat(plan.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        verify(paymentPlanMapper).updateById(plan);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.PAYMENT_PLAN), eq(PLAN_ID),
                eq("GENERATE"), eq(PaymentPlanStatusEnum.PENDING.getStatus()),
                eq(PaymentPlanStatusEnum.GENERATED.getStatus()), eq(null), any(), eq(null));
    }

    @Test
    void generateReceivable_retainageStage_createsRetainageWithoutSourceId() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.RETENTION);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX))
                .thenReturn("YS20261118000002");
        org.mockito.Mockito.doAnswer(invocation -> {
            ErpFinReceivableDO inserted = invocation.getArgument(0);
            inserted.setId(RECEIVABLE_ID);
            return 1;
        }).when(receivableMapper).insert(any(ErpFinReceivableDO.class));

        ErpFinReceivableDO result = paymentPlanService.generateReceivable(PLAN_ID);

        assertThat(result.getSourceType()).isEqualTo(ReceivableSourceTypeEnum.RETAINAGE.getSourceType());
        assertThat(result.getSourceId()).isNull();
        assertThat(result.getSourceNo()).isNull();
        assertThat(result.getPaymentPlanId()).isEqualTo(PLAN_ID);
        assertThat(result.getReceivableDate()).isEqualTo(LocalDate.now());
        assertThat(plan.getStatus()).isEqualTo(PaymentPlanStatusEnum.GENERATED.getStatus());
        assertThat(plan.getReceivableId()).isEqualTo(RECEIVABLE_ID);
    }

    @Test
    void generateReceivable_alreadyGenerated_throws() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setStatus(PaymentPlanStatusEnum.GENERATED.getStatus());
        plan.setReceivableId(RECEIVABLE_ID);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);

        assertThatThrownBy(() -> paymentPlanService.generateReceivable(PLAN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_GENERATE_FAIL_STATUS.getCode());
    }

    @Test
    void generateReceivable_zeroAmount_throws() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setAmount(BigDecimal.ZERO);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);

        assertThatThrownBy(() -> paymentPlanService.generateReceivable(PLAN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PLAN_AMOUNT_INVALID.getCode());
    }

    @Test
    void updatePaymentPlan_sortNull_doesNotReset() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setSort(5);
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        PaymentPlanSaveReqVO reqVO = planReq(PaymentPlanStageEnum.PROGRESS, "40000", null);
        reqVO.setSort(null);

        paymentPlanService.updatePaymentPlan(reqVO);

        ArgumentCaptor<ErpFinPaymentPlanDO> captor =
                ArgumentCaptor.forClass(ErpFinPaymentPlanDO.class);
        verify(paymentPlanMapper).updateById(captor.capture());
        // null 表示不更新该字段（updateById 忽略 null），不会把原 sort=5 重置为 0
        assertThat(captor.getValue().getSort()).isNull();
    }

    @Test
    void resetPlanByReceivableId_restoresPending() {
        ErpFinPaymentPlanDO plan = pendingPlan(PaymentPlanStageEnum.PROGRESS);
        plan.setStatus(PaymentPlanStatusEnum.GENERATED.getStatus());
        plan.setReceivableId(RECEIVABLE_ID);
        when(paymentPlanMapper.selectList(any())).thenReturn(Collections.singletonList(plan));
        when(paymentPlanMapper.selectByIdForUpdate(PLAN_ID)).thenReturn(plan);
        when(paymentPlanMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        paymentPlanService.resetPlanByReceivableId(RECEIVABLE_ID);

        assertThat(plan.getStatus()).isEqualTo(PaymentPlanStatusEnum.PENDING.getStatus());
        assertThat(plan.getReceivableId()).isNull();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<ErpFinPaymentPlanDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(paymentPlanMapper).update(isNull(), wrapperCaptor.capture());
        LambdaUpdateWrapper<ErpFinPaymentPlanDO> wrapper = wrapperCaptor.getValue();
        // 显式 set 片段必须包含 receivable_id，且其绑定值为 null（updateById 不会清空）
        assertThat(wrapper.getSqlSet()).contains("receivable_id").contains("status");
        assertThat(wrapper.getParamNameValuePairs().values()).containsNull();
        verify(paymentPlanMapper, never()).updateById(any(ErpFinPaymentPlanDO.class));
        verify(documentEventService).record(DocumentBizTypeConstants.PAYMENT_PLAN, PLAN_ID, "UPDATE",
                PaymentPlanStatusEnum.GENERATED.getStatus(), PaymentPlanStatusEnum.PENDING.getStatus(),
                null, "应收作废回置", null);
    }

    private static PaymentPlanSaveReqVO planReq(PaymentPlanStageEnum stage, String amount, String percent) {
        PaymentPlanSaveReqVO reqVO = new PaymentPlanSaveReqVO();
        reqVO.setId(PLAN_ID);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setPlanStage(stage.getPlanStage());
        reqVO.setPlanName("进度款节点");
        reqVO.setDueDate(DUE_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setPercent(percent != null ? new BigDecimal(percent) : null);
        return reqVO;
    }

    private static ErpFinPaymentPlanDO pendingPlan(PaymentPlanStageEnum stage) {
        return ErpFinPaymentPlanDO.builder()
                .id(PLAN_ID)
                .no("FKJH20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .planStage(stage.getPlanStage())
                .planName("进度款节点")
                .dueDate(DUE_DATE)
                .amount(new BigDecimal("40000"))
                .status(PaymentPlanStatusEnum.PENDING.getStatus())
                .sort(0)
                .build();
    }

    private static ErpContractDO effectiveContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .partyId(CUSTOMER_ID)
                .name("某某工程业主合同")
                .contractAmount(new BigDecimal("1000000"))
                .build();
    }

}
