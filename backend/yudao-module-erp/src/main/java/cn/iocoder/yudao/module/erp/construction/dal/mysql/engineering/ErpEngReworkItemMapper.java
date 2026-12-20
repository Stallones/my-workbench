package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * erp 返工明细 Mapper
 */
@Mapper
public interface ErpEngReworkItemMapper extends BaseMapperX<ErpEngReworkItemDO> {

    default List<ErpEngReworkItemDO> selectListByReworkId(Long reworkId) {
        return selectList(new LambdaQueryWrapperX<ErpEngReworkItemDO>()
                .eq(ErpEngReworkItemDO::getReworkId, reworkId)
                .orderByAsc(ErpEngReworkItemDO::getId));
    }

    default List<ErpEngReworkItemDO> selectListByReworkIds(Collection<Long> reworkIds) {
        if (reworkIds == null || reworkIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngReworkItemDO>()
                .in(ErpEngReworkItemDO::getReworkId, reworkIds)
                .orderByAsc(ErpEngReworkItemDO::getReworkId)
                .orderByAsc(ErpEngReworkItemDO::getId));
    }

    default void deleteByReworkId(Long reworkId) {
        delete(new LambdaQueryWrapper<ErpEngReworkItemDO>()
                .eq(ErpEngReworkItemDO::getReworkId, reworkId));
    }

    @Select("SELECT COUNT(1) FROM erp_eng_rework_item i "
            + "JOIN erp_eng_rework r ON r.id = i.rework_id AND r.deleted = 0 "
            + "WHERE i.deleted = 0 AND r.status <> 40 AND i.pricing_item_id = #{pricingItemId}")
    Long selectCountActiveByPricingItemId(@Param("pricingItemId") Long pricingItemId);

}
