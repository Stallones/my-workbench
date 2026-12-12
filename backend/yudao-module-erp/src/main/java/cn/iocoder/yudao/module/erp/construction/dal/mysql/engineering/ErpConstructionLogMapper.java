package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工程施工日志主表 Mapper
 */
@Mapper
public interface ErpConstructionLogMapper extends BaseMapperX<ErpConstructionLogDO> {

    default PageResult<ErpConstructionLogDO> selectPage(ConstructionLogPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpConstructionLogDO> wrapper = new LambdaQueryWrapperX<ErpConstructionLogDO>()
                .eqIfPresent(ErpConstructionLogDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(ErpConstructionLogDO::getLogNo, reqVO.getLogNo())
                .eqIfPresent(ErpConstructionLogDO::getSourceType, reqVO.getSourceType())
                .betweenIfPresent(ErpConstructionLogDO::getLogDate, reqVO.getLogDate());
        String keyword = StrUtil.trimToNull(reqVO.getKeyword());
        if (keyword != null) {
            wrapper.and(w -> w.like(ErpConstructionLogDO::getEngineeringName, keyword)
                    .or().like(ErpConstructionLogDO::getTodayWorkSummary, keyword)
                    .or().like(ErpConstructionLogDO::getTomorrowWorkPlan, keyword)
                    .or().like(ErpConstructionLogDO::getCoordinationIssues, keyword)
                    .or().like(ErpConstructionLogDO::getDailyArrivalText, keyword));
        }
        return selectPage(reqVO, wrapper.orderByDesc(ErpConstructionLogDO::getLogDate)
                .orderByDesc(ErpConstructionLogDO::getId));
    }

    default ErpConstructionLogDO selectLatestByProjectId(Long projectId) {
        return selectOne(new LambdaQueryWrapperX<ErpConstructionLogDO>()
                .eq(ErpConstructionLogDO::getProjectId, projectId)
                .orderByDesc(ErpConstructionLogDO::getLogDate)
                .orderByDesc(ErpConstructionLogDO::getId)
                .last("LIMIT 1"));
    }

}
