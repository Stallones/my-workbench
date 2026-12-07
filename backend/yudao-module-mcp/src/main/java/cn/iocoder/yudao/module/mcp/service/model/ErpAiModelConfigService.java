package cn.iocoder.yudao.module.mcp.service.model;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigSaveReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import jakarta.validation.Valid;

/**
 * ERP AI 模型配置 Service 接口
 */
public interface ErpAiModelConfigService {

    Long createModelConfig(@Valid AiModelConfigSaveReqVO createReqVO);

    void updateModelConfig(@Valid AiModelConfigSaveReqVO updateReqVO);

    void deleteModelConfig(Long id);

    ErpAiModelConfigDO getModelConfig(Long id);

    PageResult<ErpAiModelConfigDO> getModelConfigPage(AiModelConfigPageReqVO pageReqVO);

    void setDefaultModelConfig(Long id);

    AiModelConfigTestRespVO testConnection(Long id);

    /**
     * 从供应商 Base URL 的 /models 接口拉取模型列表，并自动填充上下文窗口与推荐思考强度
     *
     * @param reqVO 请求参数（包含 Base URL、API Key 或已有配置 ID）
     * @return 模型清单与推荐参数
     */
    AiModelFetchRespVO fetchRemoteModels(@Valid AiModelFetchReqVO reqVO);

    /**
     * 获取当前启用的全局默认模型配置（同时服务文本对话与视觉识图）
     *
     * 路由优先级：
     * 1. status = 0 且 is_default = true（按 id DESC 取第 1 条）
     * 2. status = 0 任意最新启用配置（按 id DESC 取第 1 条）
     *
     * @return 默认模型配置
     */
    ErpAiModelConfigDO getActiveDefaultModelConfig();

    /**
     * 获取当前启用的视觉识别模型配置（默认委托给全局默认模型）
     *
     * @return 视觉模型配置
     */
    ErpAiModelConfigDO getActiveVisionModelConfig();

}
