package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 工人精简 Response VO")
@Data
public class WorkerSimpleRespVO {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工人工号", requiredMode = Schema.RequiredMode.REQUIRED, example = "W0001")
    private String no;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    private String name;

    @Schema(description = "工种编号", example = "1024")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "木工")
    private String workTypeName;

    @Schema(description = "默认日工价，单位：元/天；为空表示回退工种默认", example = "400.000000")
    private BigDecimal defaultDailyWage;

    @Schema(description = "有效日工价，单位：元/天：工人默认优先，否则工种默认", example = "400.000000")
    private BigDecimal effectiveDailyWage;

    @Schema(description = "计薪方式：DAILY 按日记工，MONTHLY 固定月薪", example = "DAILY")
    private String payMode;

    @Schema(description = "默认月薪，单位：元/月", example = "12000.000000")
    private BigDecimal defaultMonthlySalary;

}
