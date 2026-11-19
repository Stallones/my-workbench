package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamMemberDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 班组成员 Mapper
 */
@Mapper
public interface ErpTeamMemberMapper extends BaseMapperX<ErpTeamMemberDO> {

    default ErpTeamMemberDO selectByTeamIdAndWorkerId(Long teamId, Long workerId) {
        return selectOne(ErpTeamMemberDO::getTeamId, teamId,
                ErpTeamMemberDO::getWorkerId, workerId);
    }

    default List<ErpTeamMemberDO> selectListByTeamId(Long teamId) {
        return selectList(ErpTeamMemberDO::getTeamId, teamId);
    }

}
