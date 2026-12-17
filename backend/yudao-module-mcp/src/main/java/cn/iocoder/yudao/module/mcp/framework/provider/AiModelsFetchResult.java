package cn.iocoder.yudao.module.mcp.framework.provider;

/**
 * 拉取远端模型目录结果
 */
public record AiModelsFetchResult(String resolvedModelsUrl, String rawBody) {
}
