package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 报销单批量审批 Request VO")
@Data
public class ReimburseBatchApproveReqVO {

    @Schema(description = "报销单编号列表", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[1024, 1025]")
    @NotEmpty(message = "批量审批的报销单不能为空")
    private List<Long> ids;

}
