package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 记工明细 Mapper
 */
@Mapper
public interface ErpWorkLogItemMapper extends BaseMapperX<ErpWorkLogItemDO> {

    default List<ErpWorkLogItemDO> selectListByLogId(Long logId) {
        return selectList(new LambdaQueryWrapperX<ErpWorkLogItemDO>()
                .eq(ErpWorkLogItemDO::getLogId, logId)
                .orderByAsc(ErpWorkLogItemDO::getId));
    }

    /**
     * 按工人分页查询记工明细，按记工日期倒序
     *
     * @param reqVO 分页查询
     * @return 明细分页
     */
    default PageResult<ErpWorkLogItemDO> selectPageByWorkerId(WorkLogItemPageReqVO reqVO) {
        return selectPage(reqVO, buildPageByWorkerIdQuery(reqVO));
    }

    /**
     * 构造按工人的记工明细分页查询条件，供分页与单测复用
     *
     * 始终通过相关 EXISTS 子查询排除父记工单已逻辑删除的明细；传 logStatus 时
     * 再叠加父单状态过滤，保证抽屉（全状态）与子表（已确认）口径下都不会出现
     * 已删单据的孤儿明细。
     */
    static LambdaQueryWrapper<ErpWorkLogItemDO> buildPageByWorkerIdQuery(WorkLogItemPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpWorkLogItemDO> wrapper = new LambdaQueryWrapperX<ErpWorkLogItemDO>()
                .eq(ErpWorkLogItemDO::getWorkerId, reqVO.getWorkerId());
        String existsNotDeleted = "SELECT 1 FROM erp_work_log wl"
                + " WHERE wl.id = erp_work_log_item.log_id AND wl.deleted = 0";
        if (reqVO.getLogStatus() != null) {
            wrapper.exists(existsNotDeleted + " AND wl.status = {0}", reqVO.getLogStatus());
        } else {
            wrapper.exists(existsNotDeleted);
        }
        return wrapper.orderByDesc(ErpWorkLogItemDO::getWorkDate)
                .orderByDesc(ErpWorkLogItemDO::getId);
    }

    /**
     * 查询指定记工单下尚未进入工资单的明细
     *
     * @param logIds 记工单编号数组
     * @return 明细列表
     */
    default List<ErpWorkLogItemDO> selectListByLogIdsAndPayrollIdIsNull(Collection<Long> logIds) {
        if (CollUtil.isEmpty(logIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpWorkLogItemDO>()
                .in(ErpWorkLogItemDO::getLogId, logIds)
                .isNull(ErpWorkLogItemDO::getPayrollId)
                .orderByAsc(ErpWorkLogItemDO::getId));
    }

    default List<ErpWorkLogItemDO> selectListByLogIds(Collection<Long> logIds) {
        if (CollUtil.isEmpty(logIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpWorkLogItemDO>()
                .in(ErpWorkLogItemDO::getLogId, logIds)
                .orderByAsc(ErpWorkLogItemDO::getId));
    }

    /**
     * 逻辑删除指定记工单的全部明细
     *
     * @param logId 记工单编号
     */
    default void deleteByLogId(Long logId) {
        delete(new LambdaQueryWrapper<ErpWorkLogItemDO>()
                .eq(ErpWorkLogItemDO::getLogId, logId));
    }

    /**
     * 生成工资单时回填工资单编号；仅回填尚未进入工资单的明细，保证幂等
     *
     * @param ids       明细编号数组
     * @param payrollId 工资单编号
     * @return 实际回填的行数；与 ids 数量不一致说明明细已被其他工资单并发占用
     */
    default int updatePayrollId(Collection<Long> ids, Long payrollId) {
        if (CollUtil.isEmpty(ids)) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<ErpWorkLogItemDO>()
                .in(ErpWorkLogItemDO::getId, ids)
                .isNull(ErpWorkLogItemDO::getPayrollId)
                .set(ErpWorkLogItemDO::getPayrollId, payrollId));
    }

    /**
     * 清空指定工资单占用的记工明细 payroll_id，使工时重新可被生成工资
     *
     * @param payrollId 工资单编号
     */
    default void clearPayrollId(Long payrollId) {
        update(null, new LambdaUpdateWrapper<ErpWorkLogItemDO>()
                .eq(ErpWorkLogItemDO::getPayrollId, payrollId)
                .set(ErpWorkLogItemDO::getPayrollId, null));
    }

}
