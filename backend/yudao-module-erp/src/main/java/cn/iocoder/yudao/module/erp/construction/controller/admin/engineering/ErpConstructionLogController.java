package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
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
    @Operation(summary = "获得新建施工日志默认值（版号、工程名称、施工单位及当日/累计甲供入库）")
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
    public void exportConstructionLogPdf(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        ConstructionLogRespVO data = constructionLogService.getConstructionLog(id);
        byte[] pdfBytes = constructionLogPdfService.renderPdf(data);

        String logNo = StrUtil.blankToDefault(data.getLogNo(), "HFL-WX-2026-001").replaceAll("[\\\\/:*?\"<>|]", "_");
        String logDate = data.getLogDate() != null ? data.getLogDate().toString() : "unknown";
        String filename = "施工日志_" + logNo + "_" + logDate + ".pdf";
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        response.setContentType(MediaType.APPLICATION_PDF_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFilename);
        response.setContentLength(pdfBytes.length);
        response.getOutputStream().write(pdfBytes);
        response.getOutputStream().flush();
    }

}
