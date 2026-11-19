package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 质保金台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class RetentionPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "质保金类型：QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER", example = "QUALITY")
    private String retentionType;

    @Schema(description = "状态：0 计提中，10 已结算，20 已释放完毕", example = "0")
    private Integer status;

}
