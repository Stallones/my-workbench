package cn.iocoder.yudao.module.erp.controller.admin.statistics;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.service.statistics.ErpOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 概览")
@RestController
@RequestMapping("/erp/overview")
@Validated
public class ErpOverviewController {

    @Resource
    private ErpOverviewService overviewService;

    @GetMapping("/summary")
    @Operation(summary = "获得 ERP 非财务经营概览")
    @Parameter(name = "projectId", description = "项目编号（可选）", example = "2")
    @PreAuthorize("@ss.hasPermission('erp:statistics:query')")
    public CommonResult<ErpOverviewRespVO> getOverview(
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(overviewService.getOverview(projectId));
    }

}
