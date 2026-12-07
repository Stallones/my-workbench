package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.teammember.TeamMemberRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.teammember.TeamMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamMemberDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamMemberService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - erp 班组成员")
@RestController
@RequestMapping("/erp/team-member")
@Validated
public class ErpTeamMemberController {

    @Resource
    private ErpTeamMemberService teamMemberService;
    @Resource
    private ErpWorkerService workerService;

    @PostMapping("/create")
    @Operation(summary = "创建班组成员")
    @PreAuthorize("@ss.hasPermission('erp:team:create')")
    public CommonResult<Long> createTeamMember(@Valid @RequestBody TeamMemberSaveReqVO createReqVO) {
        return success(teamMemberService.createTeamMember(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新班组成员")
    @PreAuthorize("@ss.hasPermission('erp:team:update')")
    public CommonResult<Boolean> updateTeamMember(@Valid @RequestBody TeamMemberSaveReqVO updateReqVO) {
        teamMemberService.updateTeamMember(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除班组成员")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:team:delete')")
    public CommonResult<Boolean> deleteTeamMember(@RequestParam("id") Long id) {
        teamMemberService.deleteTeamMember(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "获得班组下的成员列表")
    @Parameter(name = "teamId", description = "班组编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:team:query')")
    public CommonResult<List<TeamMemberRespVO>> getTeamMemberList(@RequestParam("teamId") Long teamId) {
        List<ErpTeamMemberDO> members = teamMemberService.getTeamMemberList(teamId);
        List<TeamMemberRespVO> voList = BeanUtils.toBean(members, TeamMemberRespVO.class);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(convertSet(members, ErpTeamMemberDO::getWorkerId)),
                ErpWorkerDO::getId);
        voList.forEach(vo -> {
            ErpWorkerDO worker = workerMap.get(vo.getWorkerId());
            if (worker != null) {
                vo.setWorkerName(worker.getName());
            }
        });
        return success(voList);
    }

}
