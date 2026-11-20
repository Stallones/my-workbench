package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - BOQ 清单项 Response VO")
@Data
public class BoqItemRespVO {

    @Schema(description = "清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "内部单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "QD20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "清单项类型：WORK/MATERIAL", example = "WORK")
    private String itemType;

    @Schema(description = "材料项库存单位", example = "m3")
    private String stockUnit;

    @Schema(description = "父清单项编号，0 表示根", example = "0")
    private Long parentId;

    @Schema(description = "清单编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "0101")
    private String itemCode;

    @Schema(description = "清单名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "土方开挖")
    private String itemName;

    @Schema(description = "WBS 编码", example = "WBS-01")
    private String wbsCode;

    @Schema(description = "单位", example = "m3")
    private String unit;

    @Schema(description = "清单数量", example = "100.000000")
    private BigDecimal quantity;

    @Schema(description = "清单单价", example = "500.000000")
    private BigDecimal unitPrice;

    @Schema(description = "清单金额", example = "50000.000000")
    private BigDecimal amount;

    @Schema(description = "累计计量数量", example = "60.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "累计计量金额", example = "30000.000000")
    private BigDecimal measuredAmount;

    @Schema(description = "剩余数量 = 清单数量 - 累计计量数量", example = "40.000000")
    private BigDecimal remainingQuantity;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
