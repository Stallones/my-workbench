package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * ERP 采购清单 Service 接口
 */
public interface ErpPurchaseCatalogService {

    Long createPurchaseCatalog(@Valid ErpPurchaseCatalogSaveReqVO createReqVO);

    void updatePurchaseCatalog(@Valid ErpPurchaseCatalogSaveReqVO updateReqVO);

    void deletePurchaseCatalog(Long id);

    void updatePurchaseCatalogStatus(Long id, Integer status);

    ErpPurchaseCatalogDO getPurchaseCatalog(Long id);

    /**
     * 校验物料清单项存在且启用（status = 0），用于采购与库存过账。
     */
    ErpPurchaseCatalogDO validatePurchaseCatalogUsable(Long id);

    Map<Long, ErpPurchaseCatalogDO> getPurchaseCatalogMap(Collection<Long> ids);

    PageResult<ErpPurchaseCatalogDO> getPurchaseCatalogPage(ErpPurchaseCatalogPageReqVO pageReqVO);

    List<ErpPurchaseCatalogDO> getPurchaseCatalogList(Collection<Long> ids);

    List<ErpPurchaseCatalogDO> getPurchaseCatalogSimpleList(Long supplierId, String keyword, Integer status);

    /**
     * 获得指定供应商的物料清单完整列表（按最近采购日期与编号倒序）。
     */
    List<ErpPurchaseCatalogDO> getPurchaseCatalogListBySupplierId(Long supplierId, Integer status);

    /**
     * 采购订单行沉淀/复用采购清单：同供应商 + 名称 + 规格 + 单位 已存在则更新参考价与票税，否则新增。
     *
     * @return 采购清单项
     */
    ErpPurchaseCatalogDO upsertForPurchaseOrder(Long supplierId, String category, String name, String spec,
                                                String unit, BigDecimal refUnitPrice,
                                                String invoiceType, BigDecimal taxPercent);

    /**
     * 采购订单行沉淀/复用采购清单。
     *
     * @param deferFinancialSync true 时：已存在清单不刷新参考价/票税/分类；新建清单默认停用且参考价/税率归零，
     *                           待人工确认或订单审批通过后再回写
     */
    ErpPurchaseCatalogDO upsertForPurchaseOrder(Long supplierId, String category, String name, String spec,
                                                String unit, BigDecimal refUnitPrice,
                                                String invoiceType, BigDecimal taxPercent,
                                                boolean deferFinancialSync);

    /**
     * 采购订单审批通过时回写采购清单：最新参考价、票税、最近采购日、累计量/额。
     */
    void applyOrderApproveWriteBack(Long catalogId, BigDecimal refUnitPrice, String invoiceType,
                                    BigDecimal taxPercent, BigDecimal count, BigDecimal amount,
                                    LocalDate purchaseDate);

    /**
     * 采购订单反审批时回扣累计量/额（下限 0，不回滚参考价）。
     */
    void rollbackOrderApproveWriteBack(Long catalogId, BigDecimal count, BigDecimal amount);

}
