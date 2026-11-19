package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 甲方对账单头 Mapper
 */
@Mapper
public interface ErpFinReconciliationMapper extends BaseMapperX<ErpFinReconciliationDO> {

    /**
     * 已作废状态
     */
    Integer STATUS_VOID = 40;

    default ErpFinReconciliationDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinReconciliationDO::getId, id);
    }

    /**
     * 查询合同下期间完全相等的有效对账单（不含已作废）
     *
     * @param contractId  合同编号
     * @param periodStart 期间开始
     * @param periodEnd   期间结束
     * @return 对账单，可为空
     */
    default ErpFinReconciliationDO selectByContractAndPeriod(Long contractId,
                                                                  LocalDate periodStart, LocalDate periodEnd) {
        return selectOne(new LambdaQueryWrapper<ErpFinReconciliationDO>()
                .eq(ErpFinReconciliationDO::getContractId, contractId)
                .eq(ErpFinReconciliationDO::getPeriodStart, periodStart)
                .eq(ErpFinReconciliationDO::getPeriodEnd, periodEnd)
                .ne(ErpFinReconciliationDO::getStatus, STATUS_VOID));
    }

    default List<ErpFinReconciliationDO> selectListByContractId(Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReconciliationDO>()
                .eq(ErpFinReconciliationDO::getContractId, contractId)
                .orderByDesc(ErpFinReconciliationDO::getPeriodEnd)
                .orderByDesc(ErpFinReconciliationDO::getId));
    }

    /**
     * 查询与指定期间重叠的有效对账单（不含已作废，可排除自身）
     *
     * 重叠条件：existing.period_start <= periodEnd AND existing.period_end >= periodStart。
     *
     * @param contractId  合同编号
     * @param periodStart 期间开始
     * @param periodEnd   期间结束
     * @param excludeId   排除的对账单编号，可为空
     * @return 重叠对账单列表
     */
    default List<ErpFinReconciliationDO> selectListOverlapping(Long contractId,
                                                                    LocalDate periodStart, LocalDate periodEnd,
                                                                    Long excludeId) {
        return selectList(new LambdaQueryWrapper<ErpFinReconciliationDO>()
                .eq(ErpFinReconciliationDO::getContractId, contractId)
                .ne(ErpFinReconciliationDO::getStatus, STATUS_VOID)
                .le(ErpFinReconciliationDO::getPeriodStart, periodEnd)
                .ge(ErpFinReconciliationDO::getPeriodEnd, periodStart)
                .ne(excludeId != null, ErpFinReconciliationDO::getId, excludeId));
    }

}
