package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲供入库新增/修改 Request VO")
@Data
public class ErpOwnerSuppliedInSaveReqVO {

    @Schema(description = "入库编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号；可为空", example = "2048")
    private Long contractId;

    @Schema(description = "现场仓编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "现场仓编号不能为空")
    private Long warehouseId;

    @Schema(description = "甲方（客户）编号；可为空", example = "2048")
    private Long customerId;

    @Schema(description = "入库时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "入库时间不能为空")
    private LocalDateTime inTime;

    @Schema(description = "到场日（验收日）")
    private LocalDate arrivalDate;

    @Schema(description = "车号")
    private String truckNo;

    @Schema(description = "附件 URL")
    private String fileUrl;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "入库项列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "入库项列表不能为空")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "入库项编号", example = "11756")
        private Long id;

        @Schema(description = "计价清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3113")
        @NotNull(message = "计价清单项编号不能为空")
        private Long pricingItemId;

        @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.00")
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "数量必须大于 0")
        private BigDecimal count;

        @Schema(description = "位号", example = "T1001")
        private String positionNo;

        @Schema(description = "质量证明文件状态（有 / 无 / 未开箱 / /）", example = "有")
        private String qualityCertStatus;

        @Schema(description = "到货汇总表是否标红加删除线", example = "false")
        private Boolean strikethrough;

        @Schema(description = "进场日期后缀变更说明", example = "型号已变更")
        private String changeNote;

        @Schema(description = "备注")
        private String remark;

    }

}
