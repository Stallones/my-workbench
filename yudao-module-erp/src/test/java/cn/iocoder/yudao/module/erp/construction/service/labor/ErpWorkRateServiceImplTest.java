package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkRateDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkRateMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORK_RATE_NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * {@link ErpWorkRateServiceImpl} 的单元测试，重点覆盖工价解析
 */
@ExtendWith(MockitoExtension.class)
class ErpWorkRateServiceImplTest {

    private static final Long WORKER_ID = 11L;
    private static final Long TEAM_ID = 22L;
    private static final Long WORK_TYPE_ID = 33L;
    private static final Long PROJECT_ID = 44L;
    private static final LocalDate WORK_DATE = LocalDate.of(2026, 4, 1);

    @Mock
    private ErpWorkRateMapper workRateMapper;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpTeamMapper teamMapper;
    @Mock
    private ErpWorkTypeMapper workTypeMapper;
    @Mock
    private ErpProjectMapper projectMapper;

    @InjectMocks
    private ErpWorkRateServiceImpl workRateService;

    @Test
    void resolveRate_priority_worker_over_team_workType_project() {
        // 四个范围同时命中：工人 > 班组 > 工种 > 项目
        List<ErpWorkRateDO> candidates = List.of(
                buildRate(4L, "PROJECT", PROJECT_ID, 0L, "40", "2026-01-01", null, 1),
                buildRate(3L, "WORK_TYPE", WORK_TYPE_ID, 0L, "35", "2026-01-01", null, 1),
                buildRate(2L, "TEAM", TEAM_ID, 0L, "32", "2026-01-01", null, 1),
                buildRate(1L, "WORKER", WORKER_ID, 0L, "30", "2026-01-01", null, 1));
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(candidates);

        ErpWorkRateDO result = workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getUnitPrice()).isEqualByComparingTo("30");
    }

    @Test
    void resolveRate_sameScope_latest_effectiveFrom_then_max_version() {
        // 同一优先级：先取 effectiveFrom 最新；同一天再取 version 最大
        List<ErpWorkRateDO> candidates = List.of(
                buildRate(2L, "WORKER", WORKER_ID, 0L, "30", "2026-01-01", null, 9),
                buildRate(3L, "WORKER", WORKER_ID, 0L, "34", "2026-03-01", null, 2),
                buildRate(4L, "WORKER", WORKER_ID, 0L, "35", "2026-03-01", null, 5));
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(candidates);

        ErpWorkRateDO result = workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE);

        assertThat(result.getId()).isEqualTo(4L);
        assertThat(result.getUnitPrice()).isEqualByComparingTo("35");
    }

    @Test
    void resolveRate_ignores_expired_and_future_versions() {
        // 已过期（effectiveTo < 工作日）与未生效（effectiveFrom > 工作日）的版本都不能命中
        List<ErpWorkRateDO> candidates = List.of(
                buildRate(1L, "WORKER", WORKER_ID, 0L, "30", "2026-03-01", "2026-03-31", 1),
                buildRate(2L, "WORKER", WORKER_ID, 0L, "31", "2026-04-02", null, 1),
                buildRate(3L, "WORKER", WORKER_ID, 0L, "32", "2026-03-01", null, 1));
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(candidates);

        ErpWorkRateDO result = workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE);

        assertThat(result.getId()).isEqualTo(3L);
        assertThat(result.getUnitPrice()).isEqualByComparingTo("32");
    }

    @Test
    void resolveRate_ignores_work_type_mismatch() {
        // 工人的工价限定工种 99，与本次记工工种 33 不匹配；班组的不限工种工价应命中
        List<ErpWorkRateDO> candidates = List.of(
                buildRate(1L, "WORKER", WORKER_ID, 99L, "30", "2026-03-01", null, 1),
                buildRate(2L, "TEAM", TEAM_ID, 0L, "28", "2026-03-01", null, 1));
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(candidates);

        ErpWorkRateDO result = workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE);

        assertThat(result.getId()).isEqualTo(2L);
    }

    @Test
    void resolveRate_matching_work_type_rate_is_usable() {
        // 工种范围、工价限定工种 33，命中
        ErpWorkRateDO workTypeRate = buildRate(
                1L, "WORK_TYPE", WORK_TYPE_ID, WORK_TYPE_ID, "35", "2026-03-01", null, 1);
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(Collections.singletonList(workTypeRate));

        ErpWorkRateDO result = workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE);

        assertThat(result.getId()).isEqualTo(1L);
    }

    @Test
    void resolveRate_not_found_throws_business_error() {
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_RATE_NOT_FOUND.getCode());
    }

    @Test
    void resolveRate_all_candidates_filtered_throws_business_error() {
        // Mapper 返回了候选，但全部不满足生效区间，仍然必须报错，不能默认 0
        ErpWorkRateDO expired = buildRate(
                1L, "WORKER", WORKER_ID, 0L, "30", "2026-03-01", "2026-03-31", 1);
        when(workRateMapper.selectListByScope(WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .thenReturn(Collections.singletonList(expired));

        assertThatThrownBy(() -> workRateService.resolveRate(
                WORKER_ID, TEAM_ID, WORK_TYPE_ID, PROJECT_ID, WORK_DATE))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_RATE_NOT_FOUND.getCode());
    }

    private static ErpWorkRateDO buildRate(Long id, String scopeType, Long scopeId, Long workTypeId,
                                                 String unitPrice, String effectiveFrom, String effectiveTo,
                                                 Integer version) {
        return ErpWorkRateDO.builder()
                .id(id)
                .scopeType(scopeType)
                .scopeId(scopeId)
                .workTypeId(workTypeId)
                .unitPrice(new BigDecimal(unitPrice))
                .overtimeMultiplier(BigDecimal.ONE)
                .effectiveFrom(LocalDate.parse(effectiveFrom))
                .effectiveTo(effectiveTo != null ? LocalDate.parse(effectiveTo) : null)
                .version(version)
                .status(0)
                .build();
    }

}
