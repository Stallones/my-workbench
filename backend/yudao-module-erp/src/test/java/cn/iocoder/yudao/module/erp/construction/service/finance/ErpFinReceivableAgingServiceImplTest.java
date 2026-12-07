package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingBucketVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingDetailRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableAgingBucketEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinReceivableAgingServiceImpl} 的单元测试：6 桶边界、收清排除、质保金单列、默认基准日
 */
@ExtendWith(MockitoExtension.class)
class ErpFinReceivableAgingServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long CUSTOMER_ID = 3L;
    private static final LocalDate AS_OF_DATE = LocalDate.of(2026, 12, 31);

    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinRetentionMapper retentionMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    @InjectMocks
    private ErpFinReceivableAgingServiceImpl agingService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinReceivableDO.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinRetentionDO.class);
    }

    @Test
    void summary_assignsSixBucketsAndRetentionSeparately() {
        stubNames();
        when(receivableMapper.selectList(any())).thenReturn(List.of(
                receivable(1L, LocalDate.of(2027, 1, 15), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(2L, LocalDate.of(2026, 12, 20), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(3L, LocalDate.of(2026, 11, 15), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(4L, LocalDate.of(2026, 10, 15), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(5L, LocalDate.of(2026, 8, 15), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(6L, LocalDate.of(2026, 5, 15), "1000", "0", ReceivableStatusEnum.PENDING.getStatus())));
        when(retentionMapper.selectList(any())).thenReturn(Collections.singletonList(
                retention(9L, "60000", RetentionStatusEnum.ACCRUING.getStatus())));

        AgingSummaryRespVO summary = agingService.getAgingSummary(req(AS_OF_DATE));

        assertThat(summary.getAsOfDate()).isEqualTo(AS_OF_DATE);
        assertThat(summary.getTotalUnreceivedAmount()).isEqualByComparingTo("6000.000000");
        assertThat(summary.getBuckets()).extracting(AgingBucketVO::getBucket).containsExactly(
                "NOT_DUE", "0_30", "31_60", "61_90", "91_180", "180_PLUS");
        for (AgingBucketVO bucket : summary.getBuckets()) {
            assertThat(bucket.getCount()).isEqualTo(1);
            assertThat(bucket.getAmount()).isEqualByComparingTo("1000.000000");
        }
        assertThat(summary.getRetentionBalance()).isEqualByComparingTo("60000.000000");
        assertThat(summary.getRetentionItems()).hasSize(1);
        // 质保金不进入账龄桶
        assertThat(summary.getTotalUnreceivedAmount()).isEqualByComparingTo("6000.000000");
    }

    @Test
    void summary_bucketBoundariesAreInclusive() {
        stubNames();
        when(receivableMapper.selectList(any())).thenReturn(List.of(
                // 30 天 -> 0-30
                receivable(1L, LocalDate.of(2026, 12, 1), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 31 天 -> 31-60
                receivable(2L, LocalDate.of(2026, 11, 30), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 60 天 -> 31-60
                receivable(3L, LocalDate.of(2026, 11, 1), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 61 天 -> 61-90
                receivable(4L, LocalDate.of(2026, 10, 31), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 180 天 -> 91-180
                receivable(5L, LocalDate.of(2026, 7, 4), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 181 天 -> 180+
                receivable(6L, LocalDate.of(2026, 7, 3), "100", "0", ReceivableStatusEnum.PENDING.getStatus()),
                // 184 天 -> 180+
                receivable(7L, LocalDate.of(2026, 6, 30), "100", "0",
                        ReceivableStatusEnum.PENDING.getStatus())));
        when(retentionMapper.selectList(any())).thenReturn(Collections.emptyList());

        AgingSummaryRespVO summary = agingService.getAgingSummary(req(AS_OF_DATE));

        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_0_30).getCount()).isEqualTo(1);
        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_31_60).getCount()).isEqualTo(2);
        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_61_90).getCount()).isEqualTo(1);
        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_91_180).getCount()).isEqualTo(1);
        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_180_PLUS).getCount()).isEqualTo(2);
        assertThat(bucket(summary, ReceivableAgingBucketEnum.DAYS_180_PLUS).getAmount())
                .isEqualByComparingTo("200.000000");
    }

    @Test
    void summary_receivedCleanAndVoidRowsExcluded() {
        stubNames();
        when(receivableMapper.selectList(any())).thenReturn(List.of(
                receivable(1L, LocalDate.of(2026, 12, 1), "1000", "0", ReceivableStatusEnum.PENDING.getStatus()),
                receivable(2L, LocalDate.of(2026, 12, 1), "1000", "1000",
                        ReceivableStatusEnum.RECEIVED.getStatus()),
                receivable(3L, LocalDate.of(2026, 12, 1), "1000", "0", ReceivableStatusEnum.VOID.getStatus()),
                receivable(4L, LocalDate.of(2026, 12, 1), "1000", "1000",
                        ReceivableStatusEnum.PARTIAL.getStatus())));
        when(retentionMapper.selectList(any())).thenReturn(Collections.emptyList());

        AgingSummaryRespVO summary = agingService.getAgingSummary(req(AS_OF_DATE));

        // 仅第一条有效：第二条已收清、第三条作废、第四条未收为 0
        assertThat(summary.getTotalUnreceivedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(summary.getBuckets()).filteredOn(bucket -> bucket.getCount() > 0).hasSize(1);
    }

    @Test
    void summary_retentionBalancesSummarizedByStatus() {
        stubNames();
        when(receivableMapper.selectList(any())).thenReturn(Collections.singletonList(
                receivable(1L, LocalDate.of(2027, 1, 15), "1000", "0",
                        ReceivableStatusEnum.PENDING.getStatus())));
        when(retentionMapper.selectList(any())).thenReturn(List.of(
                retention(9L, "60000", RetentionStatusEnum.ACCRUING.getStatus()),
                retention(10L, "5000", RetentionStatusEnum.SETTLED.getStatus())));

        AgingSummaryRespVO summary = agingService.getAgingSummary(req(AS_OF_DATE));

        assertThat(summary.getRetentionBalance()).isEqualByComparingTo("65000.000000");
        assertThat(summary.getRetentionItems()).hasSize(2);
        assertThat(summary.getTotalUnreceivedAmount()).isEqualByComparingTo("1000.000000");
    }

    @Test
    void summary_retentionFilteredByCustomerWithoutCustomerContract() {
        when(receivableMapper.selectList(any())).thenReturn(Collections.emptyList());
        // 该客户在本项目下没有 CUSTOMER 合同 -> 不应查询质保金台账
        when(contractMapper.selectList(any())).thenReturn(Collections.emptyList());
        AgingReqVO reqVO = req(AS_OF_DATE);
        reqVO.setCustomerId(CUSTOMER_ID);

        AgingSummaryRespVO summary = agingService.getAgingSummary(reqVO);

        assertThat(summary.getRetentionBalance()).isEqualByComparingTo("0.000000");
        assertThat(summary.getRetentionItems()).isEmpty();
        verify(retentionMapper, never()).selectList(any());
    }

    @Test
    void detail_mapsNamesOverdueDaysAndBucket() {
        stubNames();
        when(receivableMapper.selectList(any())).thenReturn(Collections.singletonList(
                receivable(1L, LocalDate.of(2026, 12, 20), "1000", "400",
                        ReceivableStatusEnum.PARTIAL.getStatus())));

        List<AgingDetailRespVO> details = agingService.getAgingDetail(req(AS_OF_DATE));

        assertThat(details).hasSize(1);
        AgingDetailRespVO detail = details.get(0);
        assertThat(detail.getReceivableId()).isEqualTo(1L);
        assertThat(detail.getCustomerName()).isEqualTo("某某建设集团");
        assertThat(detail.getProjectName()).isEqualTo("某某工程");
        assertThat(detail.getContractName()).isEqualTo("某某工程业主合同");
        assertThat(detail.getOverdueDays()).isEqualTo(11);
        assertThat(detail.getBucket()).isEqualTo(ReceivableAgingBucketEnum.DAYS_0_30.getBucket());
        assertThat(detail.getBucketName()).isEqualTo(ReceivableAgingBucketEnum.DAYS_0_30.getName());
        assertThat(detail.getAmount()).isEqualByComparingTo("1000.000000");
        assertThat(detail.getReceivedAmount()).isEqualByComparingTo("400.000000");
        assertThat(detail.getUnreceivedAmount()).isEqualByComparingTo("600.000000");
    }

    @Test
    void summary_asOfDateNull_defaultsToday() {
        when(receivableMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(retentionMapper.selectList(any())).thenReturn(Collections.emptyList());

        AgingSummaryRespVO summary = agingService.getAgingSummary(req(null));

        assertThat(summary.getAsOfDate()).isEqualTo(LocalDate.now());
        assertThat(summary.getTotalUnreceivedAmount()).isEqualByComparingTo("0.000000");
        assertThat(summary.getRetentionBalance()).isEqualByComparingTo("0.000000");
        assertThat(summary.getBuckets()).hasSize(6);
    }

    private void stubNames() {
        ErpProjectDO project = ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build();
        ErpContractDO contract = ErpContractDO.builder().id(CONTRACT_ID)
                .name("某某工程业主合同").build();
        ErpCustomerDO customer = ErpCustomerDO.builder().id(CUSTOMER_ID).name("某某建设集团").build();
        when(projectService.getProjectList(any())).thenReturn(Collections.singletonList(project));
        when(contractMapper.selectByIds(any())).thenReturn(Collections.singletonList(contract));
        when(erpAdapter.getCustomerMap(any())).thenReturn(Map.of(CUSTOMER_ID, customer));
    }

    private static AgingReqVO req(LocalDate asOfDate) {
        AgingReqVO reqVO = new AgingReqVO();
        reqVO.setAsOfDate(asOfDate);
        return reqVO;
    }

    private static AgingBucketVO bucket(AgingSummaryRespVO summary, ReceivableAgingBucketEnum bucket) {
        return summary.getBuckets().stream()
                .filter(item -> bucket.getBucket().equals(item.getBucket()))
                .findFirst().orElseThrow();
    }

    private static ErpFinReceivableDO receivable(Long id, LocalDate dueDate, String amount,
                                                       String receivedAmount, Integer status) {
        BigDecimal amountValue = new BigDecimal(amount);
        BigDecimal receivedValue = new BigDecimal(receivedAmount);
        return ErpFinReceivableDO.builder()
                .id(id)
                .no("YS2026111800" + id)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .customerId(CUSTOMER_ID)
                .sourceType(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType())
                .receivableDate(dueDate.minusDays(30))
                .dueDate(dueDate)
                .amount(amountValue)
                .receivedAmount(receivedValue)
                .unreceivedAmount(amountValue.subtract(receivedValue))
                .status(status)
                .build();
    }

    private static ErpFinRetentionDO retention(Long id, String balance, Integer status) {
        return ErpFinRetentionDO.builder()
                .id(id)
                .no("ZBJ2026111800" + id)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .retentionType("QUALITY")
                .balanceAmount(new BigDecimal(balance))
                .status(status)
                .build();
    }

}
