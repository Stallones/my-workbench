package cn.iocoder.yudao.module.mcp.service.memory;

import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.*;

import java.util.List;
import java.util.Map;

/**
 * ERP AI 项目记忆 Service 接口
 */
public interface ErpAiMemoryService {

    List<AiMemoryScopeRespVO> listScopes();

    AiMemoryContentRespVO getContent(String scope);

    AiMemoryContentRespVO saveContent(AiMemorySaveReqVO reqVO);

    AiMemoryContentRespVO upsertEntry(String scope, int section, String key, Map<String, String> fields);

    List<AiMemoryHistoryRespVO> listHistory(String scope);

    String getHistoryContent(String scope, String file);

    AiMemoryContentRespVO rollback(AiMemoryRollbackReqVO reqVO);

}
