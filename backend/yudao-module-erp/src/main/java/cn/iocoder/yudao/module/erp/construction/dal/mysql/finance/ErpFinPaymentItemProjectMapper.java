package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 付款明细项目分摊 Mapper
 */
@Mapper
public interface ErpFinPaymentItemProjectMapper extends BaseMapperX<ErpFinPaymentItemProjectDO> {

    default List<ErpFinPaymentItemProjectDO> selectListByPaymentId(Long paymentId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemProjectDO>()
                .eq(ErpFinPaymentItemProjectDO::getPaymentId, paymentId)
                .orderByAsc(ErpFinPaymentItemProjectDO::getId));
    }

    default List<ErpFinPaymentItemProjectDO> selectListByPaymentItemId(Long paymentItemId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemProjectDO>()
                .eq(ErpFinPaymentItemProjectDO::getPaymentItemId, paymentItemId)
                .orderByAsc(ErpFinPaymentItemProjectDO::getId));
    }

    default List<ErpFinPaymentItemProjectDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentItemProjectDO>()
                .eq(ErpFinPaymentItemProjectDO::getProjectId, projectId)
                .orderByAsc(ErpFinPaymentItemProjectDO::getId));
    }

    /**
     * 逻辑删除指定付款单的全部项目分摊
     *
     * @param paymentId 付款单编号
     */
    default void deleteByPaymentId(Long paymentId) {
        delete(new LambdaQueryWrapper<ErpFinPaymentItemProjectDO>()
                .eq(ErpFinPaymentItemProjectDO::getPaymentId, paymentId));
    }

    /**
     * 逻辑删除指定付款明细的全部项目分摊（失败标记/重发时先清后建，保证幂等）
     *
     * @param paymentItemId 付款明细编号
     */
    default void deleteByPaymentItemId(Long paymentItemId) {
        delete(new LambdaQueryWrapper<ErpFinPaymentItemProjectDO>()
                .eq(ErpFinPaymentItemProjectDO::getPaymentItemId, paymentItemId));
    }

}
