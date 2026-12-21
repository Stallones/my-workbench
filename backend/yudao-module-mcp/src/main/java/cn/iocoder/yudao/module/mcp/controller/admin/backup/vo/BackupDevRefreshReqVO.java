package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 刷新开发库请求")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupDevRefreshReqVO {

    @Schema(description = "确认口令，必须为 REFRESH_DEV", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "确认口令不能为空")
    private String confirmText;

    @Schema(description = "是否同步 MinIO 文件对象", example = "true")
    @Builder.Default
    private Boolean syncMinio = Boolean.TRUE;

}
