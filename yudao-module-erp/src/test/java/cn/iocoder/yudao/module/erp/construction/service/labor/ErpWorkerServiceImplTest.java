package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORKER_DAILY_WAGE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORKER_LEAVE_HAS_LOAN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpWorkerServiceImpl} 的单元测试：
 * 敏感字段脱敏、退场借支校验、有效日工价回退、默认日工价校验
 */
@ExtendWith(MockitoExtension.class)
class ErpWorkerServiceImplTest {

    private static final Long WORKER_ID = 11L;
    private static final Long WORK_TYPE_ID = 33L;

    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpWorkTypeMapper workTypeMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private ErpFinLoanMapper finLoanMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpWorkerServiceImpl workerService;

    @Test
    void maskIdCard_keepsPrefix3AndSuffix4() {
        assertThat(ErpMaskUtils.maskIdCard("123456789012345678"))
                .isEqualTo("123***********5678");
        assertThat(ErpMaskUtils.maskIdCard("1234567")).isEqualTo("*******");
    }

    @Test
    void maskBankAccount_keepsSuffix4() {
        assertThat(ErpMaskUtils.maskBankAccount("6222021234567890"))
                .isEqualTo("************7890");
    }

    @Test
    void getWorkerVO_withoutSensitivePermission_masksFields() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);

        WorkerRespVO result = workerService.getWorkerVO(WORKER_ID);

        assertThat(result.getIdCard()).isEqualTo("123***********5678");
        assertThat(result.getBankAccount()).isEqualTo("************7890");
    }

    @Test
    void getWorkerVO_withSensitivePermission_returnsPlaintext() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(true);

        WorkerRespVO result = workerService.getWorkerVO(WORKER_ID);

        assertThat(result.getIdCard()).isEqualTo("123456789012345678");
        assertThat(result.getBankAccount()).isEqualTo("6222021234567890");
    }

    @Test
    void getWorkerVO_workerDailyWageOverridesWorkType() {
        ErpWorkerDO worker = buildWorker();
        worker.setWorkTypeId(WORK_TYPE_ID);
        worker.setDefaultDailyWage(new BigDecimal("400"));
        when(workerMapper.selectById(WORKER_ID)).thenReturn(worker);
        when(workTypeMapper.selectByIds(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);

        WorkerRespVO result = workerService.getWorkerVO(WORKER_ID);

        assertThat(result.getDefaultDailyWage()).isEqualByComparingTo("400.000000");
        assertThat(result.getEffectiveDailyWage()).isEqualByComparingTo("400.000000");
        assertThat(result.getWorkTypeDefaultDailyWage()).isEqualByComparingTo("350.000000");
        assertThat(result.getWorkTypeName()).isEqualTo("木工");
    }

    @Test
    void getWorkerVO_withoutWorkerDailyWage_fallsBackToWorkType() {
        ErpWorkerDO worker = buildWorker();
        worker.setWorkTypeId(WORK_TYPE_ID);
        when(workerMapper.selectById(WORKER_ID)).thenReturn(worker);
        when(workTypeMapper.selectByIds(anyCollection())).thenReturn(List.of(buildWorkType(350)));
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);

        WorkerRespVO result = workerService.getWorkerVO(WORKER_ID);

        assertThat(result.getDefaultDailyWage()).isNull();
        assertThat(result.getEffectiveDailyWage()).isEqualByComparingTo("350.000000");
        assertThat(result.getWorkTypeDefaultDailyWage()).isEqualByComparingTo("350.000000");
    }

    @Test
    void getWorkerSimpleList_effectiveDailyWageFallsBackToWorkType() {
        ErpWorkerDO worker = buildWorker();
        worker.setWorkTypeId(WORK_TYPE_ID);
        when(workerMapper.selectSimpleList(null)).thenReturn(List.of(worker));
        when(workTypeMapper.selectByIds(anyCollection())).thenReturn(List.of(buildWorkType(350)));

        List<WorkerSimpleRespVO> result = workerService.getWorkerSimpleList(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getWorkTypeName()).isEqualTo("木工");
        assertThat(result.get(0).getDefaultDailyWage()).isNull();
        assertThat(result.get(0).getEffectiveDailyWage()).isEqualByComparingTo("350.000000");
    }

    @Test
    void getCheckInWorkerList_delegatesToMapperWithWorkDate() {
        LocalDate workDate = LocalDate.of(2026, 11, 18);
        when(workerMapper.selectCheckInList(workDate)).thenReturn(List.of(buildWorker()));

        List<ErpWorkerDO> result = workerService.getCheckInWorkerList(workDate);

        assertThat(result).hasSize(1);
        verify(workerMapper).selectCheckInList(workDate);
    }

    @Test
    void createWorker_generatesNoAndIgnoresRequestNo() {
        when(noRedisDAO.generate(ErpNoRedisDAO.WORKER_NO_PREFIX))
                .thenReturn("GR20261118000001");
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setNo("HANDMADE001");
        createReqVO.setName("张三");
        createReqVO.setIdCard("123456789012345678");

        workerService.createWorker(createReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        verify(workerMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("GR20261118000001");
        // 默认班组列保留但不再写入
        assertThat(captor.getValue().getDefaultTeamId()).isNull();
    }

    @Test
    void createWorker_negativeDailyWage_throws() {
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("张三");
        createReqVO.setIdCard("123456789012345678");
        createReqVO.setDefaultDailyWage(new BigDecimal("-0.01"));

        assertThatThrownBy(() -> workerService.createWorker(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_DAILY_WAGE_INVALID.getCode());
    }

    @Test
    void updateWorker_ignoresRequestNo() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        WorkerSaveReqVO updateReqVO = new WorkerSaveReqVO();
        updateReqVO.setId(WORKER_ID);
        updateReqVO.setNo("HANDMADE002");
        updateReqVO.setName("张三");
        updateReqVO.setStatus(WorkerStatusEnum.ACTIVE.getStatus());

        workerService.updateWorker(updateReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        verify(workerMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getDefaultTeamId()).isNull();
    }

    @Test
    void updateWorker_negativeDailyWage_throws() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        WorkerSaveReqVO updateReqVO = new WorkerSaveReqVO();
        updateReqVO.setId(WORKER_ID);
        updateReqVO.setName("张三");
        updateReqVO.setDefaultDailyWage(new BigDecimal("-1"));

        assertThatThrownBy(() -> workerService.updateWorker(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_DAILY_WAGE_INVALID.getCode());
    }

    @Test
    void updateWorker_toLeftWithOutstandingLoan_throws() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        when(finLoanMapper.selectListOutstanding(WORKER_ID)).thenReturn(List.of(
                ErpFinLoanDO.builder()
                        .id(1L)
                        .borrowerType("WORKER")
                        .borrowerId(WORKER_ID)
                        .amount(new BigDecimal("1000"))
                        .offsetAmount(new BigDecimal("300"))
                        .balanceAmount(new BigDecimal("700"))
                        .status(20)
                        .build()));

        WorkerSaveReqVO updateReqVO = new WorkerSaveReqVO();
        updateReqVO.setId(WORKER_ID);
        updateReqVO.setNo("W0001");
        updateReqVO.setName("张三");
        updateReqVO.setStatus(WorkerStatusEnum.LEFT.getStatus());

        assertThatThrownBy(() -> workerService.updateWorker(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_LEAVE_HAS_LOAN.getCode());
    }

    private static ErpWorkerDO buildWorker() {
        return ErpWorkerDO.builder()
                .id(WORKER_ID)
                .no("W0001")
                .name("张三")
                .idCard("123456789012345678")
                .bankAccount("6222021234567890")
                .taxType("NONE")
                .status(WorkerStatusEnum.ACTIVE.getStatus())
                .build();
    }

    private static ErpWorkTypeDO buildWorkType(Integer defaultDailyWage) {
        return ErpWorkTypeDO.builder()
                .id(WORK_TYPE_ID)
                .code("GZL001")
                .name("木工")
                .status(0)
                .sort(0)
                .defaultDailyWage(BigDecimal.valueOf(defaultDailyWage))
                .build();
    }

}
