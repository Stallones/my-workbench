package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 供应商快捷建档 Request VO：仅名称必填，同名供应商直接复用。
 */
@Schema(description = "管理后台 - ERP 供应商快捷建档 Request VO")
@Data
public class ErpSupplierQuickCreateReqVO {

    @Schema(description = "供应商名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "镇江水暖五金")
    @NotEmpty(message = "供应商名称不能为空")
    private String name;

    @Schema(description = "供应商类型：MATERIAL/MACHINE/BOTH，缺省 BOTH", example = "MATERIAL")
    private String supplierType;

    @Schema(description = "联系人", example = "王老板")
    private String contact;

    @Schema(description = "手机号码", example = "13800000000")
    private String mobile;

    @Schema(description = "税率", example = "13")
    private BigDecimal taxPercent;

}
