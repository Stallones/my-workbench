package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - Common 同机镜像层状态信息")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupCommonMirrorInfoVO {

    @Schema(description = "镜像是否存在")
    private Boolean exists;

    @Schema(description = "镜像数据库名")
    private String databaseName;

    @Schema(description = "镜像 MinIO Bucket 名")
    private String bucketName;

    @Schema(description = "镜像 Flyway 版本")
    private String flywayVersion;

    @Schema(description = "最近同步时间")
    private String lastSyncedAt;

    @Schema(description = "表数量")
    private Integer tableCount;

    @Schema(description = "活跃附件数")
    private Integer activeFileCount;

    @Schema(description = "MinIO 对象数")
    private Integer minioObjectCount;

}
