package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseCatalogMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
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

    @Resource
    private ErpPurchaseCatalogMapper purchaseCatalogMapper;
    @Resource
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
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
        validateSupplier(createReqVO.getSupplierId());
        validatePrice(createReqVO.getRefUnitPrice());
        validateTaxPercent(createReqVO.getDefaultTaxPercent());
        validateInvoiceType(createReqVO.getDefaultInvoiceType());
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
        catalog.setCategory(normalizeCategory(createReqVO.getCategory()));
        catalog.setRefUnitPrice(nullToZero(createReqVO.getRefUnitPrice()));
        catalog.setDefaultInvoiceType(ErpInvoiceTypeEnum.defaultType(createReqVO.getDefaultInvoiceType()));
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
        validateSupplier(updateReqVO.getSupplierId());
        validatePrice(updateReqVO.getRefUnitPrice());
        validateTaxPercent(updateReqVO.getDefaultTaxPercent());
        validateInvoiceType(updateReqVO.getDefaultInvoiceType());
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
                .setCategory(normalizeCategory(updateReqVO.getCategory()))
                .setRefUnitPrice(updateReqVO.getRefUnitPrice())
                .setDefaultInvoiceType(updateReqVO.getDefaultInvoiceType())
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
        Long referenced = purchaseOrderItemMapper.selectCount(ErpPurchaseOrderItemDO::getCatalogId, id);
        if (referenced != null && referenced > 0) {
            throw exception(PURCHASE_CATALOG_DELETE_FAIL_REFERENCED);
        }
        purchaseCatalogMapper.deleteById(id);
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
    @Transactional(rollbackFor = Exception.class)
    public ErpPurchaseCatalogDO upsertForPurchaseOrder(Long supplierId, String category, String name,
                                                       String spec, String unit, BigDecimal refUnitPrice,
                                                       String invoiceType, BigDecimal taxPercent) {
        validateSupplier(supplierId);
        String normalizedName = normalizeName(name);
        String normalizedSpec = normalizeSpec(spec);
        String normalizedUnit = normalizeUnit(unit);
        ErpPurchaseCatalogDO existing = purchaseCatalogMapper
                .selectBySupplierIdAndNameAndSpecAndUnit(supplierId, normalizedName, normalizedSpec, normalizedUnit);
        if (existing != null) {
            // 复用现有清单：刷新最新参考价/票税；分类仅在原值为空/OTHER 时补充
            ErpPurchaseCatalogDO updateObj = new ErpPurchaseCatalogDO().setId(existing.getId())
                    .setRefUnitPrice(refUnitPrice)
                    .setDefaultInvoiceType(invoiceType)
                    .setDefaultTaxPercent(taxPercent);
            if (StrUtil.isNotBlank(category) && (StrUtil.isBlank(existing.getCategory())
                    || "OTHER".equals(existing.getCategory()))) {
                updateObj.setCategory(normalizeCategory(category));
            }
            purchaseCatalogMapper.updateById(updateObj);
            return purchaseCatalogMapper.selectById(existing.getId());
        }
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO()
                .setCode(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX))
                .setCategory(normalizeCategory(category))
                .setName(normalizedName)
                .setSpec(normalizedSpec)
                .setUnit(normalizedUnit)
                .setSupplierId(supplierId)
                .setRefUnitPrice(nullToZero(refUnitPrice))
                .setDefaultInvoiceType(ErpInvoiceTypeEnum.defaultType(invoiceType))
                .setDefaultTaxPercent(nullToZero(taxPercent))
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO)
                .setSourceType(SOURCE_ORDER_AUTO)
                .setStatus(STATUS_ENABLE);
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
        purchaseCatalogMapper.updateById(new ErpPurchaseCatalogDO()
                .setId(catalogId)
                .setRefUnitPrice(refUnitPrice)
                .setDefaultInvoiceType(invoiceType)
                .setDefaultTaxPercent(taxPercent)
                .setLastPurchaseDate(purchaseDate)
                .setCumulativeCount(nullToZero(catalog.getCumulativeCount()).add(nullToZero(count)))
                .setCumulativeAmount(nullToZero(catalog.getCumulativeAmount()).add(nullToZero(amount))));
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

    private static String normalizeCategory(String category) {
        String value = StrUtil.trim(category);
        return StrUtil.isBlank(value) ? "OTHER" : value;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
