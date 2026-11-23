package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * ERP 库存批次明细 Mapper
 */
@Mapper
public interface ErpStockBatchItemMapper extends BaseMapperX<ErpStockBatchItemDO> {

    default List<ErpStockBatchItemDO> selectListByBatchId(Long batchId) {
        return selectList(ErpStockBatchItemDO::getBatchId, batchId);
    }

    default List<ErpStockBatchItemDO> selectListByBatchIds(Collection<Long> batchIds) {
        if (CollUtil.isEmpty(batchIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpStockBatchItemDO>()
                .in(ErpStockBatchItemDO::getBatchId, batchIds)
                .orderByAsc(ErpStockBatchItemDO::getBatchId)
                .orderByAsc(ErpStockBatchItemDO::getId));
    }

    default ErpStockBatchItemDO selectByBatchIdAndItemKey(Long batchId, String itemSource, Long itemId) {
        return selectOne(ErpStockBatchItemDO::getBatchId, batchId,
                ErpStockBatchItemDO::getItemSource, itemSource,
                ErpStockBatchItemDO::getItemId, itemId);
    }

    default ErpStockBatchItemDO selectByBatchIdAndBoqItemId(Long batchId, Long boqItemId) {
        return selectOne(ErpStockBatchItemDO::getBatchId, batchId,
                ErpStockBatchItemDO::getBoqItemId, boqItemId);
    }

    default long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpStockBatchItemDO::getBoqItemId, boqItemId);
    }

    /**
     * 按 FIFO 锁定可用批次明细；调用方必须在同一事务内。
     * 锁序：批次头 arrival_date,batch.id → 明细 batch_item.id。
     */
    @Select("SELECT i.* FROM erp_stock_batch_item i "
            + "JOIN erp_stock_batch b ON b.id = i.batch_id "
            + "WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20 "
            + "AND i.remain_count > 0 "
            + "AND b.project_id = #{projectId} AND b.warehouse_id = #{warehouseId} "
            + "AND b.owner_type = #{ownerType} AND i.item_source = #{itemSource} AND i.item_id = #{itemId} "
            + "ORDER BY b.arrival_date ASC, b.id ASC, i.id ASC FOR UPDATE")
    List<ErpStockBatchItemDO> selectAvailableForUpdate(@Param("projectId") Long projectId,
                                                       @Param("warehouseId") Long warehouseId,
                                                       @Param("ownerType") String ownerType,
                                                       @Param("itemSource") String itemSource,
                                                       @Param("itemId") Long itemId);

    @Select("SELECT COALESCE(SUM(i.remain_count), 0) FROM erp_stock_batch_item i "
            + "JOIN erp_stock_batch b ON b.id = i.batch_id "
            + "WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20 "
            + "AND b.project_id = #{projectId} AND b.warehouse_id = #{warehouseId} "
            + "AND b.owner_type = #{ownerType} AND i.item_source = #{itemSource} AND i.item_id = #{itemId}")
    BigDecimal selectSumRemainByItem(@Param("projectId") Long projectId,
                                     @Param("warehouseId") Long warehouseId,
                                     @Param("ownerType") String ownerType,
                                     @Param("itemSource") String itemSource,
                                     @Param("itemId") Long itemId);

    /**
     * 当前有效批次剩余估值 = Σ(remain_count × unit_cost_tax_incl)；A 料成本恒 0。
     */
    @Select("SELECT COALESCE(SUM(i.remain_count * i.unit_cost_tax_incl), 0) FROM erp_stock_batch_item i "
            + "JOIN erp_stock_batch b ON b.id = i.batch_id "
            + "WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20 "
            + "AND b.project_id = #{projectId} AND b.warehouse_id = #{warehouseId} "
            + "AND b.owner_type = #{ownerType} AND i.item_source = #{itemSource} AND i.item_id = #{itemId}")
    BigDecimal selectSumRemainValuation(@Param("projectId") Long projectId,
                                        @Param("warehouseId") Long warehouseId,
                                        @Param("ownerType") String ownerType,
                                        @Param("itemSource") String itemSource,
                                        @Param("itemId") Long itemId);

}
