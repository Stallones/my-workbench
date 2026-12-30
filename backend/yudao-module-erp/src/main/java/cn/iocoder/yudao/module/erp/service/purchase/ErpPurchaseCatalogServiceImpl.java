package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseCatalogMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 采购清单 Service 实现类
 */
@Service
@Validated
public class ErpPurchaseCatalogServiceImpl implements ErpPurchaseCatalogService {

    private static final String SOURCE_MANUAL = "MANUAL";
    private static final String SOURCE_ORDER_AUTO = "ORDER_AUTO";
    private static final int STATUS_ENABLE = 0;
    private static final int STATUS_DISABLE = 1;

    @Resource
    private ErpPurchaseCatalogMapper purchaseCatalogMapper;
    @Resource
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Resource
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Resource
    private ErpStockAuxConsumeItemMapper stockAuxConsumeItemMapper;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Resource
    private ErpSupplierService supplierService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseCatalog(ErpPurchaseCatalogSaveReqVO createReqVO) {
        String name = normalizeName(createReqVO.getName());
        String spec = normalizeSpec(createReqVO.getSpec());
        String unit = normalizeUnit(createReqVO.getUnit());
        String category = normalizeAndValidateCategory(createReqVO.getCategory());
        String invoiceType = ErpInvoiceTypeEnum.defaultType(StrUtil.trim(createReqVO.getDefaultInvoiceType()));
        validateSupplier(createReqVO.getSupplierId());
        validatePrice(createReqVO.getRefUnitPrice());
        validateTaxPercent(createReqVO.getDefaultTaxPercent());
        validateInvoiceType(invoiceType);
        validateStatus(createReqVO.getStatus());
        if (purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(
                createReqVO.getSupplierId(), name, spec, unit) != null) {
            throw exception(PURCHASE_CATALOG_DUPLICATE);
        }
        ErpPurchaseCatalogDO catalog = BeanUtils.toBean(createReqVO, ErpPurchaseCatalogDO.class);
        catalog.setId(null);
        catalog.setCode(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX));
        catalog.setName(name);
        catalog.setSpec(spec);
        catalog.setUnit(unit);
        catalog.setCategory(category);
        catalog.setRefUnitPrice(nullToZero(createReqVO.getRefUnitPrice()));
        catalog.setDefaultInvoiceType(invoiceType);
        catalog.setDefaultTaxPercent(nullToZero(createReqVO.getDefaultTaxPercent()));
        catalog.setCumulativeCount(BigDecimal.ZERO);
        catalog.setCumulativeAmount(BigDecimal.ZERO);
        catalog.setSourceType(SOURCE_MANUAL);
        catalog.setStatus(createReqVO.getStatus() != null ? createReqVO.getStatus() : STATUS_ENABLE);
        try {
            purchaseCatalogMapper.insert(catalog);
        } catch (DuplicateKeyException ex) {
            throw exception(PURCHASE_CATALOG_DUPLICATE);
        }
        return catalog.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseCatalog(ErpPurchaseCatalogSaveReqVO updateReqVO) {
        ErpPurchaseCatalogDO old = validateExists(updateReqVO.getId());
        String name = normalizeName(updateReqVO.getName());
        String spec = normalizeSpec(updateReqVO.getSpec());
        String unit = normalizeUnit(updateReqVO.getUnit());
        String category = normalizeAndValidateCategory(updateReqVO.getCategory());
        String invoiceType = StrUtil.isBlank(updateReqVO.getDefaultInvoiceType())
                ? ErpInvoiceTypeEnum.defaultType(old.getDefaultInvoiceType())
                : updateReqVO.getDefaultInvoiceType().trim();
        validateSupplier(updateReqVO.getSupplierId());
        validatePrice(updateReqVO.getRefUnitPrice());
        validateTaxPercent(updateReqVO.getDefaultTaxPercent());
        validateInvoiceType(invoiceType);
        validateStatus(updateReqVO.getStatus());
        ErpPurchaseCatalogDO duplicate = purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(
                updateReqVO.getSupplierId(), name, spec, unit);
        if (duplicate != null && !duplicate.getId().equals(old.getId())) {
            throw exception(PURCHASE_CATALOG_DUPLICATE);
        }
        ErpPurchaseCatalogDO updateObj = new ErpPurchaseCatalogDO()
                .setId(old.getId())
                .setName(name)
                .setSpec(spec)
                .setUnit(unit)
                .setSupplierId(updateReqVO.getSupplierId())
                .setCategory(category)
                .setRefUnitPrice(updateReqVO.getRefUnitPrice())
                .setDefaultInvoiceType(invoiceType)
                .setDefaultTaxPercent(updateReqVO.getDefaultTaxPercent())
                .setStatus(updateReqVO.getStatus())
                .setRemark(updateReqVO.getRemark());
        try {
            purchaseCatalogMapper.updateById(updateObj);
        } catch (DuplicateKeyException ex) {
            throw exception(PURCHASE_CATALOG_DUPLICATE);
        }
    }

