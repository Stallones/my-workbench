package cn.iocoder.yudao.module.erp.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * ERP 供应商 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpSupplierMapper extends BaseMapperX<ErpSupplierDO> {

    default PageResult<ErpSupplierDO> selectPage(ErpSupplierPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpSupplierDO>()
                .likeIfPresent(ErpSupplierDO::getName, reqVO.getName())
                .eqIfPresent(ErpSupplierDO::getSupplierType, reqVO.getSupplierType())
                .likeIfPresent(ErpSupplierDO::getMobile, reqVO.getMobile())
                .likeIfPresent(ErpSupplierDO::getTelephone, reqVO.getTelephone())
                .orderByDesc(ErpSupplierDO::getId));
    }

    default List<ErpSupplierDO> selectListByStatus(Integer status) {
        return selectList(ErpSupplierDO::getStatus, status);
    }

    /**
     * 按启用状态 + 供应商类型筛选：MATERIAL 含 MATERIAL/BOTH，MACHINE 含 MACHINE/BOTH。
     */
    default List<ErpSupplierDO> selectListByStatusAndType(Integer status, String supplierType) {
        LambdaQueryWrapperX<ErpSupplierDO> wrapper = new LambdaQueryWrapperX<ErpSupplierDO>()
                .eqIfPresent(ErpSupplierDO::getStatus, status);
        if (supplierType != null && !supplierType.isBlank()) {
            if ("MATERIAL".equals(supplierType)) {
                wrapper.in(ErpSupplierDO::getSupplierType, "MATERIAL", "BOTH");
            } else if ("MACHINE".equals(supplierType)) {
                wrapper.in(ErpSupplierDO::getSupplierType, "MACHINE", "BOTH");
            } else {
                wrapper.eq(ErpSupplierDO::getSupplierType, supplierType);
            }
        }
        wrapper.orderByAsc(ErpSupplierDO::getSort).orderByDesc(ErpSupplierDO::getId);
        return selectList(wrapper);
    }

    default ErpSupplierDO selectFirstByName(String name) {
        return selectOne(new LambdaQueryWrapperX<ErpSupplierDO>()
                .eq(ErpSupplierDO::getName, name)
                .orderByAsc(ErpSupplierDO::getId)
                .last("LIMIT 1"));
    }

}