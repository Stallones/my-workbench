package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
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
    private ErpMasterDataAdapter erpAdapter;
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
    }

}
