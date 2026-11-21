package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkLinkDeductReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;

/**
 * erp 返工单 Service 接口
 *
 * OWNER 甲方原因可导入月度计量；SELF/SUPPLIER 仅做质量台账与追偿/扣款闭环。
 */
public interface ErpEngReworkService {

    // ========== 管理后台 ==========

    Long createRework(@Valid EngReworkSaveReqVO createReqVO);

    /**
     * 创建并一步确认（0 -> 10）
     */
    Long createAndConfirmRework(@Valid EngReworkSaveReqVO createReqVO);

    void updateRework(@Valid EngReworkSaveReqVO updateReqVO);

    void deleteRework(Long id);

    void confirmRework(Long id);

    void unconfirmRework(Long id);

    void voidRework(Long id);

    /**
     * 关联工资/退货/手工扣款，累计回写 deduct_amount
     */
    void linkDeduct(@Valid EngReworkLinkDeductReqVO reqVO);

    EngReworkRespVO getReworkDetail(Long id);

    PageResult<EngReworkRespVO> getReworkPage(EngReworkPageReqVO pageReqVO);

    List<EngReworkRespVO> getUnmeasuredOwnerReworkList(Long contractId, Long projectId);

    // ========== 附件 ==========

    Long createReworkAttachment(@Valid EngReworkAttachmentSaveReqVO createReqVO);

    void deleteReworkAttachment(Long id);

    List<EngReworkAttachmentRespVO> getReworkAttachmentList(Long reworkId);

    // ========== 月度计量跨服务契约 ==========

    ErpEngReworkDO getRework(Long id);

    List<ErpEngReworkItemDO> getReworkItems(Long reworkId);

    /**
     * 原子抢占甲方原因返工单，供月度计量单整单导入使用
     */
    ErpEngReworkDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId);

    /**
     * 导入计量前先加行锁并复核可导入状态，读取明细期间保持锁，避免 TOCTOU。
     *
     * @param currentMeasurementId 当前草稿计量单编号；允许沿用本单已占用的来源单，新建时传 null
     */
    ErpEngReworkDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                      Long currentMeasurementId);

    /**
     * 释放某计量单占用的全部返工单
     */
    void releaseForMeasurement(Long measurementId);

    /**
     * 待计量池：仅 OWNER 甲方原因、已确认且未导入计量单
     */
    List<ErpEngReworkDO> getUnmeasuredOwnerList(Long contractId, Long projectId);

    // ========== 其他收支赔款跨服务契约 ==========

    /**
     * 登记返工赔款/追偿金额（要求已确认且为供应商责任），累计不得超过返工核算金额
     *
     * @param reworkId   返工单编号
     * @param sourceType 来源单据类型
     * @param sourceId   来源单据编号
     * @param amount     本次赔款/追偿金额
     */
    void addDeductClaim(Long reworkId, String sourceType, Long sourceId, BigDecimal amount);

    /**
     * 反冲返工赔款/追偿金额，减到 0 时清空来源类型与来源编号
     */
    void reverseDeductClaim(Long reworkId, String sourceType, Long sourceId, BigDecimal amount);

}
