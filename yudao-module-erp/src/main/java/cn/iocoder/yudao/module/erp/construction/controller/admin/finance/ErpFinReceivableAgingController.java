package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingDetailRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableAgingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 应收账龄")
@RestController
@RequestMapping("/erp/receivable-aging")
@Validated
public class ErpFinReceivableAgingController {

    @Resource
    private ErpFinReceivableAgingService receivableAgingService;

    @GetMapping("/summary")
    @Operation(summary = "获得应收账龄汇总（6 桶 + 质保金余额）")
    @PreAuthorize("@ss.hasPermission('erp:receivable-aging:query')")
    public CommonResult<AgingSummaryRespVO> getAgingSummary(@Valid AgingReqVO reqVO) {
        return success(receivableAgingService.getAgingSummary(reqVO));
    }

    @GetMapping("/detail")
    @Operation(summary = "获得应收账龄明细")
    @PreAuthorize("@ss.hasPermission('erp:receivable-aging:query')")
    public CommonResult<List<AgingDetailRespVO>> getAgingDetail(@Valid AgingReqVO reqVO) {
        return success(receivableAgingService.getAgingDetail(reqVO));
    }

}
