package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 质保金调整单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class RetentionAdjustmentPageReqVO extends PageParam {

    @Schema(description = "质保金台账编号", example = "1024")
    private Long retentionId;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "调整类型：SETTLEMENT/MANUAL", example = "MANUAL")
    private String adjustmentType;

    @Schema(description = "状态：0 草稿，10 已审批，40 已作废", example = "0")
    private Integer status;

}
