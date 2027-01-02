package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierQuickCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpSupplierTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 供应商 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpSupplierServiceImpl implements ErpSupplierService {

    @Resource
    private ErpSupplierMapper supplierMapper;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;

    @Override
    public Long createSupplier(ErpSupplierSaveReqVO createReqVO) {
        String supplierType = normalizeSupplierType(createReqVO.getSupplierType());
        validateSupplierType(supplierType);
        ErpSupplierDO supplier = BeanUtils.toBean(createReqVO, ErpSupplierDO.class);
        supplier.setName(supplier.getName().trim());
        supplier.setSupplierType(ErpSupplierTypeEnum.defaultType(supplierType));
        supplier.setMobile(normalizeSensitiveText(supplier.getMobile(), false));
        supplier.setTelephone(normalizeSensitiveText(supplier.getTelephone(), false));
        supplier.setBankAccount(normalizeSensitiveText(supplier.getBankAccount(), true));
        supplierMapper.insert(supplier);
        return supplier.getId();
    }

    @Override
    public Long quickCreateSupplier(ErpSupplierQuickCreateReqVO reqVO) {
        String supplierType = normalizeSupplierType(reqVO.getSupplierType());
        validateSupplierType(supplierType);
        String name = reqVO.getName().trim();
        ErpSupplierDO existing = supplierMapper.selectFirstByName(name);
        if (existing != null) {
            return existing.getId();
        }
        ErpSupplierDO supplier = new ErpSupplierDO()
                .setName(name)
                .setSupplierType(ErpSupplierTypeEnum.defaultType(supplierType))
                .setContact(reqVO.getContact())
                .setMobile(normalizeSensitiveText(reqVO.getMobile(), false))
                .setTaxPercent(reqVO.getTaxPercent())
                .setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSort(0);
        supplierMapper.insert(supplier);
        return supplier.getId();
    }

    @Override
    public void updateSupplier(ErpSupplierSaveReqVO updateReqVO) {
        // 校验存在
        validateSupplierExists(updateReqVO.getId());
        String supplierType = normalizeSupplierType(updateReqVO.getSupplierType());
        validateSupplierType(supplierType);
        // 更新（敏感字段传空或回传脱敏值时保留数据库原值）
        ErpSupplierDO updateObj = BeanUtils.toBean(updateReqVO, ErpSupplierDO.class);
        updateObj.setSupplierType(supplierType);
        if (updateObj.getName() != null) {
            updateObj.setName(updateObj.getName().trim());
        }
        updateObj.setMobile(normalizeSensitiveText(updateReqVO.getMobile(), false));
        updateObj.setTelephone(normalizeSensitiveText(updateReqVO.getTelephone(), false));
        updateObj.setBankAccount(normalizeSensitiveText(updateReqVO.getBankAccount(), true));
        supplierMapper.updateById(updateObj);
    }

    private static String normalizeSensitiveText(String value, boolean cleanWhitespace) {
        if (ErpMaskUtils.isBlankOrMasked(value)) {
            return null;
        }
        String normalized = cleanWhitespace ? StrUtil.cleanBlank(value) : StrUtil.trim(value);
        return StrUtil.isBlank(normalized) ? null : normalized;
    }

    private static String normalizeSupplierType(String supplierType) {
        return StrUtil.isBlank(supplierType) ? null : supplierType.trim();
    }

    private void validateSupplierType(String supplierType) {
        if (supplierType != null && !supplierType.isBlank()
                && !ErpSupplierTypeEnum.isValid(supplierType)) {
            throw exception(SUPPLIER_TYPE_INVALID, supplierType);
        }
    }

    @Override
    public void deleteSupplier(Long id) {
        // 校验存在
        validateSupplierExists(id);
        if (referenceMapper.countSupplierReferences(id) > 0) {
            throw exception(SUPPLIER_DELETE_HAS_REFERENCE, id);
        }
        try {
            supplierMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(SUPPLIER_DELETE_HAS_REFERENCE, id);
        }
    }

    private void validateSupplierExists(Long id) {
        if (supplierMapper.selectById(id) == null) {
            throw exception(SUPPLIER_NOT_EXISTS);
        }
    }

    @Override
    public ErpSupplierDO getSupplier(Long id) {
        return supplierMapper.selectById(id);
    }

    @Override
    public ErpSupplierDO validateSupplier(Long id) {
        ErpSupplierDO supplier = supplierMapper.selectById(id);
        if (supplier == null) {
            throw exception(SUPPLIER_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(supplier.getStatus())) {
            throw exception(SUPPLIER_NOT_ENABLE, supplier.getName());
        }
        return supplier;
    }

    @Override
    public List<ErpSupplierDO> getSupplierList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return supplierMapper.selectByIds(ids);
    }

    @Override
    public PageResult<ErpSupplierDO> getSupplierPage(ErpSupplierPageReqVO pageReqVO) {
        return supplierMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ErpSupplierDO> getSupplierListByStatus(Integer status) {
        return supplierMapper.selectListByStatus(status);
    }

    @Override
    public List<ErpSupplierDO> getSupplierListByStatus(Integer status, String supplierType) {
        return supplierMapper.selectListByStatusAndType(status, supplierType);
    }

}
