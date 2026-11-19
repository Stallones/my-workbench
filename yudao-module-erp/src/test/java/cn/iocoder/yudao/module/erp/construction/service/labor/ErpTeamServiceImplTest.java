package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.TeamStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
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
 * {@link ErpTeamServiceImpl} 的单元测试：班组编号由后端生成且更新时不改号
 */
@ExtendWith(MockitoExtension.class)
class ErpTeamServiceImplTest {

    private static final Long TEAM_ID = 3L;

    @Mock
    private ErpTeamMapper teamMapper;
    @Mock
    private ErpWorkTypeMapper workTypeMapper;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpTeamServiceImpl teamService;

    @Test
    void createTeam_generatesNoAndIgnoresRequestNo() {
        when(noRedisDAO.generate(ErpNoRedisDAO.TEAM_NO_PREFIX))
                .thenReturn("BZ20261118000001");
        TeamSaveReqVO createReqVO = new TeamSaveReqVO();
        createReqVO.setNo("HANDMADE001");
        createReqVO.setName("木工一班");

        teamService.createTeam(createReqVO);

        ArgumentCaptor<ErpTeamDO> captor = ArgumentCaptor.forClass(ErpTeamDO.class);
        verify(teamMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("BZ20261118000001");
    }

    @Test
    void updateTeam_ignoresRequestNo() {
        when(teamMapper.selectById(TEAM_ID)).thenReturn(ErpTeamDO.builder()
                .id(TEAM_ID)
                .no("BZ20261118000001")
                .name("木工一班")
                .status(TeamStatusEnum.NORMAL.getStatus())
                .build());
        TeamSaveReqVO updateReqVO = new TeamSaveReqVO();
        updateReqVO.setId(TEAM_ID);
        updateReqVO.setNo("HANDMADE002");
        updateReqVO.setName("木工一班");
        updateReqVO.setStatus(TeamStatusEnum.NORMAL.getStatus());

        teamService.updateTeam(updateReqVO);

        ArgumentCaptor<ErpTeamDO> captor = ArgumentCaptor.forClass(ErpTeamDO.class);
        verify(teamMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
    }

}
