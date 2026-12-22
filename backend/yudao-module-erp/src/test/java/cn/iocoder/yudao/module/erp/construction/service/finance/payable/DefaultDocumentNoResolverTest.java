package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinInvoiceDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinInvoiceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultDocumentNoResolver} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class DefaultDocumentNoResolverTest {

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinInvoiceMapper finInvoiceMapper;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpMealSettlementMapper mealSettlementMapper;

    private DefaultDocumentNoResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new DefaultDocumentNoResolver(
                purchaseInMapper, purchaseReturnMapper, payrollMapper, reimburseMapper,
                machineSettlementMapper, machineShiftMapper, otherEntryMapper, paymentMapper,
                ownerReceiptMapper, finInvoiceMapper, mealRecordMapper, mealSettlementMapper);
    }

    @Test
    void resolveDocumentNos_mapsAllTwelveBizTypesAndUnknownToEmpty() {
        when(purchaseInMapper.selectBatchIds(List.of(1L)))
                .thenReturn(List.of(ErpPurchaseInDO.builder().id(1L).no("CGRK-1").build()));
        when(purchaseReturnMapper.selectBatchIds(List.of(2L)))
                .thenReturn(List.of(ErpPurchaseReturnDO.builder().id(2L).no("CGTH-2").build()));
        when(purchaseReturnMapper.selectBatchIds(List.of(3L)))
                .thenReturn(List.of(ErpPurchaseReturnDO.builder().id(3L).no("CGTH-3").build()));
        when(payrollMapper.selectBatchIds(List.of(4L)))
                .thenReturn(List.of(ErpPayrollDO.builder().id(4L).no("GZ-4").build()));
        when(reimburseMapper.selectBatchIds(List.of(5L)))
                .thenReturn(List.of(ErpFinReimburseDO.builder().id(5L).no("BX-5").build()));
        when(machineSettlementMapper.selectBatchIds(List.of(6L)))
                .thenReturn(List.of(ErpMachineSettlementDO.builder().id(6L).no("JXJS-6").build()));
        when(machineShiftMapper.selectBatchIds(List.of(7L)))
                .thenReturn(List.of(ErpMachineShiftDO.builder().id(7L).no("JXTB-7").build()));
        when(otherEntryMapper.selectBatchIds(List.of(8L)))
                .thenReturn(List.of(ErpFinOtherEntryDO.builder().id(8L).no("QTSZ-8").build()));
        when(paymentMapper.selectBatchIds(List.of(9L)))
                .thenReturn(List.of(ErpFinPaymentDO.builder().id(9L).no("FK-9").build()));
        when(ownerReceiptMapper.selectBatchIds(List.of(10L)))
                .thenReturn(List.of(ErpFinOwnerReceiptDO.builder().id(10L).no("SK-10").build()));
        when(finInvoiceMapper.selectBatchIds(List.of(11L)))
                .thenReturn(List.of(ErpFinInvoiceDO.builder().id(11L).no("FP-11").build()));
        when(mealRecordMapper.selectBatchIds(List.of(12L)))
                .thenReturn(List.of(ErpMealRecordDO.builder().id(12L).no("CF-12").build()));
        when(mealSettlementMapper.selectNosByIdsIncludingDeleted(List.of(13L)))
                .thenReturn(List.of(ErpMealSettlementDO.builder().id(13L).no("CFHZ-13").build()));

        Map<String, Map<Long, String>> result = resolver.resolveDocumentNos(Map.ofEntries(
                Map.entry(DocumentBizTypeConstants.PURCHASE_IN, List.of(1L)),
                Map.entry(DocumentBizTypeConstants.PURCHASE_RETURN, List.of(2L)),
                Map.entry(DocumentBizTypeConstants.PURCHASE_RETURN_DIFF, List.of(3L)),
                Map.entry(DocumentBizTypeConstants.PAYROLL, List.of(4L)),
                Map.entry(DocumentBizTypeConstants.REIMBURSE, List.of(5L)),
                Map.entry(DocumentBizTypeConstants.MACHINE_SETTLEMENT, List.of(6L)),
                Map.entry(DocumentBizTypeConstants.MACHINE_SHIFT, List.of(7L)),
                Map.entry(DocumentBizTypeConstants.OTHER_ENTRY, List.of(8L)),
                Map.entry(DocumentBizTypeConstants.PAYMENT, List.of(9L)),
                Map.entry(DocumentBizTypeConstants.OWNER_RECEIPT, List.of(10L)),
                Map.entry(DocumentBizTypeConstants.FIN_INVOICE, List.of(11L)),
                Map.entry(DocumentBizTypeConstants.MEAL_RECORD, List.of(12L)),
                Map.entry(DocumentBizTypeConstants.MEAL_SETTLEMENT, List.of(13L)),
                Map.entry("UNKNOWN", List.of(99L))));

        assertThat(result.get(DocumentBizTypeConstants.PURCHASE_IN)).containsEntry(1L, "CGRK-1");
        assertThat(result.get(DocumentBizTypeConstants.PURCHASE_RETURN)).containsEntry(2L, "CGTH-2");
        assertThat(result.get(DocumentBizTypeConstants.PURCHASE_RETURN_DIFF)).containsEntry(3L, "CGTH-3");
        assertThat(result.get(DocumentBizTypeConstants.PAYROLL)).containsEntry(4L, "GZ-4");
        assertThat(result.get(DocumentBizTypeConstants.REIMBURSE)).containsEntry(5L, "BX-5");
        assertThat(result.get(DocumentBizTypeConstants.MACHINE_SETTLEMENT)).containsEntry(6L, "JXJS-6");
        assertThat(result.get(DocumentBizTypeConstants.MACHINE_SHIFT)).containsEntry(7L, "JXTB-7");
        assertThat(result.get(DocumentBizTypeConstants.OTHER_ENTRY)).containsEntry(8L, "QTSZ-8");
        assertThat(result.get(DocumentBizTypeConstants.PAYMENT)).containsEntry(9L, "FK-9");
        assertThat(result.get(DocumentBizTypeConstants.OWNER_RECEIPT)).containsEntry(10L, "SK-10");
        assertThat(result.get(DocumentBizTypeConstants.FIN_INVOICE)).containsEntry(11L, "FP-11");
        assertThat(result.get(DocumentBizTypeConstants.MEAL_RECORD)).containsEntry(12L, "CF-12");
        assertThat(result.get(DocumentBizTypeConstants.MEAL_SETTLEMENT)).containsEntry(13L, "CFHZ-13");
        assertThat(result.get("UNKNOWN")).isEmpty();
    }

}
