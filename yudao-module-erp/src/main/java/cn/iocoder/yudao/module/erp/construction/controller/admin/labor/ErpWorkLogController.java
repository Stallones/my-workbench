package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Tag(name = "管理后台 - erp 记工")
@RestController
@RequestMapping("/erp/work-log")
@Validated
public class ErpWorkLogController {

    @Resource
    private ErpWorkLogService workLogService;

    @PostMapping("/create")
    @Operation(summary = "创建记工单")
    @PreAuthorize("@ss.hasPermission('erp:work-log:create')")
    public CommonResult<Long> createWorkLog(@Valid @RequestBody WorkLogSaveReqVO createReqVO) {
        return success(workLogService.createWorkLog(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新记工单")
    @PreAuthorize("@ss.hasPermission('erp:work-log:update')")
    public CommonResult<Boolean> updateWorkLog(@Valid @RequestBody WorkLogSaveReqVO updateReqVO) {
        workLogService.updateWorkLog(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除记工单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:work-log:delete')")
    public CommonResult<Boolean> deleteWorkLog(@RequestParam("id") Long id) {
        workLogService.deleteWorkLog(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得记工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<WorkLogRespVO> getWorkLog(@RequestParam("id") Long id) {
        return success(workLogService.getWorkLog(id));
    }

    @GetMapping("/get-by-date")
    @Operation(summary = "按项目与日期获得当前有效记工单")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @Parameter(name = "workDate", description = "记工日期", required = true, example = "2026-11-18")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<WorkLogRespVO> getWorkLogByDate(
            @RequestParam("projectId") Long projectId,
            @RequestParam("workDate") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY) LocalDate workDate) {
        return success(workLogService.getWorkLogByDate(projectId, workDate));
    }

    @PostMapping("/save-and-lock")
    @Operation(summary = "每日签到保存并锁定记工单")
    @PreAuthorize("@ss.hasAnyPermissions('erp:work-log:create', 'erp:work-log:update')")
    public CommonResult<Long> saveAndLockWorkLog(@Valid @RequestBody WorkLogSaveReqVO reqVO) {
        return success(workLogService.saveAndLockWorkLog(reqVO));
    }

    @PostMapping("/return")
    @Operation(summary = "退回记工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-log:confirm') or @ss.hasPermission('erp:work-log:void')")
    public CommonResult<Boolean> returnWorkLog(@RequestParam("id") Long id) {
        workLogService.returnWorkLog(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得记工单分页")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<PageResult<WorkLogRespVO>> getWorkLogPage(@Valid WorkLogPageReqVO pageReqVO) {
        return success(workLogService.getWorkLogPage(pageReqVO));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认记工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-log:confirm')")
    public CommonResult<Boolean> confirmWorkLog(@RequestParam("id") Long id) {
        workLogService.confirmWorkLog(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废记工单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-log:void')")
    public CommonResult<Boolean> voidWorkLog(@RequestParam("id") Long id) {
        workLogService.voidWorkLog(id);
        return success(true);
    }

    @GetMapping("/check-in-candidates")
    @Operation(summary = "获得每日签到候选工人列表")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @Parameter(name = "workDate", description = "签到日期", required = true, example = "2026-11-18")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<List<WorkLogCheckInCandidateRespVO>> getCheckInCandidates(
            @RequestParam("projectId") Long projectId,
            @RequestParam("workDate") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY) LocalDate workDate) {
        return success(workLogService.getCheckInCandidates(projectId, workDate));
    }

    @PostMapping("/check-in")
    @Operation(summary = "每日签到：为勾选工人生成记工记录")
    @PreAuthorize("@ss.hasPermission('erp:work-log:update')")
    public CommonResult<WorkLogCheckInRespVO> checkIn(@Valid @RequestBody WorkLogCheckInReqVO reqVO) {
        return success(workLogService.checkIn(reqVO));
    }

    @GetMapping("/item/page")
    @Operation(summary = "获得工人记工明细分页")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<PageResult<WorkLogItemRespVO>> getWorkLogItemPage(
            @Valid WorkLogItemPageReqVO pageReqVO) {
        return success(workLogService.getWorkLogItemPage(pageReqVO));
    }

    @PutMapping("/item/update")
    @Operation(summary = "记录内改价")
    @PreAuthorize("@ss.hasPermission('erp:work-log:update')")
    public CommonResult<Boolean> updateWorkLogItem(@Valid @RequestBody WorkLogItemUpdateReqVO updateReqVO) {
        workLogService.updateWorkLogItem(updateReqVO);
        return success(true);
    }

    @PostMapping("/attachment/create")
    @Operation(summary = "新增记工附件")
    @PreAuthorize("@ss.hasAnyPermissions('erp:work-log:create', 'erp:work-log:update')")
    public CommonResult<Long> createWorkLogAttachment(
            @Valid @RequestBody WorkLogAttachmentSaveReqVO createReqVO) {
        return success(workLogService.createWorkLogAttachment(createReqVO));
    }

    @DeleteMapping("/attachment/delete")
    @Operation(summary = "删除记工附件")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:work-log:update')")
    public CommonResult<Boolean> deleteWorkLogAttachment(@RequestParam("id") Long id) {
        workLogService.deleteWorkLogAttachment(id);
        return success(true);
    }

    @GetMapping("/attachment/list")
    @Operation(summary = "获得记工附件列表")
    @Parameter(name = "workLogId", description = "记工单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public CommonResult<List<WorkLogAttachmentRespVO>> getWorkLogAttachmentList(
            @RequestParam("workLogId") Long workLogId) {
        return success(workLogService.getWorkLogAttachmentList(workLogId));
    }

}
