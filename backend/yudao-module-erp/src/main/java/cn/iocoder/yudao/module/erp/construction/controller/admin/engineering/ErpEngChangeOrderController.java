package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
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

@Tag(name = "管理后台 - erp 变更签证单")
@RestController
@RequestMapping("/erp/eng-change-order")
@Validated
public class ErpEngChangeOrderController {

    @Resource
    private ErpEngChangeOrderService changeOrderService;

    @PostMapping("/create")
    @Operation(summary = "创建变更签证单")
    @PreAuthorize("@ss.hasPermission('erp:change-order:create')")
    public CommonResult<Long> createChangeOrder(@Valid @RequestBody EngChangeOrderSaveReqVO createReqVO) {
        return success(changeOrderService.createChangeOrder(createReqVO));
    }

    @PostMapping("/create-and-confirm")
    @Operation(summary = "创建并确认变更签证单")
    @PreAuthorize("@ss.hasPermission('erp:change-order:create') and @ss.hasPermission('erp:change-order:confirm')")
    public CommonResult<Long> createAndConfirmChangeOrder(
            @Valid @RequestBody EngChangeOrderSaveReqVO createReqVO) {
        return success(changeOrderService.createAndConfirmChangeOrder(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新变更签证单")
    @PreAuthorize("@ss.hasPermission('erp:change-order:update')")
    public CommonResult<Boolean> updateChangeOrder(@Valid @RequestBody EngChangeOrderSaveReqVO updateReqVO) {
        changeOrderService.updateChangeOrder(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除变更签证单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:delete')")
    public CommonResult<Boolean> deleteChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.deleteChangeOrder(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认变更签证单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:confirm')")
    public CommonResult<Boolean> confirmChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.confirmChangeOrder(id);
        return success(true);
    }

    @PostMapping("/unconfirm")
    @Operation(summary = "反确认变更签证单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:confirm')")
    public CommonResult<Boolean> unconfirmChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.unconfirmChangeOrder(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废变更签证单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:void')")
    public CommonResult<Boolean> voidChangeOrder(@RequestParam("id") Long id) {
        changeOrderService.voidChangeOrder(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得变更签证单（含明细与附件）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:query')")
    public CommonResult<EngChangeOrderRespVO> getChangeOrder(@RequestParam("id") Long id) {
        return success(changeOrderService.getChangeOrderDetail(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得变更签证单分页")
    @PreAuthorize("@ss.hasPermission('erp:change-order:query')")
    public CommonResult<PageResult<EngChangeOrderRespVO>> getChangeOrderPage(
            @Valid EngChangeOrderPageReqVO pageReqVO) {
        return success(changeOrderService.getChangeOrderPage(pageReqVO));
    }

    @GetMapping("/unmeasured-list")
    @Operation(summary = "获得待计量每日签证单列表")
    @Parameter(name = "contractId", description = "合同编号", example = "1024")
    @Parameter(name = "projectId", description = "项目编号", example = "2048")
    @PreAuthorize("@ss.hasAnyPermissions('erp:change-order:query','erp:measurement:query','erp:measurement:create','erp:measurement:update')")
    public CommonResult<List<EngChangeOrderRespVO>> getUnmeasuredChangeOrderList(
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(changeOrderService.getUnmeasuredChangeOrderList(contractId, projectId));
    }

    @PostMapping("/attachment/create")
    @Operation(summary = "新增变更签证附件")
    @PreAuthorize("@ss.hasPermission('erp:change-order:create')")
    public CommonResult<Long> createChangeOrderAttachment(
            @Valid @RequestBody EngChangeOrderAttachmentSaveReqVO createReqVO) {
        return success(changeOrderService.createChangeOrderAttachment(createReqVO));
    }

    @DeleteMapping("/attachment/delete")
    @Operation(summary = "删除变更签证附件")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:update')")
    public CommonResult<Boolean> deleteChangeOrderAttachment(@RequestParam("id") Long id) {
        changeOrderService.deleteChangeOrderAttachment(id);
        return success(true);
    }

    @GetMapping("/attachment/list")
    @Operation(summary = "获得变更签证附件列表")
    @Parameter(name = "changeOrderId", description = "变更签证单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:change-order:query')")
    public CommonResult<List<EngChangeOrderAttachmentRespVO>> getChangeOrderAttachmentList(
            @RequestParam("changeOrderId") Long changeOrderId) {
        return success(changeOrderService.getChangeOrderAttachmentList(changeOrderId));
    }

}
