package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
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

@Tag(name = "管理后台 - erp 报销")
@RestController
@RequestMapping({"/erp/reimburse", "/erp/fin-reimburse"})
@Validated
public class ErpReimburseController {

    @Resource
    private ErpFinReimburseService reimburseService;

    @PostMapping("/create")
    @Operation(summary = "创建报销单")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:create')")
    public CommonResult<Long> createReimburse(@Valid @RequestBody ReimburseSaveReqVO createReqVO) {
        return success(reimburseService.createReimburse(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新报销单")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:update')")
    public CommonResult<Boolean> updateReimburse(@Valid @RequestBody ReimburseSaveReqVO updateReqVO) {
        reimburseService.updateReimburse(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除报销单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:reimburse:delete')")
    public CommonResult<Boolean> deleteReimburse(@RequestParam("id") Long id) {
        reimburseService.deleteReimburse(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得报销单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public CommonResult<ReimburseRespVO> getReimburse(@RequestParam("id") Long id) {
        return success(reimburseService.getReimburse(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得报销单分页")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public CommonResult<PageResult<ReimburseRespVO>> getReimbursePage(
            @Valid ReimbursePageReqVO pageReqVO) {
        return success(reimburseService.getReimbursePage(pageReqVO));
    }

    @GetMapping("/tree")
    @Operation(summary = "获得报销左侧树结构（一级项目、二级报销人）")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public CommonResult<List<ReimburseTreeRespVO>> getReimburseTree(@Valid ReimburseTreeReqVO reqVO) {
        return success(reimburseService.getReimburseTree(reqVO));
    }

    @PostMapping("/approve")
    @Operation(summary = "审批报销单")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:approve')")
    public CommonResult<Boolean> approveReimburse(@Valid @RequestBody ReimburseApproveReqVO approveReqVO) {
        reimburseService.approveReimburse(approveReqVO);
        return success(true);
    }

    @PostMapping("/batch-approve")
    @Operation(summary = "批量审批报销单")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:approve')")
    public CommonResult<Boolean> batchApproveReimburse(
            @Valid @RequestBody ReimburseBatchApproveReqVO batchApproveReqVO) {
        reimburseService.batchApproveReimburse(batchApproveReqVO);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "退回报销单（仅未进工资单的随工资报销）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:approve')")
    public CommonResult<Boolean> returnReimburse(@RequestParam("id") Long id) {
        reimburseService.returnReimburseFromUpstream(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废报销单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:approve')")
    public CommonResult<Boolean> voidReimburse(@RequestParam("id") Long id) {
        reimburseService.voidReimburse(id);
        return success(true);
    }

    @PostMapping("/batch-settle")
    @Operation(summary = "批量核销报销单")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:settle')")
    public CommonResult<Boolean> batchSettleReimburse(
            @Valid @RequestBody ReimburseBatchSettleReqVO settleReqVO) {
        reimburseService.batchSettleReimburse(settleReqVO);
        return success(true);
    }

    @PostMapping("/unsettle")
    @Operation(summary = "取消报销核销")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:unsettle')")
    public CommonResult<Boolean> unsettleReimburse(@RequestParam("id") Long id) {
        reimburseService.unsettleReimburse(id);
        return success(true);
    }

    @GetMapping("/purchase-in-options")
    @Operation(summary = "获得可关联的采购垫付入库单")
    @Parameter(name = "projectId", description = "项目编号", example = "1024")
    @Parameter(name = "keyword", description = "入库单号关键字", example = "CGRK")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public CommonResult<List<ReimbursePurchaseInRespVO>> getEligiblePurchaseInList(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(reimburseService.getEligiblePurchaseInList(projectId, keyword));
    }

    @PostMapping("/attachment/create")
    @Operation(summary = "新增报销附件")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:create')")
    public CommonResult<Long> createReimburseAttachment(
            @Valid @RequestBody ReimburseAttachmentSaveReqVO createReqVO) {
        return success(reimburseService.createReimburseAttachment(createReqVO));
    }

    @DeleteMapping("/attachment/delete")
    @Operation(summary = "删除报销附件")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:reimburse:delete')")
    public CommonResult<Boolean> deleteReimburseAttachment(@RequestParam("id") Long id) {
        reimburseService.deleteReimburseAttachment(id);
        return success(true);
    }

    @GetMapping("/attachment/list")
    @Operation(summary = "获得报销附件列表")
    @Parameter(name = "reimburseId", description = "报销单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public CommonResult<List<ReimburseAttachmentRespVO>> getReimburseAttachmentList(
            @RequestParam("reimburseId") Long reimburseId) {
        return success(reimburseService.getReimburseAttachmentList(reimburseId));
    }

}
