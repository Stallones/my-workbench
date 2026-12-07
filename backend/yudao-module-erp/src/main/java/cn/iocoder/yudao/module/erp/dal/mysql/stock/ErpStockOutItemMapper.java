package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * ERP 其它出库单项 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpStockOutItemMapper extends BaseMapperX<ErpStockOutItemDO> {

    default List<ErpStockOutItemDO> selectListByOutId(Long outId) {
        return selectList(ErpStockOutItemDO::getOutId, outId);
    }

    default List<ErpStockOutItemDO> selectListByOutIds(Collection<Long> outIds) {
        return selectList(ErpStockOutItemDO::getOutId, outIds);
    }

    default int deleteByOutId(Long outId) {
        return delete(ErpStockOutItemDO::getOutId, outId);
    }

    /**
     * 统计清单项被甲供退回/领用等出库明细引用的次数（含草稿单据，用于清单删除/变更保护）
     */
    default Long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpStockOutItemDO::getBoqItemId, boqItemId);
    }

    default Long selectCountByPricingItemId(Long pricingItemId) {
        return selectCount(ErpStockOutItemDO::getPricingItemId, pricingItemId);
    }

}