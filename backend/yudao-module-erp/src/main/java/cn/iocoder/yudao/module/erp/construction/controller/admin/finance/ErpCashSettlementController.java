package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpCashSettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 收付款出纳池")
@RestController
@RequestMapping("/erp/fin-cash-settlement")
@Validated
public class ErpCashSettlementController {

    @Resource
    private ErpCashSettlementService cashSettlementService;

    @GetMapping("/page")
    @Operation(summary = "获得收付款出纳池分页")
    @PreAuthorize("@ss.hasPermission('erp:cash-settlement:query')")
    public CommonResult<PageResult<CashSettlementRespVO>> getCashSettlementPage(
            @Valid CashSettlementPageReqVO pageReqVO) {
        return success(cashSettlementService.getCashSettlementPage(pageReqVO));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得收付款出纳池汇总")
    @Parameter(name = "projectId", description = "项目编号", example = "4096")
    @PreAuthorize("@ss.hasPermission('erp:cash-settlement:query')")
    public CommonResult<CashSettlementSummaryRespVO> getCashSettlementSummary(
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(cashSettlementService.getCashSettlementSummary(projectId));
    }

}
