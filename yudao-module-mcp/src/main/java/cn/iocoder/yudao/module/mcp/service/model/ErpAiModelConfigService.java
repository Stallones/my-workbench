package cn.iocoder.yudao.module.mcp.service.model;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigSaveReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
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
     * 获取当前启用的视觉识别模型配置
     *
     * 路由优先级：
     * 1. status = 0 且 purpose = VISION_OCR 且 is_default = true
     * 2. status = 0 且 purpose = VISION_OCR（按 id DESC 取第 1 条）
     * 3. status = 0 且 purpose = GENERAL 且 is_default = true
     *
     * @return 视觉模型配置
     */
    ErpAiModelConfigDO getActiveVisionModelConfig();

}
