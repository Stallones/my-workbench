package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SHIFT_ALREADY_SETTLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SHIFT_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MACHINE_SHIFT_OWNED_NOT_ALLOWED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMachineShiftServiceImpl} 的单元测试
 *
 * 覆盖：自有机械禁录、同机同日超 1 天留痕、金额按 2 位小数计价、已结算台班不可作废。
 */
@ExtendWith(MockitoExtension.class)
class ErpMachineShiftServiceImplTest {

    private static final Long SHIFT_ID = 1700L;
    private static final Long MACHINE_ID = 1800L;
    private static final Long PROJECT_ID = 1900L;
    private static final Long SUPPLIER_ID = 2000L;
    private static final LocalDate WORK_DATE = LocalDate.of(2026, 11, 10);

    @Mock
    private ErpMachineShiftMapper shiftMapper;
    @Mock
    private ErpMachineSettlementMapper settlementMapper;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpMachineShiftServiceImpl shiftService;

    @Test
    void createShift_ownedMachine_throws() {
        when(machineService.validateLeasedEnabledMachine(MACHINE_ID))
                .thenThrow(exception(MACHINE_SHIFT_OWNED_NOT_ALLOWED, MACHINE_ID));

        assertThatThrownBy(() -> shiftService.createShift(
                shiftReq("0.5", "1200.00", false, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_SHIFT_OWNED_NOT_ALLOWED.getCode());
        verify(shiftMapper, never()).insert(any(ErpMachineShiftDO.class));
    }

    @Test
    void createShift_zeroDailyRate_throwsAmountInvalid() {
        assertThatThrownBy(() -> shiftService.createShift(
                shiftReq("1.0", "0", false, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_SHIFT_AMOUNT_INVALID.getCode());
        verify(shiftMapper, never()).insert(any(ErpMachineShiftDO.class));
    }

    @Test
    void createShift_sameMachineDayExceedOneDayWithoutOvertimeConfirm_throws() {
        when(machineService.validateLeasedEnabledMachine(MACHINE_ID)).thenReturn(leasedMachine());
        when(shiftMapper.selectListByMachineAndDate(MACHINE_ID, WORK_DATE))
                .thenReturn(List.of(existingShift("1.0")));

        assertThatThrownBy(() -> shiftService.createShift(
                shiftReq("0.5", "1200.00", false, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY.getCode());
        verify(shiftMapper, never()).insert(any(ErpMachineShiftDO.class));
    }

    @Test
    void createShift_overtimeConfirmedWithReason_passesAndRoundsAmount() {
        when(machineService.validateLeasedEnabledMachine(MACHINE_ID)).thenReturn(leasedMachine());
        when(shiftMapper.selectListByMachineAndDate(MACHINE_ID, WORK_DATE))
                .thenReturn(List.of(existingShift("0.8")));
        when(noRedisDAO.generate(anyString())).thenReturn("TB20261118000001");
        doAnswer(invocation -> {
            ErpMachineShiftDO shift = invocation.getArgument(0);
            shift.setId(SHIFT_ID);
            return 1;
        }).when(shiftMapper).insert(any(ErpMachineShiftDO.class));

        Long id = shiftService.createShift(
                shiftReq("0.333333", "1000.00", true, "夜间加班"));

        assertThat(id).isEqualTo(SHIFT_ID);
        ArgumentCaptor<ErpMachineShiftDO> captor =
                ArgumentCaptor.forClass(ErpMachineShiftDO.class);
        verify(shiftMapper).insert(captor.capture());
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("333.33");
        assertThat(captor.getValue().getSupplierId()).isEqualTo(SUPPLIER_ID);
        assertThat(captor.getValue().getPeriodYm()).isEqualTo("2026-11");
        assertThat(captor.getValue().getStatus()).isEqualTo(MachineShiftStatusEnum.DRAFT.getStatus());
    }

    @Test
    void voidShift_settledShift_throws() {
        ErpMachineShiftDO shift = existingShift("1.0");
        shift.setStatus(MachineShiftStatusEnum.CONFIRMED.getStatus());
        shift.setSettlementId(2100L);
        when(shiftMapper.selectByIdForUpdate(SHIFT_ID)).thenReturn(shift);

        assertThatThrownBy(() -> shiftService.voidShift(SHIFT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", MACHINE_SHIFT_ALREADY_SETTLED.getCode());
        verify(shiftMapper, never()).update(any(), any());
    }

    // ========== 构造 ==========

    private static MachineShiftSaveReqVO shiftReq(String days, String rate,
                                                  boolean overtimeConfirmed, String reason) {
        MachineShiftSaveReqVO reqVO = new MachineShiftSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setMachineId(MACHINE_ID);
        reqVO.setWorkDate(WORK_DATE);
        reqVO.setShiftDays(new BigDecimal(days));
        reqVO.setDailyRate(new BigDecimal(rate));
        reqVO.setOvertimeConfirmed(overtimeConfirmed);
        reqVO.setOvertimeReason(reason);
        return reqVO;
    }

    private static ErpMachineDO leasedMachine() {
        return ErpMachineDO.builder()
                .id(MACHINE_ID)
                .no("JX20261118000001")
                .name("25T 汽车吊")
                .ownershipType(MachineOwnershipTypeEnum.LEASED.getType())
                .supplierId(SUPPLIER_ID)
                .billingUnit("DAY")
                .status(0)
                .build();
    }

    private static ErpMachineShiftDO existingShift(String days) {
        return ErpMachineShiftDO.builder()
                .id(SHIFT_ID)
                .no("TB20261118000001")
                .projectId(PROJECT_ID)
                .machineId(MACHINE_ID)
                .supplierId(SUPPLIER_ID)
                .workDate(WORK_DATE)
                .shiftDays(new BigDecimal(days))
                .dailyRate(new BigDecimal("1200.00"))
                .amount(new BigDecimal(days).multiply(new BigDecimal("1200.00")))
                .status(MachineShiftStatusEnum.CONFIRMED.getStatus())
                .build();
    }

}
