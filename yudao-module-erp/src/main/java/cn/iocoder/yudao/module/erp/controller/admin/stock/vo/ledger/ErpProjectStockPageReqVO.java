package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 项目库存分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ErpProjectStockPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "现场仓编号", example = "2048")
    private Long warehouseId;

    @Schema(description = "BOQ 材料项编号", example = "4096")
    private Long boqItemId;

    @Schema(description = "货主类型：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

}
