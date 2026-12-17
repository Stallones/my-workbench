package cn.iocoder.yudao.module.mcp.service.vision;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionPurchaseExtractRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionReimburseExtractRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.provider.AiImageAttachment;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderClient;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderResponse;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED;

/**
 * AI 视觉识图自动填表 Service 实现类
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiVisionExtractServiceImpl implements AiVisionExtractService {

    private static final BigDecimal AMOUNT_DIFF_THRESHOLD = new BigDecimal("0.01");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private static final Set<String> VALID_REIMBURSE_CATEGORIES = Set.of(
            "MEAL", "HOTEL", "PURCHASE_ADVANCE", "REPAIR", "FUEL", "TRAVEL", "OTHER"
    );

    private static final Set<String> VALID_INVOICE_TYPES = Set.of(
            "NONE", "NORMAL", "SPECIAL"
    );

    private static final String REIMBURSE_PROMPT = """
            你是一名施工企业财务凭证识别助手。请仔细识别图片中的支付截图、电子回单、收据或发票，并严格只返回一段 JSON 对象（不要输出其他解释文字），字段定义如下：
            {
              "expenseDate": "消费或付款日期，格式必须为 yyyy-MM-dd，无法识别填 null",
              "amount": 实付总金额（纯数字，不含货币符号；无法识别填 null）,
              "expenseCategory": "费用分类，必须严格从以下 7 个枚举值中选一：MEAL(吃饭/餐饮)、HOTEL(住宿/酒店)、PURCHASE_ADVANCE(零星采购垫付)、REPAIR(机械维修/机械用油)、FUEL(车辆或一般加油/油费)、TRAVEL(路费/车船高速通行)、OTHER(其他)",
              "summary": "简明扼要的报销摘要/事由，20字以内",
              "merchantName": "商户或收款方名称，无法识别填 null",
              "paymentChannel": "支付渠道，如微信支付/支付宝/银行卡/现金，无法识别填 null",
              "remark": "补充说明（如车牌、人数、发票号等关键附注），没有填 null"
            }
            """;

    private static final String PURCHASE_PROMPT = """
            你是一名施工物资采购单据识别助手。请仔细识别图片中的采购送货单、材料清单、结算单或进货票据，并严格只返回一段 JSON 对象（不要输出其他解释文字），字段定义如下：
            {
              "supplierName": "供应商/供货单位名称，无法识别填 null",
              "orderDate": "单据/送货日期，格式必须为 yyyy-MM-dd，无法识别填 null",
              "truckNo": "送货车牌号，无法识别填 null",
              "invoiceType": "发票类型，严格从 NONE(不开票/收据)、NORMAL(普通发票)、SPECIAL(专用发票) 中选一，无法判断填 NONE",
              "declaredTotal": 单据上标注的总金额（纯数字，不含货币符号；没有填 null）,
              "remark": "单据整体备注，没有填 null",
              "items": [
                {
                  "itemName": "材料名称",
                  "spec": "规格型号，没有填 null",
                  "unit": "计量单位，如 kg/吨/个/米/根/桶",
                  "count": 数量（纯数字）,
                  "purchasePrice": 未税单价（纯数字，若单据仅有含税单价且税率>0请保留原单价并如实填写）,
                  "taxPercent": 税率百分比数字（如 13 表示 13%，未写明填 0）,
                  "lineTotal": 该行单据上标注的小计金额（纯数字，没有填 null）,
                  "remark": "行备注，没有填 null"
                }
              ]
            }
            """;

    private final ErpAiModelConfigService modelConfigService;
    private final FileService fileService;
    private final ModelCryptoService modelCryptoService;
    private final ErpSupplierService supplierService;
    private final AiProviderClient aiProviderClient;
    private final AiUploadImageStager uploadImageStager;
    private final ObjectMapper objectMapper;

    @Override
    public AiVisionReimburseExtractRespVO extractReimburse(MultipartFile file, Long projectId) {
        ExtractionContext ctx = extractJsonFromImage(file, "reimburse", REIMBURSE_PROMPT);
        JsonNode root = ctx.rootNode();
        List<String> warnings = new ArrayList<>();

        String expenseDate = parseIsoDate(textOrNull(root, "expenseDate"));
        if (expenseDate == null) {
            warnings.add("消费日期未能识别或格式非法，请人工核对");
        }

        BigDecimal amount = parseBigDecimal(root.get("amount"));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            amount = null;
            warnings.add("报销金额未能识别或非正数，请人工核对");
        } else {
            amount = MoneyUtils.priceScale(amount);
        }

        String rawCategory = textOrNull(root, "expenseCategory");
        String expenseCategory = normalizeReimburseCategory(rawCategory, warnings);

        return AiVisionReimburseExtractRespVO.builder()
                .fileUrl(ctx.fileUrl())
                .modelName(ctx.modelName())
                .expenseDate(expenseDate)
                .amount(amount)
                .expenseCategory(expenseCategory)
                .summary(textOrNull(root, "summary"))
                .merchantName(textOrNull(root, "merchantName"))
                .paymentChannel(textOrNull(root, "paymentChannel"))
                .remark(textOrNull(root, "remark"))
                .warnings(warnings)
                .build();
    }

    @Override
    public AiVisionPurchaseExtractRespVO extractPurchase(MultipartFile file, Long projectId) {
        ExtractionContext ctx = extractJsonFromImage(file, "purchase", PURCHASE_PROMPT);
        JsonNode root = ctx.rootNode();
        List<String> warnings = new ArrayList<>();

        String supplierName = textOrNull(root, "supplierName");
        SupplierMatchResult supplierMatch = matchSupplier(supplierName, warnings);

        String orderDate = parseIsoDate(textOrNull(root, "orderDate"));
        if (orderDate == null) {
            warnings.add("采购日期未能识别或格式非法，请人工核对");
        }

        String invoiceType = normalizeInvoiceType(textOrNull(root, "invoiceType"), warnings);

        JsonNode declaredTotalNode = root.get("declaredTotal");
        BigDecimal declaredTotal = parseBigDecimal(declaredTotalNode);
        if (declaredTotalNode != null && !declaredTotalNode.isNull()
                && StrUtil.isNotBlank(declaredTotalNode.asText()) && declaredTotal == null) {
            warnings.add("单据总金额格式无法解析，请人工核对");
        } else if (declaredTotal != null) {
            declaredTotal = MoneyUtils.priceScale(declaredTotal);
        }

        List<AiVisionPurchaseExtractRespVO.Item> items = new ArrayList<>();
        BigDecimal computedTotal = BigDecimal.ZERO;
        JsonNode itemsNode = root.get("items");
        if (itemsNode != null && itemsNode.isArray()) {
            int rowIndex = 0;
            for (JsonNode itemNode : itemsNode) {
                if (itemNode == null || !itemNode.isObject()) {
                    continue;
                }
                rowIndex++;
                AiVisionPurchaseExtractRespVO.Item item = parseAndReconcileItem(itemNode, rowIndex, warnings);
                items.add(item);
                if (item.getLineTotal() != null) {
                    computedTotal = MoneyUtils.priceAdd(computedTotal, item.getLineTotal());
                }
            }
        }
        computedTotal = MoneyUtils.priceScale(computedTotal);

        if (items.isEmpty()) {
            warnings.add("未从单据中识别到采购明细行，请手动添加明细");
        } else if (declaredTotal != null
                && computedTotal.subtract(declaredTotal).abs().compareTo(AMOUNT_DIFF_THRESHOLD) > 0) {
            warnings.add(String.format("单据识别总金额(%s)与明细重算汇总(%s)偏差超过 0.01，请人工核对",
                    declaredTotal.toPlainString(), computedTotal.toPlainString()));
        }

        return AiVisionPurchaseExtractRespVO.builder()
                .fileUrl(ctx.fileUrl())
                .modelName(ctx.modelName())
                .supplierName(supplierName)
                .matchedSupplierId(supplierMatch.supplierId())
                .matchedSupplierName(supplierMatch.supplierName())
                .orderDate(orderDate)
                .truckNo(textOrNull(root, "truckNo"))
                .invoiceType(invoiceType)
                .declaredTotal(declaredTotal)
                .computedTotal(computedTotal)
                .remark(textOrNull(root, "remark"))
                .items(items)
                .warnings(warnings)
                .build();
    }

    private ExtractionContext extractJsonFromImage(MultipartFile file, String scene, String prompt) {
        AiUploadImageStager.ValidatedUploadImage image = uploadImageStager.validate(file, "vision-upload");
        ErpAiModelConfigDO config = modelConfigService.getActiveVisionModelConfig();
        String apiKey = StrUtil.isNotBlank(config.getApiKeyEncrypted())
                ? modelCryptoService.decrypt(config.getApiKeyEncrypted())
                : "";

        String fileUrl = fileService.createFile(image.bytes(), image.fileName(), "ai-vision/" + scene, image.mimeType());
        String base64Image = Base64.getEncoder().encodeToString(image.bytes());
        AiProviderResponse response = aiProviderClient.chat(AiProviderRequest.forVision(
                config,
                apiKey,
                prompt,
                new AiImageAttachment(image.mimeType(), base64Image),
                image.fileName()
        ));
        if (response == null || StrUtil.isBlank(response.content())) {
            throw exception(AI_VISION_EXTRACT_FAILED, "模型响应中未包含有效文本内容");
        }
        JsonNode rootNode = parseJsonObject(response.content());
        String modelName = StrUtil.blankToDefault(config.getName(), config.getModelId());
        return new ExtractionContext(fileUrl, modelName, rootNode);
    }

    JsonNode parseJsonObject(String rawText) {
        if (StrUtil.isBlank(rawText)) {
            throw exception(AI_VISION_EXTRACT_FAILED, "模型返回内容为空");
        }
        int firstBrace = rawText.indexOf('{');
        int lastBrace = rawText.lastIndexOf('}');
        if (firstBrace < 0 || lastBrace <= firstBrace) {
            throw exception(AI_VISION_EXTRACT_FAILED, "模型输出未包含有效的 JSON 对象");
        }
        String jsonSegment = rawText.substring(firstBrace, lastBrace + 1);
        try {
            JsonNode node = objectMapper.readTree(jsonSegment);
            if (node == null || !node.isObject()) {
                throw exception(AI_VISION_EXTRACT_FAILED, "模型输出 JSON 根节点不是对象");
            }
            return node;
        } catch (IOException ex) {
            throw exception(AI_VISION_EXTRACT_FAILED, "模型输出 JSON 解析失败：" + ex.getMessage());
        }
    }

    private String normalizeReimburseCategory(String rawCategory, List<String> warnings) {
        if (StrUtil.isBlank(rawCategory)) {
            warnings.add("未识别到费用分类，已默认归为其他(OTHER)");
            return "OTHER";
        }
        String upper = rawCategory.trim().toUpperCase(Locale.ROOT);
        if (VALID_REIMBURSE_CATEGORIES.contains(upper)) {
            return upper;
        }
        warnings.add(String.format("识别费用分类「%s」不在预设 7 类中，已自动归并到其他(OTHER)", rawCategory));
        return "OTHER";
    }

    private String normalizeInvoiceType(String rawInvoiceType, List<String> warnings) {
        if (StrUtil.isBlank(rawInvoiceType)) {
            return "NONE";
        }
        String upper = rawInvoiceType.trim().toUpperCase(Locale.ROOT);
        if (VALID_INVOICE_TYPES.contains(upper)) {
            return upper;
        }
        warnings.add(String.format("识别发票类型「%s」不合法，已默认设为不开票(NONE)", rawInvoiceType));
        return "NONE";
    }

    private SupplierMatchResult matchSupplier(String supplierName, List<String> warnings) {
        if (StrUtil.isBlank(supplierName)) {
            warnings.add("未从单据中识别到供应商名称，请手动选择供应商");
            return new SupplierMatchResult(null, null);
        }
        String trimmed = supplierName.trim();
        ErpSupplierPageReqVO reqVO = new ErpSupplierPageReqVO();
        reqVO.setName(trimmed);
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        PageResult<ErpSupplierDO> pageResult = supplierService.getSupplierPage(reqVO);
        List<ErpSupplierDO> candidates = pageResult != null && pageResult.getList() != null
                ? pageResult.getList()
                : List.of();

        List<ErpSupplierDO> exactMatches = candidates.stream()
                .filter(s -> s.getName() != null && s.getName().trim().equalsIgnoreCase(trimmed))
                .toList();
        if (exactMatches.size() == 1) {
            ErpSupplierDO matched = exactMatches.get(0);
            return new SupplierMatchResult(matched.getId(), matched.getName());
        }
        if (candidates.size() == 1) {
            ErpSupplierDO matched = candidates.get(0);
            return new SupplierMatchResult(matched.getId(), matched.getName());
        }
        if (candidates.size() > 1) {
            warnings.add(String.format("识别供应商「%s」匹配到 %d 个候选供应商，请手动确认", trimmed, candidates.size()));
            return new SupplierMatchResult(null, null);
        }
        warnings.add(String.format("识别供应商「%s」未在系统中匹配到记录，请手动选择或快捷新建供应商", trimmed));
        return new SupplierMatchResult(null, null);
    }

    private AiVisionPurchaseExtractRespVO.Item parseAndReconcileItem(JsonNode itemNode, int rowIndex, List<String> warnings) {
        String itemName = textOrNull(itemNode, "itemName");
        String spec = textOrNull(itemNode, "spec");
        String unit = textOrNull(itemNode, "unit");
        String remark = textOrNull(itemNode, "remark");

        BigDecimal count = parseBigDecimal(itemNode.get("count"));
        if (count == null || count.compareTo(BigDecimal.ZERO) <= 0) {
            warnings.add(String.format("第 %d 行明细数量缺失或非正数，请人工核对", rowIndex));
            count = null;
        } else {
            count = count.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
            if (count.scale() < 0) {
                count = count.setScale(0, RoundingMode.UNNECESSARY);
            }
        }

        BigDecimal purchasePrice = parseBigDecimal(itemNode.get("purchasePrice"));
        if (purchasePrice == null || purchasePrice.compareTo(BigDecimal.ZERO) < 0) {
            warnings.add(String.format("第 %d 行明细未税单价缺失或非法，请人工核对", rowIndex));
            purchasePrice = null;
        } else {
            purchasePrice = MoneyUtils.priceScale(purchasePrice);
        }

        BigDecimal taxPercent = parseBigDecimal(itemNode.get("taxPercent"));
        if (taxPercent == null) {
            taxPercent = BigDecimal.ZERO;
        } else if (taxPercent.compareTo(BigDecimal.ZERO) < 0 || taxPercent.compareTo(HUNDRED) > 0) {
            warnings.add(String.format("第 %d 行明细税率(%s%%)超出 0~100 范围，已重置为 0%%", rowIndex, taxPercent.toPlainString()));
            taxPercent = BigDecimal.ZERO;
        } else {
            taxPercent = MoneyUtils.priceScale(taxPercent);
        }

        BigDecimal declaredLineTotal = parseBigDecimal(itemNode.get("lineTotal"));
        if (declaredLineTotal != null) {
            declaredLineTotal = MoneyUtils.priceScale(declaredLineTotal);
        }

        BigDecimal resolvedLineTotal = declaredLineTotal;
        if (purchasePrice != null && count != null) {
            BigDecimal net = MoneyUtils.priceMultiply(purchasePrice, count);
            BigDecimal tax = MoneyUtils.priceMultiplyPercent(net, taxPercent);
            BigDecimal serverLineTotal = MoneyUtils.priceAdd(net, tax);
            if (declaredLineTotal != null
                    && serverLineTotal.subtract(declaredLineTotal).abs().compareTo(AMOUNT_DIFF_THRESHOLD) > 0) {
                String label = StrUtil.blankToDefault(itemName, "未命名材料");
                warnings.add(String.format("第 %d 行「%s」识别小计(%s)与系统重算含税金额(%s)偏差超过 0.01，请人工核对",
                        rowIndex, label, declaredLineTotal.toPlainString(), serverLineTotal.toPlainString()));
            }
            resolvedLineTotal = serverLineTotal;
        }

        return AiVisionPurchaseExtractRespVO.Item.builder()
                .itemName(itemName)
                .spec(spec)
                .unit(unit)
                .count(count)
                .purchasePrice(purchasePrice)
                .taxPercent(taxPercent)
                .lineTotal(resolvedLineTotal)
                .remark(remark)
                .build();
    }

    private String parseIsoDate(String rawDate) {
        if (StrUtil.isBlank(rawDate)) {
            return null;
        }
        String candidate = rawDate.trim();
        try {
            LocalDate parsed = LocalDate.parse(candidate, DateTimeFormatter.ISO_LOCAL_DATE);
            return parsed.format(DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private BigDecimal parseBigDecimal(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        if (!node.isTextual()) {
            return null;
        }
        String cleaned = node.asText()
                .replace("¥", "")
                .replace("￥", "")
                .replace("元", "")
                .replace(",", "")
                .trim();
        if (StrUtil.isBlank(cleaned) || "null".equalsIgnoreCase(cleaned)) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String textOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String val = node.asText();
        if (StrUtil.isBlank(val) || "null".equalsIgnoreCase(val.trim())) {
            return null;
        }
        return val.trim();
    }

    private record ExtractionContext(String fileUrl, String modelName, JsonNode rootNode) {
    }

    private record SupplierMatchResult(Long supplierId, String supplierName) {
    }

}
