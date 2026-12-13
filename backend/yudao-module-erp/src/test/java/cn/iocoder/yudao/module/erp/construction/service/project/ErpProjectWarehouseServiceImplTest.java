package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpProjectWarehouseServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpProjectWarehouseServiceImplTest {

    private static final Long PROJECT_ID = 3L;
    private static final Long OTHER_PROJECT_ID = 2L;
    private static final Long WAREHOUSE_ID = 2L;
    private static final Long MAPPING_ID = 10L;

    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    @InjectMocks
    private ErpProjectWarehouseServiceImpl projectWarehouseService;

    private ProjectWarehouseSaveReqVO buildReqVO(boolean isDefault) {
        ProjectWarehouseSaveReqVO reqVO = new ProjectWarehouseSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setIsDefault(isDefault);
        reqVO.setRemark("现场仓绑定");
        return reqVO;
    }

    @Test
    void createProjectWarehouse_success() {
        when(erpAdapter.getWarehouse(WAREHOUSE_ID)).thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).name("三车间钢结构仓库").build());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID)).thenReturn(null);
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID)).thenReturn(null);
        when(projectWarehouseMapper.selectDefaultByProjectId(PROJECT_ID)).thenReturn(null);
        doAnswer(inv -> {
            ErpProjectWarehouseDO arg = inv.getArgument(0);
            arg.setId(MAPPING_ID);
            return 1;
        }).when(projectWarehouseMapper).insert(any(ErpProjectWarehouseDO.class));

        Long id = projectWarehouseService.createProjectWarehouse(buildReqVO(true));

        assertThat(id).isEqualTo(MAPPING_ID);
        ArgumentCaptor<ErpProjectWarehouseDO> captor = ArgumentCaptor.forClass(ErpProjectWarehouseDO.class);
        verify(projectWarehouseMapper).insert(captor.capture());
        assertThat(captor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(captor.getValue().getWarehouseId()).isEqualTo(WAREHOUSE_ID);
        assertThat(captor.getValue().getIsDefault()).isTrue();
    }

    @Test
    void createProjectWarehouse_duplicateInSameProject_throwsExists() {
        when(erpAdapter.getWarehouse(WAREHOUSE_ID)).thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).build());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(ErpProjectWarehouseDO.builder().id(1L).projectId(PROJECT_ID).warehouseId(WAREHOUSE_ID).build());

        assertThatThrownBy(() -> projectWarehouseService.createProjectWarehouse(buildReqVO(false)))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(PROJECT_WAREHOUSE_EXISTS.getCode());
    }

    @Test
    void createProjectWarehouse_boundToOtherProject_throwsBoundOtherProject() {
        when(erpAdapter.getWarehouse(WAREHOUSE_ID)).thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).build());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID)).thenReturn(null);
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID))
                .thenReturn(ErpProjectWarehouseDO.builder().id(1L).projectId(OTHER_PROJECT_ID).warehouseId(WAREHOUSE_ID).build());

        assertThatThrownBy(() -> projectWarehouseService.createProjectWarehouse(buildReqVO(false)))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(PROJECT_WAREHOUSE_BOUND_OTHER_PROJECT.getCode());
    }

    @Test
    void createProjectWarehouse_duplicateDefault_throwsDefaultExists() {
        when(erpAdapter.getWarehouse(WAREHOUSE_ID)).thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).build());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID)).thenReturn(null);
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID)).thenReturn(null);
        when(projectWarehouseMapper.selectDefaultByProjectId(PROJECT_ID))
                .thenReturn(ErpProjectWarehouseDO.builder().id(1L).projectId(PROJECT_ID).warehouseId(1L).isDefault(true).build());

        assertThatThrownBy(() -> projectWarehouseService.createProjectWarehouse(buildReqVO(true)))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(PROJECT_WAREHOUSE_DEFAULT_EXISTS.getCode());
    }

    @Test
    void deleteProjectWarehouse_exists_deletesById() {
        when(projectWarehouseMapper.selectById(MAPPING_ID))
                .thenReturn(ErpProjectWarehouseDO.builder().id(MAPPING_ID).projectId(PROJECT_ID).warehouseId(WAREHOUSE_ID).build());

        projectWarehouseService.deleteProjectWarehouse(MAPPING_ID);

        verify(projectWarehouseMapper).deleteById(MAPPING_ID);
    }

    @Test
    void deleteProjectWarehouse_notExists_throwsNotExists() {
        when(projectWarehouseMapper.selectById(MAPPING_ID)).thenReturn(null);

        assertThatThrownBy(() -> projectWarehouseService.deleteProjectWarehouse(MAPPING_ID))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(PROJECT_WAREHOUSE_NOT_EXISTS.getCode());
    }

}
