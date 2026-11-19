package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 工种 Response VO")
@Data
public class WorkTypeRespVO {

    @Schema(description = "工种编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工种编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "MUJ")
    private String code;

    @Schema(description = "工种名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "木工")
    private String name;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    @Schema(description = "默认日工价，单位：元/天", example = "350.000000")
    private BigDecimal defaultDailyWage;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
