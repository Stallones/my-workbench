package cn.iocoder.yudao.module.mcp.service.backup;

import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDevRefreshReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunTriggerReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;

import java.util.List;

/**
 * 分层数据备份与同步管理服务
 */
public interface ErpBackupService {

    BackupStatusRespVO getStatus();

    List<BackupDriveRespVO> listDrives();

    BackupConfigVO updateConfig(BackupConfigVO configVO);

    BackupRunRespVO triggerRun(BackupRunTriggerReqVO reqVO);

    BackupRunRespVO refreshDevDb(BackupDevRefreshReqVO reqVO);

    List<BackupRunRespVO> getRuns(Integer limit);

    BackupRunRespVO getRun(String runId);

    BackupVerifyRespVO verifySnapshot(BackupVerifyReqVO reqVO);

}
