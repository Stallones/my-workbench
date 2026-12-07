package cn.iocoder.yudao.module.erp.construction.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectDocService;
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

@Tag(name = "管理后台 - erp 项目 ERP 单据关联")
@RestController
@RequestMapping("/erp/project-doc")
@Validated
public class ErpProjectDocController {

    @Resource
    private ErpProjectDocService projectErpDocService;

    @PostMapping("/create")
    @Operation(summary = "创建项目 ERP 单据关联")
    @PreAuthorize("@ss.hasPermission('erp:project-doc:create')")
    public CommonResult<Long> createProjectDoc(@Valid @RequestBody ProjectDocSaveReqVO createReqVO) {
        return success(projectErpDocService.createProjectDoc(createReqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目 ERP 单据关联")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:project-doc:delete')")
    public CommonResult<Boolean> deleteProjectDoc(@RequestParam("id") Long id) {
        projectErpDocService.deleteProjectDoc(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目 ERP 单据关联")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project-doc:query')")
    public CommonResult<ProjectDocRespVO> getProjectDoc(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(projectErpDocService.validateProjectDocExists(id),
                ProjectDocRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目 ERP 单据关联分页")
    @PreAuthorize("@ss.hasPermission('erp:project-doc:query')")
    public CommonResult<PageResult<ProjectDocRespVO>> getProjectDocPage(
            @Valid ProjectDocPageReqVO pageReqVO) {
        return success(projectErpDocService.getProjectDocPage(pageReqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "获得项目 ERP 单据关联列表")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project-doc:query')")
    public CommonResult<List<ProjectDocRespVO>> getProjectDocList(
            @RequestParam("projectId") Long projectId) {
        return success(projectErpDocService.getProjectDocListByProjectId(projectId));
    }

}
