package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * erp 应收 Service 接口
 *
 * 手工来源（SETTLEMENT/ADVANCE/OPENING/OTHER）开放 CRUD/作废；
 * 自动来源（MEASUREMENT/RETAINAGE）只能通过源单服务调用内部方法生成/作废。
 */
public interface ErpFinReceivableService {

    /**
     * 手工创建应收
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createManualReceivable(@Valid ReceivableSaveReqVO createReqVO);

    /**
     * 更新手工应收
     *
     * @param updateReqVO 更新信息
     */
    void updateReceivable(@Valid ReceivableSaveReqVO updateReqVO);

    /**
     * 删除手工应收（仅无来源、无分配、未收款）
     *
     * @param id 编号
     */
    void deleteReceivable(Long id);

    /**
     * 作废手工应收（仅未收款、无分配）
     *
     * @param id 编号
     */
    void voidReceivable(Long id);

    /**
     * 获得应收
     *
     * @param id 编号
     * @return 应收
     */
    ReceivableRespVO getReceivable(Long id);

    /**
     * 获得应收分页
     *
     * @param pageReqVO 分页查询
     * @return 应收分页
     */
    PageResult<ReceivableRespVO> getReceivablePage(ReceivablePageReqVO pageReqVO);

    /**
     * 获得未收应收列表（分配选择器）
     *
     * @param projectId  项目编号，可为空
     * @param contractId 合同编号，可为空
     * @return 未收应收列表
     */
    List<ReceivableSimpleRespVO> getUnreceivedReceivableList(Long projectId, Long contractId);

    /**
     * 应用收款核销：行锁应收，复核状态/未收金额后回写已收/未收/状态
     *
     * @param receivableId 应收编号
     * @param amount       核销金额
     */
    void applyReceiptAllocation(Long receivableId, BigDecimal amount);

    /**
     * 反冲收款核销：行锁应收，回退已收/未收/状态
     *
     * @param receivableId 应收编号
     * @param amount       反冲金额
     */
    void reverseReceiptAllocation(Long receivableId, BigDecimal amount);

    // ========== 内部方法：供计量/质保金释放等源单服务调用 ==========

    /**
     * 创建自动来源应收（同事务调用）
     *
     * @param sourceType      来源类型，MEASUREMENT/RETAINAGE
     * @param sourceId        来源单据编号
     * @param sourceNo        来源单据号快照
     * @param projectId       项目编号
     * @param contractId      合同编号
     * @param receivableDate  应收日期
     * @param amount          应收金额，>= 0
     * @param paymentPlanId   付款计划编号，可为空
     * @param dueDate         到期日，不能为空
     * @param dueDateSource   到期日来源
     * @param remark          备注
     * @return 应收
     */
    ErpFinReceivableDO createAutoReceivable(ReceivableSourceTypeEnum sourceType, Long sourceId, String sourceNo,
                                                  Long projectId, Long contractId, LocalDate receivableDate,
                                                  BigDecimal amount, Long paymentPlanId, LocalDate dueDate,
                                                  DueDateSourceEnum dueDateSource, String remark);

    /**
     * 按来源获得有效应收（不含已作废）
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     * @return 应收，可为空
     */
    ErpFinReceivableDO getReceivableBySource(String sourceType, Long sourceId);

    /**
     * 按来源作废自动应收（同事务调用）：要求未收款、无有效分配
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     */
    void voidAutoReceivableBySource(String sourceType, Long sourceId);

    /**
     * 按合同账期计算到期日：baseDate + contract.paymentDays（缺省 30）
     *
     * @param baseDate   基准日期（计量日/应收日期）
     * @param contractId 合同编号
     * @return 到期日
     */
    LocalDate calculateDueDate(LocalDate baseDate, Long contractId);

}
