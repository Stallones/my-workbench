package cn.iocoder.yudao.module.agent.dal.mysql.session;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentSessionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * ERP Agent 会话 Mapper
 */
@Mapper
public interface ErpAgentSessionMapper extends BaseMapperX<ErpAgentSessionDO> {

    default ErpAgentSessionDO selectBySessionKey(String sessionKey) {
        return selectOne(ErpAgentSessionDO::getSessionKey, sessionKey);
    }

    default List<ErpAgentSessionDO> selectListByUserId(Long userId, int limit) {
        return selectList(new LambdaQueryWrapperX<ErpAgentSessionDO>()
                .eq(ErpAgentSessionDO::getUserId, userId)
                .orderByDesc(ErpAgentSessionDO::getLastActiveTime)
                .orderByDesc(ErpAgentSessionDO::getId)
                .last("LIMIT " + Math.max(1, limit)));
    }

}
