package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 从合同清单同步计价清单结果 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingSyncRespVO {

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "本次新增条数", example = "120")
    private Integer createdCount;

    @Schema(description = "已存在跳过条数", example = "800")
    private Integer skippedCount;

}
