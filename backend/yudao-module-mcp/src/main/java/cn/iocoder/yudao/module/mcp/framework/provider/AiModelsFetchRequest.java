package cn.iocoder.yudao.module.mcp.framework.provider;

/**
 * 拉取远端模型目录请求
 */
public record AiModelsFetchRequest(String baseUrl, String apiKey) {
}
