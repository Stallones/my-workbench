package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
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

@Tag(name = "管理后台 - erp 班组")
@RestController
@RequestMapping("/erp/team")
@Validated
public class ErpTeamController {

    @Resource
    private ErpTeamService teamService;

    @PostMapping("/create")
    @Operation(summary = "创建班组")
    @PreAuthorize("@ss.hasPermission('erp:team:create')")
    public CommonResult<Long> createTeam(@Valid @RequestBody TeamSaveReqVO createReqVO) {
        return success(teamService.createTeam(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新班组")
    @PreAuthorize("@ss.hasPermission('erp:team:update')")
    public CommonResult<Boolean> updateTeam(@Valid @RequestBody TeamSaveReqVO updateReqVO) {
        teamService.updateTeam(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除班组")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:team:delete')")
    public CommonResult<Boolean> deleteTeam(@RequestParam("id") Long id) {
        teamService.deleteTeam(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得班组")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:team:query')")
    public CommonResult<TeamRespVO> getTeam(@RequestParam("id") Long id) {
        return success(teamService.getTeamVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得班组分页")
    @PreAuthorize("@ss.hasPermission('erp:team:query')")
    public CommonResult<PageResult<TeamRespVO>> getTeamPage(@Valid TeamPageReqVO pageReqVO) {
        return success(teamService.getTeamPage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得班组精简列表", description = "主要用于前端的班组下拉选项，可按项目、工种过滤")
    public CommonResult<List<TeamSimpleRespVO>> getTeamSimpleList(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "workTypeId", required = false) Long workTypeId,
            @RequestParam(value = "status", required = false) Integer status) {
        return success(BeanUtils.toBean(teamService.getTeamSimpleList(projectId, workTypeId, status),
                TeamSimpleRespVO.class));
    }

}
