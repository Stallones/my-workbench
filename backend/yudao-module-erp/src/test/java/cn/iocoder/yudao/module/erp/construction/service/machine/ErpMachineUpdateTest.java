package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpMachineServiceImpl} 机械档案局部更新与计费字段保护测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpMachineUpdateTest {

    private static final Long MACHINE_ID = 10L;

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpMachineDO.class);
    }

    @Mock
    private ErpMachineMapper machineMapper;
    @Mock
    private ErpMachineShiftMapper shiftMapper;
    @Mock
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    @InjectMocks
    private ErpMachineServiceImpl machineService;

    @Test
    @SuppressWarnings("unchecked")
    void updateMachine_leasedPartialUpdate_preservesBillingFieldsStatusAndStrings() {
        when(machineMapper.selectByIdForUpdate(MACHINE_ID)).thenReturn(ErpMachineDO.builder()
                .id(MACHINE_ID)
                .no("JX001")
                .name("200型挖掘机")
                .model("PC200-8")
                .plateOrSerial("苏A12345")
                .ownershipType("LEASED")
                .supplierId(2L)
                .billingUnit("DAY")
                .defaultDailyRate(new BigDecimal("1200.000000"))
                .fuelIncluded(true)
                .repairIncluded(true)
                .status(1)
                .remark("原备注")
                .build());

        MachineSaveReqVO reqVO = new MachineSaveReqVO();
        reqVO.setId(MACHINE_ID);
        reqVO.setName("200型挖掘机改名");

        machineService.updateMachine(reqVO);

        ArgumentCaptor<ErpMachineDO> entityCaptor = ArgumentCaptor.forClass(ErpMachineDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpMachineDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(machineMapper).update(entityCaptor.capture(), wrapperCaptor.capture());

        ErpMachineDO updated = entityCaptor.getValue();
        assertThat(updated.getName()).isEqualTo("200型挖掘机改名");
        assertThat(updated.getModel()).isEqualTo("PC200-8");
        assertThat(updated.getPlateOrSerial()).isEqualTo("苏A12345");
        assertThat(updated.getRemark()).isEqualTo("原备注");
        assertThat(updated.getOwnershipType()).isEqualTo("LEASED");
        assertThat(updated.getBillingUnit()).isEqualTo("DAY");
        assertThat(updated.getDefaultDailyRate()).isEqualByComparingTo("1200");
        assertThat(updated.getFuelIncluded()).isTrue();
        assertThat(updated.getRepairIncluded()).isTrue();
        assertThat(updated.getStatus()).isEqualTo(1);
        assertThat(updated.getSupplierId()).isNull();
        assertThat(wrapperCaptor.getValue().getSqlSet()).contains("supplier_id");
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs()).containsValue(2L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMachine_leasedToOwned_clearsSupplierAndBillingFields() {
        when(machineMapper.selectByIdForUpdate(MACHINE_ID)).thenReturn(ErpMachineDO.builder()
                .id(MACHINE_ID)
                .name("200型挖掘机")
                .ownershipType("LEASED")
                .supplierId(2L)
                .billingUnit("DAY")
                .defaultDailyRate(new BigDecimal("1200"))
                .fuelIncluded(true)
                .repairIncluded(true)
                .status(0)
                .build());
        when(shiftMapper.selectCountByMachineId(MACHINE_ID)).thenReturn(0L);
        when(settlementItemMapper.selectCountByMachineId(MACHINE_ID)).thenReturn(0L);

        MachineSaveReqVO reqVO = new MachineSaveReqVO();
        reqVO.setId(MACHINE_ID);
        reqVO.setName("200型挖掘机");
        reqVO.setOwnershipType("OWNED");
        reqVO.setDefaultDailyRate(new BigDecimal("1200"));
        reqVO.setFuelIncluded(true);
        reqVO.setRepairIncluded(true);
        reqVO.setStatus(0);

        machineService.updateMachine(reqVO);

        ArgumentCaptor<ErpMachineDO> entityCaptor = ArgumentCaptor.forClass(ErpMachineDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpMachineDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(machineMapper).update(entityCaptor.capture(), wrapperCaptor.capture());

        ErpMachineDO updated = entityCaptor.getValue();
        assertThat(updated.getOwnershipType()).isEqualTo("OWNED");
        assertThat(updated.getSupplierId()).isNull();
        assertThat(updated.getDefaultDailyRate()).isEqualByComparingTo("0");
        assertThat(updated.getFuelIncluded()).isFalse();
        assertThat(updated.getRepairIncluded()).isFalse();
        assertThat(updated.getStatus()).isEqualTo(0);
        assertThat(wrapperCaptor.getValue().getSqlSet()).contains("supplier_id");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMachine_leasedExplicitBillingFields_areApplied() {
        when(machineMapper.selectByIdForUpdate(MACHINE_ID)).thenReturn(ErpMachineDO.builder()
                .id(MACHINE_ID)
                .name("200型挖掘机")
                .ownershipType("LEASED")
                .supplierId(2L)
                .billingUnit("DAY")
                .defaultDailyRate(new BigDecimal("1200"))
                .fuelIncluded(true)
                .repairIncluded(true)
                .status(1)
                .build());

        MachineSaveReqVO reqVO = new MachineSaveReqVO();
        reqVO.setId(MACHINE_ID);
        reqVO.setName("200型挖掘机");
        reqVO.setOwnershipType("LEASED");
        reqVO.setSupplierId(2L);
        reqVO.setDefaultDailyRate(new BigDecimal("1500"));
        reqVO.setFuelIncluded(false);
        reqVO.setRepairIncluded(false);
        reqVO.setStatus(0);

        machineService.updateMachine(reqVO);

        ArgumentCaptor<ErpMachineDO> entityCaptor = ArgumentCaptor.forClass(ErpMachineDO.class);
        ArgumentCaptor<LambdaUpdateWrapper<ErpMachineDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(machineMapper).update(entityCaptor.capture(), wrapperCaptor.capture());

        ErpMachineDO updated = entityCaptor.getValue();
        assertThat(updated.getDefaultDailyRate()).isEqualByComparingTo("1500");
        assertThat(updated.getFuelIncluded()).isFalse();
        assertThat(updated.getRepairIncluded()).isFalse();
        assertThat(updated.getStatus()).isEqualTo(0);
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs()).containsValue(2L);
    }

}
