package cn.iocoder.yudao.module.mcp.controller.admin.model;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigSaveReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP AI 模型配置")
@RestController
@RequestMapping("/erp/ai/model-config")
@Validated
public class ErpAiModelConfigController {

    @Resource
    private ErpAiModelConfigService modelConfigService;

    @GetMapping("/page")
    @Operation(summary = "获得 AI 模型配置分页")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:query')")
    public CommonResult<PageResult<AiModelConfigRespVO>> getModelConfigPage(@Valid AiModelConfigPageReqVO pageReqVO) {
        PageResult<ErpAiModelConfigDO> pageResult = modelConfigService.getModelConfigPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiModelConfigRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得 AI 模型配置详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-model:query')")
    public CommonResult<AiModelConfigRespVO> getModelConfig(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(modelConfigService.getModelConfig(id), AiModelConfigRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建 AI 模型配置")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:create')")
    public CommonResult<Long> createModelConfig(@Valid @RequestBody AiModelConfigSaveReqVO createReqVO) {
        return success(modelConfigService.createModelConfig(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AI 模型配置")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:update')")
    public CommonResult<Boolean> updateModelConfig(@Valid @RequestBody AiModelConfigSaveReqVO updateReqVO) {
        modelConfigService.updateModelConfig(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AI 模型配置")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-model:delete')")
    public CommonResult<Boolean> deleteModelConfig(@RequestParam("id") Long id) {
        modelConfigService.deleteModelConfig(id);
        return success(true);
    }

    @PutMapping("/set-default")
    @Operation(summary = "设为同用途默认模型")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-model:update')")
    public CommonResult<Boolean> setDefaultModelConfig(@RequestParam("id") Long id) {
        modelConfigService.setDefaultModelConfig(id);
        return success(true);
    }

    @PostMapping("/test")
    @Operation(summary = "测试 AI 模型连通性")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-model:test')")
    public CommonResult<AiModelConfigTestRespVO> testModelConnection(@RequestParam("id") Long id) {
        return success(modelConfigService.testConnection(id));
    }

    @PostMapping("/fetch-models")
    @Operation(summary = "从 Base URL 自动拉取可用模型并填充上下文窗口与思考强度")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:query') or @ss.hasPermission('erp:ai-model:create') or @ss.hasPermission('erp:ai-model:update')")
    public CommonResult<AiModelFetchRespVO> fetchRemoteModels(@Valid @RequestBody AiModelFetchReqVO reqVO) {
        return success(modelConfigService.fetchRemoteModels(reqVO));
    }

}
