package cn.iocoder.yudao.module.erp.dal.mysql.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * ERP 采购入库项 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpPurchaseInItemMapper extends BaseMapperX<ErpPurchaseInItemDO> {

    default List<ErpPurchaseInItemDO> selectListByInId(Long inId) {
        return selectList(ErpPurchaseInItemDO::getInId, inId);
    }

    default List<ErpPurchaseInItemDO> selectListByInIds(Collection<Long> inIds) {
        return selectList(ErpPurchaseInItemDO::getInId, inIds);
    }

    default int deleteByInId(Long inId) {
        return delete(ErpPurchaseInItemDO::getInId, inId);
    }

    /**
     * 基于采购订单编号，查询每个采购订单项的入库数量之和
     *
     * @param inIds 入库订单项编号数组
     * @return key：采购订单项编号；value：入库数量之和
     */
    default Map<Long, BigDecimal> selectOrderItemCountSumMapByInIds(Collection<Long> inIds) {
        if (CollUtil.isEmpty(inIds)) {
            return Collections.emptyMap();
        }
        // SQL sum 查询
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ErpPurchaseInItemDO>()
                .select("order_item_id, SUM(count) AS sum_count")
                .groupBy("order_item_id")
                .in("in_id", inIds));
        // 获得数量
        return convertMap(result, obj -> (Long) obj.get("order_item_id"), obj -> (BigDecimal) obj.get("sum_count"));
    }


    default long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpPurchaseInItemDO::getBoqItemId, boqItemId);
    }

    default long selectCountByCatalogId(Long catalogId) {
        return selectCount(ErpPurchaseInItemDO::getCatalogId, catalogId);
    }

    /**
     * 查询截至指定日期（含当日）的采购入库到货明细，用于施工日志材料勾选导入
     */
    @Select("SELECT h.id AS purchase_in_id, h.no AS purchase_in_no, h.arrival_date AS arrival_date, h.in_time AS in_time, "
            + "i.id AS purchase_in_item_id, i.item_code AS item_code, i.item_name AS item_name, i.spec AS spec, i.unit AS unit, "
            + "i.count AS count, i.remark AS remark "
            + "FROM erp_purchase_in_items i "
            + "INNER JOIN erp_purchase_in h ON h.id = i.in_id "
            + "WHERE i.deleted = 0 AND h.deleted = 0 "
            + "  AND h.status IN (10, 20) "
            + "  AND h.project_id = #{projectId} "
            + "  AND COALESCE(h.arrival_date, CAST(h.in_time AS date)) <= #{logDate} "
            + "ORDER BY COALESCE(h.arrival_date, CAST(h.in_time AS date)) DESC, h.id DESC, i.id ASC")
    List<PurchaseArrivalItem> selectPurchaseArrivalItemsUpToDate(@Param("projectId") Long projectId,
                                                                 @Param("logDate") LocalDate logDate);

    @Data
    class PurchaseArrivalItem {
        private Long purchaseInId;
        private String purchaseInNo;
        private LocalDate arrivalDate;
        private LocalDateTime inTime;
        private Long purchaseInItemId;
        private String itemCode;
        private String itemName;
        private String spec;
        private String unit;
        private BigDecimal count;
        private String remark;
    }

}
