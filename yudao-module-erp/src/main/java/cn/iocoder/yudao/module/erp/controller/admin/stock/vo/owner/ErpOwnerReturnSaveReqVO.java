package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲供退回新增/修改 Request VO")
@Data
public class ErpOwnerReturnSaveReqVO {

    @Schema(description = "退回编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号；可为空", example = "2048")
    private Long contractId;

    @Schema(description = "现场仓编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "现场仓编号不能为空")
    private Long warehouseId;

    @Schema(description = "甲方（客户）编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "甲方编号不能为空")
    private Long customerId;

    @Schema(description = "退回时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "退回时间不能为空")
    private LocalDateTime outTime;

    @Schema(description = "附件 URL")
    private String fileUrl;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "退回明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "退回明细不能为空")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "退回项编号", example = "11756")
        private Long id;

        @Schema(description = "BOQ 材料项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3113")
        @NotNull(message = "BOQ 材料项编号不能为空")
        private Long boqItemId;

        @Schema(description = "指定批次明细编号；为空按 FIFO", example = "8192")
        private Long batchItemId;

        @Schema(description = "退回数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.00")
        @NotNull(message = "退回数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "退回数量必须大于 0")
        private BigDecimal count;

        @Schema(description = "备注")
        private String remark;

    }

}
