package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 校验归档快照请求")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupVerifyReqVO {

    @Schema(description = "待校验快照目录路径", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "快照路径不能为空")
    private String snapshotPath;

}
