package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 应收账龄桶 Response VO")
@Data
public class AgingBucketVO {

    @Schema(description = "桶编码：NOT_DUE/0_30/31_60/61_90/91_180/180_PLUS", example = "0_30")
    private String bucket;

    @Schema(description = "桶名称", example = "0-30天")
    private String name;

    @Schema(description = "应收笔数", example = "3")
    private Integer count;

    @Schema(description = "未收金额合计", example = "3000.000000")
    private BigDecimal amount;

}
