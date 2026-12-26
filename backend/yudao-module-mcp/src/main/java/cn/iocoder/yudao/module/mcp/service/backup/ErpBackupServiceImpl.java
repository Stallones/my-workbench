package cn.iocoder.yudao.module.mcp.service.backup;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDevRefreshReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunTriggerReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.BackupRunnerProperties;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_DEV_REFRESH_CONFIRM_INVALID;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_DEV_REFRESH_FORBIDDEN;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_FEATURE_DISABLED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_AUTH_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_OFFLINE;

/**
 * 分层数据备份与同步管理服务实现
 */
@Service
public class ErpBackupServiceImpl implements ErpBackupService {

    static final String DISABLED_REASON =
            "备份功能未启用（yudao.backup.enabled=false），如需启用请配置环境变量 ERP_BACKUP_ENABLED=true";
    static final String REFRESH_DEV_CONFIRM_TOKEN = "REFRESH_DEV";

    @Resource
    private BackupRunnerProperties properties;

    @Resource
    private WslBackupRunnerClient runnerClient;

    @Override
    public BackupStatusRespVO getStatus() {
        BackupStatusRespVO runnerStatus = null;
        String runnerErrorMessage = null;
        try {
            runnerStatus = runnerClient.getStatus();
            if (runnerStatus == null) {
                runnerStatus = new BackupStatusRespVO();
                runnerStatus.setRunnerOnline(false);
            }
        } catch (ServiceException ex) {
            if (properties.isEnabled()
                    && !BACKUP_RUNNER_OFFLINE.getCode().equals(ex.getCode())
                    && !BACKUP_RUNNER_AUTH_FAILED.getCode().equals(ex.getCode())) {
                throw ex;
            }
            runnerErrorMessage = ex.getMessage();
        }

        if (!properties.isEnabled()) {
            return BackupStatusRespVO.builder()
                    .featureEnabled(false)
                    .environment(properties.getEnvironment())
                    .allowDevRefresh(false)
                    .disabledReason(DISABLED_REASON)
                    .runnerOnline(runnerStatus != null && Boolean.TRUE.equals(runnerStatus.getRunnerOnline()))
                    .runnerVersion(runnerStatus == null ? null : runnerStatus.getRunnerVersion())
                    .runnerMessage(resolveRunnerMessage(runnerStatus, runnerErrorMessage))
                    .config(BackupConfigVO.defaults())
                    .build();
        }

        if (runnerStatus == null) {
            return BackupStatusRespVO.builder()
                    .featureEnabled(true)
                    .environment(properties.getEnvironment())
                    .allowDevRefresh(properties.isAllowDevRefresh())
                    .runnerOnline(false)
                    .runnerMessage(runnerErrorMessage)
                    .config(BackupConfigVO.defaults())
                    .build();
        }
        runnerStatus.setFeatureEnabled(true);
        runnerStatus.setEnvironment(properties.getEnvironment());
        runnerStatus.setAllowDevRefresh(properties.isAllowDevRefresh());
        runnerStatus.setDisabledReason(null);
        if (runnerStatus.getConfig() == null) {
            runnerStatus.setConfig(BackupConfigVO.defaults());
        }
        return runnerStatus;
    }

    private static String resolveRunnerMessage(BackupStatusRespVO runnerStatus, String runnerErrorMessage) {
        if (runnerStatus != null && StrUtil.isNotBlank(runnerStatus.getRunnerMessage())) {
            return runnerStatus.getRunnerMessage();
        }
        return runnerErrorMessage;
    }

    @Override
    public List<BackupDriveRespVO> listDrives() {
        ensureEnabled();
        return runnerClient.listDrives();
    }

    @Override
    public BackupConfigVO updateConfig(BackupConfigVO configVO) {
        ensureEnabled();
        return runnerClient.updateConfig(configVO);
    }

    @Override
    public BackupRunRespVO triggerRun(BackupRunTriggerReqVO reqVO) {
        ensureEnabled();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("targets", reqVO.getTargets());
        if (StrUtil.isNotBlank(reqVO.getWindowsArchivePath())) {
            payload.put("windowsArchivePath", reqVO.getWindowsArchivePath().trim());
        }
        if (reqVO.getWindowsArchiveKeepCount() != null) {
            payload.put("windowsArchiveKeepCount", reqVO.getWindowsArchiveKeepCount());
        }
        if (StrUtil.isNotBlank(reqVO.getRemovableMountPath())) {
            payload.put("removableMountPath", reqVO.getRemovableMountPath());
        }
        if (StrUtil.isNotBlank(reqVO.getRemovableSubdir())) {
            payload.put("removableSubdir", reqVO.getRemovableSubdir());
        }
        if (reqVO.getIncludeAiMemory() != null) {
            payload.put("includeAiMemory", reqVO.getIncludeAiMemory());
        }
        payload.put("triggeredBy", resolveActorName());
        return runnerClient.triggerRun(payload);
    }

    @Override
    public BackupRunRespVO refreshDevDb(BackupDevRefreshReqVO reqVO) {
        ensureEnabled();
        if (!properties.isAllowDevRefresh()) {
            throw exception(BACKUP_DEV_REFRESH_FORBIDDEN);
        }
        if (reqVO == null || !REFRESH_DEV_CONFIRM_TOKEN.equals(reqVO.getConfirmText())) {
            throw exception(BACKUP_DEV_REFRESH_CONFIRM_INVALID);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("confirmText", reqVO.getConfirmText());
        payload.put("syncMinio", reqVO.getSyncMinio() == null || reqVO.getSyncMinio());
        payload.put("triggeredBy", resolveActorName());
        return runnerClient.refreshDevDb(payload);
    }

    @Override
    public List<BackupRunRespVO> getRuns(Integer limit) {
        ensureEnabled();
        int safeLimit = (limit == null || limit <= 0) ? 30 : Math.min(limit, 200);
        return runnerClient.listRuns(safeLimit);
    }

    @Override
    public BackupRunRespVO getRun(String runId) {
        ensureEnabled();
        return runnerClient.getRun(runId);
    }

    @Override
    public BackupVerifyRespVO verifySnapshot(BackupVerifyReqVO reqVO) {
        ensureEnabled();
        return runnerClient.verifySnapshot(reqVO.getSnapshotPath());
    }

    private void ensureEnabled() {
        if (!properties.isEnabled()) {
            throw exception(BACKUP_FEATURE_DISABLED);
        }
    }

    private String resolveActorName() {
        String nickname = SecurityFrameworkUtils.getLoginUserNickname();
        if (StrUtil.isNotBlank(nickname)) {
            return nickname;
        }
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return userId != null ? "u" + userId : "admin";
    }

}
