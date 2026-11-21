package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 企业/清单外定额库 Mapper
 */
@Mapper
public interface ErpEngQuotaMapper extends BaseMapperX<ErpEngQuotaDO> {

    default PageResult<ErpEngQuotaDO> selectPage(EngQuotaPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .likeIfPresent(ErpEngQuotaDO::getCode, reqVO.getCode())
                .likeIfPresent(ErpEngQuotaDO::getName, reqVO.getName())
                .likeIfPresent(ErpEngQuotaDO::getCategory, reqVO.getCategory())
                .likeIfPresent(ErpEngQuotaDO::getSpec, reqVO.getSpec())
                .likeIfPresent(ErpEngQuotaDO::getMaterial, reqVO.getMaterial())
                .eqIfPresent(ErpEngQuotaDO::getStatus, reqVO.getStatus())
                .orderByAsc(ErpEngQuotaDO::getCode)
                .orderByDesc(ErpEngQuotaDO::getId));
    }

    default ErpEngQuotaDO selectByCodeAndSpec(String code, String spec) {
        return selectOne(new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .eq(ErpEngQuotaDO::getCode, code)
                .eq(ErpEngQuotaDO::getSpec, spec));
    }

    /**
     * 启用状态的定额精简列表，供变更/返工选价弹窗检索
     */
    default List<ErpEngQuotaDO> selectSimpleList() {
        return selectList(new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .eq(ErpEngQuotaDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByAsc(ErpEngQuotaDO::getCategory)
                .orderByAsc(ErpEngQuotaDO::getCode)
                .orderByAsc(ErpEngQuotaDO::getId));
    }

    default ErpEngQuotaDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpEngQuotaDO::getId, id);
    }

    default List<ErpEngQuotaDO> selectListByIds(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectBatchIds(ids);
    }

}
