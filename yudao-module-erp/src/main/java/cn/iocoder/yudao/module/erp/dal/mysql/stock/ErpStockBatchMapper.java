package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * ERP 库存批次 Mapper
 */
@Mapper
public interface ErpStockBatchMapper extends BaseMapperX<ErpStockBatchDO> {

    default PageResult<ErpStockBatchDO> selectPage(ErpStockBatchPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpStockBatchDO> query = new LambdaQueryWrapperX<ErpStockBatchDO>()
                .likeIfPresent(ErpStockBatchDO::getBatchNo, reqVO.getBatchNo())
                .eqIfPresent(ErpStockBatchDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpStockBatchDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpStockBatchDO::getOwnerType, reqVO.getOwnerType())
                .eqIfPresent(ErpStockBatchDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ErpStockBatchDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpStockBatchDO::getArrivalDate, reqVO.getArrivalDate());
        Long effectiveItemId = reqVO.getItemId() != null ? reqVO.getItemId() : reqVO.getBoqItemId();
        String itemSource = reqVO.getItemSource();
        if (effectiveItemId != null) {
            if (itemSource != null && !itemSource.isBlank()) {
                if (Boolean.TRUE.equals(reqVO.getOnlyPositive())) {
                    query.exists("SELECT 1 FROM erp_stock_batch_item i "
                                    + "WHERE i.batch_id = erp_stock_batch.id AND i.deleted = 0 "
                                    + "AND i.item_source = {0} AND i.item_id = {1} AND i.remain_count > 0",
                            itemSource, effectiveItemId);
                } else {
                    query.exists("SELECT 1 FROM erp_stock_batch_item i "
                                    + "WHERE i.batch_id = erp_stock_batch.id AND i.deleted = 0 "
                                    + "AND i.item_source = {0} AND i.item_id = {1}",
                            itemSource, effectiveItemId);
                }
            } else if (Boolean.TRUE.equals(reqVO.getOnlyPositive())) {
                query.exists("SELECT 1 FROM erp_stock_batch_item i "
                                + "WHERE i.batch_id = erp_stock_batch.id AND i.deleted = 0 "
                                + "AND i.item_id = {0} AND i.remain_count > 0",
                        effectiveItemId);
            } else {
                query.exists("SELECT 1 FROM erp_stock_batch_item i "
                                + "WHERE i.batch_id = erp_stock_batch.id AND i.deleted = 0 AND i.item_id = {0}",
                        effectiveItemId);
            }
        } else if (Boolean.TRUE.equals(reqVO.getOnlyPositive())) {
            query.exists("SELECT 1 FROM erp_stock_batch_item i "
                    + "WHERE i.batch_id = erp_stock_batch.id AND i.deleted = 0 AND i.remain_count > 0");
        }
        if (Boolean.TRUE.equals(reqVO.getFifoOrder())) {
            query.orderByAsc(ErpStockBatchDO::getArrivalDate)
                    .orderByAsc(ErpStockBatchDO::getId);
        } else {
            query.orderByDesc(ErpStockBatchDO::getId);
        }
        return selectPage(reqVO, query);
    }

    default ErpStockBatchDO selectByBatchNo(String batchNo) {
        return selectOne(ErpStockBatchDO::getBatchNo, batchNo);
    }

    default ErpStockBatchDO selectActiveBySource(String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapperX<ErpStockBatchDO>()
                .eq(ErpStockBatchDO::getSourceType, sourceType)
                .eq(ErpStockBatchDO::getSourceId, sourceId)
                .eq(ErpStockBatchDO::getStatus, 20));
    }

    default ErpStockBatchDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpStockBatchDO::getId, id);
    }

}
