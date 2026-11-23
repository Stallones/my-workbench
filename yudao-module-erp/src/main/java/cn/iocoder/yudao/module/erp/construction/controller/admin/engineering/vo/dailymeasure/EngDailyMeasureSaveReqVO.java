package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 每日计量单新增/修改 Request VO")
@Data
public class EngDailyMeasureSaveReqVO {

    @Schema(description = "每日计量单编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "现场仓编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "现场仓编号不能为空")
    private Long warehouseId;

    @Schema(description = "计量日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-23")
    @NotNull(message = "计量日期不能为空")
    private LocalDate measureDate;

    @Schema(description = "备注", example = "当日完成安装与拆除工作量")
    private String remark;

    @Schema(description = "每日计量明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "每日计量明细不能为空")
    @Valid
    private List<EngDailyMeasureItemSaveReqVO> items;

}
