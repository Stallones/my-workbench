package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORKER_MONTHLY_SALARY_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORKER_PAY_MODE_INVALID;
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

    @InjectMocks
    private ErpWorkerServiceImpl workerService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpWorkerDO.class);
    }

    @Test
    void maskIdCard_keepsPrefix3AndSuffix4() {
        assertThat(ErpMaskUtils.maskIdCard("123456789012345678"))
                .isEqualTo("123***********5678");
        assertThat(ErpMaskUtils.maskIdCard("1234567")).isEqualTo("*******");
    }

    @Test
    void maskBankAccount_keepsSuffix4() {
        assertThat(ErpMaskUtils.maskBankAccount("6222021234567890"))
                .isEqualTo("****" + "********7890");
    }

    @Test
    void maskMobile_keepsPrefix3AndSuffix4() {
        assertThat(ErpMaskUtils.maskMobile("13800138000"))
                .isEqualTo("138****8000");
        assertThat(ErpMaskUtils.maskMobile("138****8000"))
                .isEqualTo("138****8000");
        assertThat(ErpMaskUtils.maskMobile("1234567"))
                .isEqualTo("*******");
    }

    @Test
    void getWorkerVO_alwaysMasksSensitiveFields() {
        ErpWorkerDO worker = buildWorker();
        worker.setMobile("13800138000");
        when(workerMapper.selectById(WORKER_ID)).thenReturn(worker);

        WorkerRespVO result = workerService.getWorkerVO(WORKER_ID);

        assertThat(result.getIdCard()).isEqualTo("123***********5678");
        assertThat(result.getMobile()).isEqualTo("138****8000");
        assertThat(result.getBankAccount()).isEqualTo("************7890");
    }

    @Test
    void updateWorker_preservesMaskedOrBlankMobile() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        WorkerSaveReqVO updateReqVO = new WorkerSaveReqVO();
        updateReqVO.setId(WORKER_ID);
        updateReqVO.setName("张三");
        updateReqVO.setMobile("138****8000");
        updateReqVO.setStatus(WorkerStatusEnum.ACTIVE.getStatus());

        workerService.updateWorker(updateReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpWorkerDO>> wrapperCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(workerMapper).update(captor.capture(), wrapperCaptor.capture());
        assertThat(captor.getValue().getMobile()).isNull();
    }

    @Test
    void getWorkerVO_workerDailyWageOverridesWorkType() {
        ErpWorkerDO worker = buildWorker();
        worker.setWorkTypeId(WORK_TYPE_ID);
        worker.setDefaultDailyWage(new BigDecimal("400"));
        when(workerMapper.selectById(WORKER_ID)).thenReturn(worker);
        when(workTypeMapper.selectByIds(anyCollection())).thenReturn(List.of(buildWorkType(350)));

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
        when(workerMapper.nextWorkerNo()).thenReturn(50001L);
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setNo("HANDMADE001");
        createReqVO.setName("张三");
        createReqVO.setIdCard("123456789012345678");

        workerService.createWorker(createReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        verify(workerMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("50001");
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
        ArgumentCaptor<LambdaUpdateWrapper<ErpWorkerDO>> wrapperCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(workerMapper).update(captor.capture(), wrapperCaptor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getDefaultTeamId()).isNull();
    }

    @Test
    void createWorker_normalizesBankCascadeFields() {
        when(workerMapper.nextWorkerNo()).thenReturn(50003L);
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("李四");
        createReqVO.setIdCard("123456789012345679");
        createReqVO.setBankName("  中国建设银行  ");
        createReqVO.setBankProvince(" 湖北省 ");
        createReqVO.setBankCity(" 荆门市 ");
        createReqVO.setBankBranchName(" 中国建设银行股份有限公司沙洋支行 ");
        createReqVO.setBankUnionNo(" 1055 3830 0304 ");
        createReqVO.setBankAccount(" 6222 0212 3456 7890 ");

        workerService.createWorker(createReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        verify(workerMapper).insert(captor.capture());
        assertThat(captor.getValue().getBankName()).isEqualTo("中国建设银行");
        assertThat(captor.getValue().getBankProvince()).isEqualTo("湖北省");
        assertThat(captor.getValue().getBankCity()).isEqualTo("荆门市");
        assertThat(captor.getValue().getBankBranchName()).isEqualTo("中国建设银行股份有限公司沙洋支行");
        assertThat(captor.getValue().getBankUnionNo()).isEqualTo("105538300304");
        assertThat(captor.getValue().getBankAccount()).isEqualTo("6222021234567890");
    }

    @Test
    void updateWorker_clearsBankFieldsAndPreservesMaskedBankAccount() {
        when(workerMapper.selectById(WORKER_ID)).thenReturn(buildWorker());
        WorkerSaveReqVO updateReqVO = new WorkerSaveReqVO();
        updateReqVO.setId(WORKER_ID);
        updateReqVO.setName("张三");
        updateReqVO.setBankAccount("************7890");
        updateReqVO.setBankName("   ");
        updateReqVO.setBankProvince("");
        updateReqVO.setBankCity("  ");
        updateReqVO.setBankBranchName("");
        updateReqVO.setBankUnionNo("  ");
        updateReqVO.setStatus(WorkerStatusEnum.ACTIVE.getStatus());

        workerService.updateWorker(updateReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpWorkerDO>> wrapperCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(workerMapper).update(captor.capture(), wrapperCaptor.capture());
        assertThat(captor.getValue().getBankAccount()).isNull(); // masked -> unchanged
        assertThat(captor.getValue().getBankName()).isNull();
        assertThat(captor.getValue().getBankBranchName()).isNull();
        assertThat(captor.getValue().getBankProvince()).isNull();
        assertThat(captor.getValue().getBankCity()).isNull();
        assertThat(captor.getValue().getBankUnionNo()).isNull();
        String sqlSet = wrapperCaptor.getValue().getSqlSet();
        assertThat(sqlSet)
                .contains("bank_name=")
                .contains("bank_branch_name=")
                .contains("bank_province=")
                .contains("bank_city=")
                .contains("bank_union_no=");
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
    void createWorker_monthlyWithoutSalary_throws() {
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("王经理");
        createReqVO.setIdCard("123456789012345678");
        createReqVO.setPayMode("MONTHLY");

        assertThatThrownBy(() -> workerService.createWorker(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_MONTHLY_SALARY_REQUIRED.getCode());
    }

    @Test
    void createWorker_invalidPayMode_throws() {
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("张三");
        createReqVO.setIdCard("123456789012345678");
        createReqVO.setPayMode("HOURLY");

        assertThatThrownBy(() -> workerService.createWorker(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_PAY_MODE_INVALID.getCode());
    }

    @Test
    void createWorker_monthlyWithPositiveSalary_succeeds() {
        when(workerMapper.nextWorkerNo()).thenReturn(50002L);
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("王经理");
        createReqVO.setIdCard("123456789012345678");
        createReqVO.setPayMode("MONTHLY");
        createReqVO.setDefaultMonthlySalary(new BigDecimal("12000"));

        workerService.createWorker(createReqVO);

        ArgumentCaptor<ErpWorkerDO> captor = ArgumentCaptor.forClass(ErpWorkerDO.class);
        verify(workerMapper).insert(captor.capture());
        assertThat(captor.getValue().getPayMode()).isEqualTo("MONTHLY");
        assertThat(captor.getValue().getDefaultMonthlySalary()).isEqualByComparingTo("12000");
    }

    @Test
    void createWorker_dailyNegativeMonthlySalary_throws() {
        when(workerMapper.selectByIdCardHash(anyString())).thenReturn(null);
        WorkerSaveReqVO createReqVO = new WorkerSaveReqVO();
        createReqVO.setName("张三");
        createReqVO.setIdCard("123456789012345678");
        createReqVO.setPayMode("DAILY");
        createReqVO.setDefaultMonthlySalary(new BigDecimal("-100"));

        assertThatThrownBy(() -> workerService.createWorker(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORKER_MONTHLY_SALARY_REQUIRED.getCode());
    }

    @Test
    void getActiveMonthlyWorkerList_delegatesToMapper() {
        ErpWorkerDO monthly = buildWorker();
        monthly.setPayMode("MONTHLY");
        monthly.setDefaultMonthlySalary(new BigDecimal("12000"));
        when(workerMapper.selectActiveMonthlyList()).thenReturn(List.of(monthly));

        List<ErpWorkerDO> result = workerService.getActiveMonthlyWorkerList();

        assertThat(result).hasSize(1);
        verify(workerMapper).selectActiveMonthlyList();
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
