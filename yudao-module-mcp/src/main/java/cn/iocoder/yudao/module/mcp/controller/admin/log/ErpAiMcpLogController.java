package cn.iocoder.yudao.module.mcp.controller.admin.log;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogStatsRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.service.log.ErpAiMcpLogService;
import cn.iocoder.yudao.module.mcp.service.log.McpLogBizStatusResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP AI MCP 审计日志")
@RestController
@RequestMapping("/erp/ai/mcp-log")
@Validated
public class ErpAiMcpLogController {

    @Resource
    private ErpAiMcpLogService mcpLogService;
    @Resource
    private McpLogBizStatusResolver bizStatusResolver;

    @GetMapping("/page")
    @Operation(summary = "获得 MCP 审计日志分页")
    @PreAuthorize("@ss.hasPermission('erp:ai-mcp-log:query')")
    public CommonResult<PageResult<McpLogRespVO>> getMcpLogPage(@Valid McpLogPageReqVO pageReqVO) {
        PageResult<ErpAiMcpLogDO> pageResult = mcpLogService.getLogPage(pageReqVO);
        PageResult<McpLogRespVO> voPage = BeanUtils.toBean(pageResult, McpLogRespVO.class);
        bizStatusResolver.enrich(voPage.getList());
        return success(voPage);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 MCP 审计日志详情")
    @Parameter(name = "id", description = "日志编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:ai-mcp-log:query')")
    public CommonResult<McpLogRespVO> getMcpLog(@RequestParam("id") Long id) {
        McpLogRespVO respVO = BeanUtils.toBean(mcpLogService.getLog(id), McpLogRespVO.class);
        bizStatusResolver.enrich(respVO);
        return success(respVO);
    }

    @GetMapping("/stats")
    @Operation(summary = "获得 MCP 审计日志今日统计")
    @PreAuthorize("@ss.hasPermission('erp:ai-mcp-log:query')")
    public CommonResult<McpLogStatsRespVO> getMcpLogStats() {
        return success(mcpLogService.getTodayStats());
    }

}
