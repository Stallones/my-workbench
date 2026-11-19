package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 合同收付款计划 Mapper
 */
@Mapper
public interface ErpFinPaymentPlanMapper extends BaseMapperX<ErpFinPaymentPlanDO> {

    /**
     * 未执行状态
     */
    Integer STATUS_PENDING = 0;

    default ErpFinPaymentPlanDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinPaymentPlanDO::getId, id);
    }

    default List<ErpFinPaymentPlanDO> selectListByContractId(Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentPlanDO>()
                .eq(ErpFinPaymentPlanDO::getContractId, contractId)
                .orderByAsc(ErpFinPaymentPlanDO::getDueDate)
                .orderByAsc(ErpFinPaymentPlanDO::getSort)
                .orderByAsc(ErpFinPaymentPlanDO::getId));
    }

    /**
     * 查询合同下未执行、指定阶段且到期日不早于指定日期的计划，按到期日/排序/编号升序
     *
     * @param contractId   合同编号
     * @param planStage    计划阶段，为空时不过滤
     * @param dueDateFloor 到期日下限（含）
     * @return 计划列表
     */
    default List<ErpFinPaymentPlanDO> selectListPendingByContractAndStage(
            Long contractId, String planStage, LocalDate dueDateFloor) {
        return selectList(new LambdaQueryWrapperX<ErpFinPaymentPlanDO>()
                .eq(ErpFinPaymentPlanDO::getContractId, contractId)
                .eq(ErpFinPaymentPlanDO::getStatus, STATUS_PENDING)
                .eqIfPresent(ErpFinPaymentPlanDO::getPlanStage, planStage)
                .geIfPresent(ErpFinPaymentPlanDO::getDueDate, dueDateFloor)
                .orderByAsc(ErpFinPaymentPlanDO::getDueDate)
                .orderByAsc(ErpFinPaymentPlanDO::getSort)
                .orderByAsc(ErpFinPaymentPlanDO::getId));
    }

    default List<ErpFinPaymentPlanDO> selectListByContractIdAndStatus(Long contractId, Integer status) {
        return selectList(new LambdaQueryWrapper<ErpFinPaymentPlanDO>()
                .eq(ErpFinPaymentPlanDO::getContractId, contractId)
                .eq(ErpFinPaymentPlanDO::getStatus, status)
                .orderByAsc(ErpFinPaymentPlanDO::getDueDate)
                .orderByAsc(ErpFinPaymentPlanDO::getSort)
                .orderByAsc(ErpFinPaymentPlanDO::getId));
    }

}
