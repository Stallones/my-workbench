package cn.iocoder.yudao.module.mcp.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * MCP 模块错误码枚举类
 *
 * 使用 1-031-120-000 ~ 1-031-123-999 段
 */
public interface McpErrorCodeConstants {

    // ========== 模型配置（1-031-120-000） ==========
    ErrorCode AI_MODEL_CONFIG_NOT_EXISTS = new ErrorCode(1_031_120_000, "AI 模型配置不存在");
    ErrorCode AI_MODEL_CONFIG_NAME_EXISTS = new ErrorCode(1_031_120_001, "AI 模型配置名称({})已存在");
    ErrorCode AI_MODEL_CONFIG_DISABLED = new ErrorCode(1_031_120_002, "AI 模型配置({})已停用");
    ErrorCode AI_CRYPTO_KEY_MISSING = new ErrorCode(1_031_120_003, "未配置主密钥环境变量 AI_CRYPTO_KEY，拒绝保存模型密钥");
    ErrorCode AI_CRYPTO_FAILED = new ErrorCode(1_031_120_004, "模型密钥加解密失败");
    ErrorCode AI_MODEL_TEST_FAILED = new ErrorCode(1_031_120_005, "模型连通性测试失败：{}");
    ErrorCode AI_VISION_MODEL_NOT_CONFIGURED = new ErrorCode(1_031_120_006, "未配置启用的默认模型，请先在「AI 管理 → 模型配置」中配置并启用");
    ErrorCode AI_VISION_EXTRACT_FAILED = new ErrorCode(1_031_120_007, "AI 识别截图失败：{}");
    ErrorCode AI_VISION_IMAGE_INVALID = new ErrorCode(1_031_120_008, "上传文件必须为图片（JPG/PNG/WEBP）且不超过 10MB");

    // ========== 项目记忆（1-031-121-000） ==========
    ErrorCode AI_MEMORY_SCOPE_INVALID = new ErrorCode(1_031_121_000, "项目记忆作用域({})不合法");
    ErrorCode AI_MEMORY_SECTION_INVALID = new ErrorCode(1_031_121_001, "项目记忆章节({})不合法，仅支持 1~4");
    ErrorCode AI_MEMORY_KEY_REQUIRED = new ErrorCode(1_031_121_002, "项目记忆键名不能为空");
    ErrorCode AI_MEMORY_SNAPSHOT_NOT_EXISTS = new ErrorCode(1_031_121_003, "项目记忆历史快照({})不存在");
    ErrorCode AI_MEMORY_IO_ERROR = new ErrorCode(1_031_121_004, "项目记忆文件读写失败：{}");

    // ========== MCP 鉴权 / 媒体 / 幂等 / 确认令牌（1-031-122-000） ==========
    ErrorCode MCP_AUTH_DISABLED = new ErrorCode(1_031_122_000, "MCP 服务未启用或未配置访问密钥");
    ErrorCode MCP_AUTH_IP_FORBIDDEN = new ErrorCode(1_031_122_001, "来源 IP({}) 不在 MCP 白名单内");
    ErrorCode MCP_AUTH_KEY_INVALID = new ErrorCode(1_031_122_002, "MCP 访问密钥无效");
    ErrorCode MCP_GATEWAY_USER_INVALID = new ErrorCode(1_031_122_003, "MCP 网关账号({})不存在、已禁用或违规持有超级管理员角色");
    ErrorCode MCP_MEDIA_PATH_FORBIDDEN = new ErrorCode(1_031_122_004, "媒体路径({})不在允许白名单目录内或存在越权逃逸");
    ErrorCode MCP_MEDIA_NOT_FOUND = new ErrorCode(1_031_122_005, "媒体文件({})不存在");
    ErrorCode MCP_MEDIA_TYPE_NOT_ALLOWED = new ErrorCode(1_031_122_006, "不支持的媒体文件扩展名({})");
    ErrorCode MCP_MEDIA_SIZE_EXCEEDED = new ErrorCode(1_031_122_007, "媒体文件大小超过上限({})字节");
    ErrorCode MCP_CONFIRM_TOKEN_INVALID = new ErrorCode(1_031_122_008, "确认令牌无效或已过期");
    ErrorCode MCP_CONFIRM_FINGERPRINT_MISMATCH = new ErrorCode(1_031_122_009, "待确认单据数据已发生变化，请重新核对确认");
    ErrorCode MCP_LOG_NOT_EXISTS = new ErrorCode(1_031_122_010, "MCP 审计日志不存在");
    ErrorCode MCP_IDEMPOTENCY_KEY_REQUIRED = new ErrorCode(1_031_122_011, "写操作必须传入幂等键 idempotencyKey");
    ErrorCode MCP_IDEMPOTENCY_IN_PROGRESS = new ErrorCode(1_031_122_012, "同一幂等键的请求正在处理中，请稍后使用相同参数重试");
    ErrorCode MCP_IDEMPOTENCY_KEY_CONFLICT = new ErrorCode(1_031_122_013, "同一幂等键已绑定其他请求参数，请更换幂等键");
    ErrorCode MCP_IDEMPOTENCY_STATE_INVALID = new ErrorCode(1_031_122_014, "幂等记录状态异常，请更换幂等键并人工核对原请求结果");
    ErrorCode MCP_IDEMPOTENCY_KEY_INVALID = new ErrorCode(1_031_122_015,
            "幂等键 idempotencyKey 长度不能超过 128 个字符且不能包含控制字符");

    // ========== 分层数据备份与同步（1-031-123-000） ==========
    ErrorCode BACKUP_FEATURE_DISABLED = new ErrorCode(1_031_123_000, "备份功能默认关闭，如需启用请配置环境变量 ERP_BACKUP_ENABLED=true");
    ErrorCode BACKUP_RUNNER_OFFLINE = new ErrorCode(1_031_123_001, "备份执行器离线或不可达：{}");
    ErrorCode BACKUP_RUNNER_AUTH_FAILED = new ErrorCode(1_031_123_002, "备份执行器鉴权失败：{}");
    ErrorCode BACKUP_RUN_IN_PROGRESS = new ErrorCode(1_031_123_003, "当前已有备份或同步任务正在执行，请稍后再试");
    ErrorCode BACKUP_DEV_REFRESH_FORBIDDEN = new ErrorCode(1_031_123_004, "当前环境禁止刷新开发库");
    ErrorCode BACKUP_DEV_REFRESH_CONFIRM_INVALID = new ErrorCode(1_031_123_005, "确认口令不正确，请输入 REFRESH_DEV");
    ErrorCode BACKUP_RUNNER_REQUEST_FAILED = new ErrorCode(1_031_123_006, "备份执行器请求失败：{}");

}
