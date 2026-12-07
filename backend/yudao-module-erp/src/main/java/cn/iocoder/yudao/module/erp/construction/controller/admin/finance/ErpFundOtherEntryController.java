package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFundOtherEntryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 其他收入/支出")
@RestController
@RequestMapping("/erp/fund-other-entry")
@Validated
public class ErpFundOtherEntryController {

    @Resource
    private ErpFundOtherEntryService fundOtherEntryService;

    @GetMapping("/page")
    @Operation(summary = "获得其他收入/支出分页")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<PageResult<FundOtherEntryRespVO>> getFundOtherEntryPage(
            @Valid FundOtherEntryPageReqVO pageReqVO) {
        return success(fundOtherEntryService.getFundOtherEntryPage(pageReqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "创建其他收入/支出（保存即生效）")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:entry:create')")
    public CommonResult<Long> createFundOtherEntry(
            @Valid @RequestBody FundOtherEntrySaveReqVO createReqVO) {
        return success(fundOtherEntryService.createFundOtherEntry(createReqVO));
    }

    @PostMapping("/void")
    @Operation(summary = "作废其他收入/支出")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fund-ledger:entry:void')")
    public CommonResult<Boolean> voidFundOtherEntry(@RequestParam("id") Long id) {
        fundOtherEntryService.voidFundOtherEntry(id);
        return success(true);
    }

}
