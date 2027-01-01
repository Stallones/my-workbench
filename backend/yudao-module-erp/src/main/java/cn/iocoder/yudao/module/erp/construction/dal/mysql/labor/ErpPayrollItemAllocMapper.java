package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemAllocDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 工资明细项目拆解 Mapper
 */
@Mapper
public interface ErpPayrollItemAllocMapper extends BaseMapperX<ErpPayrollItemAllocDO> {

    default List<ErpPayrollItemAllocDO> selectListByPayrollId(Long payrollId) {
        return selectList(new LambdaQueryWrapperX<ErpPayrollItemAllocDO>()
                .eq(ErpPayrollItemAllocDO::getPayrollId, payrollId)
                .orderByAsc(ErpPayrollItemAllocDO::getId));
    }

    default List<ErpPayrollItemAllocDO> selectListByPayrollIds(Collection<Long> payrollIds) {
        if (CollUtil.isEmpty(payrollIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpPayrollItemAllocDO>()
                .in(ErpPayrollItemAllocDO::getPayrollId, payrollIds)
                .orderByAsc(ErpPayrollItemAllocDO::getId));
    }

    default List<ErpPayrollItemAllocDO> selectListByPayrollItemId(Long payrollItemId) {
        return selectList(new LambdaQueryWrapperX<ErpPayrollItemAllocDO>()
                .eq(ErpPayrollItemAllocDO::getPayrollItemId, payrollItemId)
                .orderByAsc(ErpPayrollItemAllocDO::getId));
    }

    default ErpPayrollItemAllocDO selectOneByKey(Long payrollItemId, Long projectId, String sourceKind) {
        List<ErpPayrollItemAllocDO> list = selectList(new LambdaQueryWrapperX<ErpPayrollItemAllocDO>()
                .eq(ErpPayrollItemAllocDO::getPayrollItemId, payrollItemId)
                .eq(ErpPayrollItemAllocDO::getProjectId, projectId)
                .eq(ErpPayrollItemAllocDO::getSourceKind, sourceKind)
                .orderByAsc(ErpPayrollItemAllocDO::getId));
        return list.isEmpty() ? null : list.get(0);
    }

    default void deleteByPayrollId(Long payrollId) {
        delete(new LambdaQueryWrapper<ErpPayrollItemAllocDO>()
                .eq(ErpPayrollItemAllocDO::getPayrollId, payrollId));
    }

    default void deleteByPayrollItemId(Long payrollItemId) {
        delete(new LambdaQueryWrapper<ErpPayrollItemAllocDO>()
                .eq(ErpPayrollItemAllocDO::getPayrollItemId, payrollItemId));
    }

}
