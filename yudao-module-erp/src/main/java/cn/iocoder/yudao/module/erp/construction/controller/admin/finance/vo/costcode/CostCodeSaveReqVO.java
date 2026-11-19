package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 成本科目新增/修改 Request VO")
@Data
public class CostCodeSaveReqVO {

    @Schema(description = "科目编号", example = "1024")
    private Long id;

    @Schema(description = "父科目编号，0 表示一级科目", example = "0")
    private Long parentId;

    @Schema(description = "科目编码，后端自动生成，传入值会被忽略", example = "CB20261118000001")
    private String code;

    @Schema(description = "科目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "人工费")
    @NotEmpty(message = "科目名称不能为空")
    private String name;

    @Schema(description = "成本类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "LABOR")
    @NotEmpty(message = "成本类型不能为空")
    private String costType;

    @Schema(description = "状态", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
