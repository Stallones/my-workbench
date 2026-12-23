package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.dal.mysql.statistics.ErpOverviewMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpOverviewServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpOverviewServiceImplTest {

    @InjectMocks
    private ErpOverviewServiceImpl overviewService;

    @Mock
    private ErpOverviewMapper overviewMapper;

    @Mock
    private AdminUserService adminUserService;

    @Test
    void testGetOverview_padsTrendAndNormalizesNulls() {
        LocalDate today = LocalDate.of(2026, 11, 30);

        ErpOverviewMapper.KeyCountDTO st0 = new ErpOverviewMapper.KeyCountDTO();
        st0.setBizKey("0");
        st0.setCount(1L);
        ErpOverviewMapper.KeyCountDTO st10 = new ErpOverviewMapper.KeyCountDTO();
        st10.setBizKey("10");
        st10.setCount(2L);
        when(overviewMapper.selectProjectCountByStatus()).thenReturn(List.of(st0, st10));
        when(overviewMapper.selectActiveWorkerCount()).thenReturn(30L);
        when(overviewMapper.selectTodayAttendance(today, 2L)).thenReturn(14);

        ErpOverviewMapper.PurchaseSummaryDTO purchaseSummary = new ErpOverviewMapper.PurchaseSummaryDTO();
        purchaseSummary.setCount(3L);
        purchaseSummary.setTotalAmount(null);
        when(overviewMapper.selectMonthPurchaseInSummary(any(LocalDateTime.class), any(LocalDateTime.class), eq(2L)))
                .thenReturn(purchaseSummary);
        when(overviewMapper.selectMonthShiftDays(any(LocalDate.class), any(LocalDate.class), eq(2L)))
                .thenReturn(null);
        when(overviewMapper.selectMonthDailyMeasureAmount(any(LocalDate.class), any(LocalDate.class), eq(2L)))
                .thenReturn(null);

        ErpOverviewMapper.KeyCountDTO workLogTodo = new ErpOverviewMapper.KeyCountDTO();
        workLogTodo.setBizKey("WORK_LOG_PENDING");
        workLogTodo.setCount(2L);
        ErpOverviewMapper.KeyCountDTO poTodo = new ErpOverviewMapper.KeyCountDTO();
        poTodo.setBizKey("PURCHASE_ORDER_UNAUDITED");
        poTodo.setCount(4L);
        ErpOverviewMapper.KeyCountDTO payrollTodo = new ErpOverviewMapper.KeyCountDTO();
        payrollTodo.setBizKey("PAYROLL_DRAFT");
        payrollTodo.setCount(1L);
        ErpOverviewMapper.KeyCountDTO payrollExtra = new ErpOverviewMapper.KeyCountDTO();
        payrollExtra.setBizKey("PAYROLL_DRAFT_EXTRA_GLOBAL");
        payrollExtra.setCount(3L);
        when(overviewMapper.selectTodoCounts(2L)).thenReturn(List.of(workLogTodo, poTodo, payrollTodo, payrollExtra));

        AdminUserDO gatewayUser = AdminUserDO.builder()
                .id(31700L)
                .username("ai-gateway")
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        when(overviewMapper.selectAiGatewayPendingCount("31700", 2L)).thenReturn(5L);

        ErpOverviewMapper.DateCountDTO d1 = new ErpOverviewMapper.DateCountDTO();
        d1.setBizDate(LocalDate.of(2026, 11, 27));
        d1.setHeadcount(12);
        ErpOverviewMapper.DateCountDTO d2 = new ErpOverviewMapper.DateCountDTO();
        d2.setBizDate(LocalDate.of(2026, 11, 30));
        d2.setHeadcount(14);
        when(overviewMapper.selectAttendanceTrend(today.minusDays(6), today, 2L))
                .thenReturn(List.of(d1, d2));

        ErpOverviewMapper.ProjectRowDTO row = new ErpOverviewMapper.ProjectRowDTO();
        row.setId(2L);
        row.setName("镇江项目管道安装");
        row.setStatus(0);
        row.setStartDate(LocalDate.of(2026, 11, 20));
        row.setTodayAttendance(14);
        row.setMonthDailyMeasureAmount(null);
        row.setPendingCount(5L);
        when(overviewMapper.selectActiveProjects(eq(today), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(row));

        ErpOverviewMapper.KeyCountDTO stockA = new ErpOverviewMapper.KeyCountDTO();
        stockA.setBizKey("A");
        stockA.setCount(6L);
        when(overviewMapper.selectStockItemCounts(2L)).thenReturn(List.of(stockA));

        ErpOverviewRespVO result = overviewService.getOverview(2L, today);

        assertThat(result.getToday()).isEqualTo("2026-11-30");
        assertThat(result.getProjectId()).isEqualTo(2L);
        assertThat(result.getKpi().getProjectTotal()).isEqualTo(3L);
        assertThat(result.getKpi().getProjectActive()).isEqualTo(2L);
        assertThat(result.getKpi().getProjectNotStarted()).isEqualTo(1L);
        assertThat(result.getKpi().getWorkerActive()).isEqualTo(30L);
        assertThat(result.getKpi().getTodayAttendance()).isEqualTo(14);
        assertThat(result.getKpi().getMonthPurchaseInCount()).isEqualTo(3L);
        assertThat(result.getKpi().getMonthPurchaseInAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.getKpi().getMonthShiftDays()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.getKpi().getMonthDailyMeasureAmount()).isEqualByComparingTo(BigDecimal.ZERO);

        assertThat(result.getTodos()).hasSize(16);
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("WORK_LOG_PENDING");
            assertThat(t.getCount()).isEqualTo(2L);
        });
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("PURCHASE_ORDER_UNAUDITED");
            assertThat(t.getCount()).isEqualTo(4L);
        });
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("WORKER_DISABLED");
            assertThat(t.getCount()).isEqualTo(0L);
        });
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("PAYROLL_DRAFT");
            assertThat(t.getCount()).isEqualTo(1L);
            assertThat(t.getExtraGlobalCount()).isEqualTo(3L);
        });
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("AI_GATEWAY_PENDING");
            assertThat(t.getCount()).isEqualTo(5L);
        });
        verify(overviewMapper).selectAiGatewayPendingCount("31700", 2L);

        assertThat(result.getAttendanceTrend()).hasSize(7);
        assertThat(result.getAttendanceTrend().get(0).getDate()).isEqualTo("2026-11-24");
        assertThat(result.getAttendanceTrend().get(0).getHeadcount()).isEqualTo(0);
        assertThat(result.getAttendanceTrend().get(3).getDate()).isEqualTo("2026-11-27");
        assertThat(result.getAttendanceTrend().get(3).getHeadcount()).isEqualTo(12);
        assertThat(result.getAttendanceTrend().get(6).getDate()).isEqualTo("2026-11-30");
        assertThat(result.getAttendanceTrend().get(6).getHeadcount()).isEqualTo(14);

        assertThat(result.getProjects()).hasSize(1);
        assertThat(result.getProjects().get(0).getStartDate()).isEqualTo("2026-11-20");
        assertThat(result.getProjects().get(0).getMonthDailyMeasureAmount()).isEqualByComparingTo(BigDecimal.ZERO);

        assertThat(result.getStock().getOwnerAItemCount()).isEqualTo(6L);
        assertThat(result.getStock().getOwnerBItemCount()).isEqualTo(0L);
    }

    @Test
    void testGetOverview_allProjects_leavesExtraGlobalCountNullAndUsesGatewayUserId() {
        LocalDate today = LocalDate.of(2026, 11, 30);
        ErpOverviewMapper.KeyCountDTO payrollTodo = new ErpOverviewMapper.KeyCountDTO();
        payrollTodo.setBizKey("PAYROLL_DRAFT");
        payrollTodo.setCount(4L);
        ErpOverviewMapper.KeyCountDTO payrollExtra = new ErpOverviewMapper.KeyCountDTO();
        payrollExtra.setBizKey("PAYROLL_DRAFT_EXTRA_GLOBAL");
        payrollExtra.setCount(9L);
        when(overviewMapper.selectTodoCounts(null)).thenReturn(List.of(payrollTodo, payrollExtra));

        AdminUserDO gatewayUser = AdminUserDO.builder()
                .id(42L)
                .username("ai-gateway")
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        when(overviewMapper.selectAiGatewayPendingCount("42", null)).thenReturn(7L);

        ErpOverviewRespVO result = overviewService.getOverview(null, today);

        assertThat(result.getTodos()).hasSize(16);
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("PAYROLL_DRAFT");
            assertThat(t.getCount()).isEqualTo(4L);
            assertThat(t.getExtraGlobalCount()).isNull();
        });
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("AI_GATEWAY_PENDING");
            assertThat(t.getCount()).isEqualTo(7L);
        });
        verify(overviewMapper).selectAiGatewayPendingCount("42", null);
    }

    @Test
    void testGetOverview_gatewayUserMissing_returnsZeroWithoutQuerying() {
        LocalDate today = LocalDate.of(2026, 11, 30);
        when(overviewMapper.selectTodoCounts(null)).thenReturn(List.of());
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(null);

        ErpOverviewRespVO result = overviewService.getOverview(null, today);

        assertThat(result.getTodos()).hasSize(16);
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("AI_GATEWAY_PENDING");
            assertThat(t.getCount()).isEqualTo(0L);
        });
        verify(overviewMapper, never()).selectAiGatewayPendingCount(any(), any());
    }

    @Test
    void testGetOverview_gatewayUserDisabled_returnsZeroWithoutQuerying() {
        LocalDate today = LocalDate.of(2026, 11, 30);
        when(overviewMapper.selectTodoCounts(2L)).thenReturn(List.of());
        AdminUserDO disabledUser = AdminUserDO.builder()
                .id(99L)
                .username("ai-gateway")
                .status(CommonStatusEnum.DISABLE.getStatus())
                .build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(disabledUser);

        ErpOverviewRespVO result = overviewService.getOverview(2L, today);

        assertThat(result.getTodos()).hasSize(16);
        assertThat(result.getTodos()).anySatisfy(t -> {
            assertThat(t.getKey()).isEqualTo("AI_GATEWAY_PENDING");
            assertThat(t.getCount()).isEqualTo(0L);
        });
        verify(overviewMapper, never()).selectAiGatewayPendingCount(any(), any());
    }

}
