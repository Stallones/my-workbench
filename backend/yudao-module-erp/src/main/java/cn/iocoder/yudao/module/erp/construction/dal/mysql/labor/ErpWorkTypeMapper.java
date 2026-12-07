package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 工种 Mapper
 */
@Mapper
public interface ErpWorkTypeMapper extends BaseMapperX<ErpWorkTypeDO> {

    default PageResult<ErpWorkTypeDO> selectPage(WorkTypePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpWorkTypeDO>()
                .likeIfPresent(ErpWorkTypeDO::getCode, reqVO.getCode())
                .likeIfPresent(ErpWorkTypeDO::getName, reqVO.getName())
                .eqIfPresent(ErpWorkTypeDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpWorkTypeDO::getCreateTime, reqVO.getCreateTime())
                .orderByAsc(ErpWorkTypeDO::getSort)
                .orderByDesc(ErpWorkTypeDO::getId));
    }

    default ErpWorkTypeDO selectByCode(String code) {
        return selectOne(ErpWorkTypeDO::getCode, code);
    }

    default List<ErpWorkTypeDO> selectSimpleList(Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpWorkTypeDO>()
                .eqIfPresent(ErpWorkTypeDO::getStatus, status)
                .orderByAsc(ErpWorkTypeDO::getSort)
                .orderByDesc(ErpWorkTypeDO::getId));
    }

}
