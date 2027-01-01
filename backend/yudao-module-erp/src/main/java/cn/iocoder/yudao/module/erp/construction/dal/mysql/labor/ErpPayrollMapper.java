package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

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

    /**
     * 查询指定月份的全部工资单，用于随工资报销审批时判断是否仍有可归集窗口
     *
     * @param periodYm 工资月份，格式 yyyy-MM
     * @return 工资单列表
     */
    default List<ErpPayrollDO> selectListByPeriod(String periodYm) {
        return selectList(new LambdaQueryWrapperX<ErpPayrollDO>()
                .eq(ErpPayrollDO::getPeriodYm, periodYm)
                .orderByAsc(ErpPayrollDO::getId));
    }

    /**
     * 获取 PostgreSQL 事务级咨询锁，串行化同一月份 × 项目的草稿工资单创建
     *
     * @param lockKey 稳定锁键
     */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(hashtext(#{lockKey}))")
    Long lockDraftScope(@Param("lockKey") String lockKey);

    /**
     * 加行锁查询指定月份的公司统一合并草稿工资单（scope_type = ALL, status = DRAFT）
     *
     * @param periodYm 工资月份，格式 yyyy-MM
     * @return 草稿工资单，不存在返回 null
     */
    default ErpPayrollDO selectAllDraftForUpdate(String periodYm) {
        List<ErpPayrollDO> drafts = selectListForUpdate(new LambdaQueryWrapperX<ErpPayrollDO>()
                .eq(ErpPayrollDO::getPeriodYm, periodYm)
                .eq(ErpPayrollDO::getScopeType, PayrollScopeTypeEnum.ALL.getType())
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                .orderByAsc(ErpPayrollDO::getId));
        return drafts.isEmpty() ? null : drafts.get(0);
    }

    /**
     * 加行锁查询「月份 × 项目」草稿工资单（兼容历史旧单）
     *
     * @param periodYm 工资月份，格式 yyyy-MM
     * @param projectId 项目编号
     * @return 草稿工资单，不存在返回 null
     */
    default ErpPayrollDO selectDraftForUpdate(String periodYm, Long projectId) {
        // V52 前可能存在重复草稿（局部唯一索引会跳过建索引），按最早一张归集，避免 selectOne 抛多行异常
        List<ErpPayrollDO> drafts = selectListForUpdate(new LambdaQueryWrapperX<ErpPayrollDO>()
                .eq(ErpPayrollDO::getPeriodYm, periodYm)
                .eq(ErpPayrollDO::getScopeType, PayrollScopeTypeEnum.PROJECT.getType())
                .eq(ErpPayrollDO::getScopeId, projectId)
                .eq(ErpPayrollDO::getStatus, PayrollStatusEnum.DRAFT.getStatus())
                .orderByAsc(ErpPayrollDO::getId));
        return drafts.isEmpty() ? null : drafts.get(0);
    }

}
