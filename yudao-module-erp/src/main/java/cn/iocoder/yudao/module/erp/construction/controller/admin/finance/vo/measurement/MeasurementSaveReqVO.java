package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 月度计量新增/修改 Request VO")
@Data
public class MeasurementSaveReqVO {

    @Schema(description = "计量单编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "内部单号，后端自动生成，传入值会被忽略", example = "JL20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "期间 yyyy-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @NotBlank(message = "计量期间不能为空")
    private String periodYm;

    @Schema(description = "计量日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "计量日期不能为空")
    private LocalDate measureDate;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "整单导入的每日计量单编号（已确认、未计量）")
    private List<Long> dailyMeasureIds;

    @Schema(description = "整单导入的变更签证单/每日签证单编号（已确认、未计量）")
    private List<Long> changeOrderIds;

    @Schema(description = "整单导入的甲方返工单编号（已确认、未计量）")
    private List<Long> reworkIds;

    @Schema(description = "直接录入的计量明细（装新/拆除）；纯来源单导入时可为空")
    @Valid
    private List<MeasurementItemSaveReqVO> items;

}
