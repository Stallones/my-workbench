package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * erp 变更签证明细 Mapper
 */
@Mapper
public interface ErpEngChangeOrderItemMapper extends BaseMapperX<ErpEngChangeOrderItemDO> {

    default List<ErpEngChangeOrderItemDO> selectListByChangeOrderId(Long changeOrderId) {
        return selectList(new LambdaQueryWrapperX<ErpEngChangeOrderItemDO>()
                .eq(ErpEngChangeOrderItemDO::getChangeOrderId, changeOrderId)
                .orderByAsc(ErpEngChangeOrderItemDO::getId));
    }

    default List<ErpEngChangeOrderItemDO> selectListByChangeOrderIds(Collection<Long> changeOrderIds) {
        if (changeOrderIds == null || changeOrderIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngChangeOrderItemDO>()
                .in(ErpEngChangeOrderItemDO::getChangeOrderId, changeOrderIds)
                .orderByAsc(ErpEngChangeOrderItemDO::getChangeOrderId)
                .orderByAsc(ErpEngChangeOrderItemDO::getId));
    }

    default void deleteByChangeOrderId(Long changeOrderId) {
        delete(new LambdaQueryWrapper<ErpEngChangeOrderItemDO>()
                .eq(ErpEngChangeOrderItemDO::getChangeOrderId, changeOrderId));
    }

    /**
     * 统计定额被变更签证明细引用次数（用于定额删除保护）
     */
    default Long selectCountByQuotaId(Long quotaId) {
        return selectCount(ErpEngChangeOrderItemDO::getQuotaId, quotaId);
    }

    /**
     * 统计定额被未作废变更签证单引用的明细行数（用于定额删除与项目/合同锁定保护）
     *
     * @param quotaId 定额编号
     * @return 明细行数
     */
    @Select("SELECT COUNT(1) FROM erp_eng_change_order_item i "
            + "JOIN erp_eng_change_order o ON o.id = i.change_order_id AND o.deleted = 0 "
            + "WHERE i.deleted = 0 AND o.status <> 40 AND i.quota_id = #{quotaId}")
    Long selectCountActiveByQuotaId(@Param("quotaId") Long quotaId);

    @Select("SELECT COUNT(1) FROM erp_eng_change_order_item i "
            + "JOIN erp_eng_change_order o ON o.id = i.change_order_id AND o.deleted = 0 "
            + "WHERE i.deleted = 0 AND o.status <> 40 AND i.pricing_item_id = #{pricingItemId}")
    Long selectCountActiveByPricingItemId(@Param("pricingItemId") Long pricingItemId);

    /**
     * 统计合同清单项被变更签证明细引用次数（用于清单删除保护）
     */
    default Long selectCountByBoqItemId(Long boqItemId) {
        return selectCount(ErpEngChangeOrderItemDO::getBoqItemId, boqItemId);
    }

}
