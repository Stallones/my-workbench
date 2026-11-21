package cn.iocoder.yudao.module.erp.construction.controller.admin.report;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 项目毛利报表")
@RestController
@RequestMapping("/erp/report/project-profit")
@Validated
public class ErpProjectProfitReportController {

    @Resource
    private ErpProjectProfitReportService projectProfitReportService;

    @GetMapping("/page")
    @Operation(summary = "获得项目毛利报表分页")
    @PreAuthorize("@ss.hasPermission('erp:report:profit:query')")
    public CommonResult<PageResult<ProjectProfitRespVO>> getProjectProfitPage(
            @Valid ProjectProfitPageReqVO pageReqVO) {
        return success(projectProfitReportService.getProjectProfitPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得单个项目毛利")
    @Parameter(name = "id", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:report:profit:query')")
    public CommonResult<ProjectProfitRespVO> getProjectProfit(@RequestParam("id") Long id) {
        return success(projectProfitReportService.getProjectProfit(id));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得项目毛利报表汇总栏")
    @PreAuthorize("@ss.hasPermission('erp:report:profit:query')")
    public CommonResult<ProjectProfitSummaryRespVO> getProjectProfitSummary(
            @Valid ProjectProfitPageReqVO reqVO) {
        return success(projectProfitReportService.getProjectProfitSummary(reqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目毛利报表 Excel")
    @PreAuthorize("@ss.hasPermission('erp:report:profit:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProjectProfitExcel(@Valid ProjectProfitPageReqVO pageReqVO,
                                         HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<ProjectProfitRespVO> pageResult =
                projectProfitReportService.getProjectProfitPage(pageReqVO);
        // 列头已注明「含期末库存参考毛利」非会计净利润的口径边界
        ExcelUtils.write(response, "项目毛利报表.xls", "数据",
                ProjectProfitRespVO.class, pageResult.getList());
    }

}
