package cn.iocoder.yudao.module.mcp.controller.admin.backup;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDevRefreshReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunTriggerReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;
import cn.iocoder.yudao.module.mcp.service.backup.ErpBackupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 分层数据备份与同步")
@RestController
@RequestMapping("/erp/ai/backup")
@Validated
public class ErpBackupController {

    @Resource
    private ErpBackupService backupService;

    @GetMapping("/status")
    @Operation(summary = "获取分层备份系统总览状态")
    @PreAuthorize("@ss.hasPermission('erp:backup:query')")
    public CommonResult<BackupStatusRespVO> getStatus() {
        return success(backupService.getStatus());
    }

    @GetMapping("/drives")
    @Operation(summary = "列出可用磁盘与移动存储盘符")
    @PreAuthorize("@ss.hasPermission('erp:backup:query')")
    public CommonResult<List<BackupDriveRespVO>> listDrives() {
        return success(backupService.listDrives());
    }

    @PutMapping("/config")
    @Operation(summary = "更新备份策略与定时配置")
    @PreAuthorize("@ss.hasPermission('erp:backup:config')")
    public CommonResult<BackupConfigVO> updateConfig(@Valid @RequestBody BackupConfigVO configVO) {
        return success(backupService.updateConfig(configVO));
    }

    @PostMapping("/run")
    @Operation(summary = "触发分层备份任务")
    @PreAuthorize("@ss.hasPermission('erp:backup:run')")
    public CommonResult<BackupRunRespVO> triggerRun(@Valid @RequestBody BackupRunTriggerReqVO reqVO) {
        return success(backupService.triggerRun(reqVO));
    }

    @PostMapping("/refresh-dev")
    @Operation(summary = "从 Common 镜像层刷新开发库")
    @PreAuthorize("@ss.hasPermission('erp:backup:refresh-dev')")
    public CommonResult<BackupRunRespVO> refreshDevDb(@Valid @RequestBody BackupDevRefreshReqVO reqVO) {
        return success(backupService.refreshDevDb(reqVO));
    }

    @GetMapping("/runs")
    @Operation(summary = "查询备份与同步运行历史")
    @Parameter(name = "limit", description = "返回条数上限", example = "30")
    @PreAuthorize("@ss.hasPermission('erp:backup:query')")
    public CommonResult<List<BackupRunRespVO>> getRuns(
            @RequestParam(value = "limit", defaultValue = "30") Integer limit) {
        return success(backupService.getRuns(limit));
    }

    @GetMapping("/runs/{runId}")
    @Operation(summary = "查询单次备份运行详情")
    @Parameter(name = "runId", description = "运行任务 ID", required = true)
    @PreAuthorize("@ss.hasPermission('erp:backup:query')")
    public CommonResult<BackupRunRespVO> getRun(@PathVariable("runId") String runId) {
        return success(backupService.getRun(runId));
    }

    @PostMapping("/verify")
    @Operation(summary = "校验指定归档快照完整性")
    @PreAuthorize("@ss.hasPermission('erp:backup:query')")
    public CommonResult<BackupVerifyRespVO> verifySnapshot(@Valid @RequestBody BackupVerifyReqVO reqVO) {
        return success(backupService.verifySnapshot(reqVO));
    }

}
