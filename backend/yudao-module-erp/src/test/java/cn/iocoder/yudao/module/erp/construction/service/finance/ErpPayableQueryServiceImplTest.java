package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyKey;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyResolver;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSource;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSourceRegistry;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSourceSnapshot;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPayableQueryServiceImpl} 单元测试：
 * 应付来源组合筛选、项目/收款方名称补齐、在途付款占用、阶段过滤与分项目未付聚合。
 */
@ExtendWith(MockitoExtension.class)
class ErpPayableQueryServiceImplTest {

    @Mock
    private ErpProjectService projectService;
    @Mock
    private PaymentReservationQuery paymentReservationQuery;

    @InjectMocks
    private ErpPayableQueryServiceImpl payableQueryService;

    private final Map<CounterpartyKey, String> counterpartyNames = new LinkedHashMap<>();
    private FakeLedgerSource purchaseInSource;
    private FakeLedgerSource purchaseReturnSource;
    private FakeLedgerSource reimburseSource;
    private FakeLedgerSource machineSettlementSource;
    private FakeLedgerSource machineShiftSource;
    private FakeLedgerSource mealRecordSource;
    private FakeLedgerSource mealSettlementSource;

    @BeforeEach
    void setUp() {
        counterpartyNames.clear();
        purchaseInSource = new FakeLedgerSource("PURCHASE_IN", "PURCHASE");
        purchaseReturnSource = new FakeLedgerSource("PURCHASE_RETURN", "PURCHASE");
        reimburseSource = new FakeLedgerSource("REIMBURSE", null);
        machineSettlementSource = new FakeLedgerSource("MACHINE_SETTLEMENT", "MACHINE");
        machineShiftSource = new FakeLedgerSource("MACHINE_SHIFT", "MACHINE");
        mealRecordSource = new FakeLedgerSource("MEAL_RECORD", "MEAL");
        mealSettlementSource = new FakeLedgerSource("MEAL_SETTLEMENT", "MEAL");

        PayableSourceRegistry registry = new PayableSourceRegistry(List.of(
                purchaseInSource, purchaseReturnSource, reimburseSource,
                machineSettlementSource, machineShiftSource, mealRecordSource, mealSettlementSource));
        CounterpartyResolver fakeCounterpartyResolver = new CounterpartyResolver() {
            @Override
            public Map<CounterpartyKey, String> resolveNames(Collection<CounterpartyKey> keys) {
                Map<CounterpartyKey, String> result = new LinkedHashMap<>();
                for (CounterpartyKey key : keys) {
                    String name = counterpartyNames.get(key);
                    if (name != null) {
                        result.put(key, name);
                    }
                }
                return result;
            }

            @Override
            public Map<Long, String> resolveFallbackPaymentPayeeNames(Map<Long, String> missingPaymentTypesById) {
                return Map.of();
            }
        };
        ReflectionTestUtils.setField(payableQueryService, "payableSourceRegistry", registry);
        ReflectionTestUtils.setField(payableQueryService, "counterpartyResolver", fakeCounterpartyResolver);
    }

    @Test
    void getPayablePage_reimburseOtherClaimant_preservesClaimantNameAndNullPayeeId() {
        PayableRespVO row = row("REIMBURSE", "报销单", 501L, "BX20261126000001",
                LocalDate.of(2026, 11, 26), 1L, "OTHER", null, "260.00", "0");
        row.setPayeeName("张三");
        reimburseSource.rows = List.of(row);
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO reqVO = new PayablePageReqVO();
        reqVO.setSourceType("REIMBURSE");

        PageResult<PayableRespVO> page = payableQueryService.getPayablePage(reqVO);

        assertThat(page.getTotal()).isEqualTo(1L);
        PayableRespVO actual = page.getList().get(0);
        assertThat(actual.getPayeeType()).isEqualTo("OTHER");
        assertThat(actual.getPayeeId()).isNull();
        assertThat(actual.getPayeeName()).isEqualTo("张三");
        assertThat(actual.getProjectName()).isEqualTo("一号工程");
        assertThat(actual.getUnpaidAmount()).isEqualByComparingTo("260.000000");
    }

