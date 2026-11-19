package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpCostCodeService;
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

@Tag(name = "管理后台 - erp 成本科目")
@RestController
@RequestMapping("/erp/cost-code")
@Validated
public class ErpCostCodeController {

    @Resource
    private ErpCostCodeService costCodeService;

    @PostMapping("/create")
    @Operation(summary = "创建成本科目")
    @PreAuthorize("@ss.hasPermission('erp:cost-code:create')")
    public CommonResult<Long> createCostCode(@Valid @RequestBody CostCodeSaveReqVO createReqVO) {
        return success(costCodeService.createCostCode(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新成本科目")
    @PreAuthorize("@ss.hasPermission('erp:cost-code:update')")
    public CommonResult<Boolean> updateCostCode(@Valid @RequestBody CostCodeSaveReqVO updateReqVO) {
        costCodeService.updateCostCode(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除成本科目")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:cost-code:delete')")
    public CommonResult<Boolean> deleteCostCode(@RequestParam("id") Long id) {
        costCodeService.deleteCostCode(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得成本科目")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:cost-code:query')")
    public CommonResult<CostCodeRespVO> getCostCode(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(costCodeService.validateCostCodeExists(id), CostCodeRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得成本科目分页")
    @PreAuthorize("@ss.hasPermission('erp:cost-code:query')")
    public CommonResult<PageResult<CostCodeRespVO>> getCostCodePage(@Valid CostCodePageReqVO pageReqVO) {
        return success(costCodeService.getCostCodePage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得成本科目精简列表", description = "只包含被开启的成本科目，主要用于前端的下拉选项")
    public CommonResult<List<CostCodeRespVO>> getCostCodeSimpleList() {
        List<ErpFinCostCodeDO> list = costCodeService.getCostCodeListByStatus(
                CommonStatusEnum.ENABLE.getStatus());
        return success(BeanUtils.toBean(list, CostCodeRespVO.class));
    }

}
