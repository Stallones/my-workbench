package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInInvoiceSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRegisterInvoiceReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpPreviousBStockRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * ERP 采购入库 Service 接口
 *
 * @author 芋道源码
 */
public interface ErpPurchaseInService {

    /**
     * 创建采购入库
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPurchaseIn(@Valid ErpPurchaseInSaveReqVO createReqVO);

    /**
     * 更新采购入库
     *
     * @param updateReqVO 更新信息
     */
    void updatePurchaseIn(@Valid ErpPurchaseInSaveReqVO updateReqVO);

    /**
     * 更新采购入库的状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updatePurchaseInStatus(Long id, Integer status);

    /**
     * 更新采购入库的状态；审核时可顺手核销当前现场仓的前批 B 料结存。
     *
     * @param id                        编号
     * @param status                    状态
     * @param clearPreviousBoqItemIds   需在本次入库前按 FIFO 清零的 B 料 BOQ 编号，可为空
     */
    void updatePurchaseInStatus(Long id, Integer status, List<Long> clearPreviousBoqItemIds);

    /**
     * 一键退回采购订单：若已入库则先反冲库存/成本/同步发票并回扣订单入库数，再删除入库单并将关联采购订单退回待确认草稿。
     *
     * @param id 采购入库编号
     */
    void returnPurchaseInToOrder(Long id);

    /**
     * 从采购入库上游页面退回采购订单：仅允许待入库（status=10）；已入库须在应付台账退回
     *
     * @param id 采购入库编号
     */
    void returnPendingPurchaseInToOrder(Long id);

    /**
     * 从应付台账退回已入库采购入库单：退回一格至待入库（status=10），反冲库存/成本/同步票并记录退回原因
     *
     * @param id           采购入库编号
     * @param returnReason 退回原因
     */
    void returnPurchaseInFromPayable(Long id, String returnReason);

    /**
     * 获得本次采购入库涉及的当前现场仓 B 料旧结存。
     *
     * @param id 采购入库编号
     * @return 旧结存清单
     */
    List<ErpPreviousBStockRespVO> getPreviousBStock(Long id);

    /**
     * 更新采购入库的付款金额
     *
     * @param id 编号
     * @param paymentPrice 付款金额
     */
    void updatePurchaseInPaymentPrice(Long id, BigDecimal paymentPrice);

    /**
     * 删除采购入库
     *
     * @param ids 编号数组
     */
    void deletePurchaseIn(List<Long> ids);

    /**
     * 获得采购入库
     *
     * @param id 编号
     * @return 采购入库
     */
    ErpPurchaseInDO getPurchaseIn(Long id);

    /**
     * 校验采购入库，已经审核通过
     *
     * @param id 编号
     * @return 采购入库
     */
    ErpPurchaseInDO validatePurchaseIn(Long id);

    /**
     * 获得采购入库分页
     *
     * @param pageReqVO 分页查询
     * @return 采购入库分页
     */
    PageResult<ErpPurchaseInDO> getPurchaseInPage(ErpPurchaseInPageReqVO pageReqVO);

    /**
     * 已审核入库单登记/修改收票信息，不改动库存与成本。
     *
     * @param reqVO 收票信息
     */
    void registerPurchaseInInvoice(@Valid ErpPurchaseInRegisterInvoiceReqVO reqVO);

    /**
     * 按分页筛选条件汇总已审核入库单票税。
     *
     * @param pageReqVO 筛选条件
     * @return 汇总
     */
    ErpPurchaseInInvoiceSummaryRespVO getPurchaseInInvoiceSummary(ErpPurchaseInPageReqVO pageReqVO);

    // ==================== 采购入库项 ====================

    /**
     * 获得采购入库项列表
     *
     * @param inId 采购入库编号
     * @return 采购入库项列表
     */
    List<ErpPurchaseInItemDO> getPurchaseInItemListByInId(Long inId);

    /**
     * 获得采购入库项 List
     *
     * @param inIds 采购入库编号数组
     * @return 采购入库项 List
     */
    List<ErpPurchaseInItemDO> getPurchaseInItemListByInIds(Collection<Long> inIds);

    /**
     * 获得引用指定产品的采购入库项数量
     *
     * @param productId 产品编号
     * @return 数量
     */
    Long getPurchaseInItemCountByProductId(Long productId);

    /**
     * 采购订单审核通过时，按 1:1 规则自动生成待审核采购入库草稿。
     *
     * @param purchaseOrder 已审核采购订单
     * @param orderItems    采购订单明细
     * @return 新建采购入库单编号
     */
    Long createDraftFromApprovedOrder(ErpPurchaseOrderDO purchaseOrder, List<ErpPurchaseOrderItemDO> orderItems);

    /**
     * 采购订单反审核前清理关联采购入库草稿；若入库单已审核、已付款或已收票则拒绝。
     *
     * @param orderId 采购订单编号
     */
    void deleteDraftByOrderIdOnOrderUnapprove(Long orderId);

}
