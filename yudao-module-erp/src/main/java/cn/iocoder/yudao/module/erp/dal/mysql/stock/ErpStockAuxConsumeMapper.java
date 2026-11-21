package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumePageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ErpStockAuxConsumeMapper extends BaseMapperX<ErpStockAuxConsumeDO> {

    default PageResult<ErpStockAuxConsumeDO> selectPage(ErpStockAuxConsumePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpStockAuxConsumeDO>()
                .eqIfPresent(ErpStockAuxConsumeDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpStockAuxConsumeDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpStockAuxConsumeDO::getOpType, reqVO.getOpType())
                .eqIfPresent(ErpStockAuxConsumeDO::getStatus, reqVO.getStatus())
                .likeIfPresent(ErpStockAuxConsumeDO::getNo, reqVO.getNo())
                .betweenIfPresent(ErpStockAuxConsumeDO::getBizDate, reqVO.getBizDate())
                .orderByDesc(ErpStockAuxConsumeDO::getId));
    }

    default ErpStockAuxConsumeDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpStockAuxConsumeDO::getId, id);
    }

    default ErpStockAuxConsumeDO selectByNo(String no) {
        return selectOne(ErpStockAuxConsumeDO::getNo, no);
    }

}
