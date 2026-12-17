package cn.iocoder.yudao.module.mcp.framework.provider;

/**
 * 模型请求附带的多模态图片载荷
 */
public record AiImageAttachment(String mimeType, String base64) {
}
