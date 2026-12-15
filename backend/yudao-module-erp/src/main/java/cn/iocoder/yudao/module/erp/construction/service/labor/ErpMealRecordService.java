package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordMonthStatusRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * erp 餐费统计 Service 接口
 */
public interface ErpMealRecordService {

    /**
     * 查询指定项目和日期的在职候选工人，并标记当日是否已在当前项目签到
     */
    List<MealRecordCandidateRespVO> getCandidates(Long projectId, LocalDate mealDate);

    /**
     * 获取项目同餐次的默认餐标单价（取最近一次历史单价，无则返回 null）
     */
    BigDecimal getDefaultUnitPrice(Long projectId, String mealType);

    /**
     * 按项目 × 日期 × 餐次查询单条餐费记录（含明细），不存在时返回 null
     */
    MealRecordRespVO getMealRecordByDate(Long projectId, LocalDate mealDate, String mealType);

    /**
     * 查询某月每日中餐/晚餐登记状态，供日历圆点渲染
     */
    List<MealRecordMonthStatusRespVO> getMonthStatus(Long projectId, String monthYm);

    /**
     * 获得餐费记录详情（含用餐工人明细）
     */
    MealRecordRespVO getMealRecord(Long id);

    /**
     * 获得餐费记录分页
     */
    PageResult<MealRecordRespVO> getMealRecordPage(MealRecordPageReqVO pageReqVO);

    /**
     * 获得餐费记录汇总
     */
    MealRecordSummaryRespVO getMealRecordSummary(MealRecordPageReqVO reqVO);

    /**
     * 保存餐费记录草稿（按项目 × 日期 × 餐次幂等新增或更新）
     */
    Long saveMealRecord(@Valid MealRecordSaveReqVO reqVO);

    /**
     * 一键保存并确认入应付
     */
    Long saveAndConfirmMealRecord(@Valid MealRecordSaveReqVO reqVO);

    /**
     * 确认入应付（同时写入项目成本 EXPENSE）
     */
    void confirmMealRecord(Long id);

    /**
     * 批量确认入应付
     */
    void confirmMealRecordBatch(Collection<Long> ids);

    /**
     * 反确认回草稿（校验无待确认付款且未发生付款，反冲项目成本）
     */
    void unconfirmMealRecord(Long id);

    /**
     * 删除草稿餐费记录
     */
    void deleteMealRecord(Long id);

    /**
     * 加行锁读取餐费记录（供付款过账/回滚调用）
     */
    ErpMealRecordDO getMealRecordForUpdate(Long id);

    /**
     * 付款过账：累加已付金额
     */
    void applyPayment(Long recordId, BigDecimal amount, Long paymentId);

    /**
     * 付款退回/作废：扣减已付金额
     */
    void reversePayment(Long recordId, BigDecimal amount, Long paymentId);

}
