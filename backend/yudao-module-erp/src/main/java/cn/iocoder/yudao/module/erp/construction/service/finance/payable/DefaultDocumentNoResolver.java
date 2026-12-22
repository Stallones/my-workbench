package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * {@link DocumentNoResolver} 默认实现
 */
@Component
public class DefaultDocumentNoResolver implements DocumentNoResolver {

    private final ErpPurchaseInMapper purchaseInMapper;
    private final ErpPurchaseReturnMapper purchaseReturnMapper;
    private final ErpPayrollMapper payrollMapper;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpMachineSettlementMapper machineSettlementMapper;
    private final ErpMachineShiftMapper machineShiftMapper;
    private final ErpFinOtherEntryMapper otherEntryMapper;
    private final ErpFinPaymentMapper paymentMapper;
    private final ErpFinOwnerReceiptMapper ownerReceiptMapper;
    private final ErpFinInvoiceMapper finInvoiceMapper;
    private final ErpMealRecordMapper mealRecordMapper;
    private final ErpMealSettlementMapper mealSettlementMapper;

    @Autowired
    public DefaultDocumentNoResolver(
            ErpPurchaseInMapper purchaseInMapper,
            ErpPurchaseReturnMapper purchaseReturnMapper,
            ErpPayrollMapper payrollMapper,
            ErpFinReimburseMapper reimburseMapper,
            ErpMachineSettlementMapper machineSettlementMapper,
            ErpMachineShiftMapper machineShiftMapper,
            ErpFinOtherEntryMapper otherEntryMapper,
            ErpFinPaymentMapper paymentMapper,
            ErpFinOwnerReceiptMapper ownerReceiptMapper,
            ErpFinInvoiceMapper finInvoiceMapper,
            @Autowired(required = false) ErpMealRecordMapper mealRecordMapper,
            @Autowired(required = false) ErpMealSettlementMapper mealSettlementMapper) {
        this.purchaseInMapper = purchaseInMapper;
        this.purchaseReturnMapper = purchaseReturnMapper;
        this.payrollMapper = payrollMapper;
        this.reimburseMapper = reimburseMapper;
        this.machineSettlementMapper = machineSettlementMapper;
        this.machineShiftMapper = machineShiftMapper;
        this.otherEntryMapper = otherEntryMapper;
        this.paymentMapper = paymentMapper;
        this.ownerReceiptMapper = ownerReceiptMapper;
        this.finInvoiceMapper = finInvoiceMapper;
        this.mealRecordMapper = mealRecordMapper;
        this.mealSettlementMapper = mealSettlementMapper;
    }

    public DefaultDocumentNoResolver(
            ErpPurchaseInMapper purchaseInMapper,
            ErpPurchaseReturnMapper purchaseReturnMapper,
            ErpPayrollMapper payrollMapper,
            ErpFinReimburseMapper reimburseMapper,
            ErpMachineSettlementMapper machineSettlementMapper,
            ErpMachineShiftMapper machineShiftMapper,
            ErpFinOtherEntryMapper otherEntryMapper,
            ErpFinPaymentMapper paymentMapper,
            ErpFinOwnerReceiptMapper ownerReceiptMapper,
            ErpFinInvoiceMapper finInvoiceMapper,
            ErpMealRecordMapper mealRecordMapper) {
        this(purchaseInMapper, purchaseReturnMapper, payrollMapper, reimburseMapper,
                machineSettlementMapper, machineShiftMapper, otherEntryMapper, paymentMapper,
                ownerReceiptMapper, finInvoiceMapper, mealRecordMapper, null);
    }

    @Override
    public Map<String, Map<Long, String>> resolveDocumentNos(
            Map<String, ? extends Collection<Long>> idsBySourceType) {
        if (CollUtil.isEmpty(idsBySourceType)) {
            return Collections.emptyMap();
        }
        Map<String, Map<Long, String>> result = new HashMap<>(idsBySourceType.size());
        idsBySourceType.forEach((sourceType, ids) ->
                result.put(sourceType, resolveDocumentNos(sourceType, ids)));
        return result;
    }

    @Override
    public Map<Long, String> resolveDocumentNos(String sourceType, Collection<Long> ids) {
        if (sourceType == null || CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return switch (sourceType) {
            case DocumentBizTypeConstants.PURCHASE_IN -> convertMap(
                    purchaseInMapper.selectBatchIds(ids), ErpPurchaseInDO::getId, ErpPurchaseInDO::getNo);
            case DocumentBizTypeConstants.PURCHASE_RETURN, DocumentBizTypeConstants.PURCHASE_RETURN_DIFF ->
                    convertMap(purchaseReturnMapper.selectBatchIds(ids),
                            ErpPurchaseReturnDO::getId, ErpPurchaseReturnDO::getNo);
            case DocumentBizTypeConstants.PAYROLL -> convertMap(
                    payrollMapper.selectBatchIds(ids), ErpPayrollDO::getId, ErpPayrollDO::getNo);
            case DocumentBizTypeConstants.REIMBURSE -> convertMap(
                    reimburseMapper.selectBatchIds(ids), ErpFinReimburseDO::getId, ErpFinReimburseDO::getNo);
            case DocumentBizTypeConstants.MACHINE_SETTLEMENT -> convertMap(
                    machineSettlementMapper.selectBatchIds(ids),
                    ErpMachineSettlementDO::getId, ErpMachineSettlementDO::getNo);
            case DocumentBizTypeConstants.MACHINE_SHIFT -> convertMap(
                    machineShiftMapper.selectBatchIds(ids),
                    ErpMachineShiftDO::getId, ErpMachineShiftDO::getNo);
            case DocumentBizTypeConstants.OTHER_ENTRY -> convertMap(
                    otherEntryMapper.selectBatchIds(ids), ErpFinOtherEntryDO::getId, ErpFinOtherEntryDO::getNo);
            case DocumentBizTypeConstants.PAYMENT -> convertMap(
                    paymentMapper.selectBatchIds(ids), ErpFinPaymentDO::getId, ErpFinPaymentDO::getNo);
            case DocumentBizTypeConstants.OWNER_RECEIPT -> convertMap(
                    ownerReceiptMapper.selectBatchIds(ids),
                    ErpFinOwnerReceiptDO::getId, ErpFinOwnerReceiptDO::getNo);
            case DocumentBizTypeConstants.FIN_INVOICE -> convertMap(
                    finInvoiceMapper.selectBatchIds(ids),
                    ErpFinInvoiceDO::getId, ErpFinInvoiceDO::getNo);
            case DocumentBizTypeConstants.MEAL_RECORD -> mealRecordMapper == null ? Collections.emptyMap()
                    : convertMap(mealRecordMapper.selectBatchIds(ids),
                            ErpMealRecordDO::getId, ErpMealRecordDO::getNo);
            case DocumentBizTypeConstants.MEAL_SETTLEMENT -> resolveMealSettlementNos(ids);
            default -> Collections.emptyMap();
        };
    }

    private Map<Long, String> resolveMealSettlementNos(Collection<Long> ids) {
        if (mealSettlementMapper == null) {
            return Collections.emptyMap();
        }
        java.util.List<ErpMealSettlementDO> rows = mealSettlementMapper.selectNosByIdsIncludingDeleted(ids);
        if (CollUtil.isEmpty(rows)) {
            rows = mealSettlementMapper.selectBatchIds(ids);
        }
        return convertMap(rows, ErpMealSettlementDO::getId, ErpMealSettlementDO::getNo);
    }

}
