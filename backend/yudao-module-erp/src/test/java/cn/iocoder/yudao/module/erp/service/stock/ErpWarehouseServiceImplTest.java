package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehouseRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link ErpWarehouseServiceImpl} 仓库与项目绑定单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpWarehouseServiceImplTest {

    private static final Long WAREHOUSE_ID = 10L;
    private static final Long PROJECT_ID = 100L;
    private static final Long OTHER_PROJECT_ID = 200L;
    private static final Long BINDING_ID = 1000L;
    private static final Long OLD_DEFAULT_BINDING_ID = 1001L;

    @Mock
    private ErpWarehouseMapper warehouseMapper;
    @Mock
    private ErpMasterDataReferenceMapper referenceMapper;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpProjectMapper projectMapper;

    @InjectMocks
    private ErpWarehouseServiceImpl warehouseService;

    private ErpWarehouseSaveReqVO buildReqVO(Long id, Long projectId, Boolean projectDefault) {
        ErpWarehouseSaveReqVO reqVO = new ErpWarehouseSaveReqVO();
        reqVO.setId(id);
        reqVO.setName("一号现场仓");
        reqVO.setSort(1L);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setProjectId(projectId);
        reqVO.setProjectDefault(projectDefault);
        return reqVO;
    }

    @Test
    void createWarehouse_withProjectBinding_insertsMappingAndClearsOldDefault() {
        doAnswer(inv -> {
            ErpWarehouseDO arg = inv.getArgument(0);
            arg.setId(WAREHOUSE_ID);
            return 1;
        }).when(warehouseMapper).insert(any(ErpWarehouseDO.class));
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID)).thenReturn(null);
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(ErpProjectDO.builder().id(PROJECT_ID).name("A项目").build());
        when(projectWarehouseMapper.selectDefaultByProjectId(PROJECT_ID)).thenReturn(
                ErpProjectWarehouseDO.builder()
                        .id(OLD_DEFAULT_BINDING_ID)
                        .projectId(PROJECT_ID)
                        .warehouseId(99L)
                        .isDefault(true)
                        .build());

        Long id = warehouseService.createWarehouse(buildReqVO(null, PROJECT_ID, true));

        assertThat(id).isEqualTo(WAREHOUSE_ID);
        ArgumentCaptor<ErpProjectWarehouseDO> updateCaptor = ArgumentCaptor.forClass(ErpProjectWarehouseDO.class);
        verify(projectWarehouseMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getId()).isEqualTo(OLD_DEFAULT_BINDING_ID);
        assertThat(updateCaptor.getValue().getIsDefault()).isFalse();

        ArgumentCaptor<ErpProjectWarehouseDO> insertCaptor = ArgumentCaptor.forClass(ErpProjectWarehouseDO.class);
        verify(projectWarehouseMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(insertCaptor.getValue().getWarehouseId()).isEqualTo(WAREHOUSE_ID);
        assertThat(insertCaptor.getValue().getIsDefault()).isTrue();
    }

    @Test
    void updateWarehouse_clearsProjectId_deletesExistingMapping() {
        when(warehouseMapper.selectById(WAREHOUSE_ID))
                .thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).name("一号现场仓").build());
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID)).thenReturn(
                ErpProjectWarehouseDO.builder()
                        .id(BINDING_ID)
                        .projectId(PROJECT_ID)
                        .warehouseId(WAREHOUSE_ID)
                        .isDefault(false)
                        .build());

        warehouseService.updateWarehouse(buildReqVO(WAREHOUSE_ID, null, false));

        verify(projectWarehouseMapper).deleteById(BINDING_ID);
        verify(projectWarehouseMapper, never()).insert(any(ErpProjectWarehouseDO.class));
    }

    @Test
    void updateWarehouse_switchesProjectAndSetsDefault_updatesMapping() {
        when(warehouseMapper.selectById(WAREHOUSE_ID))
                .thenReturn(ErpWarehouseDO.builder().id(WAREHOUSE_ID).name("一号现场仓").build());
        when(projectWarehouseMapper.selectByWarehouseId(WAREHOUSE_ID)).thenReturn(
                ErpProjectWarehouseDO.builder()
                        .id(BINDING_ID)
                        .projectId(PROJECT_ID)
                        .warehouseId(WAREHOUSE_ID)
                        .isDefault(false)
                        .build());
        when(projectMapper.selectById(OTHER_PROJECT_ID))
                .thenReturn(ErpProjectDO.builder().id(OTHER_PROJECT_ID).name("B项目").build());
        when(projectWarehouseMapper.selectDefaultByProjectId(OTHER_PROJECT_ID)).thenReturn(null);

        warehouseService.updateWarehouse(buildReqVO(WAREHOUSE_ID, OTHER_PROJECT_ID, true));

        ArgumentCaptor<ErpProjectWarehouseDO> updateCaptor = ArgumentCaptor.forClass(ErpProjectWarehouseDO.class);
        verify(projectWarehouseMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getId()).isEqualTo(BINDING_ID);
        assertThat(updateCaptor.getValue().getProjectId()).isEqualTo(OTHER_PROJECT_ID);
        assertThat(updateCaptor.getValue().getIsDefault()).isTrue();
    }

    @Test
    void getWarehousePage_withProjectId_filtersByBoundWarehouses() {
        ErpWarehousePageReqVO reqVO = new ErpWarehousePageReqVO();
        reqVO.setProjectId(PROJECT_ID);
        when(projectWarehouseMapper.selectListByProjectId(PROJECT_ID)).thenReturn(List.of(
                ErpProjectWarehouseDO.builder().id(BINDING_ID).projectId(PROJECT_ID).warehouseId(WAREHOUSE_ID).isDefault(true).build()));
        PageResult<ErpWarehouseDO> expected = new PageResult<>(
                List.of(ErpWarehouseDO.builder().id(WAREHOUSE_ID).name("一号现场仓").build()), 1L);
        when(warehouseMapper.selectPage(reqVO, Set.of(WAREHOUSE_ID))).thenReturn(expected);

        PageResult<ErpWarehouseDO> result = warehouseService.getWarehousePage(reqVO);

        assertThat(result.getTotal()).isEqualTo(1L);
        assertThat(result.getList()).hasSize(1);
        verify(warehouseMapper).selectPage(reqVO, Set.of(WAREHOUSE_ID));
    }

    @Test
    void getWarehousePage_withProjectIdNoBindings_returnsEmpty() {
        ErpWarehousePageReqVO reqVO = new ErpWarehousePageReqVO();
        reqVO.setProjectId(PROJECT_ID);
        when(projectWarehouseMapper.selectListByProjectId(PROJECT_ID)).thenReturn(List.of());

        PageResult<ErpWarehouseDO> result = warehouseService.getWarehousePage(reqVO);

        assertThat(result.getTotal()).isZero();
        assertThat(result.getList()).isEmpty();
        verify(warehouseMapper, never()).selectPage(any(ErpWarehousePageReqVO.class), anyCollection());
    }

    @Test
    void enrichWarehouseRespVOList_populatesProjectNameAndDefault() {
        ErpWarehouseRespVO bound = new ErpWarehouseRespVO();
        bound.setId(WAREHOUSE_ID);
        ErpWarehouseRespVO unbound = new ErpWarehouseRespVO();
        unbound.setId(20L);
        when(projectWarehouseMapper.selectListByWarehouseIds(Set.of(WAREHOUSE_ID, 20L))).thenReturn(List.of(
                ErpProjectWarehouseDO.builder().id(BINDING_ID).projectId(PROJECT_ID).warehouseId(WAREHOUSE_ID).isDefault(true).build()));
        when(projectMapper.selectByIds(Set.of(PROJECT_ID))).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("A项目").build()));

        warehouseService.enrichWarehouseRespVOList(List.of(bound, unbound));

        assertThat(bound.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(bound.getProjectName()).isEqualTo("A项目");
        assertThat(bound.getProjectDefault()).isTrue();
        assertThat(unbound.getProjectId()).isNull();
        assertThat(unbound.getProjectName()).isNull();
        assertThat(unbound.getProjectDefault()).isFalse();
    }

}
