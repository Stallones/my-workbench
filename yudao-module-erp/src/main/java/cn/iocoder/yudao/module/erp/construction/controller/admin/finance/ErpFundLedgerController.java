package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountBalanceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerLinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerPageRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFundLedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * erp 资金台账（只读汇总 + 账户期初维护）
 *
 * 期初写接口使用 erp:fund-ledger:update 权限串（plan §3.2 暂无此串，V17 菜单阶段补按钮）。
 */
@Tag(name = "管理后台 - erp 资金台账")
@RestController
@RequestMapping("/erp/fund-ledger")
@Validated
public class ErpFundLedgerController {

    @Resource
    private ErpFundLedgerService fundLedgerService;

    @GetMapping("/summary")
    @Operation(summary = "获得资金台账汇总")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<FundLedgerSummaryRespVO> getFundLedgerSummary(
            @Valid FundLedgerSummaryReqVO reqVO) {
        return success(fundLedgerService.getFundLedgerSummary(reqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "获得收支明细总账分页")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<FundLedgerPageRespVO> getFundLedgerPage(
            @Valid FundLedgerLinePageReqVO pageReqVO) {
        return success(fundLedgerService.getFundLedgerPage(pageReqVO));
    }

    @GetMapping("/account-balances")
    @Operation(summary = "获得账户余额列表")
    @Parameter(name = "accountId", description = "账户编号，为空时返回全部账户", example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:account:query') or @ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<List<FundAccountBalanceRespVO>> getAccountBalanceList(
            @RequestParam(value = "accountId", required = false) Long accountId) {
        return success(fundLedgerService.getAccountBalanceList(accountId));
    }

    @GetMapping("/opening/get")
    @Operation(summary = "获得账户期初")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<FundAccountOpeningRespVO> getAccountOpening(@RequestParam("id") Long id) {
        return success(fundLedgerService.getAccountOpening(id));
    }

    @GetMapping("/opening/list")
    @Operation(summary = "获得账户期初列表")
    @Parameter(name = "accountId", description = "账户编号", example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<List<FundAccountOpeningRespVO>> getAccountOpeningList(
            @RequestParam(value = "accountId", required = false) Long accountId) {
        return success(fundLedgerService.getAccountOpeningList(accountId));
    }

    @PostMapping("/opening/save")
    @Operation(summary = "保存账户期初（按账户 upsert）")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:update')")
    public CommonResult<Long> saveAccountOpening(
            @Valid @RequestBody FundAccountOpeningSaveReqVO saveReqVO) {
        return success(fundLedgerService.saveAccountOpening(saveReqVO));
    }

    @DeleteMapping("/opening/delete")
    @Operation(summary = "删除账户期初")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:update')")
    public CommonResult<Boolean> deleteAccountOpening(@RequestParam("id") Long id) {
        fundLedgerService.deleteAccountOpening(id);
        return success(true);
    }

}
