package cn.iocoder.yudao.module.erp.construction.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpContractService;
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

@Tag(name = "管理后台 - erp 合同")
@RestController
@RequestMapping("/erp/contract")
@Validated
public class ErpContractController {

    @Resource
    private ErpContractService contractService;

    @PostMapping("/create")
    @Operation(summary = "创建合同")
    @PreAuthorize("@ss.hasPermission('erp:contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody ContractSaveReqVO createReqVO) {
        return success(contractService.createContract(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新合同")
    @PreAuthorize("@ss.hasPermission('erp:contract:update')")
    public CommonResult<Boolean> updateContract(@Valid @RequestBody ContractSaveReqVO updateReqVO) {
        contractService.updateContract(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除合同")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:contract:delete')")
    public CommonResult<Boolean> deleteContract(@RequestParam("id") Long id) {
        contractService.deleteContract(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得合同")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:contract:query')")
    public CommonResult<ContractRespVO> getContract(@RequestParam("id") Long id) {
        return success(contractService.getContractVO(id));
    }

    @GetMapping("/list-by-project-id")
    @Operation(summary = "获得项目下的合同列表", description = "主要用于前端项目详情的合同页签、父合同下拉")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:contract:query')")
    public CommonResult<List<ContractRespVO>> getContractListByProjectId(
            @RequestParam("projectId") Long projectId) {
        return success(contractService.getContractListByProjectId(projectId));
    }

    @GetMapping("/page")
    @Operation(summary = "获得合同分页")
    @PreAuthorize("@ss.hasPermission('erp:contract:query')")
    public CommonResult<PageResult<ContractRespVO>> getContractPage(@Valid ContractPageReqVO pageReqVO) {
        return success(contractService.getContractPage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得合同精简列表", description = "主要用于前端的合同下拉选项")
    @Parameter(name = "projectId", description = "项目编号", example = "1024")
    public CommonResult<List<ContractSimpleRespVO>> getContractSimpleList(
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(BeanUtils.toBean(contractService.getContractSimpleList(projectId),
                ContractSimpleRespVO.class));
    }

}
