package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 当月质保金比率分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class RetentionRatePageReqVO extends PageParam {

    @Schema(description = "期间，格式 yyyy-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

}