    @Override
    public void deletePurchaseCatalog(Long id) {
        validateExists(id);
        List<String> references = new ArrayList<>();
        Long orderRef = purchaseOrderItemMapper.selectCount(ErpPurchaseOrderItemDO::getCatalogId, id);
        if (orderRef != null && orderRef > 0) {
            references.add("采购订单");
        }
        if (purchaseInItemMapper.selectCountByCatalogId(id) > 0) {
            references.add("采购入库单");
        }
        if (purchaseReturnItemMapper != null && purchaseReturnItemMapper.selectCountByCatalogId(id) > 0) {
            references.add("采购退货单");
        }
        if (stockAuxConsumeItemMapper != null && stockAuxConsumeItemMapper.selectCountByCatalogId(id) > 0) {
            references.add("辅材消耗单");
        }
        // 仅校验当前正向库存（count > 0），避免历史归零台账永久锁死删除
        if (stockMapper.selectCountPositiveByItemKey(ErpStockItemSourceEnum.CATALOG.getSource(), id) > 0) {
            references.add("当前库存");
        }
        if (consumptionMapper.selectCountActiveByItemKey(ErpStockItemSourceEnum.CATALOG.getSource(), id) > 0) {
            references.add("工程消耗记录");
        }
        if (!references.isEmpty()) {
            throw exception(PURCHASE_CATALOG_DELETE_FAIL_REFERENCED_DETAIL, String.join("、", references));
        }
        try {
            purchaseCatalogMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(PURCHASE_CATALOG_DELETE_FAIL_REFERENCED_DETAIL, "业务单据");
        }
    }

    @Override
    public void updatePurchaseCatalogStatus(Long id, Integer status) {
        validateExists(id);
        validateStatus(status);
        purchaseCatalogMapper.updateById(new ErpPurchaseCatalogDO().setId(id).setStatus(status));
    }

    @Override
    public ErpPurchaseCatalogDO getPurchaseCatalog(Long id) {
        return validateExists(id);
    }

    @Override
    public ErpPurchaseCatalogDO validatePurchaseCatalogUsable(Long id) {
        ErpPurchaseCatalogDO catalog = validateExists(id);
        if (!Integer.valueOf(STATUS_ENABLE).equals(catalog.getStatus())) {
            throw exception(PURCHASE_CATALOG_DISABLED, id);
        }
        return catalog;
    }

    @Override
    public Map<Long, ErpPurchaseCatalogDO> getPurchaseCatalogMap(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return convertMap(purchaseCatalogMapper.selectListByIds(ids), ErpPurchaseCatalogDO::getId);
    }

    @Override
    public PageResult<ErpPurchaseCatalogDO> getPurchaseCatalogPage(ErpPurchaseCatalogPageReqVO pageReqVO) {
        return purchaseCatalogMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ErpPurchaseCatalogDO> getPurchaseCatalogList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return purchaseCatalogMapper.selectListByIds(ids);
    }

    @Override
    public List<ErpPurchaseCatalogDO> getPurchaseCatalogSimpleList(Long supplierId, String keyword, Integer status) {
        return purchaseCatalogMapper.selectSimpleList(supplierId,
                keyword != null ? keyword.trim() : null, status);
    }

