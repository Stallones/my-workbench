package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectTypeEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

/**
 * {@link ErpProjectServiceImpl} 的单元测试：项目编号由后端生成且更新时不改号
 */
@ExtendWith(MockitoExtension.class)
class ErpProjectServiceImplTest {

    private static final Long PROJECT_ID = 1L;

    @Mock
    private ErpProjectMapper projectMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpWorkLogMapper workLogMapper;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpProjectServiceImpl projectService;

    @Test
    void createProject_generatesNoAndIgnoresRequestNo() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PROJECT_NO_PREFIX))
                .thenReturn("XM20261118000001");
        ProjectSaveReqVO createReqVO = new ProjectSaveReqVO();
        createReqVO.setNo("HANDMADE001");
        createReqVO.setName("某某工程");
        createReqVO.setProjectType(ProjectTypeEnum.OVERHEAD.getType());

        projectService.createProject(createReqVO);

        ArgumentCaptor<ErpProjectDO> captor =
                ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("XM20261118000001");
        assertThat(captor.getValue().getProjectType()).isEqualTo(ProjectTypeEnum.PROJECT.getType());
    }

    @Test
    void updateProject_ignoresRequestNo() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(ErpProjectDO.builder()
                .id(PROJECT_ID)
                .no("XM20261118000001")
                .name("某某工程")
                .projectType(ProjectTypeEnum.PROJECT.getType())
                .status(ProjectStatusEnum.NOT_STARTED.getStatus())
                .build());
        ProjectSaveReqVO updateReqVO = new ProjectSaveReqVO();
        updateReqVO.setId(PROJECT_ID);
        updateReqVO.setNo("HANDMADE002");
        updateReqVO.setName("某某工程");
        updateReqVO.setProjectType(ProjectTypeEnum.OVERHEAD.getType());
        updateReqVO.setStatus(ProjectStatusEnum.NOT_STARTED.getStatus());

        projectService.updateProject(updateReqVO);

        ArgumentCaptor<ErpProjectDO> captor =
                ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getProjectType()).isNull();
        assertThat(captor.getValue().getDefaultStatus()).isNull();
    }

    @Test
    void updateProjectDefaultStatus_clearsPreviousDefaultAndSetsTarget() {
        when(projectMapper.selectById(2L)).thenReturn(ErpProjectDO.builder()
                .id(2L)
                .no("XM20261118000002")
                .name("新默认项目")
                .defaultStatus(Boolean.FALSE)
                .build());
        when(projectMapper.selectByDefaultStatus()).thenReturn(ErpProjectDO.builder()
                .id(PROJECT_ID)
                .no("XM20261118000001")
                .name("旧默认项目")
                .defaultStatus(Boolean.TRUE)
                .build());

        projectService.updateProjectDefaultStatus(2L, true);

        ArgumentCaptor<ErpProjectDO> captor = ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper, times(2)).updateById(captor.capture());
        assertThat(captor.getAllValues().get(0).getId()).isEqualTo(PROJECT_ID);
        assertThat(captor.getAllValues().get(0).getDefaultStatus()).isFalse();
        assertThat(captor.getAllValues().get(1).getId()).isEqualTo(2L);
        assertThat(captor.getAllValues().get(1).getDefaultStatus()).isTrue();
    }

    @Test
    void updateProjectDefaultStatus_unsetClearsOnlyTarget() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(ErpProjectDO.builder()
                .id(PROJECT_ID)
                .defaultStatus(Boolean.TRUE)
                .build());

        projectService.updateProjectDefaultStatus(PROJECT_ID, false);

        ArgumentCaptor<ErpProjectDO> captor = ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(PROJECT_ID);
        assertThat(captor.getValue().getDefaultStatus()).isFalse();
    }

    @Test
    void updateProjectDefaultStatus_overheadSetTrue_forbidden() {
        when(projectMapper.selectById(99L)).thenReturn(ErpProjectDO.builder()
                .id(99L)
                .projectType(ProjectTypeEnum.OVERHEAD.getType())
                .defaultStatus(Boolean.FALSE)
                .build());

        assertThatThrownBy(() -> projectService.updateProjectDefaultStatus(99L, true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PROJECT_OVERHEAD_DEFAULT_FORBIDDEN.getCode());
    }

    @Test
    void deleteProject_overhead_forbidden() {
        when(projectMapper.selectById(99L)).thenReturn(ErpProjectDO.builder()
                .id(99L)
                .projectType(ProjectTypeEnum.OVERHEAD.getType())
                .build());

        assertThatThrownBy(() -> projectService.deleteProject(99L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PROJECT_OVERHEAD_DELETE_FORBIDDEN.getCode());
    }

    @Test
    void validateConstructionProject_overhead_forbiddenAndProjectAllowed() {
        ErpProjectDO overhead = ErpProjectDO.builder()
                .id(99L)
                .projectType(ProjectTypeEnum.OVERHEAD.getType())
                .build();
        ErpProjectDO construction = ErpProjectDO.builder()
                .id(PROJECT_ID)
                .projectType(ProjectTypeEnum.PROJECT.getType())
                .build();
        when(projectMapper.selectById(99L)).thenReturn(overhead);
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(construction);

        assertThatThrownBy(() -> projectService.validateConstructionProject(99L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PROJECT_OVERHEAD_OPERATION_FORBIDDEN.getCode());
        assertThat(projectService.validateConstructionProject(PROJECT_ID)).isSameAs(construction);
    }

    @Test
    void getOverheadProject_missingThrows() {
        when(projectMapper.selectOverheadProject()).thenReturn(null);

        assertThatThrownBy(() -> projectService.getOverheadProject())
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PROJECT_OVERHEAD_NOT_EXISTS.getCode());
    }

    @Test
    void getOverheadProject_returnsConfiguredProject() {
        ErpProjectDO overhead = ErpProjectDO.builder()
                .id(99L)
                .no("PRJ-OVERHEAD")
                .name("公司（公共费用）")
                .projectType(ProjectTypeEnum.OVERHEAD.getType())
                .build();
        when(projectMapper.selectOverheadProject()).thenReturn(overhead);

        assertThat(projectService.getOverheadProject()).isSameAs(overhead);
    }

    @Test
    void getProjectSimpleList_invalidType_throws() {
        assertThatThrownBy(() -> projectService.getProjectSimpleList("UNKNOWN"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PROJECT_TYPE_INVALID.getCode());
    }

}
