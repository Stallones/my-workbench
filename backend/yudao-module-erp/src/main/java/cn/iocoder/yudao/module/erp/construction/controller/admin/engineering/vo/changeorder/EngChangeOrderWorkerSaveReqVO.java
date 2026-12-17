package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日签证工人明细 Request VO")
@Data
public class EngChangeOrderWorkerSaveReqVO {

    @Schema(description = "工人档案编号（选填，选定后可自动带出姓名与工种）", example = "1024")
    private Long workerId;

    @Schema(description = "工人姓名", example = "张三")
    private String workerName;

    @Schema(description = "工种名称", example = "管工")
    private String workTypeName;

    @Schema(description = "工种档案编号", example = "1024")
    private Long workTypeId;

    @Schema(description = "工时（小时）", example = "8")
    @DecimalMin(value = "0", message = "工时不能为负")
    private BigDecimal workHours;

    @Schema(description = "工时单价（元/小时，选填）", example = "50")
    @DecimalMin(value = "0", message = "工时单价不能为负")
    private BigDecimal hourlyRate;

    @Schema(description = "备注", example = "现场配合吊装")
    private String remark;

}
