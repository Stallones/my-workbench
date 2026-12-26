package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixDayRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixGrandTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixWorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpAttendanceMealMatrixService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 劳务餐费台账、餐费汇总单与考勤就餐矩阵 MCP 工具单元测试
 */
@ExtendWith(MockitoExtension.class)
class LaborMealToolTest {

    @Mock
    private ErpMealRecordService mealRecordService;
    @Mock
    private ErpAttendanceMealMatrixService attendanceMealMatrixService;
    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private McpIdempotencyService idempotencyService;

    private LaborMealTool laborMealTool;

    @BeforeEach
    void setUp() {
        laborMealTool = new LaborMealTool(
                mealRecordService, attendanceMealMatrixService, memoryService, idempotencyService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryMealRecords_normalizesMealTypeAndReturnsSummary() {
        MealRecordRespVO record = new MealRecordRespVO();
        record.setId(101L);
        record.setNo("CF20261201001");
        record.setMealType("LUNCH");
        record.setTotalAmount(new BigDecimal("45.00"));
        MealRecordSummaryRespVO summary = new MealRecordSummaryRespVO();
        summary.setRecordCount(1L);
        summary.setTotalMealCount(3L);
        summary.setTotalAmount(new BigDecimal("45.00"));

        when(mealRecordService.getMealRecordPage(any())).thenReturn(new PageResult<>(List.of(record), 1L));
        when(mealRecordService.getMealRecordSummary(any())).thenReturn(summary);

        McpToolResult result = laborMealTool.erpQueryMealRecords(
                12L, "2026-12-01", "2026-12-31", "lunch", 0, 0, "工地食堂", 1, 20);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(20);
        assertThat(data.get("summary")).isSameAs(summary);
        assertThat((List<MealRecordRespVO>) data.get("items")).hasSize(1);

        ArgumentCaptor<MealRecordPageReqVO> captor = ArgumentCaptor.forClass(MealRecordPageReqVO.class);
        verify(mealRecordService).getMealRecordPage(captor.capture());
        MealRecordPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(12L);
        assertThat(req.getMealType()).isEqualTo("LUNCH");
        assertThat(req.getMealDateRange()).containsExactly(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(req.getPayeeName()).isEqualTo("工地食堂");
    }

    @Test
    void queryMealRecords_invalidMealType_returnsValidationError() {
        McpToolResult result = laborMealTool.erpQueryMealRecords(
                12L, null, null, "BREAKFAST", null, null, null, 1, 20);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(mealRecordService, never()).getMealRecordPage(any());
    }

    @Test
    void saveMealRecordDraft_usesDefaultUnitPriceMemoryAliasAndNeverConfirms() {
        LocalDate mealDate = LocalDate.of(2026, 12, 2);
        when(idempotencyService.getCachedResult("erp_save_meal_record_draft", "idem-meal-1"))
                .thenReturn(Optional.empty());
        when(mealRecordService.getDefaultUnitPrice(12L, "LUNCH")).thenReturn(new BigDecimal("18.00"));
        when(mealRecordService.getCandidates(12L, mealDate)).thenReturn(List.of(
                candidate(1024L, "王建国", true),
                candidate(1039L, "王小军", true),
                candidate(1055L, "张三", false)
        ));
        when(memoryService.getContent("project-12")).thenReturn(AiMemoryContentRespVO.builder()
                .section1Rows(List.of(MemoryMarkdownEngine.MemoryTableRow.builder()
                        .key("老王")
                        .type("WORKER")
                        .targetId("1024")
                        .standardName("王建国")
                        .build()))
                .build());
        when(memoryService.getContent("global")).thenReturn(AiMemoryContentRespVO.builder()
                .section1Rows(Collections.emptyList()).build());
        when(mealRecordService.saveMealRecord(any())).thenReturn(8001L);

        MealRecordRespVO saved = new MealRecordRespVO();
        saved.setId(8001L);
        saved.setNo("CF20261202001");
        saved.setStatus(0);
        saved.setMealCount(3);
        saved.setTotalAmount(new BigDecimal("54.00"));
        saved.setPayeeName("工地食堂");
        when(mealRecordService.getMealRecord(8001L)).thenReturn(saved);

        McpToolResult result = laborMealTool.erpSaveMealRecordDraft(
                12L,
                "2026-12-02",
                "lunch",
                null,
                "工地食堂",
                List.of("张三"),
                List.of(LaborMealTool.MealRecordLineItem.builder()
                        .workerName("老王")
                        .mealPortions(2)
                        .remark("加饭")
                        .build()),
                "中午班组餐",
                "idem-meal-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.MEAL_RECORD);
        assertThat(result.getBizRef().getBizId()).isEqualTo(8001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("CF20261202001");

        ArgumentCaptor<MealRecordSaveReqVO> captor = ArgumentCaptor.forClass(MealRecordSaveReqVO.class);
        verify(mealRecordService).saveMealRecord(captor.capture());
        MealRecordSaveReqVO reqVO = captor.getValue();
        assertThat(reqVO.getProjectId()).isEqualTo(12L);
        assertThat(reqVO.getMealType()).isEqualTo("LUNCH");
        assertThat(reqVO.getUnitPrice()).isEqualByComparingTo("18.00");
        assertThat(reqVO.getItems()).hasSize(2);
        assertThat(reqVO.getItems().get(0).getWorkerId()).isEqualTo(1024L);
        assertThat(reqVO.getItems().get(0).getMealPortions()).isEqualTo(2);
        assertThat(reqVO.getItems().get(1).getWorkerId()).isEqualTo(1055L);
        assertThat(reqVO.getItems().get(1).getMealPortions()).isEqualTo(1);

        // 安全红线：严禁直接确认或一键保存并确认
        verify(mealRecordService, never()).confirmMealRecord(any());
        verify(mealRecordService, never()).saveAndConfirmMealRecord(any());
        verify(idempotencyService).cacheResult(eq("erp_save_meal_record_draft"), eq("idem-meal-1"), eq(result));
    }

    @Test
    void saveMealRecordDraft_ambiguousZeroAndMultipleMatches_doNotPersist() {
        LocalDate mealDate = LocalDate.of(2026, 12, 2);
        when(mealRecordService.getCandidates(12L, mealDate)).thenReturn(List.of(
                candidate(1024L, "王建国", true),
                candidate(1039L, "王小军", true)
        ));
        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section1Rows(Collections.emptyList()).build());

        McpToolResult multiMatch = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "DINNER", new BigDecimal("20"), null,
                List.of("老王"), null, null, null);
        assertThat(multiMatch.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(multiMatch.getCandidates()).hasSize(2);

        McpToolResult zeroMatch = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "DINNER", new BigDecimal("20"), null,
                List.of("赵六"), null, null, null);
        assertThat(zeroMatch.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(zeroMatch.getCandidates()).hasSize(2);

        verify(mealRecordService, never()).saveMealRecord(any());
        verify(mealRecordService, never()).confirmMealRecord(any());
        verify(mealRecordService, never()).saveAndConfirmMealRecord(any());
    }

    @Test
    void saveMealRecordDraft_duplicateWorkerOrInvalidWorkerIdOrInvalidPortions_returnsValidationError() {
        LocalDate mealDate = LocalDate.of(2026, 12, 2);
        when(mealRecordService.getCandidates(12L, mealDate)).thenReturn(List.of(
                candidate(1024L, "王建国", true)
        ));
        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section1Rows(Collections.emptyList()).build());

        McpToolResult dup = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "LUNCH", new BigDecimal("18"), null,
                List.of("王建国"),
                List.of(LaborMealTool.MealRecordLineItem.builder().workerId(1024L).mealPortions(1).build()),
                null, null);
        assertThat(dup.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);

        McpToolResult notInCandidates = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "LUNCH", new BigDecimal("18"), null,
                null,
                List.of(LaborMealTool.MealRecordLineItem.builder().workerId(9999L).mealPortions(1).build()),
                null, null);
        assertThat(notInCandidates.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);

        McpToolResult badPortions = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "LUNCH", new BigDecimal("18"), null,
                null,
                List.of(LaborMealTool.MealRecordLineItem.builder().workerId(1024L).mealPortions(0).build()),
                null, null);
        assertThat(badPortions.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);

        verify(mealRecordService, never()).saveMealRecord(any());
        verify(mealRecordService, never()).confirmMealRecord(any());
        verify(mealRecordService, never()).saveAndConfirmMealRecord(any());
    }

