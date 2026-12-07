package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 成本科目 Mapper
 */
@Mapper
public interface ErpFinCostCodeMapper extends BaseMapperX<ErpFinCostCodeDO> {

    default PageResult<ErpFinCostCodeDO> selectPage(CostCodePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinCostCodeDO>()
                .eqIfPresent(ErpFinCostCodeDO::getParentId, reqVO.getParentId())
                .likeIfPresent(ErpFinCostCodeDO::getCode, reqVO.getCode())
                .likeIfPresent(ErpFinCostCodeDO::getName, reqVO.getName())
                .eqIfPresent(ErpFinCostCodeDO::getCostType, reqVO.getCostType())
                .eqIfPresent(ErpFinCostCodeDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpFinCostCodeDO::getCreateTime, reqVO.getCreateTime())
                .orderByAsc(ErpFinCostCodeDO::getSort)
                .orderByAsc(ErpFinCostCodeDO::getId));
    }

    default ErpFinCostCodeDO selectByCode(String code) {
        return selectOne(ErpFinCostCodeDO::getCode, code);
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(ErpFinCostCodeDO::getParentId, parentId);
    }

    default List<ErpFinCostCodeDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpFinCostCodeDO>()
                .eq(ErpFinCostCodeDO::getStatus, status)
                .orderByAsc(ErpFinCostCodeDO::getSort)
                .orderByAsc(ErpFinCostCodeDO::getId));
    }

}
