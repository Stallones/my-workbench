package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 单据流转轨迹 Response VO")
@Data
public class DocFlowTraceRespVO {

    @Schema(description = "单据类型", example = "REIMBURSE")
    private String docType;

    @Schema(description = "单据编号", example = "1024")
    private Long docId;

    @Schema(description = "业务链路类型", example = "REIMBURSE_AP")
    private String lineType;

    @Schema(description = "流转步骤列表")
    private List<DocFlowStepVO> steps;

}
