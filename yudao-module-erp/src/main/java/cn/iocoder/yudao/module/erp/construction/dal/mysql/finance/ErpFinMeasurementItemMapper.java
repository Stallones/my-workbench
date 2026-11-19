package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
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
     * 统计 BOQ 行在「已审定」计量单中的累计审定数量
     *
     * @param boqItemId BOQ 清单项编号
     * @return 累计审定数量
     */
    @Select("SELECT COALESCE(SUM(i.approved_quantity), 0) FROM erp_fin_measurement_item i "
            + "JOIN erp_fin_measurement m ON m.id = i.measurement_id "
            + "WHERE i.deleted = 0 AND i.boq_item_id = #{boqItemId} "
            + "AND m.deleted = 0 AND m.status = 20")
    BigDecimal sumApprovedQuantityByBoqItemId(@Param("boqItemId") Long boqItemId);

    /**
     * 统计 BOQ 行被未作废计量单引用的明细行数（含审定量为 0 的行）
     *
     * @param boqItemId BOQ 清单项编号
     * @return 明细行数
     */
    @Select("SELECT COUNT(1) FROM erp_fin_measurement_item i "
            + "JOIN erp_fin_measurement m ON m.id = i.measurement_id AND m.deleted = 0 "
            + "WHERE i.deleted = 0 AND m.status <> 40 AND i.boq_item_id = #{boqItemId}")
    Long selectCountActiveByBoqItemId(@Param("boqItemId") Long boqItemId);

}
