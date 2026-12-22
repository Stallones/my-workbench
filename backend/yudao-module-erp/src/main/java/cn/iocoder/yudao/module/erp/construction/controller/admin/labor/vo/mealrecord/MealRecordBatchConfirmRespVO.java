package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - erp 餐费批量确认汇总入应付 Response VO")
@Data
public class MealRecordBatchConfirmRespVO {

    @Schema(description = "已确认的餐次记录条数")
    private Integer confirmedRecordCount;

    @Schema(description = "生成的餐费汇总应付单数量")
    private Integer settlementCount;

    @Schema(description = "生成的餐费汇总应付单编号列表")
    private List<Long> settlementIds;

    @Schema(description = "生成的餐费汇总应付单单号列表")
    private List<String> settlementNos;

}
