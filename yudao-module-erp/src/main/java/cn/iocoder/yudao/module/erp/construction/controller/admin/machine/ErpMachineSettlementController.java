package cn.iocoder.yudao.module.erp.construction.controller.admin.machine;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementProjectAmountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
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

@Tag(name = "管理后台 - erp 机械月结")
@RestController
@RequestMapping("/erp/machine-settlement")
@Validated
public class ErpMachineSettlementController {

    @Resource
    private ErpMachineSettlementService settlementService;

    @PostMapping("/create")
    @Operation(summary = "创建机械月结单")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:create')")
    public CommonResult<Long> createSettlement(@Valid @RequestBody MachineSettlementSaveReqVO createReqVO) {
        return success(settlementService.createSettlement(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新机械月结单")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:update')")
    public CommonResult<Boolean> updateSettlement(@Valid @RequestBody MachineSettlementSaveReqVO updateReqVO) {
        settlementService.updateSettlement(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除机械月结单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:delete')")
    public CommonResult<Boolean> deleteSettlement(@RequestParam("id") Long id) {
        settlementService.deleteSettlement(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得机械月结单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:query')")
    public CommonResult<MachineSettlementRespVO> getSettlement(@RequestParam("id") Long id) {
        return success(settlementService.getSettlement(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得机械月结单分页")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:query')")
    public CommonResult<PageResult<MachineSettlementRespVO>> getSettlementPage(
            @Valid MachineSettlementPageReqVO pageReqVO) {
        return success(settlementService.getSettlementPage(pageReqVO));
    }

    @GetMapping({"/items", "/list-items"})
    @Operation(summary = "获得机械月结单明细")
    @Parameter(name = "settlementId", description = "结算单编号", example = "1024")
    @Parameter(name = "id", description = "结算单编号", example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:query')")
    public CommonResult<List<MachineSettlementItemRespVO>> getSettlementItems(
            @RequestParam(value = "settlementId", required = false) Long settlementId,
            @RequestParam(value = "id", required = false) Long id) {
        return success(settlementService.getSettlementItems(id != null ? id : settlementId));
    }

    @GetMapping("/project-amounts")
    @Operation(summary = "获得机械月结单按项目汇总金额")
    @Parameter(name = "settlementId", description = "结算单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:query')")
    public CommonResult<List<MachineSettlementProjectAmountRespVO>> getSettlementProjectAmounts(
            @RequestParam("settlementId") Long settlementId) {
        return success(settlementService.getSettlementProjectAmounts(settlementId));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认机械月结单（唯一成本过账点）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:confirm')")
    public CommonResult<Boolean> confirmSettlement(@RequestParam("id") Long id) {
        settlementService.confirmSettlement(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废机械月结单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:machine-settlement:void')")
    public CommonResult<Boolean> voidSettlement(@RequestParam("id") Long id) {
        settlementService.voidSettlement(id);
        return success(true);
    }

}
