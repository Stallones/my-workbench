package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 收款核销明细 Mapper
 */
@Mapper
public interface ErpFinReceiptAllocationMapper extends BaseMapperX<ErpFinReceiptAllocationDO> {

    /**
     * 正常分配状态
     */
    Integer STATUS_NORMAL = 0;

    default ErpFinReceiptAllocationDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReceiptAllocationDO::getId, id);
    }

    default List<ErpFinReceiptAllocationDO> selectListByReceiptId(Long receiptId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                .eq(ErpFinReceiptAllocationDO::getReceiptId, receiptId)
                .orderByAsc(ErpFinReceiptAllocationDO::getId));
    }

    default List<ErpFinReceiptAllocationDO> selectListByReceivableId(Long receivableId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                .eq(ErpFinReceiptAllocationDO::getReceivableId, receivableId)
                .orderByAsc(ErpFinReceiptAllocationDO::getId));
    }

    default List<ErpFinReceiptAllocationDO> selectListActiveByReceiptIds(Collection<Long> receiptIds) {
        if (CollUtil.isEmpty(receiptIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                .in(ErpFinReceiptAllocationDO::getReceiptId, receiptIds)
                .eq(ErpFinReceiptAllocationDO::getStatus, STATUS_NORMAL)
                .orderByAsc(ErpFinReceiptAllocationDO::getId));
    }

    /**
     * 统计应收下的正常分配数量
     *
     * @param receivableId 应收编号
     * @return 数量
     */
    default Long selectCountActiveByReceivableId(Long receivableId) {
        return selectCount(new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                .eq(ErpFinReceiptAllocationDO::getReceivableId, receivableId)
                .eq(ErpFinReceiptAllocationDO::getStatus, STATUS_NORMAL));
    }

    /**
     * 逻辑删除收款下的全部分配，供草稿整体替换使用
     *
     * @param receiptId 收款编号
     */
    default void deleteByReceiptId(Long receiptId) {
        delete(new LambdaQueryWrapperX<ErpFinReceiptAllocationDO>()
                .eq(ErpFinReceiptAllocationDO::getReceiptId, receiptId));
    }

}
