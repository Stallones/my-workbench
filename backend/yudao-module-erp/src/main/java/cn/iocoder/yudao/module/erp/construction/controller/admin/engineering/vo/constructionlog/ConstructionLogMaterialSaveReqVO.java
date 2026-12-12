package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 施工日志材料汇总快照保存 Request VO")
@Data
public class ConstructionLogMaterialSaveReqVO {

    @Schema(description = "汇总表序号", example = "1")
    private Integer sortOrder;

    @Schema(description = "来源甲供入库单编号（手工行可空）")
    private Long sourceStockInId;

    @Schema(description = "来源甲供入库明细编号（手工行可空）")
    private Long sourceStockInItemId;

    @Schema(description = "名称", example = "双锥干燥器")
    private String materialName;

    @Schema(description = "位号", example = "V1001A/B")
    private String positionNo;

    @Schema(description = "单位", example = "台")
    private String unit;

    @Schema(description = "数量", example = "2")
    private BigDecimal quantity;

    @Schema(description = "质量证明文件（有 / 无 / 未开箱 / /）", example = "有")
    private String qualityCertStatus;

    @Schema(description = "进场日期文本（如 2025.8.16、已到货、2025.8.18 型号已变更）", example = "2025.8.16")
    private String arrivalDateText;

    @Schema(description = "是否日志当日到货", example = "true")
    private Boolean isDailyArrival;

    @Schema(description = "是否标红加删除线", example = "false")
    private Boolean strikethrough;

    @Schema(description = "备注")
    private String remark;

}
