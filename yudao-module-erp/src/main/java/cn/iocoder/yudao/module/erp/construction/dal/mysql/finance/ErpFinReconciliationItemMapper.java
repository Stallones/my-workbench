package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 甲方对账明细 Mapper
 */
@Mapper
public interface ErpFinReconciliationItemMapper extends BaseMapperX<ErpFinReconciliationItemDO> {

    default ErpFinReconciliationItemDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReconciliationItemDO::getId, id);
    }

    default List<ErpFinReconciliationItemDO> selectListByReconciliationId(Long reconciliationId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReconciliationItemDO>()
                .eq(ErpFinReconciliationItemDO::getReconciliationId, reconciliationId)
                .orderByAsc(ErpFinReconciliationItemDO::getDirection)
                .orderByAsc(ErpFinReconciliationItemDO::getId));
    }

    /**
     * 逻辑删除对账单下的全部明细，供草稿重新生成使用
     *
     * @param reconciliationId 对账单编号
     */
    default void deleteByReconciliationId(Long reconciliationId) {
        delete(new LambdaQueryWrapper<ErpFinReconciliationItemDO>()
                .eq(ErpFinReconciliationItemDO::getReconciliationId, reconciliationId));
    }

}
