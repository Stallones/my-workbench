package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 机械档案新增/修改 Request VO")
@Data
public class MachineSaveReqVO {

    @Schema(description = "机械编号", example = "1024")
    private Long id;

    @Schema(description = "机械名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "25T汽车吊")
    @NotEmpty(message = "机械名称不能为空")
    private String name;

    @Schema(description = "型号/规格", example = "QY25K5")
    private String model;

    @Schema(description = "车牌号/出厂机身号", example = "苏A12345")
    private String plateOrSerial;

    @Schema(description = "权属类型：LEASED/OWNED", requiredMode = Schema.RequiredMode.REQUIRED, example = "LEASED")
    @NotEmpty(message = "权属类型不能为空")
    private String ownershipType;

    @Schema(description = "默认出租供应商编号（外租必填）", example = "1024")
    private Long supplierId;

    @Schema(description = "计费方式，当前固定 DAY", example = "DAY")
    private String billingUnit;

    @Schema(description = "默认参考日租单价，单位：元/天", example = "1200.00")
    private BigDecimal defaultDailyRate;

    @Schema(description = "租金是否含油", example = "false")
    private Boolean fuelIncluded;

    @Schema(description = "租金是否含修", example = "false")
    private Boolean repairIncluded;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
