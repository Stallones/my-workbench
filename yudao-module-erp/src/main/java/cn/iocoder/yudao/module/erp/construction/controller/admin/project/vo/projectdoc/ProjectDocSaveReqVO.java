package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 项目 ERP 单据关联新增/修改 Request VO")
@Data
public class ProjectDocSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "ERP 单据类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE_ORDER")
    @NotEmpty(message = "ERP 单据类型不能为空")
    private String bizType;

    @Schema(description = "ERP 单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "ERP 单据编号不能为空")
    private Long bizId;

    @Schema(description = "ERP 单据号", example = "CG202611180001")
    private String bizNo;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
