package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPLICANT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_CLAIMANT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_CLAIMANT_NAME_MISMATCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReimburseClaimantResolverTest {

    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private AdminUserService adminUserService;

    private ReimburseClaimantResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new ReimburseClaimantResolver(
                archiveLookupMapper, workerService, teamService, adminUserService);
    }

    @Test
    void validateAndResolve_handlesOtherWorkerTeamEmployeeAndMismatches() {
        ReimburseClaimantResolver.ResolvedClaimant other =
                resolver.validateAndResolve("other", 99L, " 临时司机 ");
        assertThat(other).isEqualTo(new ReimburseClaimantResolver.ResolvedClaimant("OTHER", null, "临时司机"));

        assertThatThrownBy(() -> resolver.validateAndResolve("OTHER", null, "  "))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getCode())
                .isEqualTo(REIMBURSE_CLAIMANT_INVALID.getCode());

        when(workerService.validateWorkerExists(10L))
                .thenReturn(ErpWorkerDO.builder().id(10L).name("张三").build());
        assertThat(resolver.validateAndResolve("WORKER", 10L, null))
                .isEqualTo(new ReimburseClaimantResolver.ResolvedClaimant("WORKER", 10L, "张三"));
        assertThatThrownBy(() -> resolver.validateAndResolve("WORKER", 10L, "李四"))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getCode())
                .isEqualTo(REIMBURSE_CLAIMANT_NAME_MISMATCH.getCode());

        when(teamService.validateTeamExists(20L))
                .thenReturn(ErpTeamDO.builder().id(20L).name("木工班").build());
        assertThat(resolver.validateAndResolve("TEAM", 20L, "木工班"))
                .isEqualTo(new ReimburseClaimantResolver.ResolvedClaimant("TEAM", 20L, "木工班"));

        AdminUserDO user = new AdminUserDO();
        user.setId(30L);
        user.setNickname("管理员");
        when(adminUserService.getUser(30L)).thenReturn(user);
        assertThat(resolver.validateAndResolve("EMPLOYEE", 30L, null))
                .isEqualTo(new ReimburseClaimantResolver.ResolvedClaimant("EMPLOYEE", 30L, "管理员"));

        when(adminUserService.getUser(31L)).thenReturn(null);
        assertThatThrownBy(() -> resolver.validateAndResolve("EMPLOYEE", 31L, null))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getCode())
                .isEqualTo(REIMBURSE_APPLICANT_INVALID.getCode());
    }

    @Test
    void buildClaimantSearch_andLoadLookup_resolveArchivedNames() {
        ReimbursePageReqVO req = new ReimbursePageReqVO();
        req.setClaimantName("张");
        when(archiveLookupMapper.selectWorkerIdsByNameLikeIncludingDeleted("张")).thenReturn(List.of(1L));
        when(archiveLookupMapper.selectTeamIdsByNameLikeIncludingDeleted("张")).thenReturn(List.of());
        when(archiveLookupMapper.selectSystemUserIdsByNicknameLikeIncludingDeleted("张")).thenReturn(List.of(3L));

        ErpFinReimburseMapper.ClaimantSearch search = resolver.buildClaimantSearch(req);
        assertThat(search.overflow()).isFalse();
        assertThat(search.workerIds()).containsExactly(1L);
        assertThat(search.employeeIds()).containsExactly(3L);

        ErpArchiveLookupMapper.ArchiveNameRow workerRow = new ErpArchiveLookupMapper.ArchiveNameRow();
        workerRow.setId(1L);
        workerRow.setName("张三（新名）");
        when(archiveLookupMapper.selectWorkersIncludingDeleted(Set.of(1L))).thenReturn(List.of(workerRow));

        ErpFinReimburseDO doc = ErpFinReimburseDO.builder()
                .claimantType("WORKER").claimantId(1L).claimantName("旧名").build();
        ReimburseClaimantResolver.ClaimantLookup lookup = resolver.loadLookup(List.of(doc));
        assertThat(ReimburseClaimantResolver.resolveDisplayName(
                ReimburseClaimantResolver.toRef(doc), lookup, "")).isEqualTo("张三（新名）");
    }

}