    @Test
    void getPayablePage_purchaseAndMachineGroups_returnCombinedSources() {
        purchaseInSource.rows = List.of(row("PURCHASE_IN", "采购入库", 101L, "CGRK001",
                LocalDate.of(2026, 11, 25), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "1000", "0"));
        purchaseReturnSource.rows = List.of(row("PURCHASE_RETURN", "采购退货", 102L, "CGTH001",
                LocalDate.of(2026, 11, 25), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "-200", "0"));
        machineSettlementSource.rows = List.of(row("MACHINE_SETTLEMENT", "机械月结", 201L, "JXJS001",
                LocalDate.of(2026, 11, 25), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "500", "0"));
        machineShiftSource.rows = List.of(row("MACHINE_SHIFT", "机械台班", 202L, "JXTB001",
                LocalDate.of(2026, 11, 26), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "800", "0"));
        counterpartyNames.put(new CounterpartyKey(PayeeTypeEnum.SUPPLIER.getType(), 10L), "测试供应商");
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO purchaseReq = new PayablePageReqVO();
        purchaseReq.setSourceType("PURCHASE");
        PageResult<PayableRespVO> purchasePage = payableQueryService.getPayablePage(purchaseReq);
        assertThat(purchasePage.getList())
                .extracting(PayableRespVO::getSourceType)
                .containsExactlyInAnyOrder("PURCHASE_IN", "PURCHASE_RETURN");
        assertThat(purchasePage.getList().get(0).getPayeeName()).isEqualTo("测试供应商");

        PayablePageReqVO machineReq = new PayablePageReqVO();
        machineReq.setSourceType("MACHINE");
        PageResult<PayableRespVO> machinePage = payableQueryService.getPayablePage(machineReq);
        assertThat(machinePage.getList())
                .extracting(PayableRespVO::getSourceType)
                .containsExactlyInAnyOrder("MACHINE_SHIFT", "MACHINE_SETTLEMENT");
    }

