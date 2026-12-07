package cn.iocoder.yudao.module.mcp.controller.admin.memory;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.*;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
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

@Tag(name = "管理后台 - ERP AI 项目记忆")
@RestController
@RequestMapping("/erp/ai/memory")
@Validated
public class ErpAiMemoryController {

    @Resource
    private ErpAiMemoryService memoryService;

    @GetMapping("/scopes")
    @Operation(summary = "获得全部项目记忆作用域列表")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:query')")
    public CommonResult<List<AiMemoryScopeRespVO>> getScopes() {
        return success(memoryService.listScopes());
    }

    @GetMapping("/content")
    @Operation(summary = "读取指定作用域记忆内容（原始 Markdown + 结构化解析）")
    @Parameter(name = "scope", description = "作用域：global 或 project-{id}", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:query')")
    public CommonResult<AiMemoryContentRespVO> getContent(@RequestParam("scope") String scope) {
        return success(memoryService.getContent(scope));
    }

    @PutMapping("/save")
    @Operation(summary = "人工编辑保存整篇记忆 Markdown（保存前自动写历史快照）")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:update')")
    public CommonResult<AiMemoryContentRespVO> saveContent(@Valid @RequestBody AiMemorySaveReqVO reqVO) {
        return success(memoryService.saveContent(reqVO));
    }

    @GetMapping("/history")
    @Operation(summary = "列出指定作用域的历史快照")
    @Parameter(name = "scope", description = "作用域：global 或 project-{id}", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:query')")
    public CommonResult<List<AiMemoryHistoryRespVO>> getHistory(@RequestParam("scope") String scope) {
        return success(memoryService.listHistory(scope));
    }

    @GetMapping("/history/content")
    @Operation(summary = "读取指定历史快照的 Markdown 原文")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:query')")
    public CommonResult<String> getHistoryContent(@RequestParam("scope") String scope,
                                                  @RequestParam("file") String file) {
        return success(memoryService.getHistoryContent(scope, file));
    }

    @PostMapping("/rollback")
    @Operation(summary = "回滚至指定历史快照")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:rollback')")
    public CommonResult<AiMemoryContentRespVO> rollback(@Valid @RequestBody AiMemoryRollbackReqVO reqVO) {
        return success(memoryService.rollback(reqVO));
    }

}
