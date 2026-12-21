package cn.iocoder.yudao.module.mcp.service.backup;

import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;

import java.util.List;
import java.util.Map;

/**
 * WSL Backup Runner HTTP 客户端接口
 */
public interface WslBackupRunnerClient {

    BackupStatusRespVO getStatus();

    List<BackupDriveRespVO> listDrives();

    BackupConfigVO updateConfig(BackupConfigVO configVO);

    BackupRunRespVO triggerRun(Map<String, Object> payload);

    BackupRunRespVO refreshDevDb(Map<String, Object> payload);

    List<BackupRunRespVO> listRuns(int limit);

    BackupRunRespVO getRun(String runId);

    BackupVerifyRespVO verifySnapshot(String snapshotPath);

}
