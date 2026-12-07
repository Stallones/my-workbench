package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 计价清单筛选枚举选项 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingFilterOptionsRespVO {

    @Schema(description = "可选名称列表")
    private List<String> names;

    @Schema(description = "可选材质列表")
    private List<String> materials;

    @Schema(description = "可选牌号列表")
    private List<String> materialGrades;

    @Schema(description = "可选连接方式列表")
    private List<String> connMethods;

    @Schema(description = "可选 DN 列表")
    private List<String> dns;

}
