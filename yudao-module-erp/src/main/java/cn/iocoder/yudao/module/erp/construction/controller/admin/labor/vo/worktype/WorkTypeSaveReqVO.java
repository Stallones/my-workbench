package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 工种新增/修改 Request VO")
@Data
public class WorkTypeSaveReqVO {

    @Schema(description = "工种编号", example = "1024")
    private Long id;

    @Schema(description = "工种编码，后端自动生成，传入值会被忽略", example = "GZL20261118000001")
    private String code;

    @Schema(description = "工种名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "木工")
    @NotEmpty(message = "工种名称不能为空")
    private String name;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    @Schema(description = "默认日工价，单位：元/天", example = "350.000000")
    @DecimalMin(value = "0", message = "默认日工价不能为负")
    private BigDecimal defaultDailyWage;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
