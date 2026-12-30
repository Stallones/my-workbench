package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFundTransferService;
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

@Tag(name = "管理后台 - erp 账户转账")
@RestController
@RequestMapping("/erp/account-transfer")
@Validated
public class ErpFundTransferController {

    @Resource
    private ErpFundTransferService fundTransferService;

    @GetMapping("/get")
    @Operation(summary = "获得账户转账详情")
    @Parameter(name = "id", description = "转账编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:account:transfer:query') or @ss.hasPermission('erp:fund-ledger:query')")
    public CommonResult<FundAccountTransferRespVO> getAccountTransfer(@RequestParam("id") Long id) {
        return success(fundTransferService.getAccountTransfer(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得账户转账分页")
    @PreAuthorize("@ss.hasPermission('erp:account:transfer:query')")
    public CommonResult<PageResult<FundAccountTransferRespVO>> getAccountTransferPage(
            @Valid FundAccountTransferPageReqVO pageReqVO) {
        return success(fundTransferService.getAccountTransferPage(pageReqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "创建账户转账（保存即生效）")
    @PreAuthorize("@ss.hasPermission('erp:account:transfer:create')")
    public CommonResult<Long> createAccountTransfer(
            @Valid @RequestBody FundAccountTransferSaveReqVO createReqVO) {
        return success(fundTransferService.createAccountTransfer(createReqVO));
    }

    @PostMapping("/void")
    @Operation(summary = "作废账户转账")
    @Parameter(name = "id", description = "转账编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:account:transfer:void')")
    public CommonResult<Boolean> voidAccountTransfer(@RequestParam("id") Long id) {
        fundTransferService.voidAccountTransfer(id);
        return success(true);
    }

}
