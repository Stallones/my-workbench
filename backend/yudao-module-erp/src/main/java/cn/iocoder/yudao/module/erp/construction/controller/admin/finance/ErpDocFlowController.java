package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowTraceRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocFlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 单据流转轨迹")
@RestController
@RequestMapping("/erp/construction/finance/doc-flow")
@Validated
public class ErpDocFlowController {

    @Resource
    private ErpDocFlowService docFlowService;

    @GetMapping("/trace")
    @Operation(summary = "查询单据上下游流转轨迹")
    @Parameter(name = "docType", description = "单据类型", required = true, example = "REIMBURSE")
    @Parameter(name = "docId", description = "单据编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('erp:reimburse:query','erp:payable:query','erp:receivable:query','erp:payment:query','erp:owner-receipt:query','erp:purchase-in:query','erp:purchase-return:query','erp:machine-shift:query','erp:payroll:query','erp:measurement:query')")
    public CommonResult<DocFlowTraceRespVO> getTrace(@RequestParam("docType") String docType,
                                                     @RequestParam("docId") Long docId) {
        return success(docFlowService.getTrace(docType, docId));
    }

}
