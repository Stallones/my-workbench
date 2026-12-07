package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Schema(description = "管理后台 - 乙供辅材核销分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ErpStockAuxConsumePageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "现场仓编号", example = "2048")
    private Long warehouseId;

    @Schema(description = "核销方式：MARK_EMPTY/PHYSICAL_ADJUST/RESTOCK_CLEAR", example = "MARK_EMPTY")
    private String opType;

    @Schema(description = "状态：20 已生效 / 40 已作废", example = "20")
    private Integer status;

    @Schema(description = "核销日期范围", example = "[]")
    private LocalDate[] bizDate;

    @Schema(description = "核销单号，模糊匹配")
    private String no;

}
