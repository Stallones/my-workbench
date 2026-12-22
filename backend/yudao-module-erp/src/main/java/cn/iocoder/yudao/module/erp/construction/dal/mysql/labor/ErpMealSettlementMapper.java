package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 餐费汇总应付单 Mapper
 */
@Mapper
public interface ErpMealSettlementMapper extends BaseMapperX<ErpMealSettlementDO> {

    default PageResult<ErpMealSettlementDO> selectPage(MealSettlementPageReqVO reqVO) {
        return selectPage(reqVO, buildQuery(reqVO));
    }

    default List<ErpMealSettlementDO> selectList(MealSettlementPageReqVO reqVO) {
        return selectList(buildQuery(reqVO));
    }

    static LambdaQueryWrapper<ErpMealSettlementDO> buildQuery(MealSettlementPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpMealSettlementDO> wrapper = new LambdaQueryWrapperX<ErpMealSettlementDO>()
                .eqIfPresent(ErpMealSettlementDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(ErpMealSettlementDO::getNo, reqVO.getNo())
                .betweenIfPresent(ErpMealSettlementDO::getEndDate, reqVO.getDateRange())
                .likeIfPresent(ErpMealSettlementDO::getPayeeName, reqVO.getPayeeName());
        if (Integer.valueOf(0).equals(reqVO.getPaymentStatus())) {
            wrapper.eq(ErpMealSettlementDO::getPaidAmount, BigDecimal.ZERO);
        } else if (Integer.valueOf(10).equals(reqVO.getPaymentStatus())) {
            wrapper.gt(ErpMealSettlementDO::getPaidAmount, BigDecimal.ZERO)
                    .apply("paid_amount < total_amount");
        } else if (Integer.valueOf(20).equals(reqVO.getPaymentStatus())) {
            wrapper.apply("total_amount > 0 AND paid_amount >= total_amount");
        }
        return wrapper.orderByDesc(ErpMealSettlementDO::getEndDate)
                .orderByDesc(ErpMealSettlementDO::getId);
    }

    default ErpMealSettlementDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpMealSettlementDO::getId, id);
    }

    default List<ErpMealSettlementDO> selectPayableList(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpMealSettlementDO>()
                .eq(ErpMealSettlementDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .eqIfPresent(ErpMealSettlementDO::getProjectId, projectId)
                .orderByDesc(ErpMealSettlementDO::getEndDate)
                .orderByDesc(ErpMealSettlementDO::getId));
    }

    default List<ErpMealSettlementDO> selectListConfirmedByProjectIds(Collection<Long> projectIds) {
        if (CollUtil.isEmpty(projectIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapper<ErpMealSettlementDO>()
                .eq(ErpMealSettlementDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .in(ErpMealSettlementDO::getProjectId, projectIds));
    }

    /**
     * 只读反查单号（含已退回逻辑删除行），供成本台账等历史分录展示来源单号。
     */
    @Select("<script>"
            + "SELECT id, no FROM erp_meal_settlement WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<ErpMealSettlementDO> selectNosByIdsIncludingDeleted(@Param("ids") Collection<Long> ids);

}
