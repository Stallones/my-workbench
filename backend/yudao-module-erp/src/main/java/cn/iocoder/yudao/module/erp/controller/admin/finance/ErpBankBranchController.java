package cn.iocoder.yudao.module.erp.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankBranchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankRegionRespVO;
import cn.iocoder.yudao.module.erp.service.finance.ErpBankBranchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 银行支行字典")
@RestController
@RequestMapping("/erp/bank-branch")
@Validated
public class ErpBankBranchController {

    @Resource
    private ErpBankBranchService bankBranchService;

    @GetMapping("/banks")
    @Operation(summary = "获得总行名称列表")
    public CommonResult<List<String>> getBankNameList() {
        return success(bankBranchService.getBankNameList());
    }

    @GetMapping("/regions")
    @Operation(summary = "获得银行省市级联列表")
    @Parameter(name = "bankName", description = "总行名称（可选）", example = "中国建设银行")
    public CommonResult<List<ErpBankRegionRespVO>> getRegionList(
            @RequestParam(value = "bankName", required = false) String bankName) {
        return success(bankBranchService.getRegionList(bankName));
    }

    @GetMapping("/branches")
    @Operation(summary = "查询银行支行列表（默认前 20 条，最大 50 条）")
    public CommonResult<List<ErpBankBranchRespVO>> getBranchList(
            @RequestParam(value = "bankName", required = false) String bankName,
            @RequestParam(value = "province", required = false) String province,
            @RequestParam(value = "city", required = false) String city,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", required = false) Integer limit) {
        return success(bankBranchService.getBranchList(bankName, province, city, keyword, limit));
    }

}
