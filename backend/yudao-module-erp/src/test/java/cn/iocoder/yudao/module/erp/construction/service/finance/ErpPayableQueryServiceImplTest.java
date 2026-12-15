package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPayableQueryServiceImpl} 单元测试：
 * 非工人报销人 payeeId/payeeName 映射、PURCHASE/MACHINE 分组筛选。
 */
@ExtendWith(MockitoExtension.class)
class ErpPayableQueryServiceImplTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpFinReimburseDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpFinReimburseItemDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPayrollDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMachineSettlementDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMachineSettlementItemDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMachineShiftDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpMealRecordDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseInDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseReturnDO.class);
    }

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Mock
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Mock
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Mock
    private ErpMachineSettlementItemMapper machineSettlementItemMapper;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;

    @InjectMocks
    private ErpPayableQueryServiceImpl payableQueryService;

    @Test
    void getPayablePage_reimburseOtherClaimant_usesClaimantNameAndNullPayeeId() {
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(501L)
                .no("BX20261126000001")
                .projectId(1L)
                .applicantType("OTHER")
                .applicantId(0L)
                .claimantType("OTHER")
                .claimantId(null)
                .claimantName("张三")
                .reimburseDate(LocalDate.of(2026, 11, 26))
                .approvedAmount(new BigDecimal("260.00"))
                .loanOffsetAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO)
                .payWithSalary(false)
                .status(ReimburseStatusEnum.APPROVED.getStatus())
                .build();
        when(reimbursePurchaseInMapper.selectListAll()).thenReturn(List.of());
        when(reimburseMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(reimburse));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO reqVO = new PayablePageReqVO();
        reqVO.setSourceType("REIMBURSE");

        PageResult<PayableRespVO> page = payableQueryService.getPayablePage(reqVO);

        assertThat(page.getTotal()).isEqualTo(1L);
        PayableRespVO row = page.getList().get(0);
        assertThat(row.getPayeeType()).isEqualTo("OTHER");
        assertThat(row.getPayeeId()).isNull();
        assertThat(row.getPayeeName()).isEqualTo("张三");
        assertThat(row.getProjectName()).isEqualTo("一号工程");
        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("260.000000");
    }

    @Test
    void getPayablePage_purchaseAndMachineGroups_returnCombinedSources() {
        when(reimbursePurchaseInMapper.selectListAll()).thenReturn(List.of());
        when(purchaseInMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                ErpPurchaseInDO.builder()
                        .id(101L)
                        .no("CGRK001")
                        .status(ErpAuditStatus.APPROVE.getStatus())
                        .projectId(1L)
                        .supplierId(10L)
                        .settlementMode("PAYABLE")
                        .totalPrice(new BigDecimal("1000"))
                        .paymentPrice(BigDecimal.ZERO)
                        .inTime(LocalDateTime.of(2026, 11, 25, 10, 0))
                        .build()));
        when(purchaseReturnMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
                ErpPurchaseReturnDO.builder()
                        .id(102L)
                        .no("CGTH001")
                        .status(ErpAuditStatus.APPROVE.getStatus())
                        .projectId(1L)
                        .supplierId(10L)
                        .totalPrice(new BigDecimal("200"))
                        .refundPrice(BigDecimal.ZERO)
                        .returnTime(LocalDateTime.of(2026, 11, 25, 12, 0))
                        .build()));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));
        when(erpAdapter.getSupplierMap(anyCollection()))
                .thenReturn(Map.of(10L, ErpSupplierDO.builder().id(10L).name("测试供应商").build()));

        PayablePageReqVO purchaseReq = new PayablePageReqVO();
        purchaseReq.setSourceType("PURCHASE");
        PageResult<PayableRespVO> purchasePage = payableQueryService.getPayablePage(purchaseReq);
        assertThat(purchasePage.getList())
                .extracting(PayableRespVO::getSourceType)
                .containsExactlyInAnyOrder("PURCHASE_IN", "PURCHASE_RETURN");

        when(machineSettlementMapper.selectListByStatuses(anyCollection())).thenReturn(List.of(
                ErpMachineSettlementDO.builder()
                        .id(201L)
                        .no("JXJS001")
                        .projectId(1L)
                        .supplierId(10L)
                        .settleDate(LocalDate.of(2026, 11, 25))
                        .payableAmount(new BigDecimal("500"))
                        .paidAmount(BigDecimal.ZERO)
                        .status(MachineSettlementStatusEnum.CONFIRMED.getStatus())
                        .build()));
        when(machineShiftMapper.selectPayableList(null)).thenReturn(List.of(
                ErpMachineShiftDO.builder()
                        .id(202L)
                        .no("JXTB001")
                        .projectId(1L)
                        .supplierId(10L)
                        .workDate(LocalDate.of(2026, 11, 26))
                        .amount(new BigDecimal("800"))
                        .paidAmount(BigDecimal.ZERO)
                        .status(MachineShiftStatusEnum.CONFIRMED.getStatus())
                        .build()));

        PayablePageReqVO machineReq = new PayablePageReqVO();
        machineReq.setSourceType("MACHINE");
        PageResult<PayableRespVO> machinePage = payableQueryService.getPayablePage(machineReq);
        assertThat(machinePage.getList())
                .extracting(PayableRespVO::getSourceType)
                .containsExactlyInAnyOrder("MACHINE_SHIFT", "MACHINE_SETTLEMENT");
    }

    @Test
    void getPayablePageAndSummary_draftPaymentReservations_filterStagesAndExcludeFullFromPendingPush() {
        ErpFinReimburseDO fullReserved = ErpFinReimburseDO.builder()
                .id(501L).no("BX20261214000001").projectId(1L).claimantType("WORKER").claimantId(3L)
                .claimantName("胡永斌").reimburseDate(LocalDate.of(2026, 12, 14))
                .approvedAmount(new BigDecimal("230.00")).loanOffsetAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO).payWithSalary(false)
                .status(ReimburseStatusEnum.APPROVED.getStatus()).build();
        ErpFinReimburseDO partialReserved = ErpFinReimburseDO.builder()
                .id(502L).no("BX20261214000002").projectId(1L).claimantType("OTHER").claimantName("张三")
                .reimburseDate(LocalDate.of(2026, 12, 14))
                .approvedAmount(new BigDecimal("500.00")).loanOffsetAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO).payWithSalary(false)
                .status(ReimburseStatusEnum.APPROVED.getStatus()).build();
        ErpFinReimburseDO untouched = ErpFinReimburseDO.builder()
                .id(503L).no("BX20261214000003").projectId(1L).claimantType("OTHER").claimantName("李四")
                .reimburseDate(LocalDate.of(2026, 12, 14))
                .approvedAmount(new BigDecimal("100.00")).loanOffsetAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO).payWithSalary(false)
                .status(ReimburseStatusEnum.APPROVED.getStatus()).build();
        when(reimbursePurchaseInMapper.selectListAll()).thenReturn(List.of());
        when(reimburseMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(fullReserved, partialReserved, untouched));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        ErpFinPaymentDO draft1 = ErpFinPaymentDO.builder()
                .id(3L).no("FK20261214000001").status(PaymentStatusEnum.DRAFT.getStatus()).build();
        ErpFinPaymentDO draft2 = ErpFinPaymentDO.builder()
                .id(4L).no("FK20261214000002").status(PaymentStatusEnum.APPROVED.getStatus()).build();
        when(paymentMapper.selectListPendingConfirm()).thenReturn(List.of(draft1, draft2));
        when(paymentItemMapper.selectListByPaymentIds(anyCollection())).thenReturn(List.of(
                ErpFinPaymentItemDO.builder().id(11L).paymentId(3L)
                        .bizType("REIMBURSE").bizId(501L).amount(new BigDecimal("230.00")).build(),
                ErpFinPaymentItemDO.builder().id(12L).paymentId(4L)
                        .bizType("REIMBURSE").bizId(502L).amount(new BigDecimal("200.00")).build()));

        PayablePageReqVO pendingPushReq = new PayablePageReqVO();
        pendingPushReq.setSourceType("REIMBURSE");
        pendingPushReq.setStage("PENDING_PUSH");
        PageResult<PayableRespVO> pendingPushPage = payableQueryService.getPayablePage(pendingPushReq);
        assertThat(pendingPushPage.getList())
                .extracting(PayableRespVO::getSourceId)
                .containsExactlyInAnyOrder(502L, 503L);
        PayableRespVO partialRow = pendingPushPage.getList().stream()
                .filter(row -> Long.valueOf(502L).equals(row.getSourceId())).findFirst().orElseThrow();
        assertThat(partialRow.getPendingPaymentAmount()).isEqualByComparingTo("200.000000");
        assertThat(partialRow.getAvailableAmount()).isEqualByComparingTo("300.000000");
        assertThat(partialRow.getPendingPaymentNos()).containsExactly("FK20261214000002");

        PayablePageReqVO inTransitReq = new PayablePageReqVO();
        inTransitReq.setSourceType("REIMBURSE");
        inTransitReq.setStage("IN_TRANSIT");
        PageResult<PayableRespVO> inTransitPage = payableQueryService.getPayablePage(inTransitReq);
        assertThat(inTransitPage.getList())
                .extracting(PayableRespVO::getSourceId)
                .containsExactlyInAnyOrder(501L, 502L);
        PayableRespVO fullRow = inTransitPage.getList().stream()
                .filter(row -> Long.valueOf(501L).equals(row.getSourceId())).findFirst().orElseThrow();
        assertThat(fullRow.getAvailableAmount()).isEqualByComparingTo("0.000000");
        assertThat(fullRow.getStatusName()).isEqualTo("待出纳确认");
        assertThat(fullRow.getPendingPaymentNos()).containsExactly("FK20261214000001");

        PayableSummaryReqVO summaryReq = new PayableSummaryReqVO();
        summaryReq.setSourceType("REIMBURSE");
        summaryReq.setStage("PENDING_PUSH");
        List<PayableSummaryRespVO> summaries = payableQueryService.getSummary(summaryReq);
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).getPendingPaymentAmount()).isEqualByComparingTo("200.000000");
        assertThat(summaries.get(0).getAvailableAmount()).isEqualByComparingTo("400.000000");

        PayableUnpaidListReqVO unpaidReq = new PayableUnpaidListReqVO();
        unpaidReq.setSourceType("REIMBURSE");
        assertThat(payableQueryService.getUnpaidList(unpaidReq))
                .extracting(PayableRespVO::getSourceId)
                .containsExactlyInAnyOrder(502L, 503L);
    }

    @Test
    void getPayablePage_andSumUnpaid_includeMealRecord() {
        ErpMealRecordDO lunch = ErpMealRecordDO.builder()
                .id(301L)
                .no("CF20261215000001")
                .projectId(1L)
                .mealDate(LocalDate.of(2026, 12, 15))
                .mealType(MealTypeEnum.LUNCH.getType())
                .totalAmount(new BigDecimal("360.00"))
                .paidAmount(BigDecimal.ZERO)
                .payeeName("")
                .status(MealRecordStatusEnum.CONFIRMED.getStatus())
                .build();
        when(mealRecordMapper.selectPayableList(null)).thenReturn(List.of(lunch));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO mealReq = new PayablePageReqVO();
        mealReq.setSourceType("MEAL");
        PageResult<PayableRespVO> mealPage = payableQueryService.getPayablePage(mealReq);

        assertThat(mealPage.getTotal()).isEqualTo(1L);
        PayableRespVO row = mealPage.getList().get(0);
        assertThat(row.getSourceType()).isEqualTo("MEAL_RECORD");
        assertThat(row.getSourceTypeName()).isEqualTo("餐费统计（中餐）");
        assertThat(row.getPayeeType()).isEqualTo("OTHER");
        assertThat(row.getPayeeName()).isEqualTo("餐费");
        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("360.000000");

        when(reimbursePurchaseInMapper.selectListAll()).thenReturn(List.of());
        when(mealRecordMapper.selectListConfirmedByProjectIds(anyCollection())).thenReturn(List.of(lunch));
        ErpPayableQueryService.UnpaidByProjectResult unpaidResult =
                payableQueryService.sumUnpaidDetailByProject(List.of(1L));
        assertThat(unpaidResult.amountsByProject().get(1L)).isEqualByComparingTo("360.000000");
    }

}
