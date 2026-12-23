package cn.iocoder.yudao.module.agent.controller.admin;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.agent.controller.admin.vo.*;
import cn.iocoder.yudao.module.agent.service.runtime.ErpAgentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP AI 对话助手")
@RestController
@RequestMapping("/erp/ai/agent")
@Validated
public class ErpAgentChatController {

    @Resource
    private ErpAgentService erpAgentService;
    @Resource
    private ObjectMapper objectMapper;

    @GetMapping("/status")
    @Operation(summary = "获取 Agent 模型就绪状态与注册工具")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<AgentStatusRespVO> getStatus() {
        return success(erpAgentService.getStatus());
    }

    @GetMapping("/session/list")
    @Operation(summary = "获取当前用户的会话列表")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<List<AgentSessionRespVO>> listSessions() {
        return success(erpAgentService.listSessions(SecurityFrameworkUtils.getLoginUserId()));
    }

    @PostMapping("/session/create")
    @Operation(summary = "新建对话会话")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<AgentSessionRespVO> createSession(@Valid @RequestBody(required = false) AgentSessionCreateReqVO reqVO) {
        return success(erpAgentService.createSession(SecurityFrameworkUtils.getLoginUserId(), reqVO));
    }

    @PutMapping("/session/rename")
    @Operation(summary = "重命名对话会话")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<Boolean> renameSession(@Valid @RequestBody AgentSessionRenameReqVO reqVO) {
        erpAgentService.renameSession(SecurityFrameworkUtils.getLoginUserId(), reqVO);
        return success(true);
    }

    @DeleteMapping("/session/delete")
    @Operation(summary = "删除对话会话")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<Boolean> deleteSession(@RequestParam("sessionKey") @NotBlank String sessionKey) {
        erpAgentService.deleteSession(SecurityFrameworkUtils.getLoginUserId(), sessionKey);
        return success(true);
    }

    @GetMapping("/session/messages")
    @Operation(summary = "获取会话历史消息与工具轨迹")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<List<AgentTurnMessageRespVO>> getSessionMessages(
            @RequestParam("sessionKey") @NotBlank String sessionKey) {
        return success(erpAgentService.getSessionMessages(SecurityFrameworkUtils.getLoginUserId(), sessionKey));
    }

    @GetMapping("/session/stats")
    @Operation(summary = "获取会话上下文占用与压缩统计")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<AgentSessionStatsRespVO> getSessionStats(
            @RequestParam("sessionKey") @NotBlank String sessionKey) {
        return success(erpAgentService.getSessionStats(SecurityFrameworkUtils.getLoginUserId(), sessionKey));
    }

    @PostMapping("/session/compact")
    @Operation(summary = "手动压缩会话早期上下文")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<AgentSessionCompactRespVO> compactSession(
            @Valid @RequestBody AgentSessionCompactReqVO reqVO) {
        return success(erpAgentService.compactSession(SecurityFrameworkUtils.getLoginUserId(), reqVO));
    }

    @PostMapping(value = "/chat/stream",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "SSE 流式发送对话与图片附件")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public SseEmitter streamChat(
            @RequestParam(value = "sessionKey", required = false) String sessionKey,
            @RequestParam(value = "message", required = false) String message,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "pageContext", required = false) String pageContext,
            HttpServletResponse response) throws IOException {
        final AgentPageContextVO parsedPageContext;
        try {
            parsedPageContext = AgentPageContextVO.parseAndValidate(pageContext, objectMapper);
        } catch (ServiceException ex) {
            // 绕开 Accept: text/event-stream 下的内容协商失败，确保前端收到标准 400 JSON 错误体
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), CommonResult.error(ex));
            return null;
        }
        return erpAgentService.streamChat(
                SecurityFrameworkUtils.getLoginUserId(), sessionKey, message, files, projectId, parsedPageContext);
    }

    @GetMapping(value = "/chat/attach", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "断线重连/刷新后附着并续播正在进行的对话流")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public SseEmitter attachChat(@RequestParam("sessionKey") @NotBlank String sessionKey) {
        return erpAgentService.attachChat(SecurityFrameworkUtils.getLoginUserId(), sessionKey);
    }

    @PostMapping("/chat/stop")
    @Operation(summary = "停止当前会话的流式生成")
    @PreAuthorize("@ss.hasPermission('erp:ai-agent:chat')")
    public CommonResult<Boolean> stopChat(@RequestParam("sessionKey") @NotBlank String sessionKey) {
        erpAgentService.stopChat(SecurityFrameworkUtils.getLoginUserId(), sessionKey);
        return success(true);
    }

}
