package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 施工日志入库材料候选项（甲供入库 + 采购入库合并） Response VO")
@Data
public class ConstructionLogInboundCandidateRespVO {

    @Schema(description = "来源单据类型：OWNER_SUPPLIED_IN 甲供入库 / PURCHASE_IN 采购入库", example = "OWNER_SUPPLIED_IN")
    private String sourceBillType;

    @Schema(description = "来源入库单编号", example = "10")
    private Long sourceBillId;

    @Schema(description = "来源入库明细编号", example = "101")
    private Long sourceBillItemId;

    @Schema(description = "入库单号", example = "JGRK202612090001")
    private String billNo;

    @Schema(description = "实际到货日期", example = "2026-12-09")
    private LocalDate arrivalDate;

    @Schema(description = "进场日期展示文本", example = "2026.12.9")
    private String arrivalDateText;

    @Schema(description = "是否日志当日到货", example = "true")
    private Boolean isDailyArrival;

    @Schema(description = "物料名称", example = "不锈钢无缝钢管")
    private String materialName;

    @Schema(description = "甲方编码 / 物料编码", example = "EQ-001")
    private String ownerCode;

    @Schema(description = "规格型号", example = "DN50")
    private String spec;

    @Schema(description = "位号", example = "P1003A/B")
    private String positionNo;

    @Schema(description = "单位", example = "米")
    private String unit;

    @Schema(description = "数量", example = "12")
    private BigDecimal quantity;

    @Schema(description = "质量证明文件（有 / 无 / 未开箱 / /）", example = "有")
    private String qualityCertStatus;

    @Schema(description = "是否标红加删除线", example = "false")
    private Boolean strikethrough;

    @Schema(description = "备注")
    private String remark;

}
