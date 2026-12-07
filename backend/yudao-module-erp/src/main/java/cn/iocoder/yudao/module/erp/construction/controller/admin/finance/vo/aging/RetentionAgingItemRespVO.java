package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 质保金余额明细 Response VO")
@Data
public class RetentionAgingItemRespVO {

    @Schema(description = "台账编号", example = "1024")
    private Long id;

    @Schema(description = "台账号", example = "ZBJ20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "质保金类型", example = "QUALITY")
    private String retentionType;

    @Schema(description = "质保金余额", example = "60000.000000")
    private BigDecimal balanceAmount;

    @Schema(description = "状态：0 计提中，10 已结算", example = "0")
    private Integer status;

}
