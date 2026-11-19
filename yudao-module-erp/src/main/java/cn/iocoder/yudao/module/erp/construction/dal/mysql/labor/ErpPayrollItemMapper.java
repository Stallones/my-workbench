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

}
