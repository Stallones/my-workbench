package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 月度计量单头 Mapper
 */
@Mapper
public interface ErpFinMeasurementMapper extends BaseMapperX<ErpFinMeasurementDO> {

    default ErpFinMeasurementDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinMeasurementDO::getId, id);
    }

    /**
     * 查询同一合同+期间的有效计量单（不含已作废）
     *
     * @param contractId 合同编号
     * @param periodYm   期间
     * @return 计量单，可为空
     */
    default ErpFinMeasurementDO selectByContractAndPeriod(Long contractId, String periodYm) {
        return selectOne(new LambdaQueryWrapper<ErpFinMeasurementDO>()
                .eq(ErpFinMeasurementDO::getContractId, contractId)
                .eq(ErpFinMeasurementDO::getPeriodYm, periodYm)
                .ne(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.VOID.getStatus()));
    }

    default List<ErpFinMeasurementDO> selectListByReceivableId(Long receivableId) {
        return selectList(ErpFinMeasurementDO::getReceivableId, receivableId);
    }

    default List<ErpFinMeasurementDO> selectListByContractId(Long contractId) {
        return selectList(new LambdaQueryWrapper<ErpFinMeasurementDO>()
                .eq(ErpFinMeasurementDO::getContractId, contractId)
                .orderByDesc(ErpFinMeasurementDO::getPeriodYm)
                .orderByDesc(ErpFinMeasurementDO::getId));
    }

}
