package cn.iocoder.yudao.module.mcp.service.log;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogStatsRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.dal.mysql.log.ErpAiMcpLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_LOG_NOT_EXISTS;

/**
 * MCP 审计日志 Service 实现类
 */
@Service
@RequiredArgsConstructor
public class ErpAiMcpLogServiceImpl implements ErpAiMcpLogService {

    private final ErpAiMcpLogMapper mcpLogMapper;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordLogInNewTx(ErpAiMcpLogDO logDO) {
        if (logDO == null) {
            return;
        }
        mcpLogMapper.insert(logDO);
    }

    @Override
    public PageResult<ErpAiMcpLogDO> getLogPage(McpLogPageReqVO pageReqVO) {
        return mcpLogMapper.selectPage(pageReqVO);
    }

    @Override
    public ErpAiMcpLogDO getLog(Long id) {
        ErpAiMcpLogDO logDO = mcpLogMapper.selectById(id);
        if (logDO == null) {
            throw exception(MCP_LOG_NOT_EXISTS);
        }
        return logDO;
    }

    @Override
    public McpLogStatsRespVO getTodayStats() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        return McpLogStatsRespVO.builder()
                .todayTotalCount(mcpLogMapper.selectCountSince(startOfDay))
                .todaySuccessWriteCount(mcpLogMapper.selectSuccessWriteCountSince(startOfDay))
                .todayMemoryUpdateCount(mcpLogMapper.selectMemoryUpdateCountSince(startOfDay))
                .todayAbnormalCount(mcpLogMapper.selectAbnormalCountSince(startOfDay))
                .build();
    }

}
