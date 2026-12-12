package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲供入库 Response VO")
@Data
public class ErpOwnerSuppliedInRespVO {

    @Schema(description = "入库编号", example = "1024")
    private Long id;

    @Schema(description = "入库单号", example = "JG20261120000001")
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

    @Schema(description = "入库时间")
    private LocalDateTime inTime;

    @Schema(description = "到场日")
    private LocalDate arrivalDate;

    @Schema(description = "车号")
    private String truckNo;

    @Schema(description = "合计数量", example = "100.000000")
    private BigDecimal totalCount;

    @Schema(description = "过账版本", example = "1")
    private Integer postingVersion;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "附件 URL")
    private String fileUrl;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "入库明细")
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "入库项编号", example = "11756")
        private Long id;

        @Schema(description = "计价清单项编号", example = "3113")
        private Long pricingItemId;

        @Schema(description = "关联合同清单项编号（合同外为 NULL）", example = "3113")
        private Long boqItemId;

        @Schema(description = "合同内外：CONTRACT_IN / CONTRACT_OUT")
        private String scopeType;

        @Schema(description = "材料编码快照")
        private String itemCode;

        @Schema(description = "材料名称快照")
        private String itemName;

        @Schema(description = "规格型号快照")
        private String spec;

        @Schema(description = "材质")
        private String material;

        @Schema(description = "牌号")
        private String materialGrade;

        @Schema(description = "连接方式")
        private String connMethod;

        @Schema(description = "公称直径 DN")
        private String dn;

        @Schema(description = "描述")
        private String description;

        @Schema(description = "计价清单分类")
        private String category;

        @Schema(description = "表内分组")
        private String groupName;

        @Schema(description = "单位快照")
        private String unit;

        @Schema(description = "数量", example = "100.000000")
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
