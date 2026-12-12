package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 施工日志材料汇总快照 Response VO")
@Data
public class ConstructionLogMaterialRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "日志编号")
    private Long logId;

    @Schema(description = "汇总表序号")
    private Integer sortOrder;

    @Schema(description = "来源甲供入库单编号")
    private Long sourceStockInId;

    @Schema(description = "来源甲供入库明细编号")
    private Long sourceStockInItemId;

    @Schema(description = "名称")
    private String materialName;

    @Schema(description = "位号")
    private String positionNo;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "数量")
    private BigDecimal quantity;

    @Schema(description = "质量证明文件")
    private String qualityCertStatus;

    @Schema(description = "进场日期文本")
    private String arrivalDateText;

    @Schema(description = "是否日志当日到货")
    private Boolean isDailyArrival;

    @Schema(description = "是否标红加删除线")
    private Boolean strikethrough;

    @Schema(description = "备注")
    private String remark;

}
