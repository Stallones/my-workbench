package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 合同精简 Response VO")
@Data
public class ContractSimpleRespVO {

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "合同编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "HT20261118001")
    private String no;

    @Schema(description = "合同名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某分包合同")
    private String name;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

}
