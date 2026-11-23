package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 报销单关联采购入库 Mapper
 */
@Mapper
public interface ErpFinReimbursePurchaseInMapper extends BaseMapperX<ErpFinReimbursePurchaseInDO> {

    default List<ErpFinReimbursePurchaseInDO> selectListByReimburseId(Long reimburseId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReimbursePurchaseInDO>()
                .eq(ErpFinReimbursePurchaseInDO::getReimburseId, reimburseId)
                .orderByAsc(ErpFinReimbursePurchaseInDO::getId));
    }

    default List<ErpFinReimbursePurchaseInDO> selectListByReimburseIds(Collection<Long> reimburseIds) {
        if (CollUtil.isEmpty(reimburseIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinReimbursePurchaseInDO>()
                .in(ErpFinReimbursePurchaseInDO::getReimburseId, reimburseIds)
                .orderByAsc(ErpFinReimbursePurchaseInDO::getId));
    }

    default List<ErpFinReimbursePurchaseInDO> selectListAll() {
        return selectList();
    }

    default List<ErpFinReimbursePurchaseInDO> selectListByPurchaseInId(Long purchaseInId) {
        return selectList(ErpFinReimbursePurchaseInDO::getPurchaseInId, purchaseInId);
    }

    default void deleteByReimburseId(Long reimburseId) {
        delete(new LambdaQueryWrapper<ErpFinReimbursePurchaseInDO>()
                .eq(ErpFinReimbursePurchaseInDO::getReimburseId, reimburseId));
    }

}
