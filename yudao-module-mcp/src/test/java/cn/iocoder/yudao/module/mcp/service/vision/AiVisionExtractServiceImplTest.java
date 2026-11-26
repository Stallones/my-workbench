package cn.iocoder.yudao.module.mcp.service.vision;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionPurchaseExtractRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionReimburseExtractRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.dal.mysql.model.ErpAiModelConfigMapper;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.enums.AiModelPurposeEnum;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiVisionExtractServiceImplTest {

    @Mock
    private ErpAiModelConfigService modelConfigService;
    @Mock
    private FileService fileService;
    @Mock
    private ModelCryptoService modelCryptoService;
    @Mock
    private ErpSupplierService supplierService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private String stubModelResponse;
    private AiVisionExtractServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AiVisionExtractServiceImpl(
                modelConfigService,
                fileService,
                modelCryptoService,
                supplierService,
                objectMapper
        ) {
            @Override
            protected String invokeVisionModel(ErpAiModelConfigDO config, String apiKey,
                                               String prompt, String mimeType, String base64Image, String sourceFilename) {
                return stubModelResponse;
            }
        };
        lenient().when(modelCryptoService.decrypt("enc-key")).thenReturn("raw-key");
    }

    @Test
    void validateImage_rejectsEmptyOversizedAndInvalidMime() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> service.extractReimburse(emptyFile, null))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());

        MockMultipartFile oversized = new MockMultipartFile("file", "big.png", "image/png",
                new byte[(int) AiVisionExtractServiceImpl.MAX_IMAGE_BYTES + 1]);
        assertThatThrownBy(() -> service.extractReimburse(oversized, null))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());

        MockMultipartFile pdfFile = new MockMultipartFile("file", "invoice.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.extractReimburse(pdfFile, null))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());
    }

    @Test
    void getActiveVisionModelConfig_followsPriorityAndThrowsWhenMissing() {
        ErpAiModelConfigMapper mapper = org.mockito.Mockito.mock(ErpAiModelConfigMapper.class);
        cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigServiceImpl realModelService =
                new cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigServiceImpl(mapper, modelCryptoService);

        ErpAiModelConfigDO defaultVision = ErpAiModelConfigDO.builder()
                .id(1L).name("Vision-Default").purpose(AiModelPurposeEnum.VISION_OCR.getCode()).isDefault(true).status(0).build();
        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.VISION_OCR.getCode(), Boolean.TRUE)).thenReturn(defaultVision);
        assertThat(realModelService.getActiveVisionModelConfig()).isSameAs(defaultVision);

        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.VISION_OCR.getCode(), Boolean.TRUE)).thenReturn(null);
        ErpAiModelConfigDO fallbackVision = ErpAiModelConfigDO.builder()
                .id(2L).name("Vision-Any").purpose(AiModelPurposeEnum.VISION_OCR.getCode()).isDefault(false).status(0).build();
        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.VISION_OCR.getCode(), null)).thenReturn(fallbackVision);
        assertThat(realModelService.getActiveVisionModelConfig()).isSameAs(fallbackVision);

        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.VISION_OCR.getCode(), null)).thenReturn(null);
        ErpAiModelConfigDO generalDefault = ErpAiModelConfigDO.builder()
                .id(3L).name("General-Default").purpose(AiModelPurposeEnum.GENERAL.getCode()).isDefault(true).status(0).build();
        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.GENERAL.getCode(), Boolean.TRUE)).thenReturn(generalDefault);
        assertThat(realModelService.getActiveVisionModelConfig()).isSameAs(generalDefault);

        when(mapper.selectActiveByPurpose(AiModelPurposeEnum.GENERAL.getCode(), Boolean.TRUE)).thenReturn(null);
        assertThatThrownBy(realModelService::getActiveVisionModelConfig)
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_MODEL_NOT_CONFIGURED.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void protocolHelpers_supportAllFourProviders() {
        ErpAiModelConfigDO openaiConfig = ErpAiModelConfigDO.builder()
                .provider("OPENAI_COMPAT").baseUrl("https://api.openai.com/v1").modelId("gpt-4o").build();
        assertThat(service.buildProviderUrl(openaiConfig, AiModelProviderEnum.OPENAI_COMPAT, "k"))
                .isEqualTo("https://api.openai.com/v1/chat/completions");
        Map<String, Object> openaiBody = service.buildProviderRequestBody(
                openaiConfig, AiModelProviderEnum.OPENAI_COMPAT, "hi", "image/png", "QUJD");
        assertThat((List<?>) openaiBody.get("messages")).hasSize(1);
        assertThat(service.extractProviderResponseText(AiModelProviderEnum.OPENAI_COMPAT,
                "{\"choices\":[{\"message\":{\"content\":\"{\\\"amount\\\":10}\"}}]}"))
                .isEqualTo("{\"amount\":10}");

        ErpAiModelConfigDO geminiConfig = ErpAiModelConfigDO.builder()
                .provider("GEMINI").baseUrl("https://generativelanguage.googleapis.com/v1beta").modelId("gemini-2.5-flash").build();
        assertThat(service.buildProviderUrl(geminiConfig, AiModelProviderEnum.GEMINI, "g-key"))
                .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=g-key");
        Map<String, Object> geminiBody = service.buildProviderRequestBody(
                geminiConfig, AiModelProviderEnum.GEMINI, "hi", "image/jpeg", "QUJD");
        assertThat(geminiBody).containsKey("contents").containsKey("generationConfig");
        assertThat(service.extractProviderResponseText(AiModelProviderEnum.GEMINI,
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"ok\\\":true}\"}]}}]}"))
                .isEqualTo("{\"ok\":true}");

        ErpAiModelConfigDO anthropicConfig = ErpAiModelConfigDO.builder()
                .provider("ANTHROPIC").baseUrl("https://api.anthropic.com").modelId("claude-3-7-sonnet").build();
        assertThat(service.buildProviderUrl(anthropicConfig, AiModelProviderEnum.ANTHROPIC, "a-key"))
                .isEqualTo("https://api.anthropic.com/v1/messages");
        Map<String, Object> anthropicBody = service.buildProviderRequestBody(
                anthropicConfig, AiModelProviderEnum.ANTHROPIC, "hi", "image/webp", "QUJD");
        assertThat(anthropicBody).containsEntry("max_tokens", 2048);
        assertThat(service.extractProviderResponseText(AiModelProviderEnum.ANTHROPIC,
                "{\"content\":[{\"type\":\"text\",\"text\":\"{\\\"ok\\\":true}\"}]}"))
                .isEqualTo("{\"ok\":true}");

        ErpAiModelConfigDO ollamaConfig = ErpAiModelConfigDO.builder()
                .provider("OLLAMA").baseUrl("http://127.0.0.1:11434").modelId("qwen2.5vl").build();
        assertThat(service.buildProviderUrl(ollamaConfig, AiModelProviderEnum.OLLAMA, ""))
                .isEqualTo("http://127.0.0.1:11434/api/chat");
        Map<String, Object> ollamaBody = service.buildProviderRequestBody(
                ollamaConfig, AiModelProviderEnum.OLLAMA, "hi", "image/png", "QUJD");
        assertThat(ollamaBody).containsEntry("stream", false);
        assertThat(service.extractProviderResponseText(AiModelProviderEnum.OLLAMA,
                "{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}"))
                .isEqualTo("{\"ok\":true}");
    }

    @Test
    void extractReimburse_parsesMarkdownJsonAndDegradesInvalidFieldsGracefully() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .id(10L).name("千问视觉").provider("OPENAI_COMPAT").modelId("qwen-vl-max").apiKeyEncrypted("enc-key").build();
        when(modelConfigService.getActiveVisionModelConfig()).thenReturn(config);
        byte[] imgBytes = new byte[]{1, 2, 3, 4};
        when(fileService.createFile(eq(imgBytes), eq("receipt.jpg"), eq("ai-vision/reimburse"), eq("image/jpeg")))
                .thenReturn("https://oss.example.com/ai-vision/reimburse/receipt.jpg");

        stubModelResponse = """
                好的，识别结果如下：
                ```json
                {
                  "expenseDate": "2026/11/26",
                  "amount": -5,
                  "expenseCategory": "UNKNOWN_TYPE",
                  "summary": "工地材料快递费",
                  "merchantName": "顺丰速运",
                  "paymentChannel": "微信支付",
                  "remark": "急用件"
                }
                ```
                请核对以上内容。
                """;

        MockMultipartFile file = new MockMultipartFile("file", "receipt.jpg", "image/jpeg", imgBytes);
        AiVisionReimburseExtractRespVO resp = service.extractReimburse(file, 88L);

        verify(fileService).createFile(eq(imgBytes), eq("receipt.jpg"), eq("ai-vision/reimburse"), eq("image/jpeg"));
        assertThat(resp.getFileUrl()).isEqualTo("https://oss.example.com/ai-vision/reimburse/receipt.jpg");
        assertThat(resp.getModelName()).isEqualTo("千问视觉");
        assertThat(resp.getExpenseDate()).isNull();
        assertThat(resp.getAmount()).isNull();
        assertThat(resp.getExpenseCategory()).isEqualTo("OTHER");
        assertThat(resp.getSummary()).isEqualTo("工地材料快递费");
        assertThat(resp.getMerchantName()).isEqualTo("顺丰速运");
        assertThat(resp.getPaymentChannel()).isEqualTo("微信支付");
        assertThat(resp.getWarnings()).hasSize(3);

        // 完全不可解析 JSON 抛出 AI_VISION_EXTRACT_FAILED
        stubModelResponse = "抱歉，图片太模糊无法识别";
        assertThatThrownBy(() -> service.extractReimburse(file, 88L))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED.getCode());
    }

    @Test
    void extractPurchase_matchesSupplierAndReconcilesTotalsWithWarnings() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .id(11L).name("Gemini Flash").provider("GEMINI").modelId("gemini-2.5-flash").apiKeyEncrypted("enc-key").build();
        when(modelConfigService.getActiveVisionModelConfig()).thenReturn(config);
        byte[] imgBytes = new byte[]{9, 8, 7};
        when(fileService.createFile(eq(imgBytes), eq("delivery.png"), eq("ai-vision/purchase"), eq("image/png")))
                .thenReturn("https://oss.example.com/ai-vision/purchase/delivery.png");

        ErpSupplierDO supplier = new ErpSupplierDO();
        supplier.setId(501L);
        supplier.setName("华东建材有限公司");
        when(supplierService.getSupplierPage(any())).thenReturn(new PageResult<>(List.of(supplier), 1L));

        // 10 * 100 * (1 + 13%) = 1130.00，但模型返回 lineTotal = 1120.00，declaredTotal = 1200.00
        stubModelResponse = """
                ```json
                {
                  "supplierName": "华东建材有限公司",
                  "orderDate": "2026-11-26",
                  "truckNo": "沪A88888",
                  "invoiceType": "SPECIAL",
                  "declaredTotal": 1200.00,
                  "remark": "工地东门卸货",
                  "items": [
                    {
                      "itemName": "镀锌钢管",
                      "spec": "DN50",
                      "unit": "根",
                      "count": 10,
                      "purchasePrice": 100.00,
                      "taxPercent": 13,
                      "lineTotal": 1120.00,
                      "remark": "含运费"
                    }
                  ]
                }
                ```
                """;

        MockMultipartFile file = new MockMultipartFile("file", "delivery.png", "image/png", imgBytes);
        AiVisionPurchaseExtractRespVO resp = service.extractPurchase(file, 100L);

        assertThat(resp.getFileUrl()).isEqualTo("https://oss.example.com/ai-vision/purchase/delivery.png");
        assertThat(resp.getMatchedSupplierId()).isEqualTo(501L);
        assertThat(resp.getMatchedSupplierName()).isEqualTo("华东建材有限公司");
        assertThat(resp.getOrderDate()).isEqualTo("2026-11-26");
        assertThat(resp.getTruckNo()).isEqualTo("沪A88888");
        assertThat(resp.getInvoiceType()).isEqualTo("SPECIAL");
        assertThat(resp.getComputedTotal()).isEqualByComparingTo(new BigDecimal("1130.00"));
        assertThat(resp.getDeclaredTotal()).isEqualByComparingTo(new BigDecimal("1200.00"));
        assertThat(resp.getItems()).hasSize(1);
        assertThat(resp.getItems().get(0).getLineTotal()).isEqualByComparingTo(new BigDecimal("1130.00"));
        assertThat(resp.getWarnings()).anyMatch(w -> w.contains("识别小计(1120.00)与系统重算含税金额(1130.00)偏差超过 0.01"));
        assertThat(resp.getWarnings()).anyMatch(w -> w.contains("单据识别总金额(1200.00)与明细重算汇总(1130.00)偏差超过 0.01"));
    }

    @Test
    void extractPurchase_warnsWhenMultipleOrZeroSuppliersMatched() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .id(12L).name("Vision").provider("OPENAI_COMPAT").modelId("gpt-4o").build();
        when(modelConfigService.getActiveVisionModelConfig()).thenReturn(config);
        byte[] imgBytes = new byte[]{5, 6};
        when(fileService.createFile(any(), any(), any(), any())).thenReturn("https://oss.example.com/p.webp");

        ErpSupplierDO s1 = new ErpSupplierDO();
        s1.setId(1L);
        s1.setName("顺达建材A");
        ErpSupplierDO s2 = new ErpSupplierDO();
        s2.setId(2L);
        s2.setName("顺达建材B");
        when(supplierService.getSupplierPage(any())).thenReturn(new PageResult<>(List.of(s1, s2), 2L));

        stubModelResponse = """
                {
                  "supplierName": "顺达建材",
                  "orderDate": "2026-11-26",
                  "invoiceType": "NONE",
                  "items": [
                    { "itemName": "水泥", "unit": "袋", "count": 5, "purchasePrice": 20 }
                  ]
                }
                """;
        MockMultipartFile file = new MockMultipartFile("file", "p.webp", "image/webp", imgBytes);
        AiVisionPurchaseExtractRespVO multiResp = service.extractPurchase(file, null);
        assertThat(multiResp.getMatchedSupplierId()).isNull();
        assertThat(multiResp.getWarnings()).anyMatch(w -> w.contains("匹配到 2 个候选供应商"));

        when(supplierService.getSupplierPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        AiVisionPurchaseExtractRespVO emptyResp = service.extractPurchase(file, null);
        assertThat(emptyResp.getMatchedSupplierId()).isNull();
        assertThat(emptyResp.getWarnings()).anyMatch(w -> w.contains("未在系统中匹配到记录"));
    }

    @Test
    void isLoopbackUrl_onlyMatchesLocalLoopbackHosts() {
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("http://127.0.0.1:18080/v1/chat/completions")).isTrue();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("http://localhost:18080/api/chat")).isTrue();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("http://[::1]:18080/v1/messages")).isTrue();

        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("https://api.openai.com/v1/chat/completions")).isFalse();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions")).isFalse();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("")).isFalse();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl(null)).isFalse();
        assertThat(AiVisionExtractServiceImpl.isLoopbackUrl("http://[::1")).isFalse();
    }

}
