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
import cn.iocoder.yudao.module.mcp.enums.AiModelPurposeEnum;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.provider.AiModelsFetchRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiModelsFetchResult;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderClient;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderResponse;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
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
import java.util.Collections;
import java.util.List;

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
        AiProviderClient fakeProviderClient = new AiProviderClient() {
            @Override
            public AiProviderResponse chat(AiProviderRequest request) {
                return new AiProviderResponse(stubModelResponse, Collections.emptyList(), stubModelResponse);
            }

            @Override
            public AiModelsFetchResult listModels(AiModelsFetchRequest request) {
                throw new UnsupportedOperationException();
            }
        };
        AiUploadImageStager stager = new AiUploadImageStager(new McpServerProperties(), fileService);
        service = new AiVisionExtractServiceImpl(
                modelConfigService,
                fileService,
                modelCryptoService,
                supplierService,
                fakeProviderClient,
                stager,
                objectMapper
        );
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
                new byte[(int) AiUploadImageStager.MAX_IMAGE_BYTES + 1]);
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
        AiProviderClient unusedClient = org.mockito.Mockito.mock(AiProviderClient.class);
        cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigServiceImpl realModelService =
                new cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigServiceImpl(
                        mapper, modelCryptoService, unusedClient);

        ErpAiModelConfigDO defaultModel = ErpAiModelConfigDO.builder()
                .id(1L).name("Default-Model").purpose(AiModelPurposeEnum.GENERAL.getCode()).isDefault(true).status(0).build();
        when(mapper.selectActiveDefault()).thenReturn(defaultModel);
        assertThat(realModelService.getActiveVisionModelConfig()).isSameAs(defaultModel);

        when(mapper.selectActiveDefault()).thenReturn(null);
        ErpAiModelConfigDO latestActive = ErpAiModelConfigDO.builder()
                .id(2L).name("Latest-Active").purpose(AiModelPurposeEnum.GENERAL.getCode()).isDefault(false).status(0).build();
        when(mapper.selectLatestActive()).thenReturn(latestActive);
        assertThat(realModelService.getActiveVisionModelConfig()).isSameAs(latestActive);

        when(mapper.selectLatestActive()).thenReturn(null);
        assertThatThrownBy(realModelService::getActiveVisionModelConfig)
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_MODEL_NOT_CONFIGURED.getCode());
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
    void extractPurchase_preservesFourDecimalQuantityPrecision() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .id(13L).name("Vision").provider("OPENAI_COMPAT").modelId("gpt-4o").build();
        when(modelConfigService.getActiveVisionModelConfig()).thenReturn(config);
        byte[] imgBytes = new byte[]{7, 8};
        when(fileService.createFile(any(), any(), any(), any())).thenReturn("https://oss.example.com/q4.png");

        ErpSupplierDO supplier = new ErpSupplierDO();
        supplier.setId(502L);
        supplier.setName("华东建材有限公司");
        when(supplierService.getSupplierPage(any())).thenReturn(new PageResult<>(List.of(supplier), 1L));

        stubModelResponse = """
                {
                  "supplierName": "华东建材有限公司",
                  "orderDate": "2026-11-26",
                  "invoiceType": "NONE",
                  "items": [
                    {
                      "itemName": "铜排",
                      "unit": "吨",
                      "count": 1.2345,
                      "purchasePrice": 10000.00,
                      "taxPercent": 0
                    }
                  ]
                }
                """;

        MockMultipartFile file = new MockMultipartFile("file", "q4.png", "image/png", imgBytes);
        AiVisionPurchaseExtractRespVO resp = service.extractPurchase(file, 100L);

        assertThat(resp.getItems()).hasSize(1);
        assertThat(resp.getItems().get(0).getCount()).isEqualByComparingTo(new BigDecimal("1.2345"));
        assertThat(resp.getItems().get(0).getCount().toPlainString()).isEqualTo("1.2345");
    }

}
