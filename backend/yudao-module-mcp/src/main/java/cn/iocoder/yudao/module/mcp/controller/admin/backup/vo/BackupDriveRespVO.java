package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 可用磁盘/盘符信息")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupDriveRespVO {

    @Schema(description = "盘符")
    private String letter;

    @Schema(description = "WSL 挂载路径")
    private String mountPath;

    @Schema(description = "Windows 路径")
    private String windowsPath;

    @Schema(description = "文件系统类型")
    private String fsType;

    @Schema(description = "总字节数")
    private Long totalBytes;

    @Schema(description = "可用字节数")
    private Long freeBytes;

    @Schema(description = "是否可写")
    private Boolean writable;

    @Schema(description = "是否系统盘")
    private Boolean systemDrive;

    @Schema(description = "卷标")
    private String label;

}
