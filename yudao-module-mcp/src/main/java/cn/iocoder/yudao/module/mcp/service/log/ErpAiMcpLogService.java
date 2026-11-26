package cn.iocoder.yudao.module.mcp.service.log;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogStatsRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;

/**
 * MCP 审计日志 Service 接口
 */
public interface ErpAiMcpLogService {

    /**
     * 在独立新事务中记录一条 MCP 审计日志（即使外部业务事务回滚也确保落库）
     */
    void recordLogInNewTx(ErpAiMcpLogDO logDO);

    /**
     * 分页查询 MCP 审计日志
     */
    PageResult<ErpAiMcpLogDO> getLogPage(McpLogPageReqVO pageReqVO);

    /**
     * 查询单条 MCP 审计日志
     */
    ErpAiMcpLogDO getLog(Long id);

    /**
     * 获得今日统计概览
     */
    McpLogStatsRespVO getTodayStats();

}
