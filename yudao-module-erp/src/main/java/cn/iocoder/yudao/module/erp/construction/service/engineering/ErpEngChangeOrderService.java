package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 变更签证单 Service 接口
 *
 * 状态机：0 草稿 -> 10 已确认 -> 40 已作废；已导入计量单（measurement_id 非空）后禁止修改/反确认/作废。
 */
public interface ErpEngChangeOrderService {

    // ========== 管理后台 ==========

    Long createChangeOrder(@Valid EngChangeOrderSaveReqVO createReqVO);

    /**
     * 创建并一步确认（0 -> 10）
     */
    Long createAndConfirmChangeOrder(@Valid EngChangeOrderSaveReqVO createReqVO);

    void updateChangeOrder(@Valid EngChangeOrderSaveReqVO updateReqVO);

    void deleteChangeOrder(Long id);

    void confirmChangeOrder(Long id);

    void unconfirmChangeOrder(Long id);

    void voidChangeOrder(Long id);

    EngChangeOrderRespVO getChangeOrderDetail(Long id);

    PageResult<EngChangeOrderRespVO> getChangeOrderPage(EngChangeOrderPageReqVO pageReqVO);

    List<EngChangeOrderRespVO> getUnmeasuredChangeOrderList(Long contractId, Long projectId);

    // ========== 附件 ==========

    Long createChangeOrderAttachment(@Valid EngChangeOrderAttachmentSaveReqVO createReqVO);

    void deleteChangeOrderAttachment(Long id);

    List<EngChangeOrderAttachmentRespVO> getChangeOrderAttachmentList(Long changeOrderId);

    // ========== 月度计量跨服务契约 ==========

    ErpEngChangeOrderDO getChangeOrder(Long id);

    List<ErpEngChangeOrderItemDO> getChangeOrderItems(Long changeOrderId);

    /**
     * 原子抢占变更签证单，供月度计量单整单导入使用
     *
     * @param id            变更签证单编号
     * @param measurementId 计量单编号
     * @param contractId    合同编号
     * @param projectId     项目编号
     * @return 抢占后的变更签证单
     */
    ErpEngChangeOrderDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId);

    /**
     * 导入计量前先加行锁并复核可导入状态，读取明细期间保持锁，避免 TOCTOU。
     *
     * @param currentMeasurementId 当前草稿计量单编号；允许沿用本单已占用的来源单，新建时传 null
     */
    ErpEngChangeOrderDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                           Long currentMeasurementId);

    /**
     * 释放某计量单占用的全部变更签证单
     */
    void releaseForMeasurement(Long measurementId);

    /**
     * 待计量池：已确认且未导入计量单
     */
    List<ErpEngChangeOrderDO> getUnmeasuredList(Long contractId, Long projectId);

}
