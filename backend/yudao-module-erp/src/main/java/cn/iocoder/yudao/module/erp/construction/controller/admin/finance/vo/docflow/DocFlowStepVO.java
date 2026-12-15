package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 单据流转节点 VO")
@Data
public class DocFlowStepVO {

    @Schema(description = "阶段标识", example = "REIMBURSE")
    private String stageKey;

    @Schema(description = "阶段名称", example = "报销单")
    private String stageLabel;

    @Schema(description = "单据类型", example = "REIMBURSE")
    private String docType;

    @Schema(description = "单据编号", example = "1024")
    private Long docId;

    @Schema(description = "单据号", example = "BX20261201000001")
    private String docNo;

    @Schema(description = "节点状态：DONE/ACTIVE/PENDING/VOIDED", example = "ACTIVE")
    private String state;

    @Schema(description = "状态文案", example = "待报销")
    private String statusLabel;

    @Schema(description = "状态颜色", example = "processing")
    private String statusColor;

    @Schema(description = "金额摘要", example = "¥1200.00")
    private String amountSummary;

    @Schema(description = "跳转路由", example = "/erp/reimburse")
    private String routePath;

    @Schema(description = "关联子单据列表")
    private List<DocFlowRefVO> subDocs;

}
