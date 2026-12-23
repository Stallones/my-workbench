package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.module.agent.controller.admin.vo.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * ERP 对话 Agent 核心业务接口
 */
public interface ErpAgentService {

    AgentStatusRespVO getStatus();

    List<AgentSessionRespVO> listSessions(Long userId);

    AgentSessionRespVO createSession(Long userId, AgentSessionCreateReqVO reqVO);

    void renameSession(Long userId, AgentSessionRenameReqVO reqVO);

    void deleteSession(Long userId, String sessionKey);

    List<AgentTurnMessageRespVO> getSessionMessages(Long userId, String sessionKey);

    AgentSessionStatsRespVO getSessionStats(Long userId, String sessionKey);

    AgentSessionCompactRespVO compactSession(Long userId, AgentSessionCompactReqVO reqVO);

    default SseEmitter streamChat(Long userId, String sessionKey, String message, List<MultipartFile> files, Long projectId) {
        return streamChat(userId, sessionKey, message, files, projectId, null);
    }

    SseEmitter streamChat(Long userId, String sessionKey, String message, List<MultipartFile> files, Long projectId,
                          AgentPageContextVO pageContext);

    SseEmitter attachChat(Long userId, String sessionKey);

    void stopChat(Long userId, String sessionKey);

}
