package cn.iocoder.yudao.module.erp.construction.service.common;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamServiceImpl;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeServiceImpl;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerServiceImpl;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.customer.ErpCustomerMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpAccountMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerServiceImpl;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountServiceImpl;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierServiceImpl;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.TEAM_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORKER_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORK_TYPE_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.CUSTOMER_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.SUPPLIER_DELETE_HAS_REFERENCE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.WAREHOUSE_DELETE_HAS_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpMasterDataDeleteReferenceTest {

    private static final Long ID = 10L;

    @Mock
    private ErpMasterDataReferenceMapper referenceMapper;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpTeamMapper teamMapper;
    @Mock
    private ErpWorkTypeMapper workTypeMapper;
    @Mock
    private ErpSupplierMapper supplierMapper;
    @Mock
    private ErpCustomerMapper customerMapper;
    @Mock
    private ErpAccountMapper accountMapper;
    @Mock
    private ErpWarehouseMapper warehouseMapper;
    @Mock
    private ErpFinLoanMapper finLoanMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private ErpWorkerServiceImpl workerService;
    @InjectMocks
    private ErpTeamServiceImpl teamService;
    @InjectMocks
    private ErpWorkTypeServiceImpl workTypeService;
    @InjectMocks
    private ErpSupplierServiceImpl supplierService;
    @InjectMocks
    private ErpCustomerServiceImpl customerService;
    @InjectMocks
    private ErpAccountServiceImpl accountService;
    @InjectMocks
    private ErpWarehouseServiceImpl warehouseService;

    @Test
    void deleteWorker_referenced_throwsFriendlyError() {
        when(workerMapper.selectById(ID)).thenReturn(new ErpWorkerDO());
        when(referenceMapper.countWorkerReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> workerService.deleteWorker(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_DELETE_HAS_REFERENCE.getCode());
        verify(workerMapper, never()).deleteById(ID);
    }

    @Test
    void deleteTeam_referenced_throwsFriendlyError() {
        when(teamMapper.selectById(ID)).thenReturn(new ErpTeamDO());
        when(referenceMapper.countTeamReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> teamService.deleteTeam(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", TEAM_DELETE_HAS_REFERENCE.getCode());
        verify(teamMapper, never()).deleteById(ID);
    }

    @Test
    void deleteWorkType_referenced_throwsFriendlyError() {
        when(workTypeMapper.selectById(ID)).thenReturn(new ErpWorkTypeDO());
        when(referenceMapper.countWorkTypeReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> workTypeService.deleteWorkType(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_TYPE_DELETE_HAS_REFERENCE.getCode());
        verify(workTypeMapper, never()).deleteById(ID);
    }

    @Test
    void deleteSupplier_referenced_throwsFriendlyError() {
        when(supplierMapper.selectById(ID)).thenReturn(new ErpSupplierDO());
        when(referenceMapper.countSupplierReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> supplierService.deleteSupplier(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", SUPPLIER_DELETE_HAS_REFERENCE.getCode());
        verify(supplierMapper, never()).deleteById(ID);
    }

    @Test
    void deleteCustomer_referenced_throwsFriendlyError() {
        when(customerMapper.selectById(ID)).thenReturn(new ErpCustomerDO());
        when(referenceMapper.countCustomerReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> customerService.deleteCustomer(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", CUSTOMER_DELETE_HAS_REFERENCE.getCode());
        verify(customerMapper, never()).deleteById(ID);
    }

    @Test
    void deleteAccount_referenced_throwsFriendlyError() {
        when(accountMapper.selectById(ID)).thenReturn(new ErpAccountDO());
        when(referenceMapper.countAccountReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> accountService.deleteAccount(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ACCOUNT_DELETE_HAS_REFERENCE.getCode());
        verify(accountMapper, never()).deleteById(ID);
    }

    @Test
    void deleteWarehouse_referenced_throwsFriendlyError() {
        when(warehouseMapper.selectById(ID)).thenReturn(new ErpWarehouseDO());
        when(referenceMapper.countWarehouseReferences(ID)).thenReturn(1L);

        assertThatThrownBy(() -> warehouseService.deleteWarehouse(ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WAREHOUSE_DELETE_HAS_REFERENCE.getCode());
        verify(warehouseMapper, never()).deleteById(ID);
    }

}
