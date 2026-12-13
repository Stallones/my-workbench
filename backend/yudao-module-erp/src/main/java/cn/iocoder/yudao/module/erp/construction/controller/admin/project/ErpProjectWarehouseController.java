package cn.iocoder.yudao.module.erp.construction.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectWarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 项目现场仓")
@RestController
@RequestMapping("/erp/project-warehouse")
@Validated
public class ErpProjectWarehouseController {

    @Resource
    private ErpProjectWarehouseService projectWarehouseService;

    @PostMapping("/create")
    @Operation(summary = "创建项目现场仓")
    @PreAuthorize("@ss.hasPermission('erp:project-warehouse:create')")
    public CommonResult<Long> createProjectWarehouse(@Valid @RequestBody ProjectWarehouseSaveReqVO createReqVO) {
        return success(projectWarehouseService.createProjectWarehouse(createReqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目现场仓")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:project-warehouse:delete')")
    public CommonResult<Boolean> deleteProjectWarehouse(@RequestParam("id") Long id) {
        projectWarehouseService.deleteProjectWarehouse(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目现场仓")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project-warehouse:query')")
    public CommonResult<ProjectWarehouseRespVO> getProjectWarehouse(@RequestParam("id") Long id) {
        return success(projectWarehouseService.getProjectWarehouseVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目现场仓分页")
    @PreAuthorize("@ss.hasPermission('erp:project-warehouse:query')")
    public CommonResult<PageResult<ProjectWarehouseRespVO>> getProjectWarehousePage(
            @Valid ProjectWarehousePageReqVO pageReqVO) {
        return success(projectWarehouseService.getProjectWarehousePage(pageReqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "获得项目现场仓列表")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('erp:project-warehouse:query','erp:owner-supplied:query',"
            + "'erp:owner-supplied:create','erp:owner-return:query','erp:owner-return:create',"
            + "'erp:purchase-order:query','erp:purchase-order:create','erp:purchase-order:update',"
            + "'erp:purchase-in:query','erp:purchase-in:create','erp:purchase-in:update',"
            + "'erp:daily-measure:query','erp:daily-measure:create','erp:daily-measure:update')")
    public CommonResult<List<ProjectWarehouseRespVO>> getProjectWarehouseList(
            @RequestParam("projectId") Long projectId) {
        return success(projectWarehouseService.getProjectWarehouseListByProjectId(projectId));
    }

}
