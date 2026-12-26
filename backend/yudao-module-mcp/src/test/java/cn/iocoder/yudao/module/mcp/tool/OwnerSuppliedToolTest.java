package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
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
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Group D：甲供入库与甲供退回 MCP 工具单元测试
 */
@ExtendWith(MockitoExtension.class)
class OwnerSuppliedToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpOwnerSuppliedInService ownerSuppliedInService;
    @Mock
    private ErpOwnerReturnService ownerReturnService;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpFinAttachmentMapper finAttachmentMapper;
    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;

    private OwnerSuppliedTool ownerSuppliedTool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        ownerSuppliedTool = new OwnerSuppliedTool(
                ownerSuppliedInService,
                ownerReturnService,
                pricingItemService,
                projectWarehouseMapper,
                finAttachmentMapper,
                memoryService,
                mediaIngestService,
                idempotencyService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void createOwnerSuppliedIn_successWithMemoryAndExactNameAndAttachments() throws Exception {
        Path img1 = allowedMediaDir.resolve("sign1.jpg");
        Path img2 = allowedMediaDir.resolve("sign2.png");
        byte[] jpgBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, 0x01};
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        Files.write(img1, jpgBytes);
        Files.write(img2, pngBytes);

        String url1 = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/OWNER_SUPPLIED_IN/sign1.jpg";
        String url2 = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/OWNER_SUPPLIED_IN/sign2.png";
        when(fileService.createFile(eq(jpgBytes), eq("sign1.jpg"), eq("ai-mcp/OWNER_SUPPLIED_IN"), eq("image/jpeg")))
                .thenReturn(url1);
        when(fileService.createFile(eq(pngBytes), eq("sign2.png"), eq("ai-mcp/OWNER_SUPPLIED_IN"), eq("image/png")))
                .thenReturn(url2);
        FileDO f1 = new FileDO();
        f1.setId(901L);
        f1.setUrl(url1);
        FileDO f2 = new FileDO();
        f2.setId(902L);
        f2.setUrl(url2);
        when(fileMapper.selectList(any())).thenReturn(List.of(f1), List.of(f2));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        ErpProjectWarehouseDO defWh = new ErpProjectWarehouseDO();
        defWh.setProjectId(1024L);
        defWh.setWarehouseId(200L);
        when(projectWarehouseMapper.selectDefaultByProjectId(1024L)).thenReturn(defWh);

        // 项目记忆第 3 节精确别名命中“镀锌管50” -> 3113
        AiMemoryContentRespVO projectMem = AiMemoryContentRespVO.builder()
                .scope("project-1024")
                .section3Rows(List.of(MemoryMarkdownEngine.MemoryTableRow.builder()
                        .key("镀锌管50").type("PRICING_ITEM").targetId("3113").standardName("镀锌钢管 DN50").build()))
                .build();
        when(memoryService.getContent("project-1024")).thenReturn(projectMem);
        when(memoryService.getContent("global")).thenReturn(AiMemoryContentRespVO.builder()
                .scope("global").section3Rows(Collections.emptyList()).build());

        when(pricingItemService.getPricingItemSimpleList(1024L, 300L, null, null, "镀锌管50"))
                .thenReturn(Collections.emptyList());

        PricingItemSimpleRespVO exactPipe = new PricingItemSimpleRespVO();
        exactPipe.setId(3114L);
        exactPipe.setCode("QD-002");
        exactPipe.setName("无缝钢管");
        exactPipe.setUnit("米");
        PricingItemSimpleRespVO elbow = new PricingItemSimpleRespVO();
        elbow.setId(3115L);
        elbow.setCode("QD-003");
        elbow.setName("无缝钢管弯头");
        elbow.setUnit("个");
        when(pricingItemService.getPricingItemSimpleList(1024L, 300L, null, null, "无缝钢管"))
                .thenReturn(List.of(exactPipe, elbow));

        when(ownerSuppliedInService.createOwnerSuppliedIn(any())).thenReturn(5001L);
        ErpStockInDO saved = new ErpStockInDO();
        saved.setId(5001L);
        saved.setNo("JGRK20261127001");
        saved.setStatus(ErpAuditStatus.PROCESS.getStatus());
        saved.setTotalCount(new BigDecimal("15"));
        when(ownerSuppliedInService.getOwnerSuppliedIn(5001L)).thenReturn(saved);

        List<OwnerSuppliedTool.OwnerSuppliedLineItem> items = List.of(
                OwnerSuppliedTool.OwnerSuppliedLineItem.builder()
                        .pricingKeyword("镀锌管50").count(new BigDecimal("10")).remark("主材到场").build(),
                OwnerSuppliedTool.OwnerSuppliedLineItem.builder()
                        .pricingKeyword("无缝钢管").count(new BigDecimal("5")).build()
        );

        McpToolResult result = ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                1024L, 300L, null, 88L, "2026-11-27T09:30:00", "2026-11-27", "苏A12345",
                items, List.of(img1.toString(), img2.toString()), "甲方送货到场", "idem-os-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo("OWNER_SUPPLIED_IN");
        assertThat(result.getBizRef().getBizId()).isEqualTo(5001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("JGRK20261127001");

        ArgumentCaptor<ErpOwnerSuppliedInSaveReqVO> reqCaptor = ArgumentCaptor.forClass(ErpOwnerSuppliedInSaveReqVO.class);
        verify(ownerSuppliedInService).createOwnerSuppliedIn(reqCaptor.capture());
        ErpOwnerSuppliedInSaveReqVO reqVO = reqCaptor.getValue();
        assertThat(reqVO.getWarehouseId()).isEqualTo(200L);
        assertThat(reqVO.getFileUrl()).isEqualTo(url1);
        assertThat(reqVO.getTruckNo()).isEqualTo("苏A12345");
        assertThat(reqVO.getItems()).extracting(ErpOwnerSuppliedInSaveReqVO.Item::getPricingItemId)
                .containsExactly(3113L, 3114L);

        // 严禁自动过账
        verify(ownerSuppliedInService, never()).updateOwnerSuppliedInStatus(anyLong(), anyInt());

        // 全部图片同步写入 erp_fin_attachment
        ArgumentCaptor<ErpFinAttachmentDO> attCaptor = ArgumentCaptor.forClass(ErpFinAttachmentDO.class);
        verify(finAttachmentMapper, times(2)).insert(attCaptor.capture());
        assertThat(attCaptor.getAllValues()).extracting(ErpFinAttachmentDO::getBizType)
                .containsOnly("OWNER_SUPPLIED_IN");
        assertThat(attCaptor.getAllValues()).extracting(ErpFinAttachmentDO::getFileUrl)
                .containsExactly(url1, url2);

        verify(idempotencyService).cacheResult(eq("erp_create_owner_supplied_in"), eq("idem-os-1"), any());
    }

    @Test
    void createOwnerSuppliedIn_ambiguousPricingKeyword_returnsAmbiguousWithoutWriteOrMedia() throws Exception {
        Path img = allowedMediaDir.resolve("sign.jpg");
        Files.write(img, new byte[]{1, 2, 3});

        ErpProjectWarehouseDO defWh = new ErpProjectWarehouseDO();
        defWh.setWarehouseId(200L);
        when(projectWarehouseMapper.selectDefaultByProjectId(1024L)).thenReturn(defWh);
        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section3Rows(Collections.emptyList()).build());

        PricingItemSimpleRespVO p1 = new PricingItemSimpleRespVO();
        p1.setId(1L);
        p1.setCode("A-01");
        p1.setName("钢管 DN50");
        PricingItemSimpleRespVO p2 = new PricingItemSimpleRespVO();
        p2.setId(2L);
        p2.setCode("A-02");
        p2.setName("钢管 DN80");
        when(pricingItemService.getPricingItemSimpleList(1024L, null, null, null, "钢管"))
                .thenReturn(List.of(p1, p2));

        McpToolResult result = ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                1024L, null, null, null, null, null, null,
                List.of(OwnerSuppliedTool.OwnerSuppliedLineItem.builder()
                        .pricingKeyword("钢管").count(new BigDecimal("5")).build()),
                List.of(img.toString()), null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getCandidates()).hasSize(2);
        verify(ownerSuppliedInService, never()).createOwnerSuppliedIn(any());
        verifyNoInteractions(fileService, finAttachmentMapper);
    }

    @Test
    void createOwnerSuppliedIn_zeroPricingMatch_returnsValidationErrorWithoutMedia() throws Exception {
        Path img = allowedMediaDir.resolve("sign.jpg");
        Files.write(img, new byte[]{1, 2, 3});

        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section3Rows(Collections.emptyList()).build());
        when(pricingItemService.getPricingItemSimpleList(1024L, null, null, null, "未知材料"))
                .thenReturn(Collections.emptyList());

        McpToolResult result = ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                1024L, null, 200L, null, null, null, null,
                List.of(OwnerSuppliedTool.OwnerSuppliedLineItem.builder()
                        .pricingKeyword("未知材料").count(new BigDecimal("3")).build()),
                List.of(img.toString()), null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(ownerSuppliedInService, never()).createOwnerSuppliedIn(any());
        verifyNoInteractions(fileService, finAttachmentMapper);
    }

    @Test
    void createOwnerReturn_successWithFallbackWarehouseAndFifoAndMedia() throws Exception {
        Path img = allowedMediaDir.resolve("return.jpg");
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, 0x02};
        Files.write(img, bytes);
        String url = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/OWNER_RETURN/return.jpg";
        when(fileService.createFile(eq(bytes), eq("return.jpg"), eq("ai-mcp/OWNER_RETURN"), eq("image/jpeg")))
                .thenReturn(url);
        FileDO f = new FileDO();
        f.setId(910L);
        f.setUrl(url);
        when(fileMapper.selectList(any())).thenReturn(List.of(f));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(projectWarehouseMapper.selectDefaultByProjectId(1024L)).thenReturn(null);
        ErpProjectWarehouseDO firstWh = new ErpProjectWarehouseDO();
        firstWh.setWarehouseId(205L);
        when(projectWarehouseMapper.selectListByProjectId(1024L)).thenReturn(List.of(firstWh));

        when(ownerReturnService.createOwnerReturn(any())).thenReturn(6001L);
        ErpStockOutDO saved = new ErpStockOutDO();
        saved.setId(6001L);
        saved.setNo("JGTH20261127001");
        saved.setStatus(ErpAuditStatus.PROCESS.getStatus());
        saved.setTotalCount(new BigDecimal("8"));
        when(ownerReturnService.getOwnerReturn(6001L)).thenReturn(saved);

        List<OwnerSuppliedTool.OwnerReturnLineItem> items = List.of(
                OwnerSuppliedTool.OwnerReturnLineItem.builder()
                        .pricingItemId(3113L).batchItemId(null).count(new BigDecimal("3")).build(),
                OwnerSuppliedTool.OwnerReturnLineItem.builder()
                        .pricingItemId(3114L).batchItemId(8192L).count(new BigDecimal("5")).build()
        );

        McpToolResult result = ownerSuppliedTool.erpCreateOwnerReturn(
                1024L, null, null, 88L, "2026-11-27T14:00:00",
                items, List.of(img.toString()), "余料退甲", "idem-or-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo("OWNER_RETURN");
        assertThat(result.getBizRef().getBizId()).isEqualTo(6001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("JGTH20261127001");

        ArgumentCaptor<ErpOwnerReturnSaveReqVO> reqCaptor = ArgumentCaptor.forClass(ErpOwnerReturnSaveReqVO.class);
        verify(ownerReturnService).createOwnerReturn(reqCaptor.capture());
        ErpOwnerReturnSaveReqVO reqVO = reqCaptor.getValue();
        assertThat(reqVO.getWarehouseId()).isEqualTo(205L);
        assertThat(reqVO.getFileUrl()).isEqualTo(url);
        assertThat(reqVO.getItems().get(0).getBatchItemId()).isNull();
        assertThat(reqVO.getItems().get(1).getBatchItemId()).isEqualTo(8192L);

        verify(ownerReturnService, never()).updateOwnerReturnStatus(anyLong(), anyInt());

        ArgumentCaptor<ErpFinAttachmentDO> attCaptor = ArgumentCaptor.forClass(ErpFinAttachmentDO.class);
        verify(finAttachmentMapper).insert(attCaptor.capture());
        assertThat(attCaptor.getValue().getBizType()).isEqualTo("OWNER_RETURN");
        assertThat(attCaptor.getValue().getBizId()).isEqualTo(6001L);
    }

    @Test
    void createOwnerSuppliedIn_idempotencyHit_returnsCachedResultDirectly() {
        McpToolResult cached = McpToolResult.ok("cached",
                new McpToolResult.BizRef("OWNER_SUPPLIED_IN", 5001L, "JGRK20261127001"),
                Collections.emptyMap());
        when(idempotencyService.getCachedResult("erp_create_owner_supplied_in", "idem-hit"))
                .thenReturn(Optional.of(cached));

        McpToolResult result = ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                1024L, null, null, null, null, null, null,
                Collections.emptyList(), null, null, "idem-hit");

        assertThat(result).isSameAs(cached);
        assertThat(McpAuditContext.get().getBizId()).isEqualTo(5001L);
        verifyNoInteractions(ownerSuppliedInService, pricingItemService, finAttachmentMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryOwnerSuppliedIns_mapsFiltersAndCapsPageSize() {
        ErpStockInDO row = new ErpStockInDO();
        row.setId(5001L);
        row.setNo("JGRK20261127001");
        row.setStatus(ErpAuditStatus.APPROVE.getStatus());
        when(ownerSuppliedInService.getOwnerSuppliedInPage(any()))
                .thenReturn(new PageResult<>(List.of(row), 1L));

        McpToolResult result = ownerSuppliedTool.erpQueryOwnerSuppliedIns(
                1024L, " JGRK ", 200L, 88L, 20, "2026-11-01", "2026-11-30", 0, 500);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(100);
        assertThat((List<ErpStockInDO>) data.get("items")).containsExactly(row);

        ArgumentCaptor<ErpOwnerSuppliedInPageReqVO> captor = ArgumentCaptor.forClass(ErpOwnerSuppliedInPageReqVO.class);
        verify(ownerSuppliedInService).getOwnerSuppliedInPage(captor.capture());
        ErpOwnerSuppliedInPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getNo()).isEqualTo("JGRK");
        assertThat(req.getWarehouseId()).isEqualTo(200L);
        assertThat(req.getCustomerId()).isEqualTo(88L);
        assertThat(req.getStatus()).isEqualTo(20);
        assertThat(req.getInTime()).containsExactly(
                LocalDateTime.of(2026, 11, 1, 0, 0, 0),
                LocalDateTime.of(2026, 11, 30, 23, 59, 59));
        assertThat(req.getPageNo()).isEqualTo(1);
        assertThat(req.getPageSize()).isEqualTo(100);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryOwnerReturns_mapsFiltersAndDefaultPagination() {
        ErpStockOutDO row = new ErpStockOutDO();
        row.setId(6001L);
        row.setNo("JGTH20261127001");
        row.setStatus(ErpAuditStatus.PROCESS.getStatus());
        when(ownerReturnService.getOwnerReturnPage(any()))
                .thenReturn(new PageResult<>(List.of(row), 1L));

        McpToolResult result = ownerSuppliedTool.erpQueryOwnerReturns(
                1024L, "JGTH", 205L, 88L, 10, "2026-11-10", null, null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(20);
        assertThat((List<ErpStockOutDO>) data.get("items")).containsExactly(row);

        ArgumentCaptor<ErpOwnerReturnPageReqVO> captor = ArgumentCaptor.forClass(ErpOwnerReturnPageReqVO.class);
        verify(ownerReturnService).getOwnerReturnPage(captor.capture());
        ErpOwnerReturnPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getNo()).isEqualTo("JGTH");
        assertThat(req.getWarehouseId()).isEqualTo(205L);
        assertThat(req.getCustomerId()).isEqualTo(88L);
        assertThat(req.getStatus()).isEqualTo(10);
        assertThat(req.getOutTime()).containsExactly(
                LocalDateTime.of(2026, 11, 10, 0, 0, 0),
                LocalDateTime.of(2099, 12, 31, 23, 59, 59));
        assertThat(req.getPageNo()).isEqualTo(1);
        assertThat(req.getPageSize()).isEqualTo(20);
    }

}
