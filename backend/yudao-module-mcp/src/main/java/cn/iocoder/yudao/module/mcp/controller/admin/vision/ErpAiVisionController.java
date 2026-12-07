package cn.iocoder.yudao.module.mcp.controller.admin.vision;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionPurchaseExtractRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.vision.vo.AiVisionReimburseExtractRespVO;
import cn.iocoder.yudao.module.mcp.service.vision.AiVisionExtractService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP AI 视觉识图填表")
@RestController
@RequestMapping("/erp/ai/vision")
@Validated
public class ErpAiVisionController {

    @Resource
    private AiVisionExtractService visionExtractService;

    @PostMapping(value = "/extract-reimburse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "AI 识别支付截图/票据自动填报销单")
    @Parameter(name = "projectId", description = "项目编号（可选）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:reimburse:create', 'erp:reimburse:update')")
    public CommonResult<AiVisionReimburseExtractRespVO> extractReimburse(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(visionExtractService.extractReimburse(file, projectId));
    }

    @PostMapping(value = "/extract-purchase", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "AI 识别采购送货单/清单自动填采购订单")
    @Parameter(name = "projectId", description = "项目编号（可选）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:purchase-order:create', 'erp:purchase-order:update', 'erp:purchase-in:create')")
    public CommonResult<AiVisionPurchaseExtractRespVO> extractPurchase(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(visionExtractService.extractPurchase(file, projectId));
    }

}
