package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionCreateReqVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionRenameReqVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentSessionRespVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentStatusRespVO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentTurnMessageRespVO;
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

    SseEmitter streamChat(Long userId, String sessionKey, String message, List<MultipartFile> files, Long projectId);

    void stopChat(Long userId, String sessionKey);

}
