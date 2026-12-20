package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * erp 月度计量明细 Mapper
 */
@Mapper
public interface ErpFinMeasurementItemMapper extends BaseMapperX<ErpFinMeasurementItemDO> {

    default List<ErpFinMeasurementItemDO> selectListByMeasurementId(Long measurementId) {
        return selectList(new LambdaQueryWrapper<ErpFinMeasurementItemDO>()
                .eq(ErpFinMeasurementItemDO::getMeasurementId, measurementId)
                .orderByAsc(ErpFinMeasurementItemDO::getId));
    }

    default List<ErpFinMeasurementItemDO> selectListByMeasurementIdForUpdate(Long measurementId) {
        return selectListForUpdate(new LambdaQueryWrapper<ErpFinMeasurementItemDO>()
                .eq(ErpFinMeasurementItemDO::getMeasurementId, measurementId)
                .orderByAsc(ErpFinMeasurementItemDO::getId));
    }

    /**
     * 逻辑删除计量单下的全部明细，供草稿整体替换使用
     *
     * @param measurementId 计量单编号
     */
    default void deleteByMeasurementId(Long measurementId) {
        delete(new LambdaQueryWrapper<ErpFinMeasurementItemDO>()
                .eq(ErpFinMeasurementItemDO::getMeasurementId, measurementId));
    }

    /**
     * 作废计量单时释放来源单全局防重占用（is_active = 0），保留明细行作为历史
     *
     * @param measurementId 计量单编号
     */
    default void deactivateByMeasurementId(Long measurementId) {
        update(null, new LambdaUpdateWrapper<ErpFinMeasurementItemDO>()
                .eq(ErpFinMeasurementItemDO::getMeasurementId, measurementId)
                .eq(ErpFinMeasurementItemDO::getIsActive, 1)
                .set(ErpFinMeasurementItemDO::getIsActive, 0));
    }

    /**
     * 批量统计已审定计量单中各计价清单项的累计审定数量与金额（供 PricingCatalog 按 scope_type 口径聚合展示）
     */
    @Select("<script>"
            + "SELECT i.pricing_item_id AS pricingItemId, "
            + "       i.work_category AS workCategory, "
            + "       COALESCE(SUM(i.approved_quantity), 0) AS measuredQuantity, "
            + "       COALESCE(SUM(i.approved_amount), 0) AS measuredAmount "
            + "FROM erp_fin_measurement_item i "
            + "JOIN erp_fin_measurement m ON m.id = i.measurement_id "
            + "WHERE i.deleted = 0 AND m.deleted = 0 AND m.status = 20 "
            + "  AND (i.source_doc_type IS NULL OR i.source_doc_type = 'DAILY_MEASURE') "
            + "  AND i.work_category IN ('NEW_INSTALL', 'DEMOLITION') "
            + "  <choose>"
            + "    <when test='pricingItemIds != null and pricingItemIds.size() > 0'>"
            + "      AND i.pricing_item_id IN "
            + "      <foreach collection='pricingItemIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "    </when>"
            + "    <otherwise>AND 1 = 0</otherwise>"
            + "  </choose> "
            + "GROUP BY i.pricing_item_id, i.work_category"
            + "</script>")
    List<PricingMeasuredStatRow> selectApprovedMeasuredStatsByPricingItemIds(
            @Param("pricingItemIds") Collection<Long> pricingItemIds);

    /**
     * 批量统计已审定计量单中装新（NEW_INSTALL）行累计审定数量（供审批锁内防超量校验，含人工行与每日计量行）
     */
    @Select("<script>"
            + "SELECT i.pricing_item_id AS pricingItemId, "
            + "       COALESCE(SUM(i.approved_quantity), 0) AS measuredQuantity "
            + "FROM erp_fin_measurement_item i "
            + "JOIN erp_fin_measurement m ON m.id = i.measurement_id "
            + "WHERE i.deleted = 0 AND m.deleted = 0 AND m.status = 20 "
            + "  AND i.work_category = 'NEW_INSTALL' "
            + "  <choose>"
            + "    <when test='pricingItemIds != null and pricingItemIds.size() > 0'>"
            + "      AND i.pricing_item_id IN "
            + "      <foreach collection='pricingItemIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "    </when>"
            + "    <otherwise>AND 1 = 0</otherwise>"
            + "  </choose> "
            + "GROUP BY i.pricing_item_id"
            + "</script>")
    List<PricingMeasuredStatRow> selectApprovedNewInstallQtyByPricingItemIds(
            @Param("pricingItemIds") Collection<Long> pricingItemIds);

    @Select("SELECT COUNT(1) FROM erp_fin_measurement_item i "
            + "JOIN erp_fin_measurement m ON m.id = i.measurement_id AND m.deleted = 0 "
            + "WHERE i.deleted = 0 AND m.status <> 40 AND i.pricing_item_id = #{pricingItemId}")
    Long selectCountActiveByPricingItemId(@Param("pricingItemId") Long pricingItemId);

    @Data
    class PricingMeasuredStatRow {

        private Long pricingItemId;
        private String workCategory;
        private BigDecimal measuredQuantity;
        private BigDecimal measuredAmount;

    }

}