    @Override
    public List<ErpPurchaseCatalogDO> getPurchaseCatalogListBySupplierId(Long supplierId, Integer status) {
        if (supplierId == null) {
            return Collections.emptyList();
        }
        return purchaseCatalogMapper.selectListBySupplierId(supplierId, status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpPurchaseCatalogDO upsertForPurchaseOrder(Long supplierId, String category, String name,
                                                       String spec, String unit, BigDecimal refUnitPrice,
                                                       String invoiceType, BigDecimal taxPercent) {
        return upsertForPurchaseOrder(supplierId, category, name, spec, unit,
                refUnitPrice, invoiceType, taxPercent, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpPurchaseCatalogDO upsertForPurchaseOrder(Long supplierId, String category, String name,
                                                       String spec, String unit, BigDecimal refUnitPrice,
                                                       String invoiceType, BigDecimal taxPercent,
                                                       boolean deferFinancialSync) {
        validateSupplier(supplierId);
        String normalizedName = normalizeName(name);
        String normalizedSpec = normalizeSpec(spec);
        String normalizedUnit = normalizeUnit(unit);
        String normalizedCategory = normalizeAndValidateCategory(category);
        String normalizedInvoiceType = StrUtil.isBlank(invoiceType) ? null : invoiceType.trim();
        validateInvoiceType(normalizedInvoiceType);
        ErpPurchaseCatalogDO existing = purchaseCatalogMapper
                .selectBySupplierIdAndNameAndSpecAndUnit(supplierId, normalizedName, normalizedSpec, normalizedUnit);
        if (existing != null) {
            if (deferFinancialSync) {
                validateDeferredCatalogReusable(existing);
                // 未审批的外部订单不得改写既有物料参考价、票税与分类
                return existing;
            }
            // 复用现有清单：刷新最新参考价/票税；分类仅在原值为空/OTHER 时补充
            ErpPurchaseCatalogDO updateObj = new ErpPurchaseCatalogDO().setId(existing.getId())
                    .setRefUnitPrice(refUnitPrice)
                    .setDefaultInvoiceType(normalizedInvoiceType)
                    .setDefaultTaxPercent(taxPercent);
            if (StrUtil.isNotBlank(category) && (StrUtil.isBlank(existing.getCategory())
                    || "OTHER".equals(existing.getCategory()))) {
                updateObj.setCategory(normalizedCategory);
            }
            purchaseCatalogMapper.updateById(updateObj);
            return purchaseCatalogMapper.selectById(existing.getId());
        }
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO()
                .setCode(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX))
                .setCategory(normalizedCategory)
                .setName(normalizedName)
                .setSpec(normalizedSpec)
                .setUnit(normalizedUnit)
                .setSupplierId(supplierId)
                .setRefUnitPrice(deferFinancialSync ? BigDecimal.ZERO : nullToZero(refUnitPrice))
                .setDefaultInvoiceType(deferFinancialSync
                        ? ErpInvoiceTypeEnum.NONE.getType() : ErpInvoiceTypeEnum.defaultType(normalizedInvoiceType))
                .setDefaultTaxPercent(deferFinancialSync ? BigDecimal.ZERO : nullToZero(taxPercent))
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO)
                .setSourceType(SOURCE_ORDER_AUTO)
                .setStatus(deferFinancialSync ? STATUS_DISABLE : STATUS_ENABLE);
        try {
            purchaseCatalogMapper.insert(catalog);
            return catalog;
        } catch (DuplicateKeyException ex) {
            // 并发沉淀：回查已存在记录
            ErpPurchaseCatalogDO concurrent = purchaseCatalogMapper
                    .selectBySupplierIdAndNameAndSpecAndUnit(supplierId, normalizedName, normalizedSpec, normalizedUnit);
            if (concurrent == null) {
                throw ex;
            }
            if (deferFinancialSync) {
                validateDeferredCatalogReusable(concurrent);
            }
            return concurrent;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyOrderApproveWriteBack(Long catalogId, BigDecimal refUnitPrice, String invoiceType,
                                           BigDecimal taxPercent, BigDecimal count, BigDecimal amount,
                                           LocalDate purchaseDate) {
        if (catalogId == null) {
            return;
        }
        ErpPurchaseCatalogDO catalog = purchaseCatalogMapper.selectByIdForUpdate(catalogId);
        if (catalog == null) {
            return;
        }
        ErpPurchaseCatalogDO updateObj = new ErpPurchaseCatalogDO()
                .setId(catalogId)
                .setRefUnitPrice(refUnitPrice)
                .setDefaultInvoiceType(invoiceType)
                .setDefaultTaxPercent(taxPercent)
                .setLastPurchaseDate(purchaseDate)
                .setCumulativeCount(nullToZero(catalog.getCumulativeCount()).add(nullToZero(count)))
                .setCumulativeAmount(nullToZero(catalog.getCumulativeAmount()).add(nullToZero(amount)));
        if (shouldEnableOnFirstApprove(catalog)) {
            updateObj.setStatus(STATUS_ENABLE);
        }
        purchaseCatalogMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackOrderApproveWriteBack(Long catalogId, BigDecimal count, BigDecimal amount) {
        if (catalogId == null) {
            return;
        }
        ErpPurchaseCatalogDO catalog = purchaseCatalogMapper.selectByIdForUpdate(catalogId);
        if (catalog == null) {
            return;
        }
        BigDecimal newCount = nullToZero(catalog.getCumulativeCount()).subtract(nullToZero(count));
        BigDecimal newAmount = nullToZero(catalog.getCumulativeAmount()).subtract(nullToZero(amount));
        purchaseCatalogMapper.updateById(new ErpPurchaseCatalogDO()
                .setId(catalogId)
                .setCumulativeCount(newCount.max(BigDecimal.ZERO))
                .setCumulativeAmount(newAmount.max(BigDecimal.ZERO)));
    }

    private ErpPurchaseCatalogDO validateExists(Long id) {
        ErpPurchaseCatalogDO catalog = id != null ? purchaseCatalogMapper.selectById(id) : null;
        if (catalog == null) {
            throw exception(PURCHASE_CATALOG_NOT_EXISTS);
        }
        return catalog;
    }

    private void validateSupplier(Long supplierId) {
        if (supplierId == null) {
            throw exception(PURCHASE_CATALOG_SUPPLIER_REQUIRED);
        }
        supplierService.validateSupplier(supplierId);
    }

    private static void validatePrice(BigDecimal refUnitPrice) {
        if (refUnitPrice != null && refUnitPrice.signum() < 0) {
            throw exception(PURCHASE_CATALOG_PRICE_INVALID);
        }
    }

    private static void validateTaxPercent(BigDecimal taxPercent) {
        if (taxPercent != null && (taxPercent.signum() < 0
                || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw exception(PURCHASE_CATALOG_TAX_INVALID, taxPercent);
        }
    }

    private static void validateInvoiceType(String invoiceType) {
        if (StrUtil.isNotBlank(invoiceType) && !ErpInvoiceTypeEnum.isValid(invoiceType)) {
            throw exception(PURCHASE_CATALOG_INVOICE_TYPE_INVALID, invoiceType);
        }
    }

    private static void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw exception(PURCHASE_CATALOG_STATUS_INVALID, status);
        }
    }

    /**
     * 外部订单首次审批时启用此前由系统停用、且尚未发生过采购的自动沉淀目录；
     * 人工目录与有过采购历史的目录均不自动启用。
     */
    private static boolean shouldEnableOnFirstApprove(ErpPurchaseCatalogDO catalog) {
        return SOURCE_ORDER_AUTO.equals(catalog.getSourceType())
                && Integer.valueOf(STATUS_DISABLE).equals(catalog.getStatus())
                && nullToZero(catalog.getCumulativeCount()).signum() == 0
                && nullToZero(catalog.getCumulativeAmount()).signum() == 0
                && catalog.getLastPurchaseDate() == null;
    }

    /**
     * 外部待审核订单仅可复用启用目录，或系统创建且尚未发生过采购的 ORDER_AUTO 待确认目录。
     */
    private static void validateDeferredCatalogReusable(ErpPurchaseCatalogDO catalog) {
        if (Integer.valueOf(STATUS_ENABLE).equals(catalog.getStatus())
                || shouldEnableOnFirstApprove(catalog)) {
            return;
        }
        throw exception(PURCHASE_CATALOG_DISABLED, catalog.getId());
    }

    private static String normalizeName(String name) {
        String value = StrUtil.trim(name);
        if (StrUtil.isBlank(value)) {
            throw exception(PURCHASE_CATALOG_NAME_REQUIRED);
        }
        return value;
    }

    private static String normalizeUnit(String unit) {
        String value = StrUtil.trim(unit);
        if (StrUtil.isBlank(value)) {
            throw exception(PURCHASE_CATALOG_UNIT_REQUIRED);
        }
        return value;
    }

    private static String normalizeSpec(String spec) {
        String value = StrUtil.trim(spec);
        return value != null ? value : "";
    }

    private static String normalizeAndValidateCategory(String category) {
        String value = normalizeCategory(category);
        if (value.length() > 32) {
            throw exception(PURCHASE_CATALOG_CATEGORY_INVALID, category);
        }
        return value;
    }

    private static String normalizeCategory(String category) {
        String value = StrUtil.trim(category);
        return StrUtil.isBlank(value) ? "OTHER" : value;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
