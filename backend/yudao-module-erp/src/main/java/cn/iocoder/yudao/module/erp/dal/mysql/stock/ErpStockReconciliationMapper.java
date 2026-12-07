package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/**
 * 库存对账 Mapper
 *
 * 依赖 V28 视图：v_erp_stock_reconciliation / v_erp_consumption_reconciliation /
 * v_erp_stock_record_duplicate。
 */
@Mapper
public interface ErpStockReconciliationMapper {

    @Select("SELECT * FROM v_erp_stock_reconciliation ORDER BY project_id, item_source, item_id, owner_type")
    List<Map<String, Object>> selectStockDiff();

    @Select("SELECT * FROM v_erp_consumption_reconciliation ORDER BY consumption_id")
    List<Map<String, Object>> selectConsumptionDiff();

    @Select("SELECT * FROM v_erp_stock_record_duplicate ORDER BY biz_id, biz_item_id, batch_item_id")
    List<Map<String, Object>> selectRecordDuplicates();

    /**
     * 按有效批次余量重建 erp_stock 聚合投影；仅用于对账差异修复。
     */
    @Update("UPDATE erp_stock s SET count = COALESCE(("
            + "SELECT SUM(i.remain_count) FROM erp_stock_batch_item i "
            + "JOIN erp_stock_batch b ON b.id = i.batch_id "
            + "WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20 "
            + "AND i.item_source = s.item_source AND i.item_id = s.item_id "
            + "AND b.warehouse_id = s.warehouse_id AND b.owner_type = s.owner_type), 0), "
            + "update_time = CURRENT_TIMESTAMP "
            + "WHERE s.deleted = 0 AND s.item_id IS NOT NULL")
    int rebuildStockProjection();

}
