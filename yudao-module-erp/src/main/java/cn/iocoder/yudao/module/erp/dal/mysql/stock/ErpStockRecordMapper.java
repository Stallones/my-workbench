package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordAggregateDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * ERP 产品库存明细 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpStockRecordMapper extends BaseMapperX<ErpStockRecordDO> {

    default PageResult<ErpStockRecordDO> selectLedgerPage(ErpStockLedgerRecordPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpStockRecordDO>()
                .eqIfPresent(ErpStockRecordDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpStockRecordDO::getBoqItemId, reqVO.getBoqItemId())
                .eqIfPresent(ErpStockRecordDO::getOwnerType, reqVO.getOwnerType())
                .eqIfPresent(ErpStockRecordDO::getWarehouseId, reqVO.getWarehouseId())
                .likeIfPresent(ErpStockRecordDO::getBatchNo, reqVO.getBatchNo())
                .eqIfPresent(ErpStockRecordDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ErpStockRecordDO::getBizType, reqVO.getBizType())
                .betweenIfPresent(ErpStockRecordDO::getBizTime, reqVO.getBizTime())
                .orderByDesc(ErpStockRecordDO::getId));
    }

    default List<ErpStockRecordDO> selectListForReverse(Integer bizType, Long bizId, Integer postingVersion) {
        return selectList(new LambdaQueryWrapperX<ErpStockRecordDO>()
                .eq(ErpStockRecordDO::getBizType, bizType)
                .eq(ErpStockRecordDO::getBizId, bizId)
                .eq(ErpStockRecordDO::getPostingVersion, postingVersion)
                .gt(ErpStockRecordDO::getBatchItemId, 0L)
                .orderByAsc(ErpStockRecordDO::getId));
    }

    default List<ErpStockRecordDO> selectListByBizItem(Long bizId, Long bizItemId) {
        return selectList(new LambdaQueryWrapperX<ErpStockRecordDO>()
                .eq(ErpStockRecordDO::getBizId, bizId)
                .eq(ErpStockRecordDO::getBizItemId, bizItemId)
                .gt(ErpStockRecordDO::getBatchItemId, 0L)
                .orderByAsc(ErpStockRecordDO::getId));
    }

    default long selectCountByBizKey(Integer bizType, Long bizId, Long bizItemId, Long batchItemId,
                                    Integer postingVersion) {
        return selectCount(new LambdaQueryWrapperX<ErpStockRecordDO>()
                .eq(ErpStockRecordDO::getBizType, bizType)
                .eq(ErpStockRecordDO::getBizId, bizId)
                .eq(ErpStockRecordDO::getBizItemId, bizItemId)
                .eq(ErpStockRecordDO::getBatchItemId, batchItemId)
                .eq(ErpStockRecordDO::getPostingVersion, postingVersion));
    }

    /**
     * 单物料对账聚合：入库净额 70/90/71/91、退库净额 80/110/81/111、消耗净额 100/104/130 与反向。
     */
    @Select("SELECT "
            + "COALESCE(SUM(CASE WHEN biz_type IN (70, 90, 71, 91) THEN count ELSE 0 END), 0) AS total_in_count, "
            + "COALESCE(-SUM(CASE WHEN biz_type IN (80, 110, 81, 111) THEN count ELSE 0 END), 0) AS total_return_count, "
            + "COALESCE(-SUM(CASE WHEN biz_type IN (100, 104, 130, 101, 105, 131) THEN count ELSE 0 END), 0) AS total_consume_count "
            + "FROM erp_stock_record WHERE deleted = 0 "
            + "AND project_id = #{projectId} AND warehouse_id = #{warehouseId} "
            + "AND owner_type = #{ownerType} AND boq_item_id = #{boqItemId}")
    ErpStockRecordAggregateDO selectAggregate(@Param("projectId") Long projectId,
                                              @Param("warehouseId") Long warehouseId,
                                              @Param("ownerType") String ownerType,
                                              @Param("boqItemId") Long boqItemId);

}