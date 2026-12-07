package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验收测试 2：目标 1 — 打卡合照直传原图不识图、人名歧义 AMBIGUOUS 拦截、正常建单与附件挂载
 */
@ExtendWith(MockitoExtension.class)
class LaborCheckInToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpWorkLogService workLogService;
    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;

    private LaborCheckInTool laborCheckInTool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        laborCheckInTool = new LaborCheckInTool(workLogService, memoryService, mediaIngestService, idempotencyService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void submitDailyCheckin_ambiguousNameWithoutMemory_returnsAmbiguousAndDoesNotPersist() {
        LocalDate workDate = LocalDate.of(2026, 11, 27);
        when(workLogService.getCheckInCandidates(12L, workDate)).thenReturn(List.of(
                candidate(1024L, "王建国", 10L),
                candidate(1039L, "王小军", 10L),
                candidate(1055L, "张三", 11L)
        ));
        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section1Rows(Collections.emptyList()).build());

        McpToolResult result = laborCheckInTool.erpSubmitDailyCheckin(
                12L,
                "2026-11-27",
                List.of("张三"),
                List.of(LaborCheckInTool.CheckInOverride.builder()
                        .workerName("老王")
                        .overtimeHours(new BigDecimal("3"))
                        .build()),
                "晴",
                null,
                null,
                null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getCandidates()).hasSize(2);
        verify(workLogService, never()).saveAndLockWorkLog(any());
        verifyNoInteractions(fileService);
    }

    @Test
    void submitDailyCheckin_withMemoryAndPhoto_attachesOriginalImageWithoutVisionAndLocksWorkLog() throws Exception {
        Path checkinPhoto = allowedMediaDir.resolve("checkin-group.jpg");
        byte[] imgBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x11};
        Files.write(checkinPhoto, imgBytes);

        String photoUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/WORK_LOG/checkin-group.jpg";
        when(fileService.createFile(eq(imgBytes), eq("checkin-group.jpg"), eq("ai-mcp/WORK_LOG"), eq("image/jpeg")))
                .thenReturn(photoUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(7001L);
        fileDO.setUrl(photoUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        LocalDate workDate = LocalDate.of(2026, 11, 27);
        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(workLogService.getCheckInCandidates(12L, workDate)).thenReturn(List.of(
                candidate(1024L, "王建国", 10L),
                candidate(1039L, "王小军", 10L),
                candidate(1055L, "张三", 11L)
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

        when(workLogService.saveAndLockWorkLog(any())).thenReturn(5001L);
        WorkLogRespVO savedResp = new WorkLogRespVO();
        savedResp.setId(5001L);
        savedResp.setNo("JG20261127003");
        savedResp.setStatus(5);
        savedResp.setTotalAmount(new BigDecimal("816.666667"));
        when(workLogService.getWorkLog(5001L)).thenReturn(savedResp);

        McpToolResult result = laborCheckInTool.erpSubmitDailyCheckin(
                12L,
                "2026-11-27",
                List.of("张三"),
                List.of(LaborCheckInTool.CheckInOverride.builder()
                        .workerName("老王")
                        .overtimeHours(new BigDecimal("3"))
                        .overtimeMultiplier(new BigDecimal("1.5"))
                        .build()),
                "晴",
                "东区打卡",
                List.of(checkinPhoto.toString()),
                "idem-checkin-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.WORK_LOG);
        assertThat(result.getBizRef().getBizId()).isEqualTo(5001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("JG20261127003");

        ArgumentCaptor<WorkLogSaveReqVO> saveCaptor = ArgumentCaptor.forClass(WorkLogSaveReqVO.class);
        verify(workLogService).saveAndLockWorkLog(saveCaptor.capture());
        WorkLogSaveReqVO reqVO = saveCaptor.getValue();
        assertThat(reqVO.getProjectId()).isEqualTo(12L);
        assertThat(reqVO.getWorkDate()).isEqualTo(workDate);
        assertThat(reqVO.getAttachments()).hasSize(1);
        assertThat(reqVO.getAttachments().get(0).getFileUrl()).isEqualTo(photoUrl);
        assertThat(reqVO.getAttachments().get(0).getFileId()).isEqualTo(7001L);

        assertThat(reqVO.getItems()).hasSize(3);
        var wang = reqVO.getItems().stream().filter(i -> i.getWorkerId().equals(1024L)).findFirst().orElseThrow();
        assertThat(wang.getAttendanceType()).isEqualTo(AttendanceTypeEnum.FULL.getType());
        assertThat(wang.getOvertimeHours()).isEqualByComparingTo("3");
        assertThat(wang.getOvertimeMultiplier()).isEqualByComparingTo("1.5");

        var zhang = reqVO.getItems().stream().filter(i -> i.getWorkerId().equals(1055L)).findFirst().orElseThrow();
        assertThat(zhang.getAttendanceType()).isEqualTo(AttendanceTypeEnum.LEAVE.getType());
        assertThat(zhang.getNormalHours()).isEqualByComparingTo("0");

        var wang2 = reqVO.getItems().stream().filter(i -> i.getWorkerId().equals(1039L)).findFirst().orElseThrow();
        assertThat(wang2.getAttendanceType()).isEqualTo(AttendanceTypeEnum.FULL.getType());

        assertThat(McpAuditContext.get().getMediaUrls()).containsExactly(photoUrl);
        verify(idempotencyService).cacheResult(eq("erp_submit_daily_checkin"), eq("idem-checkin-1"), eq(result));
    }

    private WorkLogCheckInCandidateRespVO candidate(Long id, String name, Long workTypeId) {
        WorkLogCheckInCandidateRespVO vo = new WorkLogCheckInCandidateRespVO();
        vo.setWorkerId(id);
        vo.setWorkerNo("GR" + id);
        vo.setWorkerName(name);
        vo.setWorkTypeId(workTypeId);
        vo.setDailyWage(new BigDecimal("350"));
        return vo;
    }

}
