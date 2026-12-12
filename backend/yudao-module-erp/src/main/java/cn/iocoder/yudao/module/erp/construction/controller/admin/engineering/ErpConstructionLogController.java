package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogInboundCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialPullRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogPdfService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 施工日志")
@RestController
@RequestMapping("/erp/construction-log")
@Validated
public class ErpConstructionLogController {

    @Resource
    private ErpConstructionLogService constructionLogService;
    @Resource
    private ErpConstructionLogPdfService constructionLogPdfService;

    @GetMapping("/defaults")
    @Operation(summary = "获得新建施工日志默认值（沿用本项目最近一篇日志内容与材料汇总）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:construction-log:query','erp:construction-log:create','erp:construction-log:update')")
    public CommonResult<ConstructionLogDefaultsRespVO> getConstructionLogDefaults(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "logDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate logDate) {
        return success(constructionLogService.getDefaults(projectId, logDate));
    }

    @GetMapping("/pull-materials")
    @Operation(summary = "拉取项目截至指定日期的甲供入库材料（用于刷新快照）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:construction-log:query','erp:construction-log:create','erp:construction-log:update')")
    public CommonResult<ConstructionLogMaterialPullRespVO> pullConstructionLogMaterials(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "logDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate logDate) {
        return success(constructionLogService.pullMaterials(projectId, logDate));
    }

    @GetMapping("/inbound-candidates")
    @Operation(summary = "查询施工日志合并入库材料候选项（甲供入库 + 采购入库）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:construction-log:query','erp:construction-log:create','erp:construction-log:update')")
    public CommonResult<List<ConstructionLogInboundCandidateRespVO>> getInboundMaterialCandidates(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "logDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate logDate,
            @RequestParam(value = "sourceBillType", required = false) String sourceBillType,
            @RequestParam(value = "dailyOnly", required = false) Boolean dailyOnly,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(constructionLogService.getInboundMaterialCandidates(
                projectId, logDate, sourceBillType, dailyOnly, keyword));
    }

    @PostMapping("/create")
    @Operation(summary = "创建施工日志")
    @PreAuthorize("@ss.hasPermission('erp:construction-log:create')")
    public CommonResult<Long> createConstructionLog(@Valid @RequestBody ConstructionLogSaveReqVO createReqVO) {
        return success(constructionLogService.createConstructionLog(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新施工日志")
    @PreAuthorize("@ss.hasPermission('erp:construction-log:update')")
    public CommonResult<Boolean> updateConstructionLog(@Valid @RequestBody ConstructionLogSaveReqVO updateReqVO) {
        constructionLogService.updateConstructionLog(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除施工日志")
    @Parameter(name = "id", description = "编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('erp:construction-log:delete')")
    public CommonResult<Boolean> deleteConstructionLog(@RequestParam("id") Long id) {
        constructionLogService.deleteConstructionLog(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得施工日志详情")
    @Parameter(name = "id", description = "编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('erp:construction-log:query')")
    public CommonResult<ConstructionLogRespVO> getConstructionLog(@RequestParam("id") Long id) {
        return success(constructionLogService.getConstructionLog(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得施工日志分页")
    @PreAuthorize("@ss.hasPermission('erp:construction-log:query')")
    public CommonResult<PageResult<ConstructionLogRespVO>> getConstructionLogPage(
            @Valid ConstructionLogPageReqVO pageReqVO) {
        return success(constructionLogService.getConstructionLogPage(pageReqVO));
    }

    @GetMapping("/export-pdf")
    @Operation(summary = "导出施工日志 PDF（无水印双页模版）")
    @Parameter(name = "id", description = "施工日志编号", required = true, example = "1")
    @PreAuthorize("@ss.hasAnyPermissions('erp:construction-log:export','erp:construction-log:query')")
    public void exportConstructionLogPdf(
            @RequestParam("id") Long id,
            @RequestParam(value = "inline", required = false, defaultValue = "false") Boolean inline,
            HttpServletResponse response) throws IOException {
        ConstructionLogRespVO data = constructionLogService.getConstructionLog(id);
        writePdfResponse(data, Boolean.TRUE.equals(inline), response);
    }

    @PostMapping("/preview-pdf")
    @Operation(summary = "实时渲染未保存施工日志草稿 PDF（用于编辑页右侧真实 PDF 预览）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:construction-log:query','erp:construction-log:create','erp:construction-log:update','erp:construction-log:export')")
    public void previewConstructionLogPdf(
            @RequestBody(required = false) ConstructionLogSaveReqVO reqVO,
            HttpServletResponse response) throws IOException {
        ConstructionLogRespVO data = constructionLogService.buildPreviewVO(reqVO);
        writePdfResponse(data, true, response);
    }

    private void writePdfResponse(ConstructionLogRespVO data, boolean inline, HttpServletResponse response) throws IOException {
        byte[] pdfBytes = constructionLogPdfService.renderPdf(data);

        String logNo = StrUtil.blankToDefault(data.getLogNo(), "HFL-WX-2026-001").replaceAll("[\\\\/:*?\"<>|]", "_");
        String logDate = data.getLogDate() != null ? data.getLogDate().toString() : "unknown";
        String filename = "施工日志_" + logNo + "_" + logDate + ".pdf";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = inline ? "inline" : "attachment";

        response.setContentType(MediaType.APPLICATION_PDF_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename*=UTF-8''" + encodedFilename);
        response.setContentLength(pdfBytes.length);
        response.getOutputStream().write(pdfBytes);
        response.getOutputStream().flush();
    }

}
