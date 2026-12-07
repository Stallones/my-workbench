package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 工程量消耗台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpConsumptionPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "来源类型：MEASUREMENT / PROGRESS", example = "MEASUREMENT")
    private String sourceType;

    @Schema(description = "来源单据编号", example = "1024")
    private Long sourceId;

    @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
    private Long boqItemId;

    @Schema(description = "库存物料来源：PRICING / CATALOG / BOQ_LEGACY", example = "PRICING")
    private String itemSource;

    @Schema(description = "来源主键（计价清单/物料清单编号）", example = "3113")
    private Long itemId;

    @Schema(description = "货主：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "状态：0 草稿 / 20 已过账 / 40 已反冲", example = "20")
    private Integer status;

}
