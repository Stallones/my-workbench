package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 归档快照校验结果")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupVerifyRespVO {

    @Schema(description = "是否校验通过")
    private Boolean valid;

    @Schema(description = "快照路径")
    private String snapshotPath;

    @Schema(description = "已校验文件数量")
    private Integer checkedFiles;

    @Schema(description = "哈希不匹配文件列表")
    private List<String> mismatchedFiles;

    @Schema(description = "缺失文件列表")
    private List<String> missingFiles;

    @Schema(description = "PostgreSQL 归档目录（TOC）是否有效")
    private Boolean pgTocValid;

    @Schema(description = "PostgreSQL 归档目录条目数")
    private Integer pgTocEntries;

    @Schema(description = "校验结果说明")
    private String message;

    @Schema(description = "校验时间")
    private String verifiedAt;

}
