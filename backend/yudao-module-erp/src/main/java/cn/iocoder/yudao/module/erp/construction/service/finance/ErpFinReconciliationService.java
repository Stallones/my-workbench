package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationAdjustmentItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationSaveReqVO;
import jakarta.validation.Valid;

/**
 * erp 甲方对账 Service 接口
 *
 * 同一合同期间不重复/不重叠；草稿可反复生成明细；确认后锁定，仅草稿可作废。
 */
public interface ErpFinReconciliationService {

    /**
     * 创建对账单（草稿，单号 DZ 后端生成、客户快照合同业主）
     *
     * @param createReqVO 创建信息
     * @return 对账编号
     */
    Long createReconciliation(@Valid ReconciliationSaveReqVO createReqVO);

    /**
     * 更新对账单（仅草稿）
     *
     * @param updateReqVO 更新信息
     */
    void updateReconciliation(@Valid ReconciliationSaveReqVO updateReqVO);

    /**
     * 删除对账单（仅草稿）
     *
     * @param id 对账编号
     */
    void deleteReconciliation(Long id);

    /**
     * 获得对账单（含明细）
     *
     * @param id 对账编号
     * @return 对账单
     */
    ReconciliationRespVO getReconciliation(Long id);

    /**
     * 获得对账单分页
     *
     * @param pageReqVO 分页查询
     * @return 对账单分页
     */
    PageResult<ReconciliationRespVO> getReconciliationPage(ReconciliationPageReqVO pageReqVO);

    /**
     * 生成明细并重算期初/表头（仅草稿；先逻辑删除旧明细）
     *
     * @param id 对账编号
     */
    void generateReconciliation(Long id);

    /**
     * 更新明细的甲方金额与说明（仅草稿），并重算表头汇总
     *
     * @param reqVO 更新信息
     */
    void updateReconciliationItems(@Valid ReconciliationItemUpdateReqVO reqVO);

    /**
     * 新增手工调整明细（ADJUSTMENT，方向 ±1，仅草稿），并重算表头汇总
     *
     * @param reqVO 调整行信息
     * @return 明细编号
     */
    Long addAdjustmentItem(@Valid ReconciliationAdjustmentItemReqVO reqVO);

    /**
     * 确认对账（仅草稿）：重算期初/表头、校验明细非空、差异非 0 必须备注，随后锁定
     *
     * @param id      对账编号
     * @param comment 确认意见/差异说明
     */
    void confirmReconciliation(Long id, String comment);

    /**
     * 作废对账单（仅草稿）
     *
     * @param id 对账编号
     */
    void voidReconciliation(Long id);

}
