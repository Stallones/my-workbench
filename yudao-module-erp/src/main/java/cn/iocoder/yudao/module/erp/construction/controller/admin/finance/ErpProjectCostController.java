package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 项目成本")
@RestController
@RequestMapping("/erp/project-cost")
@Validated
public class ErpProjectCostController {

    @Resource
    private ErpProjectCostService projectCostService;

    @GetMapping("/page")
    @Operation(summary = "获得项目成本分页")
    @PreAuthorize("@ss.hasPermission('erp:project-cost:query')")
    public CommonResult<PageResult<ProjectCostRespVO>> getProjectCostPage(
            @Valid ProjectCostPageReqVO pageReqVO) {
        return success(projectCostService.getProjectCostPage(pageReqVO));
    }

}
