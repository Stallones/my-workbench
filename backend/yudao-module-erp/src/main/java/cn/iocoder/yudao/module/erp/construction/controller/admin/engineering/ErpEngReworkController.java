package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkLinkDeductReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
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

@Tag(name = "管理后台 - erp 返工单")
@RestController
@RequestMapping("/erp/eng-rework")
@Validated
public class ErpEngReworkController {

    @Resource
    private ErpEngReworkService reworkService;

    @PostMapping("/create")
    @Operation(summary = "创建返工单")
    @PreAuthorize("@ss.hasPermission('erp:rework:create')")
    public CommonResult<Long> createRework(@Valid @RequestBody EngReworkSaveReqVO createReqVO) {
        return success(reworkService.createRework(createReqVO));
    }

    @PostMapping("/create-and-confirm")
    @Operation(summary = "创建并确认返工单")
    @PreAuthorize("@ss.hasPermission('erp:rework:create') and @ss.hasPermission('erp:rework:confirm')")
    public CommonResult<Long> createAndConfirmRework(@Valid @RequestBody EngReworkSaveReqVO createReqVO) {
        return success(reworkService.createAndConfirmRework(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新返工单")
    @PreAuthorize("@ss.hasPermission('erp:rework:update')")
    public CommonResult<Boolean> updateRework(@Valid @RequestBody EngReworkSaveReqVO updateReqVO) {
        reworkService.updateRework(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除返工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:delete')")
    public CommonResult<Boolean> deleteRework(@RequestParam("id") Long id) {
        reworkService.deleteRework(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认返工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:confirm')")
    public CommonResult<Boolean> confirmRework(@RequestParam("id") Long id) {
        reworkService.confirmRework(id);
        return success(true);
    }

    @PostMapping("/unconfirm")
    @Operation(summary = "反确认返工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:confirm')")
    public CommonResult<Boolean> unconfirmRework(@RequestParam("id") Long id) {
        reworkService.unconfirmRework(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废返工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:void')")
    public CommonResult<Boolean> voidRework(@RequestParam("id") Long id) {
        reworkService.voidRework(id);
        return success(true);
    }

    @PostMapping("/link-deduct")
    @Operation(summary = "关联扣款/追偿并回写返工单")
    @PreAuthorize("@ss.hasPermission('erp:rework:update')")
    public CommonResult<Boolean> linkDeduct(@Valid @RequestBody EngReworkLinkDeductReqVO reqVO) {
        reworkService.linkDeduct(reqVO);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得返工单（含明细、附件与扣款追偿）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:query')")
    public CommonResult<EngReworkRespVO> getRework(@RequestParam("id") Long id) {
        return success(reworkService.getReworkDetail(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得返工单分页")
    @PreAuthorize("@ss.hasPermission('erp:rework:query')")
    public CommonResult<PageResult<EngReworkRespVO>> getReworkPage(@Valid EngReworkPageReqVO pageReqVO) {
        return success(reworkService.getReworkPage(pageReqVO));
    }

    @GetMapping("/unmeasured-owner-list")
    @Operation(summary = "获得甲方原因待计量返工单列表")
    @Parameter(name = "contractId", description = "合同编号", example = "1024")
    @Parameter(name = "projectId", description = "项目编号", example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:rework:query')")
    public CommonResult<List<EngReworkRespVO>> getUnmeasuredOwnerReworkList(
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(reworkService.getUnmeasuredOwnerReworkList(contractId, projectId));
    }

    @PostMapping("/attachment/create")
    @Operation(summary = "新增返工附件")
    @PreAuthorize("@ss.hasPermission('erp:rework:create')")
    public CommonResult<Long> createReworkAttachment(
            @Valid @RequestBody EngReworkAttachmentSaveReqVO createReqVO) {
        return success(reworkService.createReworkAttachment(createReqVO));
    }

    @DeleteMapping("/attachment/delete")
    @Operation(summary = "删除返工附件")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:update')")
    public CommonResult<Boolean> deleteReworkAttachment(@RequestParam("id") Long id) {
        reworkService.deleteReworkAttachment(id);
        return success(true);
    }

    @GetMapping("/attachment/list")
    @Operation(summary = "获得返工附件列表")
    @Parameter(name = "reworkId", description = "返工单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:rework:query')")
    public CommonResult<List<EngReworkAttachmentRespVO>> getReworkAttachmentList(
            @RequestParam("reworkId") Long reworkId) {
        return success(reworkService.getReworkAttachmentList(reworkId));
    }

}
