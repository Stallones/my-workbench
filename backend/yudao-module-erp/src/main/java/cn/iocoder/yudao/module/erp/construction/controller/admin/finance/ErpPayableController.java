package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableActionService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 统一应付台账（只读聚合视图，不建物理表）
 */
@Tag(name = "管理后台 - erp 统一应付台账")
@RestController
@RequestMapping("/erp/payable")
@Validated
public class ErpPayableController {

    @Resource
    private ErpPayableQueryService payableQueryService;
    @Resource
    private ErpPayableActionService payableActionService;

    @GetMapping("/page")
    @Operation(summary = "获得统一应付台账分页")
    @PreAuthorize("@ss.hasPermission('erp:payable:query')")
    public CommonResult<PageResult<PayableRespVO>> getPayablePage(@Valid PayablePageReqVO reqVO) {
        return success(payableQueryService.getPayablePage(reqVO));
    }

    @GetMapping("/unpaid-list")
    @Operation(summary = "获得可付明细列表（给付款单选源单）")
    @PreAuthorize("@ss.hasPermission('erp:payable:query')")
    public CommonResult<List<PayableRespVO>> getUnpaidList(@Valid PayableUnpaidListReqVO reqVO) {
        return success(payableQueryService.getUnpaidList(reqVO));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得应付汇总（按项目/来源）")
    @PreAuthorize("@ss.hasPermission('erp:payable:query')")
    public CommonResult<List<PayableSummaryRespVO>> getSummary(@Valid PayableSummaryReqVO reqVO) {
        return success(payableQueryService.getSummary(reqVO));
    }

    @PostMapping("/return")
    @Operation(summary = "从应付台账退回源单")
    @PreAuthorize("@ss.hasPermission('erp:payable:return')")
    public CommonResult<Boolean> returnPayable(@Valid @RequestBody PayableReturnReqVO reqVO) {
        payableActionService.returnPayable(reqVO);
        return success(true);
    }

}
