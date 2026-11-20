package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import org.apache.ibatis.annotations.Mapper;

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

}