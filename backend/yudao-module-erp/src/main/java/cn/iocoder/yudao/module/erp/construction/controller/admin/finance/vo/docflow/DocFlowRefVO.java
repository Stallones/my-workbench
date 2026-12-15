package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 单据流转关联子单据 VO")
@Data
public class DocFlowRefVO {

    @Schema(description = "单据类型", example = "PAYMENT")
    private String docType;

    @Schema(description = "单据编号", example = "1024")
    private Long docId;

    @Schema(description = "单据号", example = "FK20261201000001")
    private String docNo;

    @Schema(description = "状态文案", example = "待出纳确认")
    private String statusLabel;

    @Schema(description = "状态颜色", example = "processing")
    private String statusColor;

    @Schema(description = "金额", example = "1200.00")
    private BigDecimal amount;

    @Schema(description = "跳转路由", example = "/erp/finance/cash-settlement")
    private String routePath;

}
