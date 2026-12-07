package cn.iocoder.yudao.module.mcp.controller.admin.playground;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundChatRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundMenuRespVO;
import cn.iocoder.yudao.module.mcp.service.playground.AiPlaygroundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP AI 链路测试台")
@RestController
@RequestMapping("/erp/ai/playground")
@Validated
public class ErpAiPlaygroundController {

    @Resource
    private AiPlaygroundService playgroundService;

    @GetMapping("/menu")
    @Operation(summary = "获取 AI 链路测试台默认菜单、触发图片说明与活跃模型状态")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:query')")
    public CommonResult<AiPlaygroundMenuRespVO> getPlaygroundMenu() {
        return success(playgroundService.getMenuInfo());
    }

    @PostMapping(value = "/chat", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "发送对话与图片执行全链路工具调用测试")
    @PreAuthorize("@ss.hasPermission('erp:ai-model:test')")
    public CommonResult<AiPlaygroundChatRespVO> chat(
            @RequestParam(value = "message", required = false) String message,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "historyJson", required = false) String historyJson,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(playgroundService.chat(message, files, historyJson, projectId));
    }

}
