package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateListReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkRateDO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkRateScopeTypeEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 工价 Mapper
 */
@Mapper
public interface ErpWorkRateMapper extends BaseMapperX<ErpWorkRateDO> {

    default PageResult<ErpWorkRateDO> selectPage(WorkRatePageReqVO reqVO) {
        LambdaQueryWrapperX<ErpWorkRateDO> wrapper = new LambdaQueryWrapperX<ErpWorkRateDO>()
                .eqIfPresent(ErpWorkRateDO::getScopeType, reqVO.getScopeType())
                .eqIfPresent(ErpWorkRateDO::getScopeId, reqVO.getScopeId())
                .eqIfPresent(ErpWorkRateDO::getWorkTypeId, reqVO.getWorkTypeId())
                .eqIfPresent(ErpWorkRateDO::getStatus, reqVO.getStatus());
        appendEffectiveDate(wrapper, reqVO.getEffectiveDate());
        wrapper.orderByDesc(ErpWorkRateDO::getEffectiveFrom)
                .orderByDesc(ErpWorkRateDO::getId);
        return selectPage(reqVO, wrapper);
    }

    default List<ErpWorkRateDO> selectListByReqVO(WorkRateListReqVO reqVO) {
        LambdaQueryWrapperX<ErpWorkRateDO> wrapper = new LambdaQueryWrapperX<ErpWorkRateDO>()
                .eqIfPresent(ErpWorkRateDO::getScopeType, reqVO.getScopeType())
                .eqIfPresent(ErpWorkRateDO::getScopeId, reqVO.getScopeId())
                .eqIfPresent(ErpWorkRateDO::getWorkTypeId, reqVO.getWorkTypeId());
        appendEffectiveDate(wrapper, reqVO.getEffectiveDate());
        wrapper.orderByDesc(ErpWorkRateDO::getEffectiveFrom)
                .orderByDesc(ErpWorkRateDO::getId);
        return selectList(wrapper);
    }

    default ErpWorkRateDO selectByUnique(String scopeType, Long scopeId, Long workTypeId,
                                               LocalDate effectiveFrom) {
        return selectOne(new LambdaQueryWrapperX<ErpWorkRateDO>()
                .eq(ErpWorkRateDO::getScopeType, scopeType)
                .eq(ErpWorkRateDO::getScopeId, scopeId)
                .eq(ErpWorkRateDO::getWorkTypeId, workTypeId)
                .eq(ErpWorkRateDO::getEffectiveFrom, effectiveFrom));
    }

    /**
     * 查询可用于解析工价的候选版本
     *
     * 这里按范围、生效日期、工种做初步过滤；Service 会再做一次防御性校验并排序取优先级最高的一条。
     *
     * @param workerId    工人编号
     * @param teamId      班组编号
     * @param workTypeId  工种编号
     * @param projectId   项目编号
     * @param workDate    工作日期
     * @return 候选工价列表
     */
    default List<ErpWorkRateDO> selectListByScope(Long workerId, Long teamId, Long workTypeId,
                                                        Long projectId, LocalDate workDate) {
        LambdaQueryWrapperX<ErpWorkRateDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(ErpWorkRateDO::getStatus, 0);
        wrapper.le(ErpWorkRateDO::getEffectiveFrom, workDate);
        wrapper.and(w -> w.isNull(ErpWorkRateDO::getEffectiveTo)
                .or().ge(ErpWorkRateDO::getEffectiveTo, workDate));
        // 范围匹配：WORKER / TEAM / WORK_TYPE / PROJECT 任一命中即可
        wrapper.and(w -> {
            boolean first = true;
            if (workerId != null) {
                w.eq(ErpWorkRateDO::getScopeType, WorkRateScopeTypeEnum.WORKER.getType())
                        .eq(ErpWorkRateDO::getScopeId, workerId);
                first = false;
            }
            if (teamId != null) {
                if (!first) {
                    w.or();
                }
                w.eq(ErpWorkRateDO::getScopeType, WorkRateScopeTypeEnum.TEAM.getType())
                        .eq(ErpWorkRateDO::getScopeId, teamId);
                first = false;
            }
            if (workTypeId != null) {
                if (!first) {
                    w.or();
                }
                w.eq(ErpWorkRateDO::getScopeType, WorkRateScopeTypeEnum.WORK_TYPE.getType())
                        .eq(ErpWorkRateDO::getScopeId, workTypeId);
                first = false;
            }
            if (projectId != null) {
                if (!first) {
                    w.or();
                }
                w.eq(ErpWorkRateDO::getScopeType, WorkRateScopeTypeEnum.PROJECT.getType())
                        .eq(ErpWorkRateDO::getScopeId, projectId);
                first = false;
            }
            if (first) {
                // 没有任何范围编号：构造恒假条件，避免查询出全表
                w.eq(ErpWorkRateDO::getScopeId, -1L);
            }
        });
        // 工种匹配：0 表示不限工种
        if (workTypeId != null) {
            wrapper.and(w -> w.eq(ErpWorkRateDO::getWorkTypeId, 0L)
                    .or().eq(ErpWorkRateDO::getWorkTypeId, workTypeId));
        } else {
            wrapper.eq(ErpWorkRateDO::getWorkTypeId, 0L);
        }
        wrapper.orderByDesc(ErpWorkRateDO::getEffectiveFrom)
                .orderByDesc(ErpWorkRateDO::getVersion)
                .orderByDesc(ErpWorkRateDO::getId);
        return selectList(wrapper);
    }

    private void appendEffectiveDate(LambdaQueryWrapperX<ErpWorkRateDO> wrapper, LocalDate effectiveDate) {
        if (effectiveDate == null) {
            return;
        }
        wrapper.le(ErpWorkRateDO::getEffectiveFrom, effectiveDate)
                .and(w -> w.isNull(ErpWorkRateDO::getEffectiveTo)
                        .or().ge(ErpWorkRateDO::getEffectiveTo, effectiveDate));
    }

}
