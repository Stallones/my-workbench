package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 报销左侧树节点（一级项目、二级报销人）Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReimburseTreeRespVO {

    @Schema(description = "项目编号；未归属项目时为空", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某石化管道工程")
    private String projectName;

    @Schema(description = "是否未归属项目公共费用节点", example = "false")
    private Boolean unassignedProject;

    @Schema(description = "单据数量", example = "12")
    private Long count;

    @Schema(description = "报销金额合计", example = "8500.00")
    private BigDecimal totalAmount;

    @Schema(description = "二级报销人节点列表")
    private List<ClaimantNode> children;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClaimantNode {

        @Schema(description = "报销人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
        private String claimantType;

        @Schema(description = "报销人编号；自由输入时为空", example = "2048")
        private Long claimantId;

        @Schema(description = "报销人姓名", example = "张三")
        private String claimantName;

        @Schema(description = "单据数量", example = "3")
        private Long count;

        @Schema(description = "报销金额合计", example = "1200.00")
        private BigDecimal totalAmount;

    }

}
