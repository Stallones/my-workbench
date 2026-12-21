package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 单个备份目标执行结果")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupTargetResultVO {

    @Schema(description = "备份目标")
    private String target;

    @Schema(description = "执行状态")
    private String status;

    @Schema(description = "写入目标路径或库名")
    private String destination;

    @Schema(description = "快照时间戳标识")
    private String snapshotStamp;

    @Schema(description = "写入字节数")
    private Long bytesWritten;

    @Schema(description = "是否已通过校验")
    private Boolean verified;

    @Schema(description = "SHA-256 摘要")
    private String sha256Summary;

    @Schema(description = "清理的历史快照数")
    private Integer prunedCount;

    @Schema(description = "结果说明")
    private String message;

}
