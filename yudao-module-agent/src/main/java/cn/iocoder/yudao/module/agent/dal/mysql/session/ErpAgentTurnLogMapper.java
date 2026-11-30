package cn.iocoder.yudao.module.agent.dal.mysql.session;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * ERP Agent 轮次聊天记录 Mapper
 */
@Mapper
public interface ErpAgentTurnLogMapper extends BaseMapperX<ErpAgentTurnLogDO> {

    default List<ErpAgentTurnLogDO> selectListBySessionKey(String sessionKey) {
        return selectList(new LambdaQueryWrapperX<ErpAgentTurnLogDO>()
                .eq(ErpAgentTurnLogDO::getSessionKey, sessionKey)
                .orderByAsc(ErpAgentTurnLogDO::getId));
    }

    default Integer selectMaxTurnIndex(String sessionKey) {
        ErpAgentTurnLogDO last = selectOne(new LambdaQueryWrapperX<ErpAgentTurnLogDO>()
                .eq(ErpAgentTurnLogDO::getSessionKey, sessionKey)
                .orderByDesc(ErpAgentTurnLogDO::getTurnIndex)
                .orderByDesc(ErpAgentTurnLogDO::getId)
                .last("LIMIT 1"));
        return last != null && last.getTurnIndex() != null ? last.getTurnIndex() : 0;
    }

    default int deleteBySessionKey(String sessionKey) {
        return delete(new LambdaQueryWrapperX<ErpAgentTurnLogDO>()
                .eq(ErpAgentTurnLogDO::getSessionKey, sessionKey));
    }

}
