package cn.iocoder.yudao.module.mcp.framework.provider;

/**
 * 多供应商原生 HTTP 模型调用端口
 */
public interface AiProviderClient {

    AiProviderResponse chat(AiProviderRequest request);

    AiModelsFetchResult listModels(AiModelsFetchRequest request);

}