    @Test
    void saveMealRecordDraft_missingDefaultUnitPrice_returnsValidationError() {
        when(mealRecordService.getDefaultUnitPrice(12L, "DINNER")).thenReturn(null);

        McpToolResult result = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "DINNER", null, null,
                List.of("王建国"), null, null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(mealRecordService, never()).saveMealRecord(any());
    }

    @Test
    void saveMealRecordDraft_idempotencyHit_returnsCachedResultWithoutSaving() {
        McpToolResult cached = McpToolResult.ok(
                "已命中幂等缓存",
                new McpToolResult.BizRef(DocumentBizTypeConstants.MEAL_RECORD, 8001L, "CF20261202001"),
                Map.of("id", 8001L));
        when(idempotencyService.getCachedResult("erp_save_meal_record_draft", "idem-hit"))
                .thenReturn(Optional.of(cached));

        McpToolResult result = laborMealTool.erpSaveMealRecordDraft(
                12L, "2026-12-02", "LUNCH", new BigDecimal("18"), null,
                List.of("王建国"), null, null, "idem-hit");

        assertThat(result).isSameAs(cached);
        verify(mealRecordService, never()).saveMealRecord(any());
        verify(mealRecordService, never()).confirmMealRecord(any());
        verify(mealRecordService, never()).saveAndConfirmMealRecord(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryMealSettlements_mapsKeywordAndDateRange() {
        MealSettlementRespVO settlement = new MealSettlementRespVO();
        settlement.setId(9001L);
        settlement.setNo("CFHZ202612001");
        MealSettlementSummaryRespVO summary = new MealSettlementSummaryRespVO();
        summary.setSettlementCount(1L);
        summary.setTotalAmount(new BigDecimal("360.00"));

        when(mealRecordService.getMealSettlementPage(any())).thenReturn(new PageResult<>(List.of(settlement), 1L));
        when(mealRecordService.getMealSettlementSummary(any())).thenReturn(summary);

        McpToolResult result = laborMealTool.erpQueryMealSettlements(
                12L, "CFHZ202612", "2026-12-01", "2026-12-31", "工地食堂", 0, 2, 10);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(2);
        assertThat(data.get("pageSize")).isEqualTo(10);
        assertThat(data.get("summary")).isSameAs(summary);

        ArgumentCaptor<MealSettlementPageReqVO> captor = ArgumentCaptor.forClass(MealSettlementPageReqVO.class);
        verify(mealRecordService).getMealSettlementPage(captor.capture());
        MealSettlementPageReqVO req = captor.getValue();
        assertThat(req.getNo()).isEqualTo("CFHZ202612");
        assertThat(req.getDateRange()).containsExactly(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(req.getPayeeName()).isEqualTo("工地食堂");
        assertThat(req.getPaymentStatus()).isEqualTo(0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryAttendanceMealMatrix_validAndInvalidInputs() {
        McpToolResult missingProject = laborMealTool.erpQueryAttendanceMealMatrix(null, "2026-12");
        assertThat(missingProject.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);

        McpToolResult badMonth = laborMealTool.erpQueryAttendanceMealMatrix(12L, "2026-13");
        assertThat(badMonth.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);

        AttendanceMealMatrixTotalsRespVO confirmed = new AttendanceMealMatrixTotalsRespVO();
        confirmed.setAttendanceDays(new BigDecimal("10.0"));
        confirmed.setLunchPortions(8L);
        confirmed.setDinnerPortions(5L);
        confirmed.setMealAmount(new BigDecimal("234.00"));
        confirmed.setAttendanceAmount(new BigDecimal("3500.00"));

        AttendanceMealMatrixTotalsRespVO unconfirmed = new AttendanceMealMatrixTotalsRespVO();
        unconfirmed.setAttendanceDays(new BigDecimal("2.0"));
        unconfirmed.setLunchPortions(2L);
        unconfirmed.setDinnerPortions(1L);
        unconfirmed.setMealAmount(new BigDecimal("54.00"));
        unconfirmed.setAttendanceAmount(new BigDecimal("700.00"));

        AttendanceMealMatrixGrandTotalsRespVO grandTotals = new AttendanceMealMatrixGrandTotalsRespVO();
        grandTotals.setConfirmed(confirmed);
        grandTotals.setUnconfirmed(unconfirmed);

        AttendanceMealMatrixRespVO matrix = new AttendanceMealMatrixRespVO();
        matrix.setProjectId(12L);
        matrix.setSelectedMonth("2026-12");
        matrix.setHasRecords(true);
        matrix.setWorkers(List.of(new AttendanceMealMatrixWorkerRespVO(), new AttendanceMealMatrixWorkerRespVO()));
        matrix.setDays(List.of(new AttendanceMealMatrixDayRespVO()));
        matrix.setGrandTotals(grandTotals);

        when(attendanceMealMatrixService.getMonthlyMatrix(12L, "2026-12")).thenReturn(matrix);

        McpToolResult ok = laborMealTool.erpQueryAttendanceMealMatrix(12L, "2026-12");
        assertThat(ok.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) ok.getData();
        assertThat(data.get("matrix")).isSameAs(matrix);
        assertThat(data.get("hasRecords")).isEqualTo(true);
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertThat(summary.get("workerCount")).isEqualTo(2);
        assertThat(summary.get("dayCount")).isEqualTo(1);
        assertThat(summary.get("totalMealPortions")).isEqualTo(16L);
        assertThat(summary.get("confirmedLunchPortions")).isEqualTo(8L);
        assertThat(summary.get("confirmedDinnerPortions")).isEqualTo(5L);
        assertThat(summary.get("unconfirmedLunchPortions")).isEqualTo(2L);
        assertThat(summary.get("unconfirmedDinnerPortions")).isEqualTo(1L);
    }

    private MealRecordCandidateRespVO candidate(Long id, String name, boolean checkedInToday) {
        MealRecordCandidateRespVO vo = new MealRecordCandidateRespVO();
        vo.setWorkerId(id);
        vo.setWorkerNo("GR" + id);
        vo.setWorkerName(name);
        vo.setCheckedInToday(checkedInToday);
        return vo;
    }

}
