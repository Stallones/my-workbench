package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 数据库与 MinIO 跨存储一致性校验结果")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupCrossStoreCheckVO {

    @Schema(description = "是否已执行校验")
    private Boolean checked;

    @Schema(description = "是否校验通过")
    private Boolean passed;

    @Schema(description = "数据库活跃附件数")
    private Integer dbActiveFileCount;

    @Schema(description = "MinIO 对象数")
    private Integer minioObjectCount;

    @Schema(description = "缺失对象列表")
    private List<String> missingObjects;

    @Schema(description = "多余对象数量")
    private Integer extraObjectsCount;

    @Schema(description = "校验说明")
    private String message;

}
