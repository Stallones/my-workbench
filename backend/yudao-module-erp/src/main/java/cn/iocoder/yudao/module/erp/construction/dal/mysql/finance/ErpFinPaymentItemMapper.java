package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 付款明细 Mapper
 */
@Mapper
public interface ErpFinPaymentItemMapper extends BaseMapperX<ErpFinPaymentItemDO> {

    /**
     * 付款明细状态：待处理
     */
    Integer STATUS_PENDING = 0;
    /**
     * 付款明细状态：成功
     */
    Integer STATUS_SUCCESS = 10;
    /**
     * 付款明细状态：失败
     */
    Integer STATUS_FAILED = 20;

    default List<ErpFinPaymentItemDO> selectListByPaymentId(Long paymentId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getPaymentId, paymentId)
                .orderByAsc(ErpFinPaymentItemDO::getId));
    }

    /**
     * 查询指定付款单下已成功的明细，用于资金台账按成功金额汇总
     *
     * @param paymentIds 付款单编号集合
     * @return 成功明细列表
     */
    default List<ErpFinPaymentItemDO> selectListSuccessByPaymentIds(Collection<Long> paymentIds) {
        if (CollUtil.isEmpty(paymentIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                .eq(ErpFinPaymentItemDO::getStatus, STATUS_SUCCESS));
    }

    /**
     * 逻辑删除指定付款单的全部明细
     *
     * @param paymentId 付款单编号
     */
    default void deleteByPaymentId(Long paymentId) {
        delete(new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getPaymentId, paymentId));
    }

    default List<ErpFinPaymentItemDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getBizType, bizType)
                .eq(ErpFinPaymentItemDO::getBizId, bizId)
                .orderByAsc(ErpFinPaymentItemDO::getId));
    }

    default List<ErpFinPaymentItemDO> selectListByPaymentIds(Collection<Long> paymentIds) {
        if (CollUtil.isEmpty(paymentIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                .orderByAsc(ErpFinPaymentItemDO::getId));
    }

    default List<ErpFinPaymentItemDO> selectListByBizIds(String bizType, Collection<Long> bizIds) {
        if (StrUtil.isBlank(bizType) || CollUtil.isEmpty(bizIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getBizType, bizType)
                .in(ErpFinPaymentItemDO::getBizId, bizIds)
                .orderByAsc(ErpFinPaymentItemDO::getId));
    }

    /**
     * 重发前将失败明细重置为待处理
     *
     * @param paymentId 付款单编号
     * @return 更新行数
     */
    default int resetFailedItems(Long paymentId) {
        return update(null, new LambdaUpdateWrapper<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getPaymentId, paymentId)
                .eq(ErpFinPaymentItemDO::getStatus, STATUS_FAILED)
                .set(ErpFinPaymentItemDO::getStatus, STATUS_PENDING)
                .set(ErpFinPaymentItemDO::getFailReason, null));
    }

}
