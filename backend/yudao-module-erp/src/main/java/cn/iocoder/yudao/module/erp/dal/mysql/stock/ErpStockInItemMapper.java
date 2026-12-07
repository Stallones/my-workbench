package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * ERP 其它入库单项 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpStockInItemMapper extends BaseMapperX<ErpStockInItemDO> {

    default List<ErpStockInItemDO> selectListByInId(Long inId) {
        return selectList(ErpStockInItemDO::getInId, inId);
    }

    default List<ErpStockInItemDO> selectListByInIds(Collection<Long> inIds) {
        return selectList(ErpStockInItemDO::getInId, inIds);
    }

    default int deleteByInId(Long inId) {
        return delete(ErpStockInItemDO::getInId, inId);
    }

    /**
     * 统计清单项被甲供入库明细引用的次数（含草稿单据，用于清单删除/变更保护）
     */
    default Long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpStockInItemDO::getBoqItemId, boqItemId);
    }

    default Long selectCountByPricingItemId(Long pricingItemId) {
        return selectCount(ErpStockInItemDO::getPricingItemId, pricingItemId);
    }

    /**
     * 按计价清单项汇总本项目已审核甲供入库累计数量
     */
    @Select("SELECT i.pricing_item_id AS pricing_item_id, COALESCE(SUM(i.count), 0) AS total_count "
            + "FROM erp_stock_in_item i "
            + "INNER JOIN erp_stock_in h ON h.id = i.in_id "
            + "WHERE i.deleted = 0 AND h.deleted = 0 "
            + "  AND h.project_id = #{projectId} "
            + "  AND h.scene = 'OWNER_SUPPLIED' "
            + "  AND h.status = 20 "
            + "  AND i.pricing_item_id IS NOT NULL "
            + "GROUP BY i.pricing_item_id")
    List<PricingCountStat> selectApprovedOwnerSuppliedInTotalsByPricing(@Param("projectId") Long projectId);

    @Data
    class PricingCountStat {
        private Long pricingItemId;
        private BigDecimal totalCount;
    }

    /**
     * 按清单项汇总本项目已审核甲供入库累计数量
     */
    @Select("SELECT i.boq_item_id AS boq_item_id, COALESCE(SUM(i.count), 0) AS total_count "
            + "FROM erp_stock_in_item i "
            + "INNER JOIN erp_stock_in h ON h.id = i.in_id "
            + "WHERE i.deleted = 0 AND h.deleted = 0 "
            + "  AND h.project_id = #{projectId} "
            + "  AND h.scene = 'OWNER_SUPPLIED' "
            + "  AND h.status = 20 "
            + "  AND i.boq_item_id IS NOT NULL "
            + "GROUP BY i.boq_item_id")
    List<BoqCountStat> selectApprovedOwnerSuppliedInTotals(@Param("projectId") Long projectId);

    /**
     * 清单项入库数量统计
     */
    @Data
    class BoqCountStat {
        private Long boqItemId;
        private BigDecimal totalCount;
    }

}