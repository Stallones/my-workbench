package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 工资明细 Mapper
 */
@Mapper
public interface ErpPayrollItemMapper extends BaseMapperX<ErpPayrollItemDO> {

    default List<ErpPayrollItemDO> selectListByPayrollId(Long payrollId) {
        return selectList(new LambdaQueryWrapperX<ErpPayrollItemDO>()
                .eq(ErpPayrollItemDO::getPayrollId, payrollId)
                .orderByAsc(ErpPayrollItemDO::getId));
    }

    /**
     * 逻辑删除指定工资单的全部明细
     *
     * @param payrollId 工资单编号
     */
    default void deleteByPayrollId(Long payrollId) {
        delete(new LambdaQueryWrapper<ErpPayrollItemDO>()
                .eq(ErpPayrollItemDO::getPayrollId, payrollId));
    }

    /**
     * 查询合并工资单下某工人的唯一汇总明细（project_id IS NULL）
     *
     * @param payrollId 工资单编号
     * @param workerId  工人编号
     * @return 工资明细，不存在返回 null
     */
    default ErpPayrollItemDO selectByPayrollIdAndWorkerId(Long payrollId, Long workerId) {
        List<ErpPayrollItemDO> list = selectList(new LambdaQueryWrapperX<ErpPayrollItemDO>()
                .eq(ErpPayrollItemDO::getPayrollId, payrollId)
                .eq(ErpPayrollItemDO::getWorkerId, workerId)
                .isNull(ErpPayrollItemDO::getProjectId)
                .orderByAsc(ErpPayrollItemDO::getId));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 查询工资单下「工人 × 项目」明细，用于记工确认归集/作废回退（兼容历史旧单）
     *
     * @param payrollId 工资单编号
     * @param workerId  工人编号
     * @param projectId 项目编号
     * @return 工资明细，不存在返回 null
     */
    default ErpPayrollItemDO selectByPayrollIdAndWorkerIdAndProjectId(Long payrollId,
                                                                       Long workerId, Long projectId) {
        List<ErpPayrollItemDO> list = selectList(new LambdaQueryWrapperX<ErpPayrollItemDO>()
                .eq(ErpPayrollItemDO::getPayrollId, payrollId)
                .eq(ErpPayrollItemDO::getWorkerId, workerId)
                .eq(ErpPayrollItemDO::getProjectId, projectId)
                .orderByAsc(ErpPayrollItemDO::getId));
        return list.isEmpty() ? null : list.get(0);
    }

}
