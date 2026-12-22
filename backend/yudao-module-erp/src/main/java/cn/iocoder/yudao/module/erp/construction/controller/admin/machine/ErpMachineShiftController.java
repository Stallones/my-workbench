package cn.iocoder.yudao.module.erp.construction.controller.admin.machine;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftBatchSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftUnsettleListReqVO;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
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

@Tag(name = "管理后台 - erp 机械台班")
@RestController
@RequestMapping("/erp/machine-shift")
@Validated
public class ErpMachineShiftController {

    @Resource
    private ErpMachineShiftService machineShiftService;

    @PostMapping("/create")
    @Operation(summary = "创建机械台班草稿")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:create')")
    public CommonResult<Long> createShift(@Valid @RequestBody MachineShiftSaveReqVO createReqVO) {
        return success(machineShiftService.createShift(createReqVO));
    }

    @PostMapping("/batch-create")
    @Operation(summary = "批量录入机械台班")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:create')")
    public CommonResult<List<Long>> batchCreateShifts(
            @Valid @RequestBody MachineShiftBatchSaveReqVO batchReqVO) {
        return success(machineShiftService.batchCreateShifts(batchReqVO.getItems()));
    }

    @PostMapping("/create-and-confirm")
    @Operation(summary = "保存并确认机械台班")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:create') and @ss.hasPermission('erp:machine-shift:confirm')")
    public CommonResult<Long> createAndConfirmShift(@Valid @RequestBody MachineShiftSaveReqVO createReqVO) {
        return success(machineShiftService.createAndConfirmShift(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新机械台班草稿")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:update')")
    public CommonResult<Boolean> updateShift(@Valid @RequestBody MachineShiftSaveReqVO updateReqVO) {
        machineShiftService.updateShift(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除机械台班草稿")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:delete')")
    public CommonResult<Boolean> deleteShift(@RequestParam("id") Long id) {
        machineShiftService.deleteShift(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得机械台班")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:query')")
    public CommonResult<MachineShiftRespVO> getShift(@RequestParam("id") Long id) {
        return success(machineShiftService.getShift(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得机械台班分页")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:query')")
    public CommonResult<PageResult<MachineShiftRespVO>> getShiftPage(
            @Valid MachineShiftPageReqVO pageReqVO) {
        return success(machineShiftService.getShiftPage(pageReqVO));
    }

    @GetMapping("/unsettle-list")
    @Operation(summary = "获得待结算台班池")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:query')")
    public CommonResult<List<MachineShiftRespVO>> getUnsettleList(
            @Valid MachineShiftUnsettleListReqVO reqVO) {
        return success(machineShiftService.getUnsettleList(reqVO));
    }

    @PostMapping("/confirm")
    @Operation(summary = "批量确认机械台班")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:confirm')")
    public CommonResult<Boolean> confirmShifts(@RequestBody List<Long> ids) {
        machineShiftService.confirmShifts(ids);
        return success(true);
    }

    @PostMapping("/unconfirm")
    @Operation(summary = "退回机械台班（已收口至应付台账）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:confirm')")
    public CommonResult<Boolean> unconfirmShift(@RequestParam("id") Long id) {
        throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
    }

    @PostMapping("/void")
    @Operation(summary = "作废机械台班")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-shift:void')")
    public CommonResult<Boolean> voidShift(@RequestParam("id") Long id) {
        machineShiftService.voidShift(id);
        return success(true);
    }

}
