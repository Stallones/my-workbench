package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 工人记工明细分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class WorkLogItemPageReqVO extends PageParam {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long workerId;

    @Schema(description = "记工单状态：0 草稿，10 已确认，20 已作废", example = "10")
    private Integer logStatus;

}
