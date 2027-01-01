package cn.iocoder.yudao.module.erp.construction.controller.admin.project;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 项目")
@RestController
@RequestMapping("/erp/project")
@Validated
public class ErpProjectController {

    @Resource
    private ErpProjectService projectService;

    @PostMapping("/create")
    @Operation(summary = "创建项目")
    @PreAuthorize("@ss.hasPermission('erp:project:create')")
    public CommonResult<Long> createProject(@Valid @RequestBody ProjectSaveReqVO createReqVO) {
        return success(projectService.createProject(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新项目")
    @PreAuthorize("@ss.hasPermission('erp:project:update')")
    public CommonResult<Boolean> updateProject(@Valid @RequestBody ProjectSaveReqVO updateReqVO) {
        projectService.updateProject(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-default-status")
    @Operation(summary = "更新项目是否默认")
    @PreAuthorize("@ss.hasPermission('erp:project:update')")
    public CommonResult<Boolean> updateProjectDefaultStatus(@RequestParam("id") Long id,
                                                            @RequestParam("defaultStatus") Boolean defaultStatus) {
        projectService.updateProjectDefaultStatus(id, defaultStatus);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:project:delete')")
    public CommonResult<Boolean> deleteProject(@RequestParam("id") Long id) {
        projectService.deleteProject(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project:query')")
    public CommonResult<ProjectRespVO> getProject(@RequestParam("id") Long id) {
        return success(projectService.getProjectVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目分页")
    @PreAuthorize("@ss.hasPermission('erp:project:query')")
    public CommonResult<PageResult<ProjectRespVO>> getProjectPage(@Valid ProjectPageReqVO pageReqVO) {
        return success(projectService.getProjectPage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得项目精简列表", description = "主要用于前端的项目下拉选项")
    @Parameter(name = "projectType", description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用", example = "PROJECT")
    public CommonResult<List<ProjectSimpleRespVO>> getProjectSimpleList(
            @RequestParam(value = "projectType", required = false) String projectType) {
        return success(BeanUtils.toBean(projectService.getProjectSimpleList(projectType), ProjectSimpleRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目 Excel")
    @PreAuthorize("@ss.hasPermission('erp:project:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProjectExcel(@Valid ProjectPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<ProjectRespVO> pageResult = projectService.getProjectPage(pageReqVO);
        // 导出 Excel
        ExcelUtils.write(response, "项目.xls", "数据", ProjectRespVO.class, pageResult.getList());
    }

}
