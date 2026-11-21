package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngQuotaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 企业/清单外定额库")
@RestController
@RequestMapping("/erp/eng-quota")
@Validated
public class ErpEngQuotaController {

    @Resource
    private ErpEngQuotaService quotaService;

    @PostMapping("/create")
    @Operation(summary = "创建定额")
    @PreAuthorize("@ss.hasPermission('erp:quota:create')")
    public CommonResult<Long> createQuota(@Valid @RequestBody EngQuotaSaveReqVO createReqVO) {
        return success(quotaService.createQuota(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新定额")
    @PreAuthorize("@ss.hasPermission('erp:quota:update')")
    public CommonResult<Boolean> updateQuota(@Valid @RequestBody EngQuotaSaveReqVO updateReqVO) {
        quotaService.updateQuota(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用/停用定额")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "status", description = "状态：0 启用 / 1 停用", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('erp:quota:update')")
    public CommonResult<Boolean> updateQuotaStatus(@RequestParam("id") Long id,
                                                   @RequestParam("status") Integer status) {
        quotaService.updateQuotaStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除定额（被引用时禁止删除）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:quota:delete')")
    public CommonResult<Boolean> deleteQuota(@RequestParam("id") Long id) {
        quotaService.deleteQuota(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得定额")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:quota:query')")
    public CommonResult<EngQuotaRespVO> getQuota(@RequestParam("id") Long id) {
        return success(quotaService.getQuota(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得定额分页")
    @PreAuthorize("@ss.hasPermission('erp:quota:query')")
    public CommonResult<PageResult<EngQuotaRespVO>> getQuotaPage(@Valid EngQuotaPageReqVO pageReqVO) {
        return success(quotaService.getQuotaPage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得启用定额精简列表（按项目 + 合同过滤，含历史通用定额）")
    @Parameter(name = "projectId", description = "项目编号", example = "1024")
    @Parameter(name = "contractId", description = "业主合同/补充协议编号", example = "2048")
    @Parameter(name = "keyword", description = "编码/名称/规格模糊匹配", example = "拆除")
    @PreAuthorize("@ss.hasPermission('erp:quota:query')")
    public CommonResult<List<EngQuotaSimpleRespVO>> getQuotaSimpleList(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(quotaService.getQuotaSimpleList(projectId, contractId, keyword));
    }

}
