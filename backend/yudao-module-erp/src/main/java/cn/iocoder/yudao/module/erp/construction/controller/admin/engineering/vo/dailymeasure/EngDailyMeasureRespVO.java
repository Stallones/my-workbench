package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 每日计量单 Response VO")
@Data
public class EngDailyMeasureRespVO {

    @Schema(description = "每日计量单编号")
    private Long id;

    @Schema(description = "单号")
    private String no;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "合同编号")
    private Long contractId;

    @Schema(description = "合同编码")
    private String contractNo;

    @Schema(description = "合同名称")
    private String contractName;

    @Schema(description = "现场仓编号")
    private Long warehouseId;

    @Schema(description = "现场仓名称")
    private String warehouseName;

    @Schema(description = "计量日期")
    private LocalDate measureDate;

    @Schema(description = "归属月份 YYYY-MM")
    private String periodYm;

    @Schema(description = "装新小计")
    private BigDecimal newInstallAmount;

    @Schema(description = "旧件拆除小计")
    private BigDecimal demolitionAmount;

    @Schema(description = "当日合计")
    private BigDecimal totalAmount;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;

    @Schema(description = "已导入月度计量单编号")
    private Long measurementId;

    @Schema(description = "已导入月度计量单号")
    private String measurementNo;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "确认人")
    private String confirmedBy;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "明细条目数")
    private Integer itemCount;

    @Schema(description = "明细列表")
    private List<EngDailyMeasureItemRespVO> items;

}
