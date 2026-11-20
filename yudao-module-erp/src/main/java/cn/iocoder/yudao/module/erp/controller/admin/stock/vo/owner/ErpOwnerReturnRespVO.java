package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲供退回 Response VO")
@Data
public class ErpOwnerReturnRespVO {

    @Schema(description = "退回编号", example = "1024")
    private Long id;

    @Schema(description = "退回单号", example = "JT20261120000001")
    private String no;

    @Schema(description = "状态：10 草稿 / 20 已审核", example = "20")
    private Integer status;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "甲方（客户）编号", example = "2048")
    private Long customerId;

    @Schema(description = "甲方名称")
    private String customerName;

    @Schema(description = "退回时间")
    private LocalDateTime outTime;

    @Schema(description = "合计数量", example = "10.000000")
    private BigDecimal totalCount;

    @Schema(description = "过账版本", example = "1")
    private Integer postingVersion;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "附件 URL")
    private String fileUrl;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "退回明细")
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "退回项编号", example = "11756")
        private Long id;

        @Schema(description = "BOQ 材料项编号", example = "3113")
        private Long boqItemId;

        @Schema(description = "材料编码快照")
        private String itemCode;

        @Schema(description = "材料名称快照")
        private String itemName;

        @Schema(description = "单位快照")
        private String unit;

        @Schema(description = "货主，固定 A", example = "A")
        private String ownerType;

        @Schema(description = "指定批次明细编号")
        private Long batchItemId;

        @Schema(description = "退回数量", example = "10.000000")
        private BigDecimal count;

        @Schema(description = "备注")
        private String remark;

    }

}
