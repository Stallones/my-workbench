package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - ERP 采购清单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpPurchaseCatalogPageReqVO extends PageParam {

    @Schema(description = "编码", example = "CGQD20261121000001")
    private String code;

    @Schema(description = "分类", example = "PIPE_FITTING")
    private String category;

    @Schema(description = "名称", example = "焊条")
    private String name;

    @Schema(description = "规格型号", example = "J422 φ3.2")
    private String spec;

    @Schema(description = "供应商编号", example = "1")
    private Long supplierId;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
