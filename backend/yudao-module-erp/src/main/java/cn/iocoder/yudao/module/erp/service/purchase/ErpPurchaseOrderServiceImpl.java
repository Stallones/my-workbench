package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 采购订单 Service 实现类
 *
 * 采购订单只表达采购承诺，不写库存；明细自动沉淀采购清单，
 * 手填辅材自动创建/复用项目级 MATERIAL，保证后续入库、批次与成本链路可用。
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpPurchaseOrderServiceImpl implements ErpPurchaseOrderService {

    private static final String SOURCE_ORDER_AUTO = "ORDER_AUTO";
    private static final int STATUS_DISABLE = 1;

    @Resource
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Resource
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;

    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Resource
    private ErpSupplierService supplierService;
    @Resource
    private ErpAccountService accountService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpDocumentAttachmentService documentAttachmentService;
    @Resource
    @Lazy
    private ErpPurchaseInService purchaseInService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseOrder(ErpPurchaseOrderSaveReqVO createReqVO) {
        return createPurchaseOrder(createReqVO, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseOrder(ErpPurchaseOrderSaveReqVO createReqVO, boolean deferCatalogFinancialSync) {
        Long contractId = normalizeContractId(createReqVO.getContractId());
        // 1.1 校验项目现场仓
        validateProjectWarehouse(createReqVO.getProjectId(), createReqVO.getWarehouseId());
        // 1.2 校验供应商、结算账户、票税
        supplierService.validateSupplier(createReqVO.getSupplierId());
        if (createReqVO.getAccountId() != null) {
            accountService.validateAccount(createReqVO.getAccountId());
        }
        String invoiceType = normalizeInvoiceType(createReqVO.getInvoiceType());
        BigDecimal defaultTaxPercent = normalizeTaxPercent(createReqVO.getDefaultTaxPercent());
        // 1.3 生成订单号，并校验唯一性
        String no = noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX);
        if (purchaseOrderMapper.selectByNo(no) != null) {
            throw exception(PURCHASE_ORDER_NO_EXISTS);
        }

        List<String> attachmentUrls = PurchaseAttachmentSupport.resolveIncomingUrls(
                createReqVO.getProofImages(), createReqVO.getFileUrl());
        List<String> paymentProofUrls = PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(
                createReqVO.getPaymentProofImages());
        // 2.1 构建订单头（允许 0 明细）
        ErpPurchaseOrderDO purchaseOrder = BeanUtils.toBean(createReqVO, ErpPurchaseOrderDO.class, in -> in
                .setNo(no).setStatus(ErpAuditStatus.PROCESS.getStatus()).setContractId(contractId)
                .setInvoiceType(invoiceType).setDefaultTaxPercent(defaultTaxPercent)
                .setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(attachmentUrls)));
        List<ErpPurchaseOrderItemDO> purchaseOrderItems = new ArrayList<>();
        if (CollUtil.isNotEmpty(createReqVO.getItems())) {
            Set<Long> usedCatalogIds = new HashSet<>();
            for (ErpPurchaseOrderSaveReqVO.Item reqItem : createReqVO.getItems()) {
                purchaseOrderItems.add(buildOrderItem(purchaseOrder, reqItem.getCatalogId(),
                        reqItem.getCategory(), reqItem.getItemName(),
                        reqItem.getSpec(), reqItem.getUnit(), reqItem.getCount(),
                        reqItem.getPurchasePrice(), reqItem.getTaxPercent(), reqItem.getRemark(),
                        usedCatalogIds, Collections.emptySet(), deferCatalogFinancialSync));
            }
        }
        calculateTotalPrice(purchaseOrder, purchaseOrderItems, createReqVO.getDiscountPrice() != null);
        purchaseOrderMapper.insert(purchaseOrder);
        if (documentAttachmentService != null && CollUtil.isNotEmpty(attachmentUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_ORDER,
                    purchaseOrder.getId(), PurchaseAttachmentSupport.toCreateReqs(attachmentUrls));
        }
        if (documentAttachmentService != null && CollUtil.isNotEmpty(paymentProofUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF,
                    purchaseOrder.getId(), PurchaseAttachmentSupport.toCreateReqs(paymentProofUrls));
        }
        // 2.2 插入订单项
        if (CollUtil.isNotEmpty(purchaseOrderItems)) {
            purchaseOrderItems.forEach(o -> o.setOrderId(purchaseOrder.getId()));
            purchaseOrderItemMapper.insertBatch(purchaseOrderItems);
        }
        return purchaseOrder.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseOrder(ErpPurchaseOrderSaveReqVO updateReqVO) {
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        // 1.1 行锁校验存在
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderMapper.selectByIdForUpdate(updateReqVO.getId());
        if (purchaseOrder == null) {
            throw exception(PURCHASE_ORDER_NOT_EXISTS);
        }
        if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseOrder.getStatus())) {
            throw exception(PURCHASE_ORDER_UPDATE_FAIL_APPROVE, purchaseOrder.getNo());
        }
        boolean replaceItems = updateReqVO.getItems() != null;
        List<ErpPurchaseOrderItemDO> storedItems =
                purchaseOrderItemMapper.selectListByOrderId(updateReqVO.getId());
        List<ErpPurchaseOrderItemDO> existingItems = replaceItems ? null : storedItems;
        Set<Long> existingCatalogIds = convertSet(storedItems, ErpPurchaseOrderItemDO::getCatalogId);
        // 1.2 仅更新主表（items == null）且已有明细时，锁定项目/合同/现场仓/供应商
        if (!replaceItems && CollUtil.isNotEmpty(existingItems)
                && (!Objects.equals(purchaseOrder.getProjectId(), updateReqVO.getProjectId())
                || !Objects.equals(normalizeContractId(purchaseOrder.getContractId()), contractId)
                || !Objects.equals(purchaseOrder.getWarehouseId(), updateReqVO.getWarehouseId())
                || !Objects.equals(purchaseOrder.getSupplierId(), updateReqVO.getSupplierId()))) {
            throw exception(PURCHASE_ORDER_HEADER_LOCKED_BY_ITEMS);
        }
        // 1.3 校验项目现场仓、供应商、结算账户、票税
        validateProjectWarehouse(updateReqVO.getProjectId(), updateReqVO.getWarehouseId());
        supplierService.validateSupplier(updateReqVO.getSupplierId());
        if (updateReqVO.getAccountId() != null) {
            accountService.validateAccount(updateReqVO.getAccountId());
        }
        String invoiceType = normalizeInvoiceType(updateReqVO.getInvoiceType());
        BigDecimal defaultTaxPercent = normalizeTaxPercent(updateReqVO.getDefaultTaxPercent());

        // 2.1 构建主表更新对象；可空字段显式置空
        List<String> incomingAttachments = PurchaseAttachmentSupport.resolveIncomingUrls(
                updateReqVO.getProofImages(), updateReqVO.getFileUrl());
        List<String> incomingPaymentProofs = PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(
                updateReqVO.getPaymentProofImages());
        ErpPurchaseOrderDO updateObj = BeanUtils.toBean(updateReqVO, ErpPurchaseOrderDO.class)
                .setContractId(contractId).setInvoiceType(invoiceType)
                .setDefaultTaxPercent(defaultTaxPercent);
        if (incomingAttachments != null) {
            updateObj.setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(incomingAttachments));
        }
        // 2.2 全单编辑（items != null）时按新表头重建明细，否则沿用既有明细重算合计
        List<ErpPurchaseOrderItemDO> finalItems;
        if (replaceItems) {
            List<ErpPurchaseOrderItemDO> newItems = new ArrayList<>(updateReqVO.getItems().size());
            Set<Long> usedCatalogIds = new HashSet<>();
            for (ErpPurchaseOrderSaveReqVO.Item reqItem : updateReqVO.getItems()) {
                newItems.add(buildOrderItem(updateObj, reqItem.getCatalogId(),
                        reqItem.getCategory(), reqItem.getItemName(),
                        reqItem.getSpec(), reqItem.getUnit(), reqItem.getCount(),
                        reqItem.getPurchasePrice(), reqItem.getTaxPercent(), reqItem.getRemark(),
                        usedCatalogIds, existingCatalogIds, false));
            }
            purchaseOrderItemMapper.deleteByOrderId(updateReqVO.getId());
            if (CollUtil.isNotEmpty(newItems)) {
                newItems.forEach(o -> o.setOrderId(updateReqVO.getId()));
                purchaseOrderItemMapper.insertBatch(newItems);
            }
            finalItems = newItems;
        } else {
            finalItems = existingItems;
        }
        calculateTotalPrice(updateObj, finalItems, updateReqVO.getDiscountPrice() != null);
        LambdaUpdateWrapper<ErpPurchaseOrderDO> updateWrapper = new LambdaUpdateWrapper<ErpPurchaseOrderDO>()
                .eq(ErpPurchaseOrderDO::getId, updateReqVO.getId())
                .set(updateObj.getAccountId() == null, ErpPurchaseOrderDO::getAccountId, null)
                .set(updateObj.getArrivalDate() == null, ErpPurchaseOrderDO::getArrivalDate, null)
                .set(updateObj.getTruckNo() == null, ErpPurchaseOrderDO::getTruckNo, null)
                .set(updateObj.getDepositPrice() == null, ErpPurchaseOrderDO::getDepositPrice, null)
                .set(updateObj.getFileUrl() == null, ErpPurchaseOrderDO::getFileUrl, null)
                .set(updateObj.getRemark() == null, ErpPurchaseOrderDO::getRemark, null);
        purchaseOrderMapper.update(updateObj, updateWrapper);
        if (documentAttachmentService != null) {
            if (incomingAttachments != null) {
                documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_ORDER,
                        updateReqVO.getId(), PurchaseAttachmentSupport.toCreateReqs(incomingAttachments));
            } else if (updateObj.getFileUrl() == null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_ORDER,
                        updateReqVO.getId());
            }
            if (incomingPaymentProofs != null) {
                documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF,
                        updateReqVO.getId(), PurchaseAttachmentSupport.toCreateReqs(incomingPaymentProofs));
            }
        }
    }

    private void calculateTotalPrice(ErpPurchaseOrderDO purchaseOrder, List<ErpPurchaseOrderItemDO> purchaseOrderItems,
                                     boolean useExplicitDiscountPrice) {
        List<ErpPurchaseOrderItemDO> items = purchaseOrderItems != null ? purchaseOrderItems : List.of();
        purchaseOrder.setTotalCount(getSumValue(items, ErpPurchaseOrderItemDO::getCount, BigDecimal::add, BigDecimal.ZERO));
        purchaseOrder.setTotalProductPrice(getSumValue(items, ErpPurchaseOrderItemDO::getTotalPrice, BigDecimal::add, BigDecimal.ZERO));
        purchaseOrder.setTotalTaxPrice(getSumValue(items, ErpPurchaseOrderItemDO::getTaxPrice, BigDecimal::add, BigDecimal.ZERO));
        BigDecimal gross = purchaseOrder.getTotalProductPrice().add(purchaseOrder.getTotalTaxPrice());
        // 计算优惠/抹零价格
        if (useExplicitDiscountPrice) {
            BigDecimal discountPrice = nullToZero(purchaseOrder.getDiscountPrice()).setScale(2, RoundingMode.HALF_UP);
            if (discountPrice.signum() < 0 || discountPrice.compareTo(gross) > 0) {
                throw exception(PURCHASE_ORDER_DISCOUNT_PRICE_INVALID, discountPrice, gross);
            }
            purchaseOrder.setDiscountPrice(discountPrice);
            purchaseOrder.setDiscountPercent(gross.signum() > 0 && discountPrice.signum() > 0
                    ? discountPrice.multiply(BigDecimal.valueOf(100)).divide(gross, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO);
        } else {
            if (purchaseOrder.getDiscountPercent() == null) {
                purchaseOrder.setDiscountPercent(BigDecimal.ZERO);
            }
            purchaseOrder.setDiscountPrice(MoneyUtils.priceMultiplyPercent(gross, purchaseOrder.getDiscountPercent()));
        }
        purchaseOrder.setTotalPrice(gross.subtract(purchaseOrder.getDiscountPrice()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseOrderStatus(Long id, Integer status) {
        boolean approve = ErpAuditStatus.APPROVE.getStatus().equals(status);
        // 1.1 行锁校验存在
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderMapper.selectByIdForUpdate(id);
        if (purchaseOrder == null) {
            throw exception(PURCHASE_ORDER_NOT_EXISTS);
        }
        // 1.2 校验状态
        if (purchaseOrder.getStatus().equals(status)) {
            throw exception(approve ? PURCHASE_ORDER_APPROVE_FAIL : PURCHASE_ORDER_PROCESS_FAIL);
        }
        // 1.3 审批前校验明细非空与支付截图必填
        List<ErpPurchaseOrderItemDO> items = purchaseOrderItemMapper.selectListByOrderId(id);
        if (approve && CollUtil.isEmpty(items)) {
            throw exception(PURCHASE_ORDER_ITEM_EMPTY);
        }
        if (approve && (documentAttachmentService == null
                || !documentAttachmentService.hasAttachments(
                        DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, id))) {
            throw exception(PURCHASE_ORDER_PAYMENT_PROOF_REQUIRED);
        }
        // 1.4 存在采购退货单，无法反审核
        if (!approve && nullToZero(purchaseOrder.getReturnCount()).compareTo(BigDecimal.ZERO) > 0) {
            throw exception(PURCHASE_ORDER_PROCESS_FAIL_EXISTS_RETURN);
        }
        // 1.5 反审核前自动清理关联采购入库草稿；若入库单已审核/付款/收票则阻断
        if (!approve) {
            if (purchaseInService != null) {
                purchaseInService.deleteDraftByOrderIdOnOrderUnapprove(id);
            } else if (nullToZero(purchaseOrder.getInCount()).compareTo(BigDecimal.ZERO) > 0
                    || (purchaseInMapper != null && CollUtil.isNotEmpty(purchaseInMapper.selectListByOrderId(id)))) {
                throw exception(PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN);
            }
        }

        // 2. 更新状态
        int updateCount = purchaseOrderMapper.updateByIdAndStatus(id, purchaseOrder.getStatus(),
                new ErpPurchaseOrderDO().setStatus(status));
        if (updateCount == 0) {
            throw exception(approve ? PURCHASE_ORDER_APPROVE_FAIL : PURCHASE_ORDER_PROCESS_FAIL);
        }
        // 3. 回写采购清单累计量/最近价（反审批回扣，不回滚参考价）
        LocalDate purchaseDate = purchaseOrder.getOrderTime() != null
                ? purchaseOrder.getOrderTime().toLocalDate() : LocalDate.now();
        for (ErpPurchaseOrderItemDO item : items) {
            if (item.getCatalogId() == null) {
                continue;
            }
            BigDecimal amount = nullToZero(item.getTotalPrice()).add(nullToZero(item.getTaxPrice()));
            if (approve) {
                purchaseCatalogService.applyOrderApproveWriteBack(item.getCatalogId(),
                        item.getPurchasePrice(), purchaseOrder.getInvoiceType(), item.getTaxPercent(),
                        item.getCount(), amount, purchaseDate);
            } else {
                purchaseCatalogService.rollbackOrderApproveWriteBack(item.getCatalogId(),
                        item.getCount(), amount);
            }
        }
        // 4. 审核通过后自动生成 1:1 采购入库单草稿
        if (approve && purchaseInService != null) {
            purchaseInService.createDraftFromApprovedOrder(purchaseOrder, items);
        }
    }

    // ==================== 订单项 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseOrderItem(ErpPurchaseOrderItemSaveReqVO reqVO) {
        ErpPurchaseOrderDO order = validateOrderEditable(reqVO.getOrderId());
        Set<Long> usedCatalogIds = convertSet(
                purchaseOrderItemMapper.selectListByOrderId(order.getId()),
                ErpPurchaseOrderItemDO::getCatalogId);
        ErpPurchaseOrderItemDO item = buildOrderItem(order, reqVO.getCatalogId(),
                reqVO.getCategory(), reqVO.getItemName(), reqVO.getSpec(), reqVO.getUnit(),
                reqVO.getCount(), reqVO.getPurchasePrice(), reqVO.getTaxPercent(), reqVO.getRemark(),
                usedCatalogIds, Collections.emptySet(), false);
        item.setOrderId(order.getId());
        purchaseOrderItemMapper.insert(item);
        recalculateOrderTotals(order.getId());
        return item.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseOrderItem(ErpPurchaseOrderItemSaveReqVO reqVO) {
        ErpPurchaseOrderDO order = validateOrderEditable(reqVO.getOrderId());
        ErpPurchaseOrderItemDO oldItem = reqVO.getId() != null
                ? purchaseOrderItemMapper.selectById(reqVO.getId()) : null;
        if (oldItem == null || !Objects.equals(oldItem.getOrderId(), order.getId())) {
            throw exception(PURCHASE_ORDER_ITEM_NOT_EXISTS);
        }
        Set<Long> usedCatalogIds = convertSet(
                purchaseOrderItemMapper.selectListByOrderId(order.getId()),
                ErpPurchaseOrderItemDO::getCatalogId);
        Set<Long> existingCatalogIds = new HashSet<>(usedCatalogIds);
        if (oldItem.getCatalogId() != null) {
            usedCatalogIds.remove(oldItem.getCatalogId());
        }
        ErpPurchaseOrderItemDO item = buildOrderItem(order, reqVO.getCatalogId(),
                reqVO.getCategory(), reqVO.getItemName(), reqVO.getSpec(), reqVO.getUnit(),
                reqVO.getCount(), reqVO.getPurchasePrice(), reqVO.getTaxPercent(), reqVO.getRemark(),
                usedCatalogIds, existingCatalogIds, false);
        item.setId(oldItem.getId());
        item.setOrderId(order.getId());
        purchaseOrderItemMapper.updateById(item);
        recalculateOrderTotals(order.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePurchaseOrderItem(Long id) {
        ErpPurchaseOrderItemDO item = purchaseOrderItemMapper.selectById(id);
        if (item == null) {
            throw exception(PURCHASE_ORDER_ITEM_NOT_EXISTS);
        }
        validateOrderEditable(item.getOrderId());
        purchaseOrderItemMapper.deleteById(id);
        recalculateOrderTotals(item.getOrderId());
    }

    /**
     * 构建订单明细：
     * 模式 A 选物料清单（可跨供应商比价复用）；模式 B 手填辅材并自动沉淀物料清单。
     */
    private ErpPurchaseOrderItemDO buildOrderItem(ErpPurchaseOrderDO order, Long catalogId,
                                                  String category, String itemName, String spec, String unit,
                                                  BigDecimal count, BigDecimal purchasePrice, BigDecimal taxPercent,
                                                  String remark, Set<Long> usedCatalogIds,
                                                  Set<Long> existingOrderCatalogIds,
                                                  boolean deferCatalogFinancialSync) {
        // 1. 数量校验
        if (count == null || count.signum() <= 0) {
            throw exception(PURCHASE_ORDER_ITEM_COUNT_INVALID);
        }
        // 2. 指定物料清单时校验存在并启用；否则按手填字段匹配/沉淀
        ErpPurchaseCatalogDO catalog = catalogId != null
                ? resolveOrderItemCatalog(catalogId, existingOrderCatalogIds) : null;
        String name;
        String normalizedSpec;
        String normalizedUnit;
        if (catalog != null) {
            name = catalog.getName();
            normalizedSpec = StrUtil.subPre(normalizeSpec(catalog.getSpec()), 128);
            normalizedUnit = catalog.getUnit();
        } else {
            name = requireText(itemName, PURCHASE_ORDER_ITEM_NAME_REQUIRED);
            normalizedSpec = StrUtil.subPre(normalizeSpec(spec), 128);
            normalizedUnit = requireText(unit, PURCHASE_ORDER_ITEM_UNIT_REQUIRED);
        }
        String normalizedCategory = normalizeCategory(
                StrUtil.isNotBlank(category) ? category : (catalog != null ? catalog.getCategory() : null));
        // 3. 单价/税率：本次录入 > 物料清单参考 > 默认 0 / 订单默认税率
        BigDecimal price = purchasePrice != null ? purchasePrice
                : (catalog != null && catalog.getRefUnitPrice() != null
                ? catalog.getRefUnitPrice() : BigDecimal.ZERO);
        if (price.signum() < 0) {
            throw exception(PURCHASE_ORDER_ITEM_PRICE_INVALID);
        }
        BigDecimal tax = taxPercent != null ? taxPercent
                : (catalog != null && catalog.getDefaultTaxPercent() != null
                ? catalog.getDefaultTaxPercent() : order.getDefaultTaxPercent());
        tax = normalizeTaxPercent(tax);
        // 4. 物料清单沉淀/跨供应商复用
        ErpPurchaseCatalogDO targetCatalog = catalog;
        if (targetCatalog == null || !Objects.equals(targetCatalog.getSupplierId(), order.getSupplierId())) {
            String invoiceType = catalog != null ? catalog.getDefaultInvoiceType() : order.getInvoiceType();
            targetCatalog = deferCatalogFinancialSync
                    ? purchaseCatalogService.upsertForPurchaseOrder(
                            order.getSupplierId(), normalizedCategory, name, normalizedSpec,
                            normalizedUnit, price, invoiceType, tax, true)
                    : purchaseCatalogService.upsertForPurchaseOrder(
                            order.getSupplierId(), normalizedCategory, name, normalizedSpec,
                            normalizedUnit, price, invoiceType, tax);
        }
        if (!usedCatalogIds.add(targetCatalog.getId())) {
            throw exception(PURCHASE_ORDER_ITEM_BOQ_DUPLICATE, targetCatalog.getId());
        }
        // 5. 组装明细（全面解耦 erp_boq_item，仅绑定 catalogId）
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO()
                .setCatalogId(targetCatalog.getId())
                .setBoqItemId(null)
                .setCategory(normalizedCategory)
                .setItemCode(targetCatalog.getCode())
                .setItemName(targetCatalog.getName())
                .setSpec(StrUtil.subPre(StrUtil.nullToEmpty(targetCatalog.getSpec()), 128))
                .setUnit(targetCatalog.getUnit())
                .setPurchasePrice(price)
                .setCount(count)
                .setTaxPercent(tax)
                .setRemark(remark);
        item.setTotalPrice(MoneyUtils.priceMultiply(price, count));
        item.setTaxPrice(MoneyUtils.priceMultiplyPercent(item.getTotalPrice(), tax));
        item.setProductId(null);
        item.setProductUnitId(null);
        return item;
    }

    /**
     * 待审核订单编辑时，允许沿用本单已有的停用 ORDER_AUTO 目录；
     * 新选目录或人工停用目录仍按停用校验拦截。
     */
    private ErpPurchaseCatalogDO resolveOrderItemCatalog(Long catalogId, Set<Long> existingOrderCatalogIds) {
        try {
            return purchaseCatalogService.validatePurchaseCatalogUsable(catalogId);
        } catch (ServiceException ex) {
            if (!Objects.equals(PURCHASE_CATALOG_DISABLED.getCode(), ex.getCode())
                    || !existingOrderCatalogIds.contains(catalogId)) {
                throw ex;
            }
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.getPurchaseCatalog(catalogId);
            if (catalog != null
                    && SOURCE_ORDER_AUTO.equals(catalog.getSourceType())
                    && Integer.valueOf(STATUS_DISABLE).equals(catalog.getStatus())) {
                return catalog;
            }
            throw ex;
        }
    }

    private ErpPurchaseOrderDO validateOrderEditable(Long orderId) {
        ErpPurchaseOrderDO order = purchaseOrderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw exception(PURCHASE_ORDER_NOT_EXISTS);
        }
        if (ErpAuditStatus.APPROVE.getStatus().equals(order.getStatus())) {
            throw exception(PURCHASE_ORDER_ITEM_UPDATE_FAIL_APPROVE);
        }
        return order;
    }

    private void recalculateOrderTotals(Long orderId) {
        ErpPurchaseOrderDO order = purchaseOrderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        List<ErpPurchaseOrderItemDO> items = purchaseOrderItemMapper.selectListByOrderId(orderId);
        BigDecimal gross = getSumValue(items, ErpPurchaseOrderItemDO::getTotalPrice, BigDecimal::add, BigDecimal.ZERO)
                .add(getSumValue(items, ErpPurchaseOrderItemDO::getTaxPrice, BigDecimal::add, BigDecimal.ZERO));
        boolean useExplicitDiscountPrice = order.getDiscountPrice() != null && order.getDiscountPrice().signum() > 0;
        if (useExplicitDiscountPrice && order.getDiscountPrice().compareTo(gross) > 0) {
            order.setDiscountPrice(gross);
        }
        calculateTotalPrice(order, items, useExplicitDiscountPrice);
        purchaseOrderMapper.updateById(new ErpPurchaseOrderDO()
                .setId(orderId)
                .setTotalCount(order.getTotalCount())
                .setTotalProductPrice(order.getTotalProductPrice())
                .setTotalTaxPrice(order.getTotalTaxPrice())
                .setDiscountPercent(order.getDiscountPercent())
                .setDiscountPrice(order.getDiscountPrice())
                .setTotalPrice(order.getTotalPrice()));
    }

    @Override
    public void updatePurchaseOrderInCount(Long id, Map<Long, BigDecimal> inCountMap) {
        List<ErpPurchaseOrderItemDO> orderItems = purchaseOrderItemMapper.selectListByOrderId(id);
        // 1. 更新每个采购订单项
        orderItems.forEach(item -> {
            BigDecimal inCount = inCountMap.getOrDefault(item.getId(), BigDecimal.ZERO);
            if (item.getInCount().compareTo(inCount) == 0) {
                return;
            }
            if (inCount.compareTo(item.getCount()) > 0) {
                throw exception(PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED,
                        item.getItemName(), item.getCount());
            }
            purchaseOrderItemMapper.updateById(new ErpPurchaseOrderItemDO().setId(item.getId()).setInCount(inCount));
        });
        // 2. 更新采购订单
        BigDecimal totalInCount = getSumValue(inCountMap.values(), value -> value, BigDecimal::add, BigDecimal.ZERO);
        purchaseOrderMapper.updateById(new ErpPurchaseOrderDO().setId(id).setInCount(totalInCount));
    }

    @Override
    public void updatePurchaseOrderReturnCount(Long orderId, Map<Long, BigDecimal> returnCountMap) {
        List<ErpPurchaseOrderItemDO> orderItems = purchaseOrderItemMapper.selectListByOrderId(orderId);
        // 1. 更新每个采购订单项
        orderItems.forEach(item -> {
            BigDecimal returnCount = returnCountMap.getOrDefault(item.getId(), BigDecimal.ZERO);
            if (item.getReturnCount().compareTo(returnCount) == 0) {
                return;
            }
            if (returnCount.compareTo(item.getInCount()) > 0) {
                throw exception(PURCHASE_ORDER_ITEM_RETURN_FAIL_IN_EXCEED,
                        item.getItemName(), item.getInCount());
            }
            purchaseOrderItemMapper.updateById(new ErpPurchaseOrderItemDO().setId(item.getId()).setReturnCount(returnCount));
        });
        // 2. 更新采购订单
        BigDecimal totalReturnCount = getSumValue(returnCountMap.values(), value -> value, BigDecimal::add, BigDecimal.ZERO);
        purchaseOrderMapper.updateById(new ErpPurchaseOrderDO().setId(orderId).setReturnCount(totalReturnCount));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePurchaseOrder(List<Long> ids) {
        // 1. 校验不处于已审批
        List<ErpPurchaseOrderDO> purchaseOrders = purchaseOrderMapper.selectByIds(ids);
        if (CollUtil.isEmpty(purchaseOrders)) {
            return;
        }
        purchaseOrders.forEach(purchaseOrder -> {
            if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseOrder.getStatus())) {
                throw exception(PURCHASE_ORDER_DELETE_FAIL_APPROVE, purchaseOrder.getNo());
            }
            if (CollUtil.isNotEmpty(purchaseInMapper.selectListByOrderId(purchaseOrder.getId()))) {
                throw exception(PURCHASE_ORDER_DELETE_FAIL_EXISTS_IN);
            }
            if (CollUtil.isNotEmpty(purchaseReturnMapper.selectListByOrderId(purchaseOrder.getId()))) {
                throw exception(PURCHASE_ORDER_DELETE_FAIL_EXISTS_RETURN);
            }
        });

        // 2. 遍历删除，并记录操作日志
        purchaseOrders.forEach(purchaseOrder -> {
            // 2.1 先删除订单项与附件，避免活跃子项阻止表头软删
            purchaseOrderItemMapper.deleteByOrderId(purchaseOrder.getId());
            if (documentAttachmentService != null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_ORDER,
                        purchaseOrder.getId());
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF,
                        purchaseOrder.getId());
            }
            // 2.2 删除订单
            purchaseOrderMapper.deleteById(purchaseOrder.getId());
        });
    }

    private ErpPurchaseOrderDO validatePurchaseOrderExists(Long id) {
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderMapper.selectById(id);
        if (purchaseOrder == null) {
            throw exception(PURCHASE_ORDER_NOT_EXISTS);
        }
        return purchaseOrder;
    }

    private void validateProjectWarehouse(Long projectId, Long warehouseId) {
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
    }

    @Override
    public ErpPurchaseOrderDO getPurchaseOrder(Long id) {
        return purchaseOrderMapper.selectById(id);
    }

    @Override
    public ErpPurchaseOrderDO validatePurchaseOrder(Long id) {
        ErpPurchaseOrderDO purchaseOrder = validatePurchaseOrderExists(id);
        if (ObjectUtil.notEqual(purchaseOrder.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PURCHASE_ORDER_NOT_APPROVE);
        }
        return purchaseOrder;
    }

    @Override
    public PageResult<ErpPurchaseOrderDO> getPurchaseOrderPage(ErpPurchaseOrderPageReqVO pageReqVO) {
        return purchaseOrderMapper.selectPage(pageReqVO);
    }

    // ==================== 订单项 ====================

    @Override
    public List<ErpPurchaseOrderItemDO> getPurchaseOrderItemListByOrderId(Long orderId) {
        return purchaseOrderItemMapper.selectListByOrderId(orderId);
    }

    @Override
    public List<ErpPurchaseOrderItemDO> getPurchaseOrderItemListByOrderIds(Collection<Long> orderIds) {
        if (CollUtil.isEmpty(orderIds)) {
            return Collections.emptyList();
        }
        return purchaseOrderItemMapper.selectListByOrderIds(orderIds);
    }

    @Override
    public Long getPurchaseOrderItemCountByProductId(Long productId) {
        return purchaseOrderItemMapper.selectCount(ErpPurchaseOrderItemDO::getProductId, productId);
    }

    private static String normalizeInvoiceType(String invoiceType) {
        String value = StrUtil.trim(invoiceType);
        if (StrUtil.isBlank(value)) {
            return ErpInvoiceTypeEnum.NONE.getType();
        }
        if (!ErpInvoiceTypeEnum.isValid(value)) {
            throw exception(PURCHASE_ORDER_INVOICE_TYPE_INVALID, value);
        }
        return value;
    }

    private static BigDecimal normalizeTaxPercent(BigDecimal taxPercent) {
        if (taxPercent == null) {
            return BigDecimal.ZERO;
        }
        if (taxPercent.signum() < 0 || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw exception(PURCHASE_ORDER_TAX_PERCENT_INVALID, taxPercent);
        }
        return taxPercent;
    }

    private static String requireText(String value, cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        String trimmed = StrUtil.trim(value);
        if (StrUtil.isBlank(trimmed)) {
            throw exception(errorCode);
        }
        return trimmed;
    }

    private static String normalizeSpec(String spec) {
        String value = StrUtil.trim(spec);
        return value != null ? value : "";
    }

    private static String normalizeCategory(String category) {
        String value = StrUtil.trim(category);
        return StrUtil.isBlank(value) ? "OTHER" : value;
    }

    private static Long normalizeContractId(Long contractId) {
        return contractId != null ? contractId : 0L;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
