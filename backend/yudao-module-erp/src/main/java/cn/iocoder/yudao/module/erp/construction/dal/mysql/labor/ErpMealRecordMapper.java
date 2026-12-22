package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 餐费统计主表 Mapper
 */
@Mapper
public interface ErpMealRecordMapper extends BaseMapperX<ErpMealRecordDO> {

    default PageResult<ErpMealRecordDO> selectPage(MealRecordPageReqVO reqVO) {
        return selectPage(reqVO, buildQuery(reqVO));
    }

    default List<ErpMealRecordDO> selectList(MealRecordPageReqVO reqVO) {
        return selectList(buildQuery(reqVO));
    }

    static LambdaQueryWrapper<ErpMealRecordDO> buildQuery(MealRecordPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpMealRecordDO> wrapper = new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eqIfPresent(ErpMealRecordDO::getProjectId, reqVO.getProjectId())
                .betweenIfPresent(ErpMealRecordDO::getMealDate, reqVO.getMealDateRange())
                .eqIfPresent(ErpMealRecordDO::getMealType, reqVO.getMealType())
                .eqIfPresent(ErpMealRecordDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpMealRecordDO::getSettlementId, reqVO.getSettlementId())
                .likeIfPresent(ErpMealRecordDO::getPayeeName, reqVO.getPayeeName());
        if (Integer.valueOf(0).equals(reqVO.getPaymentStatus())) {
            wrapper.apply("((settlement_id IS NULL AND paid_amount = 0) "
                    + "OR (settlement_id IS NOT NULL AND EXISTS (SELECT 1 FROM erp_meal_settlement s "
                    + "WHERE s.id = erp_meal_record.settlement_id AND s.deleted = 0 AND s.paid_amount = 0)))");
        } else if (Integer.valueOf(10).equals(reqVO.getPaymentStatus())) {
            wrapper.apply("((settlement_id IS NULL AND paid_amount > 0 AND paid_amount < total_amount) "
                    + "OR (settlement_id IS NOT NULL AND EXISTS (SELECT 1 FROM erp_meal_settlement s "
                    + "WHERE s.id = erp_meal_record.settlement_id AND s.deleted = 0 "
                    + "AND s.paid_amount > 0 AND s.paid_amount < s.total_amount)))");
        } else if (Integer.valueOf(20).equals(reqVO.getPaymentStatus())) {
            wrapper.apply("((settlement_id IS NULL AND total_amount > 0 AND paid_amount >= total_amount) "
                    + "OR (settlement_id IS NOT NULL AND EXISTS (SELECT 1 FROM erp_meal_settlement s "
                    + "WHERE s.id = erp_meal_record.settlement_id AND s.deleted = 0 "
                    + "AND s.total_amount > 0 AND s.paid_amount >= s.total_amount)))");
        }
        return wrapper.orderByDesc(ErpMealRecordDO::getMealDate)
                .orderByDesc(ErpMealRecordDO::getId);
    }

    default ErpMealRecordDO selectByUnique(Long projectId, LocalDate mealDate, String mealType) {
        return selectOne(new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getProjectId, projectId)
                .eq(ErpMealRecordDO::getMealDate, mealDate)
                .eq(ErpMealRecordDO::getMealType, mealType));
    }

    default ErpMealRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpMealRecordDO::getId, id);
    }

    default List<ErpMealRecordDO> selectListByMonth(Long projectId, LocalDate startDate, LocalDate endDate) {
        return selectList(new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getProjectId, projectId)
                .between(ErpMealRecordDO::getMealDate, startDate, endDate)
                .orderByAsc(ErpMealRecordDO::getMealDate)
                .orderByAsc(ErpMealRecordDO::getId));
    }

    static LambdaQueryWrapper<ErpMealRecordDO> buildLatestDateQuery(Long projectId,
                                                                    LocalDate startDate, LocalDate endDate) {
        return new LambdaQueryWrapperX<ErpMealRecordDO>()
                .leIfPresent(ErpMealRecordDO::getMealDate, endDate)
                .select(ErpMealRecordDO::getMealDate)
                .eq(ErpMealRecordDO::getProjectId, projectId)
                .ge(ErpMealRecordDO::getMealDate, startDate)
                .orderByDesc(ErpMealRecordDO::getMealDate)
                .last("LIMIT 1");
    }

    default LocalDate selectLatestDateByProjectAndDateRange(Long projectId,
                                                            LocalDate startDate, LocalDate endDate) {
        ErpMealRecordDO record = selectOne(buildLatestDateQuery(projectId, startDate, endDate));
        return record != null ? record.getMealDate() : null;
    }

    default ErpMealRecordDO selectLatestByProjectAndType(Long projectId, String mealType) {
        return selectOne(new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getProjectId, projectId)
                .eqIfPresent(ErpMealRecordDO::getMealType, mealType)
                .orderByDesc(ErpMealRecordDO::getMealDate)
                .orderByDesc(ErpMealRecordDO::getId)
                .last("LIMIT 1"));
    }

    default List<ErpMealRecordDO> selectListBySettlementId(Long settlementId) {
        if (settlementId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getSettlementId, settlementId)
                .orderByAsc(ErpMealRecordDO::getMealDate)
                .orderByAsc(ErpMealRecordDO::getId));
    }

    default List<ErpMealRecordDO> selectListBySettlementIds(Collection<Long> settlementIds) {
        if (CollUtil.isEmpty(settlementIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapper<ErpMealRecordDO>()
                .in(ErpMealRecordDO::getSettlementId, settlementIds)
                .orderByAsc(ErpMealRecordDO::getMealDate)
                .orderByAsc(ErpMealRecordDO::getId));
    }

    default List<ErpMealRecordDO> selectPayableList(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .eqIfPresent(ErpMealRecordDO::getProjectId, projectId)
                .isNull(ErpMealRecordDO::getSettlementId)
                .orderByDesc(ErpMealRecordDO::getMealDate)
                .orderByDesc(ErpMealRecordDO::getId));
    }

    default List<ErpMealRecordDO> selectListConfirmedByProjectIds(Collection<Long> projectIds) {
        if (CollUtil.isEmpty(projectIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapper<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMealRecordDO::getSettlementId)
                .in(ErpMealRecordDO::getProjectId, projectIds));
    }

}
