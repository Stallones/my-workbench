package cn.iocoder.yudao.module.erp.construction.controller.admin.machine;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 机械档案")
@RestController
@RequestMapping("/erp/machine")
@Validated
public class ErpMachineController {

    @Resource
    private ErpMachineService machineService;

    @PostMapping("/create")
    @Operation(summary = "创建机械档案")
    @PreAuthorize("@ss.hasPermission('erp:machine:create')")
    public CommonResult<Long> createMachine(@Valid @RequestBody MachineSaveReqVO createReqVO) {
        return success(machineService.createMachine(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新机械档案")
    @PreAuthorize("@ss.hasPermission('erp:machine:update')")
    public CommonResult<Boolean> updateMachine(@Valid @RequestBody MachineSaveReqVO updateReqVO) {
        machineService.updateMachine(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用/停用机械档案")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "status", description = "状态：0 启用 / 1 停用", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('erp:machine:update')")
    public CommonResult<Boolean> updateMachineStatus(@RequestParam("id") Long id,
                                                     @RequestParam("status") Integer status) {
        machineService.updateMachineStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除机械档案")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine:delete')")
    public CommonResult<Boolean> deleteMachine(@RequestParam("id") Long id) {
        machineService.deleteMachine(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得机械档案")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine:query')")
    public CommonResult<MachineRespVO> getMachine(@RequestParam("id") Long id) {
        return success(machineService.getMachine(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得机械档案分页")
    @PreAuthorize("@ss.hasPermission('erp:machine:query')")
    public CommonResult<PageResult<MachineRespVO>> getMachinePage(@Valid MachinePageReqVO pageReqVO) {
        return success(machineService.getMachinePage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得机械精简列表")
    @Parameter(name = "ownershipType", description = "权属类型：LEASED/OWNED", example = "LEASED")
    @Parameter(name = "status", description = "状态：0 启用 / 1 停用，为空默认启用", example = "0")
    @PreAuthorize("@ss.hasPermission('erp:machine:query')")
    public CommonResult<List<MachineSimpleRespVO>> getMachineSimpleList(
            @RequestParam(value = "ownershipType", required = false) String ownershipType,
            @RequestParam(value = "status", required = false) Integer status) {
        return success(machineService.getMachineSimpleList(ownershipType, status));
    }

    @GetMapping("/cost-summary")
    @Operation(summary = "按单台机械统计全口径成本")
    @PreAuthorize("@ss.hasPermission('erp:machine:query')")
    public CommonResult<List<MachineCostSummaryRespVO>> getMachineCostSummary(
            @Valid MachineCostSummaryReqVO reqVO) {
        return success(machineService.getMachineCostSummary(reqVO));
    }

}
