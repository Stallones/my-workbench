package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierQuickCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpSupplierTypeEnum;
import jakarta.annotation.Resource;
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

    @Override
    public Long createSupplier(ErpSupplierSaveReqVO createReqVO) {
        validateSupplierType(createReqVO.getSupplierType());
        ErpSupplierDO supplier = BeanUtils.toBean(createReqVO, ErpSupplierDO.class);
        supplier.setName(supplier.getName().trim());
        supplier.setSupplierType(ErpSupplierTypeEnum.defaultType(supplier.getSupplierType()));
        supplierMapper.insert(supplier);
        return supplier.getId();
    }

    @Override
    public Long quickCreateSupplier(ErpSupplierQuickCreateReqVO reqVO) {
        validateSupplierType(reqVO.getSupplierType());
        String name = reqVO.getName().trim();
        ErpSupplierDO existing = supplierMapper.selectFirstByName(name);
        if (existing != null) {
            return existing.getId();
        }
        ErpSupplierDO supplier = new ErpSupplierDO()
                .setName(name)
                .setSupplierType(ErpSupplierTypeEnum.defaultType(reqVO.getSupplierType()))
                .setContact(reqVO.getContact())
                .setMobile(reqVO.getMobile())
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
        validateSupplierType(updateReqVO.getSupplierType());
        // 更新
        ErpSupplierDO updateObj = BeanUtils.toBean(updateReqVO, ErpSupplierDO.class);
        if (updateObj.getName() != null) {
            updateObj.setName(updateObj.getName().trim());
        }
        supplierMapper.updateById(updateObj);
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
        // 删除
        supplierMapper.deleteById(id);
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
