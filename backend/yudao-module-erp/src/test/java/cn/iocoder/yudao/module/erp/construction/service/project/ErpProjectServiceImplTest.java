package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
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

        projectService.createProject(createReqVO);

        ArgumentCaptor<ErpProjectDO> captor =
                ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("XM20261118000001");
    }

    @Test
    void updateProject_ignoresRequestNo() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(ErpProjectDO.builder()
                .id(PROJECT_ID)
                .no("XM20261118000001")
                .name("某某工程")
                .status(ProjectStatusEnum.NOT_STARTED.getStatus())
                .build());
        ProjectSaveReqVO updateReqVO = new ProjectSaveReqVO();
        updateReqVO.setId(PROJECT_ID);
        updateReqVO.setNo("HANDMADE002");
        updateReqVO.setName("某某工程");
        updateReqVO.setStatus(ProjectStatusEnum.NOT_STARTED.getStatus());

        projectService.updateProject(updateReqVO);

        ArgumentCaptor<ErpProjectDO> captor =
                ArgumentCaptor.forClass(ErpProjectDO.class);
        verify(projectMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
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

}
