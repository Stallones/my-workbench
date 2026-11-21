package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - BOQ 清单项分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class BoqItemPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "清单项类型：WORK/MATERIAL", example = "MATERIAL")
    private String itemType;

    @Schema(description = "物料来源：CONTRACT/PURCHASE/OWNER_EXTRA", example = "OWNER_EXTRA")
    private String materialSource;

    @Schema(description = "关键字：编码/名称/规格模糊匹配", example = "DN50")
    private String keyword;

    @Schema(description = "合同清单分类", example = "LOW_PRESSURE")
    private String category;

    @Schema(description = "清单编码，模糊匹配", example = "0101")
    private String itemCode;

    @Schema(description = "清单名称，模糊匹配", example = "土方开挖")
    private String itemName;

    @Schema(description = "材质，模糊匹配", example = "20#")
    private String material;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

}
