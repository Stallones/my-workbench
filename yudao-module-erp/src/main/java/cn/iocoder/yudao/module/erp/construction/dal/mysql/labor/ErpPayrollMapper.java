package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * erp 工资单 Mapper
 */
@Mapper
public interface ErpPayrollMapper extends BaseMapperX<ErpPayrollDO> {

    default PageResult<ErpPayrollDO> selectPage(PayrollPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpPayrollDO>()
                .eqIfPresent(ErpPayrollDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpPayrollDO::getScopeType, reqVO.getScopeType())
                .eqIfPresent(ErpPayrollDO::getScopeId, reqVO.getScopeId())
                .eqIfPresent(ErpPayrollDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpPayrollDO::getId));
    }

    default ErpPayrollDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpPayrollDO::getId, id);
    }

}
