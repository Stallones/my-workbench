package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ProjectRespVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("项目编号")
    private Long id;

    @Schema(description = "项目编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "PRJ20261118001")
    @ExcelProperty("项目编码")
    private String no;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某工程")
    @ExcelProperty("项目名称")
    private String name;

    @Schema(description = "项目状态", example = "10")
    @ExcelProperty("项目状态")
    private Integer status;

    @Schema(description = "项目经理用户编号", example = "1")
    private Long managerUserId;

    @Schema(description = "项目经理用户昵称", example = "张三")
    private String managerUserName;

    @Schema(description = "项目地点", example = "上海市浦东新区")
    @ExcelProperty("项目地点")
    private String location;

    @Schema(description = "开工日期", example = "2026-11-01")
    @ExcelProperty("开工日期")
    private LocalDate startDate;

    @Schema(description = "竣工日期", example = "2027-06-30")
    @ExcelProperty("竣工日期")
    private LocalDate endDate;

    @Schema(description = "合同金额，单位：元", example = "1000000.00")
    @ExcelProperty("合同金额")
    private BigDecimal contractAmount;

    @Schema(description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用", example = "PROJECT")
    @ExcelProperty("项目类型")
    private String projectType;

    @Schema(description = "是否默认项目", example = "false")
    private Boolean defaultStatus;

    @Schema(description = "备注", example = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