    @Test
    void getPayablePageAndSummary_privateAdvancePurchaseInExcludedFromUnpaidListAndSummary() {
        PayableRespVO normal = row("PURCHASE_IN", "采购入库", 101L, "CGRK001",
                LocalDate.of(2026, 11, 25), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "500", "0");
        PayableRespVO privateAdvance = row("PURCHASE_IN", "采购入库（私户垫付）", 102L, "CGRK002",
                LocalDate.of(2026, 11, 26), 1L, PayeeTypeEnum.SUPPLIER.getType(), 10L, "300", "0");
        privateAdvance.setSettlementMode("PRIVATE_ADVANCE");
        privateAdvance.setStatusName("待私户报销");
        purchaseInSource.rows = List.of(normal, privateAdvance);
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO pageReq = new PayablePageReqVO();
        pageReq.setSourceType("PURCHASE_IN");
        assertThat(payableQueryService.getPayablePage(pageReq).getTotal()).isEqualTo(2L);

        PayableUnpaidListReqVO unpaidReq = new PayableUnpaidListReqVO();
        unpaidReq.setSourceType("PURCHASE_IN");
        assertThat(payableQueryService.getUnpaidList(unpaidReq))
                .extracting(PayableRespVO::getSourceId)
                .containsExactly(101L);

        PayableSummaryReqVO summaryReq = new PayableSummaryReqVO();
        summaryReq.setSourceType("PURCHASE_IN");
        List<PayableSummaryRespVO> summaries = payableQueryService.getSummary(summaryReq);
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).getUnpaidAmount()).isEqualByComparingTo("500.000000");
        assertThat(summaries.get(0).getCount()).isEqualTo(1L);
    }

    @Test
    void getPayablePageAndSummary_draftPaymentReservations_filterStagesAndExcludeFullFromPendingPush() {
        PayableRespVO fullReserved = row("REIMBURSE", "报销单", 501L, "BX20261214000001",
                LocalDate.of(2026, 12, 14), 1L, "WORKER", 3L, "230.00", "0");
        fullReserved.setPayeeName("胡永斌");
        PayableRespVO partialReserved = row("REIMBURSE", "报销单", 502L, "BX20261214000002",
                LocalDate.of(2026, 12, 14), 1L, "OTHER", null, "500.00", "0");
        partialReserved.setPayeeName("张三");
        PayableRespVO untouched = row("REIMBURSE", "报销单", 503L, "BX20261214000003",
                LocalDate.of(2026, 12, 14), 1L, "OTHER", null, "100.00", "0");
        untouched.setPayeeName("李四");
        reimburseSource.rows = List.of(fullReserved, partialReserved, untouched);
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        when(paymentReservationQuery.getAllPendingReservations()).thenReturn(Map.of(
                "REIMBURSE:501", new PendingPaymentReservation(
                        new BigDecimal("230.00"), new BigDecimal("230.00"), List.of("FK20261214000001")),
                "REIMBURSE:502", new PendingPaymentReservation(
                        new BigDecimal("200.00"), new BigDecimal("200.00"), List.of("FK20261214000002"))));

        PayablePageReqVO pendingPushReq = new PayablePageReqVO();
        pendingPushReq.setSourceType("REIMBURSE");
        pendingPushReq.setStage("PENDING_PUSH");
        PageResult<PayableRespVO> pendingPushPage = payableQueryService.getPayablePage(pendingPushReq);
        assertThat(pendingPushPage.getList())
                .extracting(PayableRespVO::getSourceId)
                .containsExactlyInAnyOrder(502L, 503L);
        PayableRespVO partialRow = pendingPushPage.getList().stream()
                .filter(r -> Long.valueOf(502L).equals(r.getSourceId())).findFirst().orElseThrow();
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
                .filter(r -> Long.valueOf(501L).equals(r.getSourceId())).findFirst().orElseThrow();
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
    void getPayablePage_andSumUnpaid_aggregateMealRecordAcrossSources() {
        PayableRespVO mealRow = row("MEAL_RECORD", "餐费统计（中餐）", 301L, "CF20261215000001",
                LocalDate.of(2026, 12, 15), 1L, "OTHER", null, "360.00", "0");
        mealRow.setPayeeName("餐费");
        mealRecordSource.rows = List.of(mealRow);
        mealRecordSource.unpaidByProject.put(1L, new BigDecimal("360.000000"));
        reimburseSource.unpaidByProject.put(1L, new BigDecimal("100.000000"));
        reimburseSource.estimatedProjects = Set.of(1L);
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一号工程").build()));

        PayablePageReqVO mealReq = new PayablePageReqVO();
        mealReq.setSourceType("MEAL");
        PageResult<PayableRespVO> mealPage = payableQueryService.getPayablePage(mealReq);

        assertThat(mealPage.getTotal()).isEqualTo(1L);
        PayableRespVO actual = mealPage.getList().get(0);
        assertThat(actual.getSourceType()).isEqualTo("MEAL_RECORD");
        assertThat(actual.getSourceTypeName()).isEqualTo("餐费统计（中餐）");
        assertThat(actual.getPayeeName()).isEqualTo("餐费");
        assertThat(actual.getUnpaidAmount()).isEqualByComparingTo("360.000000");

        ErpPayableQueryService.UnpaidByProjectResult unpaidResult =
                payableQueryService.sumUnpaidDetailByProject(List.of(1L));
        assertThat(unpaidResult.amountsByProject().get(1L)).isEqualByComparingTo("460.000000");
        assertThat(unpaidResult.estimatedProjectIds()).containsExactly(1L);
    }

    private static PayableRespVO row(String sourceType, String sourceTypeName, Long sourceId, String sourceNo,
                                     LocalDate sourceDate, Long projectId, String payeeType, Long payeeId,
                                     String total, String paid) {
        return PayableAmountSupport.buildPayableRow(
                sourceType, sourceTypeName, sourceId, sourceNo, sourceDate,
                projectId, PayableAmountSupport.UNASSIGNED_PROJECT_NAME,
                payeeType, payeeId, new BigDecimal(total), new BigDecimal(paid), false);
    }

    private static final class FakeLedgerSource implements PayableSource {

        private final String bizType;
        private final String group;
        private List<PayableRespVO> rows = List.of();
        private final Map<Long, BigDecimal> unpaidByProject = new HashMap<>();
        private Set<Long> estimatedProjects = Set.of();

        private FakeLedgerSource(String bizType, String group) {
            this.bizType = bizType;
            this.group = group;
        }

        @Override
        public String bizType() {
            return bizType;
        }

        @Override
        public String sourceGroup() {
            return group;
        }

        @Override
        public boolean isPayableLedgerSource() {
            return true;
        }

        @Override
        public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void post(cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO payment,
                         cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO item) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void reverse(cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO payment,
                            cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO item) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<PayableRespVO> loadPayableRows(Long projectId) {
            if (projectId == null) {
                return rows;
            }
            return rows.stream().filter(r -> projectId.equals(r.getProjectId())).toList();
        }

        @Override
        public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                                Map<Long, BigDecimal> amountsByProject,
                                                Set<Long> estimatedProjectIds) {
            for (Long projectId : projectIds) {
                BigDecimal amount = unpaidByProject.get(projectId);
                if (amount != null) {
                    PayableAmountSupport.addAmount(amountsByProject, projectId, amount);
                }
            }
            estimatedProjectIds.addAll(estimatedProjects);
        }

    }

}
