package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 机械精简 Response VO")
@Data
public class MachineSimpleRespVO {

    @Schema(description = "机械编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "机械编号", example = "JX20261121000001")
    private String no;

    @Schema(description = "机械名称", example = "25T汽车吊")
    private String name;

    @Schema(description = "型号/规格", example = "QY25K5")
    private String model;

    @Schema(description = "权属类型：LEASED/OWNED", example = "LEASED")
    private String ownershipType;

    @Schema(description = "默认出租供应商编号", example = "1024")
    private Long supplierId;

    @Schema(description = "默认参考日租单价", example = "1200.000000")
    private BigDecimal defaultDailyRate;

    @Schema(description = "租金是否含油", example = "false")
    private Boolean fuelIncluded;

    @Schema(description = "租金是否含修", example = "false")
    private Boolean repairIncluded;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
