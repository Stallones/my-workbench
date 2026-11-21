package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoicePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceReceiverTypeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 发票与税费台账 Service 接口
 */
public interface ErpFinInvoiceService {

    PageResult<FinInvoiceRespVO> getFinInvoicePage(FinInvoicePageReqVO pageReqVO);

    FinInvoiceRespVO getFinInvoice(Long id);

    Long createFinInvoice(@Valid FinInvoiceSaveReqVO createReqVO);

    void updateFinInvoice(@Valid FinInvoiceSaveReqVO updateReqVO);

    void deleteFinInvoice(Long id);

    void voidFinInvoice(Long id);

    /**
     * 修改受票方归属：采购入库同步生成的发票仅允许该操作。
     */
    void updateReceiverType(@Valid FinInvoiceReceiverTypeReqVO reqVO);

    /**
     * 项目开票与税费汇总（只读）。
     */
    List<FinInvoiceProjectSummaryRespVO> getProjectSummary(FinInvoiceProjectSummaryReqVO reqVO);

    /**
     * 采购入库审核 / 登记收票后同步 SUPPLIER_IN 发票。
     *
     * 收票状态为已收票时 upsert 一条生效发票；未收票 / 反审核时同步作废。
     */
    void syncPurchaseInInvoice(ErpPurchaseInDO purchaseIn);

    /**
     * 采购入库反审核 / 改为未收票时作废其同步发票。
     */
    void voidPurchaseInInvoice(Long purchaseInId);

}
