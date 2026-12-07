package cn.iocoder.yudao.module.mcp.dal.mysql.log;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogPageReqVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.enums.McpAuditStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * MCP 调用审计日志 Mapper
 */
@Mapper
public interface ErpAiMcpLogMapper extends BaseMapperX<ErpAiMcpLogDO> {

    List<String> ABNORMAL_STATUSES = Arrays.asList(
            McpAuditStatusEnum.VALIDATION_ERROR.getCode(),
            McpAuditStatusEnum.FORBIDDEN.getCode(),
            McpAuditStatusEnum.FAILED.getCode()
    );

    default PageResult<ErpAiMcpLogDO> selectPage(McpLogPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpAiMcpLogDO> wrapper = new LambdaQueryWrapperX<ErpAiMcpLogDO>()
                .betweenIfPresent(ErpAiMcpLogDO::getCreateTime, reqVO.getCreateTime())
                .eqIfPresent(ErpAiMcpLogDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpAiMcpLogDO::getModule, reqVO.getModule())
                .likeIfPresent(ErpAiMcpLogDO::getToolName, reqVO.getToolName())
                .eqIfPresent(ErpAiMcpLogDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpAiMcpLogDO::getCreateTime)
                .orderByDesc(ErpAiMcpLogDO::getId);

        if (Boolean.TRUE.equals(reqVO.getOnlyNonSuccess())) {
            wrapper.ne(ErpAiMcpLogDO::getStatus, McpAuditStatusEnum.SUCCESS.getCode());
        }
        if (StrUtil.isNotBlank(reqVO.getKeyword())) {
            String kw = reqVO.getKeyword().trim();
            wrapper.and(w -> w.like(ErpAiMcpLogDO::getBizNo, kw)
                    .or().like(ErpAiMcpLogDO::getTraceId, kw)
                    .or().like(ErpAiMcpLogDO::getToolName, kw)
                    .or().like(ErpAiMcpLogDO::getResponseSummary, kw));
        }
        return selectPage(reqVO, wrapper);
    }

    default Long selectCountSince(LocalDateTime startTime) {
        return selectCount(new LambdaQueryWrapperX<ErpAiMcpLogDO>()
                .ge(ErpAiMcpLogDO::getCreateTime, startTime));
    }

    default Long selectSuccessWriteCountSince(LocalDateTime startTime) {
        return selectCount(new LambdaQueryWrapperX<ErpAiMcpLogDO>()
                .ge(ErpAiMcpLogDO::getCreateTime, startTime)
                .eq(ErpAiMcpLogDO::getActionType, "WRITE")
                .eq(ErpAiMcpLogDO::getStatus, McpAuditStatusEnum.SUCCESS.getCode()));
    }

    default Long selectMemoryUpdateCountSince(LocalDateTime startTime) {
        return selectCount(new LambdaQueryWrapperX<ErpAiMcpLogDO>()
                .ge(ErpAiMcpLogDO::getCreateTime, startTime)
                .eq(ErpAiMcpLogDO::getActionType, "MEMORY")
                .eq(ErpAiMcpLogDO::getStatus, McpAuditStatusEnum.SUCCESS.getCode()));
    }

    default Long selectAbnormalCountSince(LocalDateTime startTime) {
        return selectCount(new LambdaQueryWrapperX<ErpAiMcpLogDO>()
                .ge(ErpAiMcpLogDO::getCreateTime, startTime)
                .in(ErpAiMcpLogDO::getStatus, ABNORMAL_STATUSES));
    }

}
