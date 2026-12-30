package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 合同 Mapper
 */
@Mapper
public interface ErpContractMapper extends BaseMapperX<ErpContractDO> {

    default PageResult<ErpContractDO> selectPage(ContractPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpContractDO>()
                .likeIfPresent(ErpContractDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpContractDO::getName, reqVO.getName())
                .eqIfPresent(ErpContractDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpContractDO::getContractType, reqVO.getContractType())
                .eqIfPresent(ErpContractDO::getPartyType, reqVO.getPartyType())
                .eqIfPresent(ErpContractDO::getPartyId, reqVO.getPartyId())
                .eqIfPresent(ErpContractDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpContractDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpContractDO::getId));
    }

    default ErpContractDO selectByNo(String no) {
        return selectOne(ErpContractDO::getNo, no);
    }

    default ErpContractDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpContractDO::getId, id);
    }

    default Long selectCountByProjectId(Long projectId) {
        return selectCount(ErpContractDO::getProjectId, projectId);
    }

    default Long selectCountByParentContractId(Long parentContractId) {
        return selectCount(ErpContractDO::getParentContractId, parentContractId);
    }

    default List<ErpContractDO> selectListByProjectId(Long projectId) {
        return selectList(ErpContractDO::getProjectId, projectId);
    }

    default List<ErpContractDO> selectSimpleList(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpContractDO>()
                .eqIfPresent(ErpContractDO::getProjectId, projectId)
                .orderByDesc(ErpContractDO::getId));
    }

}
