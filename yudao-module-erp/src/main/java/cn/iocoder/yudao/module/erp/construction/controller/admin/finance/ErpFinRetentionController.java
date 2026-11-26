package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleasePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionQuickReleaseReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinRetentionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 质保金")
@RestController
@RequestMapping("/erp/retention")
@Validated
public class ErpFinRetentionController {

    @Resource
    private ErpFinRetentionService retentionService;

    @GetMapping("/page")
    @Operation(summary = "获得质保金台账分页")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<PageResult<RetentionRespVO>> getRetentionPage(@Valid RetentionPageReqVO pageReqVO) {
        return success(retentionService.getRetentionPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得质保金台账（按 id 或合同）")
    @Parameter(name = "id", description = "台账编号", example = "1024")
    @Parameter(name = "contractId", description = "合同编号", example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<RetentionRespVO> getRetention(
            @RequestParam(value = "id", required = false) Long id,
            @RequestParam(value = "contractId", required = false) Long contractId) {
        return success(retentionService.getRetention(id, contractId));
    }

    @GetMapping("/rate/page")
    @Operation(summary = "获得当月质保金比率分页")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<PageResult<RetentionRateRespVO>> getRetentionRatePage(
            @Valid RetentionRatePageReqVO pageReqVO) {
        return success(retentionService.getRetentionRatePage(pageReqVO));
    }

    @GetMapping("/rate/get")
    @Operation(summary = "获得指定期间的质保金比率")
    @Parameter(name = "periodYm", description = "期间 yyyy-MM", required = true, example = "2026-11")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<RetentionRateRespVO> getRetentionRate(@RequestParam("periodYm") String periodYm) {
        return success(retentionService.getRetentionRate(periodYm));
    }

    @PostMapping("/rate/save")
    @Operation(summary = "保存当月质保金比率（按期间 upsert）")
    @PreAuthorize("@ss.hasPermission('erp:retention:rate-update')")
    public CommonResult<Long> saveRetentionRate(@Valid @RequestBody RetentionRateSaveReqVO saveReqVO) {
        return success(retentionService.saveRetentionRate(saveReqVO));
    }

    @DeleteMapping("/rate/delete")
    @Operation(summary = "删除当月质保金比率")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:retention:rate-update')")
    public CommonResult<Boolean> deleteRetentionRate(@RequestParam("id") Long id) {
        retentionService.deleteRetentionRate(id);
        return success(true);
    }

    // ========== 质保金释放 ==========

    @GetMapping("/release/page")
    @Operation(summary = "获得质保金释放单分页")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<PageResult<RetentionReleaseRespVO>> getRetentionReleasePage(
            @Valid RetentionReleasePageReqVO pageReqVO) {
        return success(retentionService.getRetentionReleasePage(pageReqVO));
    }

    @GetMapping("/release/get")
    @Operation(summary = "获得质保金释放单")
    @Parameter(name = "id", description = "释放单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<RetentionReleaseRespVO> getRetentionRelease(@RequestParam("id") Long id) {
        return success(retentionService.getRetentionRelease(id));
    }

    @PostMapping("/release/create")
    @Operation(summary = "创建质保金释放单")
    @PreAuthorize("@ss.hasPermission('erp:retention:create')")
    public CommonResult<Long> createRetentionRelease(@Valid @RequestBody RetentionReleaseSaveReqVO createReqVO) {
        return success(retentionService.createRetentionRelease(createReqVO));
    }

    @PutMapping("/release/update")
    @Operation(summary = "更新质保金释放单（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:retention:update')")
    public CommonResult<Boolean> updateRetentionRelease(@Valid @RequestBody RetentionReleaseSaveReqVO updateReqVO) {
        retentionService.updateRetentionRelease(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/release/delete")
    @Operation(summary = "删除质保金释放单（仅草稿）")
    @Parameter(name = "id", description = "释放单编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:retention:delete')")
    public CommonResult<Boolean> deleteRetentionRelease(@RequestParam("id") Long id) {
        retentionService.deleteRetentionRelease(id);
        return success(true);
    }

    @PostMapping("/release/approve")
    @Operation(summary = "审批质保金释放单（生成 RETAINAGE 应收）")
    @Parameter(name = "id", description = "释放单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:approve')")
    public CommonResult<Boolean> approveRetentionRelease(@RequestParam("id") Long id) {
        retentionService.approveRetentionRelease(id);
        return success(true);
    }

    @PostMapping("/release/return")
    @Operation(summary = "退回质保金释放单")
    @Parameter(name = "id", description = "释放单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:approve') or @ss.hasPermission('erp:retention:void')")
    public CommonResult<Boolean> returnRetentionRelease(@RequestParam("id") Long id) {
        retentionService.returnRetentionRelease(id);
        return success(true);
    }

    @PostMapping("/release/void")
    @Operation(summary = "作废质保金释放单")
    @Parameter(name = "id", description = "释放单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:void')")
    public CommonResult<Boolean> voidRetentionRelease(@RequestParam("id") Long id) {
        retentionService.voidRetentionRelease(id);
        return success(true);
    }

    @PostMapping("/quick-release")
    @Operation(summary = "快速释放质保金（直接生成已审批释放单与应收）")
    @PreAuthorize("@ss.hasPermission('erp:retention:approve')")
    public CommonResult<Long> quickReleaseRetention(
            @Valid @RequestBody RetentionQuickReleaseReqVO reqVO) {
        return success(retentionService.quickReleaseRetention(reqVO));
    }

    // ========== 质保金调整 ==========

    @GetMapping("/adjustment/page")
    @Operation(summary = "获得质保金调整单分页")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<PageResult<RetentionAdjustmentRespVO>> getRetentionAdjustmentPage(
            @Valid RetentionAdjustmentPageReqVO pageReqVO) {
        return success(retentionService.getRetentionAdjustmentPage(pageReqVO));
    }

    @GetMapping("/adjustment/get")
    @Operation(summary = "获得质保金调整单")
    @Parameter(name = "id", description = "调整单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:query')")
    public CommonResult<RetentionAdjustmentRespVO> getRetentionAdjustment(@RequestParam("id") Long id) {
        return success(retentionService.getRetentionAdjustment(id));
    }

    @PostMapping("/adjustment/create")
    @Operation(summary = "创建质保金调整单（仅 MANUAL）")
    @PreAuthorize("@ss.hasPermission('erp:retention:create')")
    public CommonResult<Long> createRetentionAdjustment(@Valid @RequestBody RetentionAdjustmentSaveReqVO createReqVO) {
        return success(retentionService.createRetentionAdjustment(createReqVO));
    }

    @PutMapping("/adjustment/update")
    @Operation(summary = "更新质保金调整单（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:retention:update')")
    public CommonResult<Boolean> updateRetentionAdjustment(
            @Valid @RequestBody RetentionAdjustmentSaveReqVO updateReqVO) {
        retentionService.updateRetentionAdjustment(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/adjustment/delete")
    @Operation(summary = "删除质保金调整单（仅草稿）")
    @Parameter(name = "id", description = "调整单编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:retention:delete')")
    public CommonResult<Boolean> deleteRetentionAdjustment(@RequestParam("id") Long id) {
        retentionService.deleteRetentionAdjustment(id);
        return success(true);
    }

    @PostMapping("/adjustment/approve")
    @Operation(summary = "审批质保金调整单")
    @Parameter(name = "id", description = "调整单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:approve')")
    public CommonResult<Boolean> approveRetentionAdjustment(@RequestParam("id") Long id) {
        retentionService.approveRetentionAdjustment(id);
        return success(true);
    }

    @PostMapping("/adjustment/void")
    @Operation(summary = "作废质保金调整单（仅草稿）")
    @Parameter(name = "id", description = "调整单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:retention:void')")
    public CommonResult<Boolean> voidRetentionAdjustment(@RequestParam("id") Long id) {
        retentionService.voidRetentionAdjustment(id);
        return success(true);
    }

    // ========== 竣工结算 ==========

    @PostMapping("/settle")
    @Operation(summary = "质保金竣工结算确认（差额直接落账）")
    @PreAuthorize("@ss.hasPermission('erp:retention:approve')")
    public CommonResult<Long> settleRetention(@Valid @RequestBody RetentionSettleReqVO settleReqVO) {
        return success(retentionService.settleRetention(settleReqVO));
    }

}
