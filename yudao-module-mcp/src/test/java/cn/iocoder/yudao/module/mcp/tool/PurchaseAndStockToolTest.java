package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpConfirmTokenService;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验收测试 4：目标 3 — 采购 BigDecimal 核算阻断、两阶段确认令牌签发、防篡改指纹校验与审核入库
 */
@ExtendWith(MockitoExtension.class)
class PurchaseAndStockToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpFinAttachmentMapper finAttachmentMapper;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private final Map<String, String> redisStore = new ConcurrentHashMap<>();
    private PurchaseAndStockTool purchaseAndStockTool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().doAnswer(inv -> {
            redisStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        lenient().when(valueOperations.get(anyString())).thenAnswer(inv -> redisStore.get(inv.<String>getArgument(0)));
        lenient().when(valueOperations.getAndDelete(anyString())).thenAnswer(inv -> redisStore.remove(inv.<String>getArgument(0)));

        McpConfirmTokenService confirmTokenService = new McpConfirmTokenService(stringRedisTemplate);
        purchaseAndStockTool = new PurchaseAndStockTool(
                purchaseOrderService,
                purchaseInService,
                purchaseInMapper,
                purchaseCatalogService,
                stockLedgerService,
                projectWarehouseMapper,
                finAttachmentMapper,
                mediaIngestService,
                confirmTokenService,
                idempotencyService,
                securityFrameworkService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void preparePurchaseAndIn_declaredTotalMismatch_returnsValidationErrorWithoutCreatingDocs() {
        List<PurchaseAndStockTool.PurchaseLineItem> lines = List.of(
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("镀锌铁丝").spec("DN12").unit("捆")
                        .count(new BigDecimal("10")).purchasePrice(new BigDecimal("150.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("焊条").spec("J422").unit("箱")
                        .count(new BigDecimal("2")).purchasePrice(new BigDecimal("175.00"))
                        .build()
        );
        // 真实合计 = 1500 + 350 = 1850.00，故意传入错误的 declaredTotal = 1900.00
        McpToolResult result = purchaseAndStockTool.erpPreparePurchaseAndIn(
                1024L, 15L, 200L, "2026-11-27T10:00:00",
                lines, new BigDecimal("1900.00"), null, "测试不平", null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getSummary()).contains("1850.00").contains("1900.00");
        verify(purchaseOrderService, never()).createPurchaseOrder(any());
        verify(purchaseInService, never()).createPurchaseIn(any());
        verifyNoInteractions(fileService, finAttachmentMapper);
    }

    @Test
    void prepareAndCommitPurchaseIn_fullFlowAndTamperProtection() throws Exception {
        Path deliveryNote = allowedMediaDir.resolve("delivery.jpg");
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x22};
        Files.write(deliveryNote, bytes);
        String imgUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/PURCHASE_IN/delivery.jpg";
        when(fileService.createFile(eq(bytes), eq("delivery.jpg"), eq("ai-mcp/PURCHASE_IN"), eq("image/jpeg")))
                .thenReturn(imgUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(8801L);
        fileDO.setUrl(imgUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(purchaseOrderService.createPurchaseOrder(any())).thenReturn(301L);
        when(purchaseInMapper.selectListByOrderId(301L)).thenReturn(Collections.emptyList());

        ErpPurchaseOrderDO orderDO = new ErpPurchaseOrderDO();
        orderDO.setId(301L);
        orderDO.setNo("CGDD20261127001");
        orderDO.setProjectId(1024L);
        orderDO.setContractId(0L);
        orderDO.setWarehouseId(200L);
        orderDO.setInvoiceType("NONE");
        orderDO.setDiscountPercent(BigDecimal.ZERO);
        when(purchaseOrderService.getPurchaseOrder(301L)).thenReturn(orderDO);
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(301L)).thenReturn(List.of(
                ErpPurchaseOrderItemDO.builder()
                        .id(3011L).orderId(301L).catalogId(88L).itemName("镀锌铁丝")
                        .spec("DN12").unit("捆").count(new BigDecimal("10"))
                        .purchasePrice(new BigDecimal("150.00")).taxPercent(BigDecimal.ZERO).build(),
                ErpPurchaseOrderItemDO.builder()
                        .id(3012L).orderId(301L).catalogId(89L).itemName("焊条")
                        .spec("J422").unit("箱").count(new BigDecimal("2"))
                        .purchasePrice(new BigDecimal("175.00")).taxPercent(BigDecimal.ZERO).build()
        ));
        when(purchaseInService.createPurchaseIn(any())).thenReturn(1088L);

        ErpPurchaseInDO draftIn = new ErpPurchaseInDO();
        draftIn.setId(1088L);
        draftIn.setNo("CGRK20261127001");
        draftIn.setProjectId(1024L);
        draftIn.setStatus(ErpAuditStatus.PROCESS.getStatus());
        draftIn.setTotalPrice(new BigDecimal("1850.00"));
        List<ErpPurchaseInItemDO> draftItems = List.of(
                ErpPurchaseInItemDO.builder()
                        .id(1L).inId(1088L).orderItemId(3011L).catalogId(88L).itemName("镀锌铁丝")
                        .count(new BigDecimal("10")).purchasePrice(new BigDecimal("150.00"))
                        .totalPrice(new BigDecimal("1500.00")).taxPrice(BigDecimal.ZERO).build(),
                ErpPurchaseInItemDO.builder()
                        .id(2L).inId(1088L).orderItemId(3012L).catalogId(89L).itemName("焊条")
                        .count(new BigDecimal("2")).purchasePrice(new BigDecimal("175.00"))
                        .totalPrice(new BigDecimal("350.00")).taxPrice(BigDecimal.ZERO).build()
        );
        when(purchaseInService.getPurchaseIn(1088L)).thenReturn(draftIn);
        when(purchaseInService.getPurchaseInItemListByInId(1088L)).thenReturn(draftItems);

        // 1. 第一阶段 prepare
        List<PurchaseAndStockTool.PurchaseLineItem> lines = List.of(
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("镀锌铁丝").spec("DN12").unit("捆")
                        .count(new BigDecimal("10")).purchasePrice(new BigDecimal("150.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("焊条").spec("J422").unit("箱")
                        .count(new BigDecimal("2")).purchasePrice(new BigDecimal("175.00"))
                        .build()
        );
        McpToolResult prepareResult = purchaseAndStockTool.erpPreparePurchaseAndIn(
                1024L, 15L, 200L, "2026-11-27T10:00:00",
                lines, new BigDecimal("1850.00"), List.of(deliveryNote.toString()), "顺达五金送货", "idem-prep-1");

        assertThat(prepareResult.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        assertThat(prepareResult.getConfirmToken()).startsWith("tk_");
        assertThat(prepareResult.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_IN);
        assertThat(prepareResult.getBizRef().getBizId()).isEqualTo(1088L);
        verify(purchaseOrderService).updatePurchaseOrderStatus(301L, ErpAuditStatus.APPROVE.getStatus());

        ArgumentCaptor<ErpFinAttachmentDO> attCaptor = ArgumentCaptor.forClass(ErpFinAttachmentDO.class);
        verify(finAttachmentMapper).insert(attCaptor.capture());
        assertThat(attCaptor.getValue().getBizType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_IN);
        assertThat(attCaptor.getValue().getBizId()).isEqualTo(1088L);
        assertThat(attCaptor.getValue().getFileUrl()).isEqualTo(imgUrl);

        String confirmToken = prepareResult.getConfirmToken();

        // 2. 模拟确认前人工篡改入库单价格（1850 -> 2050），持旧 token 提交必须被拒绝
        ErpPurchaseInDO tamperedIn = new ErpPurchaseInDO();
        tamperedIn.setId(1088L);
        tamperedIn.setNo("CGRK20261127001");
        tamperedIn.setProjectId(1024L);
        tamperedIn.setStatus(ErpAuditStatus.PROCESS.getStatus());
        tamperedIn.setTotalPrice(new BigDecimal("2050.00"));
        when(purchaseInService.getPurchaseIn(1088L)).thenReturn(tamperedIn);

        McpToolResult tamperedCommit = purchaseAndStockTool.erpCommitPurchaseIn(confirmToken, null);
        assertThat(tamperedCommit.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(tamperedCommit.getSummary()).contains("指纹");
        verify(purchaseInService, never()).updatePurchaseInStatus(anyLong(), anyInt());

        // 3. 恢复为原一致单据，持有效 token 正常确认入库
        when(purchaseInService.getPurchaseIn(1088L)).thenReturn(draftIn);
        McpToolResult commitResult = purchaseAndStockTool.erpCommitPurchaseIn(confirmToken, "idem-commit-1");
        assertThat(commitResult.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(commitResult.getBizRef().getBizId()).isEqualTo(1088L);
        verify(purchaseInService, times(1)).updatePurchaseInStatus(1088L, ErpAuditStatus.APPROVE.getStatus());

        // 4. 令牌单次消费后不可重放
        McpToolResult replayResult = purchaseAndStockTool.erpCommitPurchaseIn(confirmToken, null);
        assertThat(replayResult.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(purchaseInService, times(1)).updatePurchaseInStatus(anyLong(), anyInt());
    }

}
