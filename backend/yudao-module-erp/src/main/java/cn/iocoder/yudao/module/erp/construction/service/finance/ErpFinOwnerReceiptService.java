package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import jakarta.validation.Valid;

/**
 * erp 甲方收款 Service 接口
 *
 * 草稿分配行只落库、不更新应收；过账/追加核销才在行锁内应用分配；
 * 作废已过账收款会反冲全部有效分配。
 */
public interface ErpFinOwnerReceiptService {

    /**
     * 创建甲方收款（草稿）
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createOwnerReceipt(@Valid OwnerReceiptSaveReqVO createReqVO);

    /**
     * 创建并过账甲方收款（一步）：草稿 -> 已过账
     *
     * 创建、过账在同一事务内执行，任一步失败整体回滚。
     *
     * @param createReqVO 创建信息
     * @return 收款编号
     */
    Long createAndPostOwnerReceipt(@Valid OwnerReceiptSaveReqVO createReqVO);

    /**
     * 更新甲方收款（仅草稿，整体替换分配行）
     *
     * @param updateReqVO 更新信息
     */
    void updateOwnerReceipt(@Valid OwnerReceiptSaveReqVO updateReqVO);

    /**
     * 删除甲方收款（仅草稿）
     *
     * @param id 编号
     */
    void deleteOwnerReceipt(Long id);

    /**
     * 过账甲方收款：应用分配、置已过账
     *
     * @param id 编号
     */
    void postOwnerReceipt(Long id);

    /**
     * 出纳确认收款并过账：补齐出纳字段、重算净额，复用收款过账
     *
     * @param reqVO 确认信息
     */
    void confirmPostOwnerReceipt(@Valid OwnerReceiptConfirmReqVO reqVO);

    /**
     * 出纳退回待确认收款：记录原因、作废草稿分配并置已退回
     *
     * @param reqVO 退回信息
     */
    void returnOwnerReceipt(@Valid CashSettlementReturnReqVO reqVO);

    /**
     * 已过账收款追加核销
     *
     * @param reqVO 追加核销信息
     */
    void allocateOwnerReceipt(@Valid ReceiptAllocationReqVO reqVO);

    /**
     * 作废甲方收款：已过账时反冲分配
     *
     * @param id 编号
     */
    void voidOwnerReceipt(Long id);

    /**
     * 获得甲方收款（含分配明细）
     *
     * @param id 编号
     * @return 收款
     */
    OwnerReceiptRespVO getOwnerReceipt(Long id);

    /**
     * 获得甲方收款分页
     *
     * @param pageReqVO 分页查询
     * @return 分页
     */
    PageResult<OwnerReceiptRespVO> getOwnerReceiptPage(OwnerReceiptPageReqVO pageReqVO);

}
