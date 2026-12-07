package cn.iocoder.yudao.module.mcp.service.playground;

import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundChatRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundMenuRespVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * AI 链路测试台 Service 接口
 */
public interface AiPlaygroundService {

    /**
     * 获取当前默认模型状态与预设数字/图片链路测试菜单
     */
    AiPlaygroundMenuRespVO getMenuInfo();

    /**
     * 在当前默认模型上执行一轮“文本 + 图片 + MCP 工具调用”对话编排
     *
     * @param message     用户输入文本（可传数字指令如 "1" 或自然语言）
     * @param files       上传的测试图片列表（可选，支持固定文件名触发对应剧本）
     * @param historyJson 前端续传的历史消息 JSON 数组（可选）
     * @param projectId   可选默认项目编号
     * @return 本轮助手回复、工具追踪与更新后的对话历史
     */
    AiPlaygroundChatRespVO chat(String message, List<MultipartFile> files, String historyJson, Long projectId);

}
