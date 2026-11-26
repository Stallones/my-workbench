package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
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
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验收测试 3：目标 2 — 支付截图金额交叉校验告警阻断 & 确认后挂载 proofImages + attachments 建草稿
 */
@ExtendWith(MockitoExtension.class)
class ReimburseToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;

    private ReimburseTool reimburseTool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        reimburseTool = new ReimburseTool(reimburseService, workerService, mediaIngestService, idempotencyService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void createReimburseDraft_amountMismatchWithoutConfirm_returnsNeedConfirmWithWarning() {
        McpToolResult result = reimburseTool.erpCreateReimburseDraft(
                1024L,
                "2026-11-27",
                "刘工",
                null,
                null,
                "FUEL",
                new BigDecimal("280.00"),
                new BigDecimal("250.00"),
                "挖掘机加柴油",
                "WECHAT",
                null,
                false,
                null,
                null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        assertThat(result.getWarnings()).isNotEmpty();
        assertThat(result.getWarnings().get(0)).contains("280.00").contains("250.00");
        assertThat(McpAuditContext.get().getWarnings()).isNotEmpty();
        verify(reimburseService, never()).createReimburse(any());
    }

    @Test
    void createReimburseDraft_confirmedWithReceiptImage_createsReimburseWithProofImagesAndAttachments() throws Exception {
        Path receiptImg = allowedMediaDir.resolve("wechat-pay.png");
        byte[] bytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        Files.write(receiptImg, bytes);

        String receiptUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/REIMBURSE/wechat-pay.png";
        when(fileService.createFile(eq(bytes), eq("wechat-pay.png"), eq("ai-mcp/REIMBURSE"), eq("image/png")))
                .thenReturn(receiptUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(8001L);
        fileDO.setUrl(receiptUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(reimburseService.createReimburse(any())).thenReturn(901L);
        ReimburseRespVO respVO = new ReimburseRespVO();
        respVO.setId(901L);
        respVO.setNo("BX20261127001");
        respVO.setStatus(0);
        when(reimburseService.getReimburse(901L)).thenReturn(respVO);

        McpToolResult result = reimburseTool.erpCreateReimburseDraft(
                1024L,
                "2026-11-27",
                "刘工",
                null,
                null,
                "FUEL",
                new BigDecimal("280.00"),
                new BigDecimal("250.00"),
                "挖掘机加柴油",
                "WECHAT",
                List.of(receiptImg.toString()),
                true,
                "用户确认含5元手续费及30元辅料",
                "idem-reimburse-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.REIMBURSE);
        assertThat(result.getBizRef().getBizId()).isEqualTo(901L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("BX20261127001");
        assertThat(result.getWarnings()).isNotEmpty();

        ArgumentCaptor<ReimburseSaveReqVO> captor = ArgumentCaptor.forClass(ReimburseSaveReqVO.class);
        verify(reimburseService).createReimburse(captor.capture());
        ReimburseSaveReqVO savedReq = captor.getValue();
        assertThat(savedReq.getClaimantName()).isEqualTo("刘工");
        assertThat(savedReq.getClaimantType()).isEqualTo("OTHER");
        assertThat(savedReq.getExpenseCategory()).isEqualTo("FUEL");
        assertThat(savedReq.getOriginalPayChannel()).isEqualTo("WECHAT");
        assertThat(savedReq.getAmount()).isEqualByComparingTo("280.00");
        assertThat(savedReq.getProofImages()).containsExactly(receiptUrl);
        assertThat(savedReq.getAttachments()).hasSize(1);
        assertThat(savedReq.getAttachments().get(0).getFileUrl()).isEqualTo(receiptUrl);
        assertThat(savedReq.getAttachments().get(0).getFileId()).isEqualTo(8001L);

        verify(idempotencyService).cacheResult(eq("erp_create_reimburse_draft"), eq("idem-reimburse-1"), eq(result));
    }

}
