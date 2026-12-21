package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 触发备份请求")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupRunTriggerReqVO {

    @Schema(description = "备份目标列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "备份目标不能为空")
    private List<String> targets;

    @Schema(description = "Windows 归档目录（可选，未先保存策略时可直接传入）")
    private String windowsArchivePath;

    @Schema(description = "Windows 归档保留份数（可选，0 表示永久保留）")
    private Integer windowsArchiveKeepCount;

    @Schema(description = "移动存储挂载路径（当目标包含 REMOVABLE 时指定）")
    private String removableMountPath;

    @Schema(description = "移动存储子目录")
    private String removableSubdir;

    @Schema(description = "是否包含 AI 项目记忆目录")
    private Boolean includeAiMemory;

}
