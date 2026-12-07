package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionRateDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * erp 当月质保金比率 Mapper
 */
@Mapper
public interface ErpFinRetentionRateMapper extends BaseMapperX<ErpFinRetentionRateDO> {

    default PageResult<ErpFinRetentionRateDO> selectPage(RetentionRatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinRetentionRateDO>()
                .eqIfPresent(ErpFinRetentionRateDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpFinRetentionRateDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpFinRetentionRateDO::getPeriodYm));
    }

    default ErpFinRetentionRateDO selectByPeriod(String periodYm) {
        return selectOne(ErpFinRetentionRateDO::getPeriodYm, periodYm);
    }

    default ErpFinRetentionRateDO selectByPeriodForUpdate(String periodYm) {
        return selectOneForUpdate(ErpFinRetentionRateDO::getPeriodYm, periodYm);
    }

    default ErpFinRetentionRateDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(new LambdaQueryWrapper<ErpFinRetentionRateDO>()
                .eq(ErpFinRetentionRateDO::getId, id));
    }

    /**
     * 获取 PostgreSQL 事务级咨询锁，串行化同一期间的比率 upsert
     *
     * @param periodYm 期间 yyyy-MM
     */
    @Select("SELECT 1 FROM pg_advisory_xact_lock(hashtext(#{periodYm}))")
    Long lockPeriod(@Param("periodYm") String periodYm);

}
