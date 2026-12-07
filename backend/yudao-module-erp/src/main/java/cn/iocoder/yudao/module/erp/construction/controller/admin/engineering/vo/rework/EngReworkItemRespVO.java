package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 返工明细 Response VO")
@Data
public class EngReworkItemRespVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "返工单编号", example = "2048")
    private Long reworkId;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "计价来源：BOQ / QUOTA", example = "BOQ")
    private String pricingSource;

    @Schema(description = "计价来源名称", example = "合同清单价")
    private String pricingSourceName;

    @Schema(description = "BOQ 清单项编号", example = "8192")
    private Long boqItemId;

    @Schema(description = "定额编号", example = "16384")
    private Long quotaId;

    @Schema(description = "统一计价清单编号", example = "32768")
    private Long pricingItemId;

    @Schema(description = "清单编码/定额编码快照", example = "QD001")
    private String itemCode;

    @Schema(description = "工件/工作名称", example = "碳钢管安装")
    private String itemName;

    @Schema(description = "规格型号", example = "DN100")
    private String spec;

    @Schema(description = "材质", example = "碳钢")
    private String material;

    @Schema(description = "单位", example = "m")
    private String unit;

    @Schema(description = "返工数量", example = "2.000000")
    private BigDecimal quantity;

    @Schema(description = "单价", example = "100.000000")
    private BigDecimal unitPrice;

    @Schema(description = "金额", example = "200.000000")
    private BigDecimal amount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
