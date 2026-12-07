package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleasePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionQuickReleaseReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;

/**
 * erp 质保金 Service 接口（P2a：台账查询 + 当月比率 + 台账累计内部方法；P2b：释放/调整/竣工结算）
 */
public interface ErpFinRetentionService {

    /**
     * 获得质保金台账分页
     *
     * @param pageReqVO 分页查询
     * @return 台账分页
     */
    PageResult<RetentionRespVO> getRetentionPage(RetentionPageReqVO pageReqVO);

    /**
     * 获得质保金台账：优先按 id，否则按合同取 QUALITY 台账
     *
     * @param id         台账编号，可为空
     * @param contractId 合同编号，可为空
     * @return 台账
     */
    RetentionRespVO getRetention(Long id, Long contractId);

    /**
     * 获得当月质保金比率分页
     *
     * @param pageReqVO 分页查询
     * @return 比率分页
     */
    PageResult<RetentionRateRespVO> getRetentionRatePage(RetentionRatePageReqVO pageReqVO);

    /**
     * 获得指定期间的质保金比率
     *
     * @param periodYm 期间 yyyy-MM
     * @return 比率；不存在时返回 null
     */
    RetentionRateRespVO getRetentionRate(String periodYm);

    /**
     * 保存当月质保金比率（按期间唯一 upsert）
     *
     * @param saveReqVO 保存信息
     * @return 比率编号
     */
    Long saveRetentionRate(@Valid RetentionRateSaveReqVO saveReqVO);

    /**
     * 删除当月质保金比率
     *
     * @param id 编号
     */
    void deleteRetentionRate(Long id);

    // ========== P2b：质保金释放 ==========

    /**
     * 获得质保金释放单分页
     *
     * @param pageReqVO 分页查询
     * @return 释放单分页
     */
    PageResult<RetentionReleaseRespVO> getRetentionReleasePage(RetentionReleasePageReqVO pageReqVO);

    /**
     * 获得质保金释放单（校验台账归属一致）
     *
     * @param id 释放单编号
     * @return 释放单
     */
    RetentionReleaseRespVO getRetentionRelease(Long id);

    /**
     * 创建质保金释放单（仅草稿状态，FULL 金额必须等于余额，PARTIAL 不得超过余额）
     *
     * @param createReqVO 创建信息
     * @return 释放单编号
     */
    Long createRetentionRelease(@Valid RetentionReleaseSaveReqVO createReqVO);

    /**
     * 更新质保金释放单（仅草稿）
     *
     * @param updateReqVO 更新信息
     */
    void updateRetentionRelease(@Valid RetentionReleaseSaveReqVO updateReqVO);

    /**
     * 删除质保金释放单（仅草稿）
     *
     * @param id 释放单编号
     */
    void deleteRetentionRelease(Long id);

    /**
     * 审批质保金释放单：生成 RETAINAGE 应收，累计已释放并重算余额
     *
     * @param id 释放单编号
     */
    void approveRetentionRelease(Long id);

    /**
     * 退回质保金释放单回草稿：校验下游应收未收款并删除应收、反减已释放，允许继续修改
     *
     * @param id 释放单编号
     */
    void returnRetentionRelease(Long id);

    /**
     * 作废质保金释放单：反冲下游应收、已释放金额与台账状态
     *
     * @param id 释放单编号
     */
    void voidRetentionRelease(Long id);

    /**
     * 快速释放：直接生成已审批释放单及 RETAINAGE 应收，并同步台账
     *
     * @param reqVO 快速释放信息
     * @return 释放单编号
     */
    Long quickReleaseRetention(@Valid RetentionQuickReleaseReqVO reqVO);

    // ========== P2b：质保金调整 ==========

    /**
     * 获得质保金调整单分页
     *
     * @param pageReqVO 分页查询
     * @return 调整单分页
     */
    PageResult<RetentionAdjustmentRespVO> getRetentionAdjustmentPage(RetentionAdjustmentPageReqVO pageReqVO);

    /**
     * 获得质保金调整单（校验台账归属一致）
     *
     * @param id 调整单编号
     * @return 调整单
     */
    RetentionAdjustmentRespVO getRetentionAdjustment(Long id);

    /**
     * 创建质保金调整单（仅 MANUAL，金额非 0，原因必填）
     *
     * @param createReqVO 创建信息
     * @return 调整单编号
     */
    Long createRetentionAdjustment(@Valid RetentionAdjustmentSaveReqVO createReqVO);

    /**
     * 更新质保金调整单（仅草稿）
     *
     * @param updateReqVO 更新信息
     */
    void updateRetentionAdjustment(@Valid RetentionAdjustmentSaveReqVO updateReqVO);

    /**
     * 删除质保金调整单（仅草稿）
     *
     * @param id 调整单编号
     */
    void deleteRetentionAdjustment(Long id);

    /**
     * 审批质保金调整单：累计调整金额并重算余额，余额不得为负
     *
     * @param id 调整单编号
     */
    void approveRetentionAdjustment(Long id);

    /**
     * 作废质保金调整单（仅草稿；已审批不可作废）
     *
     * @param id 调整单编号
     */
    void voidRetentionAdjustment(Long id);

    // ========== P2b：竣工结算 ==========

    /**
     * 竣工结算确认：目标金额与差额直接写入台账，返回台账编号
     *
     * @param settleReqVO 结算信息
     * @return 台账编号
     */
    Long settleRetention(@Valid RetentionSettleReqVO settleReqVO);

    // ========== 内部方法：供计量审定/作废累计台账 ==========

    /**
     * 按合同获取或创建 QUALITY 质保金台账（首次创建生成 ZBJ 号并快照合同比例）
     *
     * @param contractId 合同编号
     * @return 台账
     */
    ErpFinRetentionDO getOrCreateRetention(Long contractId);

    /**
     * 累计已扣质保金：retained += amount，重算余额并校验非负
     *
     * @param contractId 合同编号
     * @param amount     本次扣款金额，>= 0
     * @return 更新后的台账
     */
    ErpFinRetentionDO addRetained(Long contractId, BigDecimal amount);

    /**
     * 反向扣减已扣质保金（计量作废）：retained -= amount，重算余额并校验非负
     *
     * @param contractId 合同编号
     * @param amount     本次冲回金额，>= 0
     * @return 更新后的台账；台账不存在且金额为 0 时返回 null
     */
    ErpFinRetentionDO reverseRetained(Long contractId, BigDecimal amount);

    /**
     * 解析当月质保金比率：合同 retention_rate 优先，合同无比例时回退有效月度比率，均无为 0
     *
     * @param periodYm   期间 yyyy-MM
     * @param contractId 合同编号
     * @return 比率（小数，6 位）
     */
    BigDecimal resolveMonthlyRetentionRate(String periodYm, Long contractId);

}
