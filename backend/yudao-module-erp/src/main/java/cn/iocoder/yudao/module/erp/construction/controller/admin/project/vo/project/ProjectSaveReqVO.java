package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 项目新增/修改 Request VO")
@Data
public class ProjectSaveReqVO {

    @Schema(description = "项目编号", example = "1024")
    private Long id;

    @Schema(description = "项目编码，后端自动生成，传入值会被忽略", example = "XM20261118000001")
    private String no;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某工程")
    @NotEmpty(message = "项目名称不能为空")
    private String name;

    @Schema(description = "项目状态", example = "0")
    private Integer status;

    @Schema(description = "项目经理用户编号", example = "1")
    private Long managerUserId;

    @Schema(description = "项目地点", example = "上海市浦东新区")
    private String location;

    @Schema(description = "开工日期", example = "2026-11-01")
    private LocalDate startDate;

    @Schema(description = "竣工日期", example = "2027-06-30")
    private LocalDate endDate;

    @Schema(description = "合同金额，单位：元", example = "1000000.00")
    private BigDecimal contractAmount;

    @Schema(description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用（创建强制为 PROJECT，更新禁止修改）", example = "PROJECT")
    private String projectType;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
