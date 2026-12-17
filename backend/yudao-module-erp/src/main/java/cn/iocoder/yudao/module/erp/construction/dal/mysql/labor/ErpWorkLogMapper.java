package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * erp 记工单 Mapper
 */
@Mapper
public interface ErpWorkLogMapper extends BaseMapperX<ErpWorkLogDO> {

    default PageResult<ErpWorkLogDO> selectPage(WorkLogPageReqVO reqVO) {
        return selectPage(reqVO, buildPageQuery(reqVO));
    }

    /**
     * 构造记工单分页查询条件，供分页与单测复用
     *
     * 日期区间 workDateRange 优先于单日 workDate：区间有任一边界时只按区间过滤，
     * 避免两个条件同时传导致交集为空。
     */
    static LambdaQueryWrapper<ErpWorkLogDO> buildPageQuery(WorkLogPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpWorkLogDO> wrapper = new LambdaQueryWrapperX<ErpWorkLogDO>()
                .eqIfPresent(ErpWorkLogDO::getProjectId, reqVO.getProjectId());
        String stage = StrUtil.trimToNull(reqVO.getStage());
        if ("PENDING_CONFIRM".equalsIgnoreCase(stage)) {
            wrapper.in(ErpWorkLogDO::getStatus,
                    Arrays.asList(WorkLogStatusEnum.DRAFT.getStatus(), WorkLogStatusEnum.SUBMITTED.getStatus()));
        } else if ("WAIT_PAYROLL".equalsIgnoreCase(stage)) {
            wrapper.eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.CONFIRMED.getStatus())
                    .notExists("SELECT 1 FROM erp_work_log_item wi WHERE wi.deleted = 0 AND wi.log_id = erp_work_log.id AND wi.payroll_id IS NOT NULL");
        } else if ("IN_PAYROLL".equalsIgnoreCase(stage)) {
            wrapper.eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.CONFIRMED.getStatus())
                    .exists("SELECT 1 FROM erp_work_log_item wi WHERE wi.deleted = 0 AND wi.log_id = erp_work_log.id AND wi.payroll_id IS NOT NULL");
        } else {
            wrapper.eqIfPresent(ErpWorkLogDO::getStatus, reqVO.getStatus());
        }
        LocalDate[] workDateRange = reqVO.getWorkDateRange();
        if (workDateRange != null && Arrays.stream(workDateRange).anyMatch(Objects::nonNull)) {
            wrapper.betweenIfPresent(ErpWorkLogDO::getWorkDate, workDateRange);
        } else {
            wrapper.eqIfPresent(ErpWorkLogDO::getWorkDate, reqVO.getWorkDate());
        }
        return wrapper.orderByDesc(ErpWorkLogDO::getWorkDate)
                .orderByDesc(ErpWorkLogDO::getId);
    }

    /**
     * 按项目 × 日期查询有效记工单（team_id 为空），用于唯一性校验与每日签到
     *
     * 已作废单据不占用项目日期，允许重新生成；与唯一索引
     * uk_erp_work_log_project_date_active 的条件保持一致。
     *
     * @param projectId 项目编号
     * @param workDate  记工日期
     * @return 有效记工单（草稿/已确认），不存在时返回 null
     */
    default ErpWorkLogDO selectByUnique(Long projectId, LocalDate workDate) {
        return selectOne(buildUniqueQuery(projectId, workDate));
    }

    /**
     * 构造有效记工单查询条件，供唯一性校验/签到与单测复用
     */
    static LambdaQueryWrapper<ErpWorkLogDO> buildUniqueQuery(Long projectId, LocalDate workDate) {
        return new LambdaQueryWrapperX<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getProjectId, projectId)
                .eq(ErpWorkLogDO::getWorkDate, workDate)
                .isNull(ErpWorkLogDO::getTeamId)
                .ne(ErpWorkLogDO::getStatus, WorkLogStatusEnum.VOIDED.getStatus());
    }

    default Long selectCountByProjectId(Long projectId) {
        return selectCount(ErpWorkLogDO::getProjectId, projectId);
    }

    /**
     * 按编号加行锁查询记工单，用于生成工资单时与确认/作废串行化
     *
     * 必须在事务中调用；按 id 升序加锁，避免死锁。
     *
     * @param ids 记工单编号数组
     * @return 记工单列表
     */
    default List<ErpWorkLogDO> selectListByIdsForUpdate(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return selectListForUpdate(new LambdaQueryWrapperX<ErpWorkLogDO>()
                .in(ErpWorkLogDO::getId, ids)
                .orderByAsc(ErpWorkLogDO::getId));
    }

    /**
     * 按编号加行锁查询记工单
     *
     * @param id 记工单编号
     * @return 记工单
     */
    default ErpWorkLogDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(new LambdaQueryWrapperX<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, id));
    }

    /**
     * 查询指定月份内已确认的记工单，用于生成工资单
     *
     * @param begin     月份开始日期
     * @param end       月份结束日期
     * @param projectId 项目编号，可为空
     * @param teamId    班组编号，可为空
     * @return 已确认记工单列表
     */
    default List<ErpWorkLogDO> selectListConfirmedByPeriod(LocalDate begin, LocalDate end,
                                                                 Long projectId, Long teamId) {
        LambdaQueryWrapperX<ErpWorkLogDO> wrapper = new LambdaQueryWrapperX<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.CONFIRMED.getStatus());
        wrapper.between(ErpWorkLogDO::getWorkDate, begin, end);
        wrapper.eqIfPresent(ErpWorkLogDO::getProjectId, projectId);
        wrapper.eqIfPresent(ErpWorkLogDO::getTeamId, teamId);
        wrapper.orderByAsc(ErpWorkLogDO::getId);
        return selectList(wrapper);
    }

    static LambdaQueryWrapper<ErpWorkLogDO> buildAttendanceMatrixQuery(Long projectId,
                                                                       LocalDate begin, LocalDate end) {
        return new LambdaQueryWrapperX<ErpWorkLogDO>()
                .leIfPresent(ErpWorkLogDO::getWorkDate, end)
                .eq(ErpWorkLogDO::getProjectId, projectId)
                .isNull(ErpWorkLogDO::getTeamId)
                .ne(ErpWorkLogDO::getStatus, WorkLogStatusEnum.VOIDED.getStatus())
                .ge(ErpWorkLogDO::getWorkDate, begin);
    }

    default List<ErpWorkLogDO> selectListForAttendanceMatrix(Long projectId,
                                                             LocalDate begin, LocalDate end) {
        return selectList(buildAttendanceMatrixQuery(projectId, begin, end)
                .orderByAsc(ErpWorkLogDO::getWorkDate)
                .orderByAsc(ErpWorkLogDO::getId));
    }

    default LocalDate selectLatestDateForAttendanceMatrix(Long projectId,
                                                          LocalDate begin, LocalDate end) {
        ErpWorkLogDO workLog = selectOne(buildAttendanceMatrixQuery(projectId, begin, end)
                .select(ErpWorkLogDO::getWorkDate)
                .orderByDesc(ErpWorkLogDO::getWorkDate)
                .last("LIMIT 1"));
        return workLog != null ? workLog.getWorkDate() : null;
    }

}
