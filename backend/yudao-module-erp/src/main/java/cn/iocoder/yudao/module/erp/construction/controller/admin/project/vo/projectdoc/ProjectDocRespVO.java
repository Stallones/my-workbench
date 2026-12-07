package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目 ERP 单据关联 Response VO")
@Data
public class ProjectDocRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "ERP 单据类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE_ORDER")
    private String bizType;

    @Schema(description = "ERP 单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long bizId;

    @Schema(description = "ERP 单据号", example = "CG202611180001")
    private String bizNo;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
