package cn.iocoder.yudao.module.erp.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * ERP 采购清单 Mapper
 */
@Mapper
public interface ErpPurchaseCatalogMapper extends BaseMapperX<ErpPurchaseCatalogDO> {

    default PageResult<ErpPurchaseCatalogDO> selectPage(ErpPurchaseCatalogPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpPurchaseCatalogDO>()
                .likeIfPresent(ErpPurchaseCatalogDO::getCode, reqVO.getCode())
                .eqIfPresent(ErpPurchaseCatalogDO::getCategory, reqVO.getCategory())
                .likeIfPresent(ErpPurchaseCatalogDO::getName, reqVO.getName())
                .likeIfPresent(ErpPurchaseCatalogDO::getSpec, reqVO.getSpec())
                .eqIfPresent(ErpPurchaseCatalogDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(ErpPurchaseCatalogDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpPurchaseCatalogDO::getId));
    }

    default ErpPurchaseCatalogDO selectBySupplierIdAndNameAndSpecAndUnit(Long supplierId,
                                                                         String name, String spec, String unit) {
        return selectOne(new LambdaQueryWrapperX<ErpPurchaseCatalogDO>()
                .eq(ErpPurchaseCatalogDO::getSupplierId, supplierId)
                .eq(ErpPurchaseCatalogDO::getName, name)
                .eq(ErpPurchaseCatalogDO::getSpec, spec)
                .eq(ErpPurchaseCatalogDO::getUnit, unit)
                .last("LIMIT 1"));
    }

    default List<ErpPurchaseCatalogDO> selectListBySupplierId(Long supplierId, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpPurchaseCatalogDO>()
                .eq(ErpPurchaseCatalogDO::getSupplierId, supplierId)
                .eqIfPresent(ErpPurchaseCatalogDO::getStatus, status)
                .orderByDesc(ErpPurchaseCatalogDO::getLastPurchaseDate)
                .orderByDesc(ErpPurchaseCatalogDO::getId));
    }

    default List<ErpPurchaseCatalogDO> selectSimpleList(Long supplierId, String keyword, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpPurchaseCatalogDO>()
                .eqIfPresent(ErpPurchaseCatalogDO::getSupplierId, supplierId)
                .eqIfPresent(ErpPurchaseCatalogDO::getStatus, status)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(ErpPurchaseCatalogDO::getName, keyword)
                        .or().like(ErpPurchaseCatalogDO::getSpec, keyword)
                        .or().like(ErpPurchaseCatalogDO::getCode, keyword))
                .orderByDesc(ErpPurchaseCatalogDO::getLastPurchaseDate)
                .orderByDesc(ErpPurchaseCatalogDO::getId));
    }

    default ErpPurchaseCatalogDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpPurchaseCatalogDO::getId, id);
    }

    default List<ErpPurchaseCatalogDO> selectListByIds(Collection<Long> ids) {
        return selectByIds(ids);
    }

    default List<ErpPurchaseCatalogDO> selectListByKeyword(String keyword) {
        String trimmed = keyword != null ? keyword.trim() : null;
        return selectList(new LambdaQueryWrapperX<ErpPurchaseCatalogDO>()
                .and(trimmed != null && !trimmed.isEmpty(), w -> w
                        .like(ErpPurchaseCatalogDO::getCode, trimmed)
                        .or().like(ErpPurchaseCatalogDO::getName, trimmed)
                        .or().like(ErpPurchaseCatalogDO::getSpec, trimmed))
                .select(ErpPurchaseCatalogDO::getId));
    }

}
