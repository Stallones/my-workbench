package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerPayModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 工人 Mapper
 */
@Mapper
public interface ErpWorkerMapper extends BaseMapperX<ErpWorkerDO> {

    default PageResult<ErpWorkerDO> selectPage(WorkerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpWorkerDO>()
                .likeIfPresent(ErpWorkerDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpWorkerDO::getName, reqVO.getName())
                .likeIfPresent(ErpWorkerDO::getMobile, reqVO.getMobile())
                .eqIfPresent(ErpWorkerDO::getWorkTypeId, reqVO.getWorkTypeId())
                .eqIfPresent(ErpWorkerDO::getDefaultTeamId, reqVO.getDefaultTeamId())
                .eqIfPresent(ErpWorkerDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpWorkerDO::getPayMode, reqVO.getPayMode())
                .betweenIfPresent(ErpWorkerDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpWorkerDO::getId));
    }

    default ErpWorkerDO selectByNo(String no) {
        return selectOne(ErpWorkerDO::getNo, no);
    }

    /**
     * 获取下一个工号（从 50001 起自增）
     *
     * @return 下一个工号序号
     */
    @Select("SELECT nextval('erp_worker_no_seq')")
    Long nextWorkerNo();

    default ErpWorkerDO selectByIdCardHash(String idCardHash) {
        return selectOne(ErpWorkerDO::getIdCardHash, idCardHash);
    }

    default List<ErpWorkerDO> selectSimpleList(Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpWorkerDO>()
                .eqIfPresent(ErpWorkerDO::getStatus, status)
                .orderByDesc(ErpWorkerDO::getId));
    }

    /**
     * 查询指定日期可签到的在职工人：状态在职，且入场/退场日期覆盖签到日期
     *
     * @param workDate 签到日期
     * @return 在职工人列表
     */
    default List<ErpWorkerDO> selectCheckInList(LocalDate workDate) {
        return selectList(new LambdaQueryWrapperX<ErpWorkerDO>()
                .eq(ErpWorkerDO::getStatus, WorkerStatusEnum.ACTIVE.getStatus())
                .and(wrapper -> wrapper.isNull(ErpWorkerDO::getEntryDate)
                        .or().le(ErpWorkerDO::getEntryDate, workDate))
                .and(wrapper -> wrapper.isNull(ErpWorkerDO::getLeaveDate)
                        .or().ge(ErpWorkerDO::getLeaveDate, workDate))
                .orderByAsc(ErpWorkerDO::getId));
    }

    /**
     * 查询在职的固定月薪人员列表
     *
     * @return 在职固定月薪工人列表
     */
    default List<ErpWorkerDO> selectActiveMonthlyList() {
        return selectList(new LambdaQueryWrapperX<ErpWorkerDO>()
                .eq(ErpWorkerDO::getStatus, WorkerStatusEnum.ACTIVE.getStatus())
                .eq(ErpWorkerDO::getPayMode, WorkerPayModeEnum.MONTHLY.getMode())
                .orderByAsc(ErpWorkerDO::getId));
    }

    static LambdaQueryWrapper<ErpWorkerDO> buildAttendanceMatrixQuery(LocalDate startDate,
                                                                      LocalDate endDate) {
        return new LambdaQueryWrapperX<ErpWorkerDO>()
                .isNotNull(ErpWorkerDO::getEntryDate)
                .le(ErpWorkerDO::getEntryDate, endDate)
                .and(wrapper -> wrapper.isNull(ErpWorkerDO::getLeaveDate)
                        .or().ge(ErpWorkerDO::getLeaveDate, startDate));
    }

    default List<ErpWorkerDO> selectListForAttendanceMatrix(LocalDate startDate, LocalDate endDate) {
        return selectList(buildAttendanceMatrixQuery(startDate, endDate));
    }

}
