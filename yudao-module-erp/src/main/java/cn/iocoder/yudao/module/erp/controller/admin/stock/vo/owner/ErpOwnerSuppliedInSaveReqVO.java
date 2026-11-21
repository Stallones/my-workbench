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

        @Schema(description = "BOQ 材料项编号；手填合同外甲供时为空", example = "3113")
        private Long boqItemId;

        @Schema(description = "合同外甲供材料名称；boqItemId 为空时必填", example = "临时镀锌管")
        private String materialName;

        @Schema(description = "合同外甲供规格型号", example = "DN50")
        private String spec;

        @Schema(description = "合同外甲供单位；boqItemId 为空时必填", example = "米")
        private String unit;

        @Schema(description = "合同外甲供分类，缺省 OTHER", example = "OTHER")
        private String category;

        @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.00")
        @NotNull(message = "数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "数量必须大于 0")
        private BigDecimal count;

        @Schema(description = "备注")
        private String remark;

    }

}
