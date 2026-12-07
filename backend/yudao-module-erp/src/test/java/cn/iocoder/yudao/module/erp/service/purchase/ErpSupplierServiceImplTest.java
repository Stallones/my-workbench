package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierQuickCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpSupplierTypeEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.SUPPLIER_TYPE_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpSupplierServiceImpl} 供应商类型与快捷建档单元测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpSupplierServiceImplTest {

    @Mock
    private ErpSupplierMapper supplierMapper;

    @InjectMocks
    private ErpSupplierServiceImpl supplierService;

    @Test
    void quickCreate_existingName_reusesSupplierWithoutInsert() {
        ErpSupplierDO existing = new ErpSupplierDO().setId(9L).setName("镇江水暖五金");
        when(supplierMapper.selectFirstByName("镇江水暖五金")).thenReturn(existing);

        Long id = supplierService.quickCreateSupplier(
                new ErpSupplierQuickCreateReqVO().setName(" 镇江水暖五金 "));

        assertThat(id).isEqualTo(9L);
        verify(supplierMapper, never()).insert((ErpSupplierDO) any());
    }

    @Test
    void quickCreate_newSupplier_defaultsBothAndEnable() {
        when(supplierMapper.selectFirstByName("新供应商")).thenReturn(null);
        when(supplierMapper.insert(any(ErpSupplierDO.class))).thenAnswer(invocation -> {
            ErpSupplierDO supplier = invocation.getArgument(0);
            supplier.setId(12L);
            return 1;
        });

        ErpSupplierQuickCreateReqVO reqVO = new ErpSupplierQuickCreateReqVO()
                .setName(" 新供应商 ")
                .setContact("王老板")
                .setMobile("13800000000")
                .setTaxPercent(new BigDecimal("13"));
        Long id = supplierService.quickCreateSupplier(reqVO);

        ArgumentCaptor<ErpSupplierDO> captor = ArgumentCaptor.forClass(ErpSupplierDO.class);
        verify(supplierMapper).insert(captor.capture());
        ErpSupplierDO supplier = captor.getValue();
        assertThat(id).isEqualTo(12L);
        assertThat(supplier.getName()).isEqualTo("新供应商");
        assertThat(supplier.getSupplierType()).isEqualTo(ErpSupplierTypeEnum.BOTH.getType());
        assertThat(supplier.getStatus()).isEqualTo(CommonStatusEnum.ENABLE.getStatus());
        assertThat(supplier.getSort()).isZero();
        assertThat(supplier.getTaxPercent()).isEqualByComparingTo("13");
    }

    @Test
    void quickCreate_invalidType_throws() {
        assertThatThrownBy(() -> supplierService.quickCreateSupplier(
                new ErpSupplierQuickCreateReqVO().setName("供应商").setSupplierType("UNKNOWN")))
                .isInstanceOf(ServiceException.class);
        verify(supplierMapper, never()).insert((ErpSupplierDO) any());
    }

    @Test
    void createSupplier_defaultsTypeToBoth() {
        ErpSupplierSaveReqVO reqVO = new ErpSupplierSaveReqVO()
                .setName("材料商")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(supplierMapper.insert(any(ErpSupplierDO.class))).thenAnswer(invocation -> {
            ErpSupplierDO supplier = invocation.getArgument(0);
            supplier.setId(21L);
            return 1;
        });

        Long id = supplierService.createSupplier(reqVO);

        ArgumentCaptor<ErpSupplierDO> captor = ArgumentCaptor.forClass(ErpSupplierDO.class);
        verify(supplierMapper).insert(captor.capture());
        assertThat(id).isEqualTo(21L);
        assertThat(captor.getValue().getSupplierType()).isEqualTo(ErpSupplierTypeEnum.BOTH.getType());
    }

    @Test
    void getSupplierListByStatus_passesTypeFilter() {
        ErpSupplierDO supplier = new ErpSupplierDO().setId(1L).setName("机械商")
                .setSupplierType(ErpSupplierTypeEnum.MACHINE.getType());
        when(supplierMapper.selectListByStatusAndType(0, "MACHINE")).thenReturn(List.of(supplier));

        List<ErpSupplierDO> result = supplierService.getSupplierListByStatus(0, "MACHINE");

        assertThat(result).containsExactly(supplier);
        verify(supplierMapper).selectListByStatusAndType(0, "MACHINE");
    }

    @Test
    void updateSupplier_blankType_setsNullInsteadOfEmptyString() {
        when(supplierMapper.selectById(1L)).thenReturn(
                new ErpSupplierDO().setId(1L).setName("材料商").setSupplierType("MATERIAL"));
        ErpSupplierSaveReqVO reqVO = new ErpSupplierSaveReqVO()
                .setId(1L)
                .setName(" 材料商 ")
                .setSupplierType("   ")
                .setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSort(0);

        supplierService.updateSupplier(reqVO);

        ArgumentCaptor<ErpSupplierDO> captor = ArgumentCaptor.forClass(ErpSupplierDO.class);
        verify(supplierMapper).updateById(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("材料商");
        assertThat(captor.getValue().getSupplierType()).isNull();
    }

    @Test
    void updateSupplier_invalidType_throws() {
        when(supplierMapper.selectById(1L)).thenReturn(new ErpSupplierDO().setId(1L));
        ErpSupplierSaveReqVO reqVO = new ErpSupplierSaveReqVO()
                .setId(1L)
                .setName("材料商")
                .setSupplierType("UNKNOWN")
                .setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSort(0);

        assertThatThrownBy(() -> supplierService.updateSupplier(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", SUPPLIER_TYPE_INVALID.getCode());
        verify(supplierMapper, never()).updateById((ErpSupplierDO) any());
    }

}
