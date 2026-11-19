package cn.iocoder.yudao.module.erp.construction.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectMemberService;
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

@Tag(name = "管理后台 - erp 项目成员")
@RestController
@RequestMapping("/erp/project-member")
@Validated
public class ErpProjectMemberController {

    @Resource
    private ErpProjectMemberService projectMemberService;

    @PostMapping("/create")
    @Operation(summary = "创建项目成员")
    @PreAuthorize("@ss.hasPermission('erp:project-member:create')")
    public CommonResult<Long> createProjectMember(@Valid @RequestBody ProjectMemberSaveReqVO createReqVO) {
        return success(projectMemberService.createProjectMember(createReqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目成员")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:project-member:delete')")
    public CommonResult<Boolean> deleteProjectMember(@RequestParam("id") Long id) {
        projectMemberService.deleteProjectMember(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目成员")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project-member:query')")
    public CommonResult<ProjectMemberRespVO> getProjectMember(@RequestParam("id") Long id) {
        return success(projectMemberService.getProjectMemberVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目成员分页")
    @PreAuthorize("@ss.hasPermission('erp:project-member:query')")
    public CommonResult<PageResult<ProjectMemberRespVO>> getProjectMemberPage(
            @Valid ProjectMemberPageReqVO pageReqVO) {
        return success(projectMemberService.getProjectMemberPage(pageReqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "获得项目成员列表")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:project-member:query')")
    public CommonResult<List<ProjectMemberRespVO>> getProjectMemberList(
            @RequestParam("projectId") Long projectId) {
        return success(projectMemberService.getProjectMemberListByProjectId(projectId));
    }

}
