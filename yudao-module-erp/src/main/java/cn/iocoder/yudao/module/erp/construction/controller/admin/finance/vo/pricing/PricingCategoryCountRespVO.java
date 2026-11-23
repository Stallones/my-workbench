package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 计价清单分类计数 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingCategoryCountRespVO {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "11 大精细分类", example = "LOW_PRESSURE_PIPE")
    private String category;

    @Schema(description = "条目数量", example = "98")
    private Long count;

}
