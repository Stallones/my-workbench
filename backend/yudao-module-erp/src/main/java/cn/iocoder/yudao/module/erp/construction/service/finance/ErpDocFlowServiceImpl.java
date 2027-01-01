package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowRefVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowStepVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowTraceRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.SettlementTypeEnum;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * erp 单据流转轨迹只读 Service 实现类
 */
@Service
public class ErpDocFlowServiceImpl implements ErpDocFlowService {

    private static final String STATE_DONE = "DONE";
    private static final String STATE_ACTIVE = "ACTIVE";
    private static final String STATE_PENDING = "PENDING";
    private static final String STATE_VOIDED = "VOIDED";

    private static final String ROUTE_PURCHASE_IN = "/erp/purchase/in";
    private static final String ROUTE_PURCHASE_RETURN = "/erp/purchase/return";
    private static final String ROUTE_REIMBURSE = "/erp/reimburse";
    private static final String ROUTE_MACHINE_SHIFT = "/erp/machine/shift";
    private static final String ROUTE_PAYROLL = "/erp/finance/payable-hub?tab=payroll";
    private static final String ROUTE_PAYABLE = "/erp/finance/payable-hub?tab=payable";
    private static final String ROUTE_MEASUREMENT = "/erp/engineering/measurement";
    private static final String ROUTE_RECEIVABLE = "/erp/finance/receivable-hub?tab=receivable";
    private static final String ROUTE_RETENTION = "/erp/finance/receivable-hub?tab=retention";
    private static final String ROUTE_CASH_SETTLEMENT = "/erp/finance/cash-settlement";
    private static final String ROUTE_ACCOUNT_LEDGER = "/erp/finance/account-ledger";

    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpMachineShiftMapper machineShiftMapper;
    @Resource
    private ErpPayrollMapper payrollMapper;
    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinRetentionMapper retentionMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Autowired(required = false)
    private ErpFinAccountOpeningMapper accountOpeningMapper;

    @Override
    public DocFlowTraceRespVO getTrace(String docType, Long docId) {
        DocFlowTraceRespVO resp = new DocFlowTraceRespVO();
        String normalizedType = StrUtil.isBlank(docType) ? null : docType.trim().toUpperCase(Locale.ROOT);
        resp.setDocType(normalizedType);
        resp.setDocId(docId);
        resp.setSteps(Collections.emptyList());
        if (normalizedType == null || docId == null) {
            return resp;
        }
        switch (normalizedType) {
            case "REIMBURSE" -> buildReimburseTrace(docId, resp);
            case "PURCHASE_IN" -> buildPurchaseInTrace(docId, resp);
            case "PURCHASE_RETURN" -> buildPurchaseReturnTrace(docId, resp);
            case "MACHINE_SHIFT" -> buildMachineShiftTrace(docId, resp);
            case "PAYROLL" -> buildPayrollTrace(docId, resp);
            case "MEASUREMENT" -> buildMeasurementTrace(docId, resp);
            case "RECEIVABLE" -> buildReceivableTrace(docId, resp);
            case "PAYMENT" -> buildPaymentTrace(docId, resp);
            case "OWNER_RECEIPT" -> buildOwnerReceiptTrace(docId, resp);
            default -> {
                // 未知单据类型静默返回空轨迹
            }
        }
        return resp;
    }

    // ========== 1. 报销单正向轨迹 ==========

    private void buildReimburseTrace(Long docId, DocFlowTraceRespVO resp) {
        if (reimburseMapper == null) {
            return;
        }
        ErpFinReimburseDO reimburse = reimburseMapper.selectById(docId);
        if (reimburse == null) {
            return;
        }
        resp.setLineType(Boolean.TRUE.equals(reimburse.getPayWithSalary())
                ? "REIMBURSE_SALARY" : "REIMBURSE_AP");
        List<DocFlowStepVO> steps = new ArrayList<>();

        // 上游关联采购垫付入库单
        if (reimbursePurchaseInMapper != null) {
            List<ErpFinReimbursePurchaseInDO> links =
                    reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
            if (CollUtil.isNotEmpty(links)) {
                steps.add(buildReimbursePurchaseInUpstreamStep(links));
            }
        }

        // 当前报销节点
        steps.add(buildReimburseStep(reimburse, true));
        appendReimburseDownstream(steps, reimburse);
        resp.setSteps(steps);
    }

    private DocFlowStepVO buildReimbursePurchaseInUpstreamStep(List<ErpFinReimbursePurchaseInDO> links) {
        Set<Long> purchaseInIds = new LinkedHashSet<>();
        BigDecimal totalLinked = BigDecimal.ZERO;
        for (ErpFinReimbursePurchaseInDO link : links) {
            if (link.getPurchaseInId() != null) {
                purchaseInIds.add(link.getPurchaseInId());
            }
            totalLinked = totalLinked.add(nullToZero(link.getAmount()));
        }
        Map<Long, ErpPurchaseInDO> inMap = batchSelectMap(purchaseInMapper, purchaseInIds, ErpPurchaseInDO::getId);
        List<DocFlowRefVO> subDocs = new ArrayList<>();
        for (ErpFinReimbursePurchaseInDO link : links) {
            ErpPurchaseInDO in = link.getPurchaseInId() != null ? inMap.get(link.getPurchaseInId()) : null;
            DocFlowRefVO ref = new DocFlowRefVO();
            ref.setDocType("PURCHASE_IN");
            ref.setDocId(link.getPurchaseInId());
            ref.setDocNo(in != null && StrUtil.isNotBlank(in.getNo())
                    ? in.getNo() : "#" + link.getPurchaseInId());
            boolean approved = in != null && ErpAuditStatus.APPROVE.getStatus().equals(in.getStatus());
            ref.setStatusLabel(in != null ? (approved ? "已审核" : "未审核") : "关联入库");
            ref.setStatusColor(in != null ? (approved ? "success" : "processing") : "blue");
            ref.setAmount(scale2(link.getAmount()));
            ref.setRoutePath(ROUTE_PURCHASE_IN);
            subDocs.add(ref);
        }
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey("PURCHASE_IN");
        step.setStageLabel("采购入库（私户垫付）");
        step.setState(STATE_DONE);
        step.setStatusLabel("已关联 " + subDocs.size() + " 笔入库");
        step.setStatusColor("success");
        step.setAmountSummary(formatMoney(totalLinked));
        step.setRoutePath(ROUTE_PURCHASE_IN);
        step.setSubDocs(subDocs);
        if (subDocs.size() == 1) {
            step.setDocType("PURCHASE_IN");
            step.setDocId(subDocs.get(0).getDocId());
            step.setDocNo(subDocs.get(0).getDocNo());
        }
        return step;
    }

    private DocFlowStepVO buildReimburseStep(ErpFinReimburseDO reimburse, boolean currentDoc) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey("REIMBURSE");
        step.setStageLabel("报销单");
        step.setDocType("REIMBURSE");
        step.setDocId(reimburse.getId());
        step.setDocNo(reimburse.getNo());
        step.setRoutePath(ROUTE_REIMBURSE);
        BigDecimal displayAmount = firstNonNull(reimburse.getApprovedAmount(), reimburse.getTotalAmount());
        step.setAmountSummary(formatMoney(displayAmount));

        Integer status = reimburse.getStatus();
        if (Objects.equals(status, ReimburseStatusEnum.VOIDED.getStatus())) {
            step.setState(STATE_VOIDED);
            step.setStatusLabel("已作废");
            step.setStatusColor("error");
        } else if (Objects.equals(status, ReimburseStatusEnum.PAID.getStatus())) {
            step.setState(STATE_DONE);
            step.setStatusLabel("已报销");
            step.setStatusColor("success");
        } else if (Objects.equals(status, ReimburseStatusEnum.APPROVED.getStatus())) {
            step.setState(STATE_ACTIVE);
            step.setStatusLabel("已审批待付");
            step.setStatusColor("processing");
        } else {
            step.setState(currentDoc ? STATE_ACTIVE : STATE_PENDING);
            step.setStatusLabel("待报销");
            step.setStatusColor("processing");
        }
        return step;
    }

    private void appendReimburseDownstream(List<DocFlowStepVO> steps, ErpFinReimburseDO reimburse) {
        Integer status = reimburse.getStatus();
        if (Objects.equals(status, ReimburseStatusEnum.VOIDED.getStatus())) {
            steps.add(buildVoidedStep("PAYABLE", "应付台账", ROUTE_PAYABLE));
            return;
        }
        if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
            ErpPayrollDO payroll = (reimburse.getPayrollId() != null && payrollMapper != null)
                    ? payrollMapper.selectById(reimburse.getPayrollId()) : null;
            if (payroll == null) {
                steps.add(buildPendingStep("PAYROLL", "并入工资单", "待工资单归集", ROUTE_PAYROLL));
                steps.add(buildPendingStep("PAYABLE", "应付台账", "待工资确认入应付", ROUTE_PAYABLE));
                steps.add(buildPendingStep("CASH_PAYMENT", "出纳付款", "待发起付款", ROUTE_CASH_SETTLEMENT));
                steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
                return;
            }
            steps.add(buildPayrollStep(payroll));
            appendApFlow(steps, PaymentItemBizTypeEnum.PAYROLL.getBizType(), payroll.getId(),
                    nullToZero(payroll.getTotalNetAmount()), nullToZero(payroll.getPaidAmount()),
                    Objects.equals(payroll.getStatus(), PayrollStatusEnum.VOIDED.getStatus()),
                    Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus()),
                    "待确认入应付", "应付台账", false);
            return;
        }
        if (Objects.equals(status, ReimburseStatusEnum.DRAFT.getStatus()) || status == null) {
            steps.add(buildPendingStep("PAYABLE", "应付台账", "待审批入应付", ROUTE_PAYABLE));
            steps.add(buildPendingStep("CASH_PAYMENT", "出纳付款", "待发起付款", ROUTE_CASH_SETTLEMENT));
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
            return;
        }
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                firstNonNull(reimburse.getApprovedAmount(), reimburse.getTotalAmount()),
                reimburse.getLoanOffsetAmount());
        boolean settledByOffsetOnly = payableAmount.signum() == 0
                && Objects.equals(status, ReimburseStatusEnum.PAID.getStatus());
        if (settledByOffsetOnly) {
            steps.add(buildDoneStep("PAYABLE", "应付台账", "冲借支结清", formatMoney(BigDecimal.ZERO), ROUTE_PAYABLE));
            steps.add(buildDoneStep("CASH_PAYMENT", "出纳付款", "无需现金付款", null, ROUTE_CASH_SETTLEMENT));
            steps.add(buildDoneStep("FUND_LEDGER", "资金过账", "冲借支结清", null, ROUTE_CASH_SETTLEMENT));
            return;
        }
        appendApFlow(steps, PaymentItemBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                payableAmount, nullToZero(reimburse.getPaidAmount()),
                false, false, "待审批入应付", "应付台账",
                Objects.equals(status, ReimburseStatusEnum.PAID.getStatus()));
    }

    // ========== 2. 采购入库正向轨迹 ==========

    private void buildPurchaseInTrace(Long docId, DocFlowTraceRespVO resp) {
        if (purchaseInMapper == null) {
            return;
        }
        ErpPurchaseInDO in = purchaseInMapper.selectById(docId);
        if (in == null) {
            return;
        }
        List<DocFlowStepVO> steps = new ArrayList<>();
        DocFlowStepVO inStep = new DocFlowStepVO();
        inStep.setStageKey("PURCHASE_IN");
        inStep.setStageLabel("采购入库");
        inStep.setDocType("PURCHASE_IN");
        inStep.setDocId(in.getId());
        inStep.setDocNo(in.getNo());
        inStep.setRoutePath(ROUTE_PURCHASE_IN);
        inStep.setAmountSummary(formatMoney(in.getTotalPrice()));
        boolean approved = ErpAuditStatus.APPROVE.getStatus().equals(in.getStatus());
        inStep.setState(approved ? STATE_DONE : STATE_ACTIVE);
        inStep.setStatusLabel(approved ? "已审核入库" : "未审核");
        inStep.setStatusColor(approved ? "success" : "processing");
        steps.add(inStep);

        if (PurchaseSettlementModeEnum.isPrivateAdvance(in.getSettlementMode())) {
            resp.setLineType("PURCHASE_IN_PRIVATE_ADVANCE");
            ErpFinReimburseDO reimburse = resolveLinkedReimburse(in);
            if (reimburse == null) {
                steps.add(buildPendingStep("REIMBURSE", "报销单", "待私户报销", ROUTE_REIMBURSE));
                steps.add(buildPendingStep("PAYABLE", "应付台账", "待审批入应付", ROUTE_PAYABLE));
                steps.add(buildPendingStep("CASH_PAYMENT", "出纳付款", "待发起付款", ROUTE_CASH_SETTLEMENT));
                steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
            } else {
                steps.add(buildReimburseStep(reimburse, false));
                appendReimburseDownstream(steps, reimburse);
            }
        } else {
            resp.setLineType("PURCHASE_IN_AP");
            appendApFlow(steps, PaymentItemBizTypeEnum.PURCHASE_IN.getBizType(), in.getId(),
                    nullToZero(in.getTotalPrice()), nullToZero(in.getPaymentPrice()),
                    false, !approved, "待审核入应付", "应付台账", false);
        }
        resp.setSteps(steps);
    }

    private ErpFinReimburseDO resolveLinkedReimburse(ErpPurchaseInDO in) {
        if (reimburseMapper == null) {
            return null;
        }
        if (in.getAdvanceReimburseId() != null) {
            ErpFinReimburseDO direct = reimburseMapper.selectById(in.getAdvanceReimburseId());
            if (direct != null) {
                return direct;
            }
        }
        if (reimbursePurchaseInMapper == null) {
            return null;
        }
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByPurchaseInId(in.getId());
        if (CollUtil.isEmpty(links)) {
            return null;
        }
        for (int i = links.size() - 1; i >= 0; i--) {
            Long reimburseId = links.get(i).getReimburseId();
            if (reimburseId == null) {
                continue;
            }
            ErpFinReimburseDO candidate = reimburseMapper.selectById(reimburseId);
            if (candidate != null && !Objects.equals(candidate.getStatus(), ReimburseStatusEnum.VOIDED.getStatus())) {
                return candidate;
            }
        }
        return null;
    }

    // ========== 3. 采购退货正向轨迹 ==========

    private void buildPurchaseReturnTrace(Long docId, DocFlowTraceRespVO resp) {
        if (purchaseReturnMapper == null) {
            return;
        }
        ErpPurchaseReturnDO ret = purchaseReturnMapper.selectById(docId);
        if (ret == null) {
            return;
        }
        resp.setLineType("PURCHASE_RETURN_AP");
        List<DocFlowStepVO> steps = new ArrayList<>();
        DocFlowStepVO retStep = new DocFlowStepVO();
        retStep.setStageKey("PURCHASE_RETURN");
        retStep.setStageLabel("采购退货");
        retStep.setDocType("PURCHASE_RETURN");
        retStep.setDocId(ret.getId());
        retStep.setDocNo(ret.getNo());
        retStep.setRoutePath(ROUTE_PURCHASE_RETURN);
        retStep.setAmountSummary(formatMoney(ret.getTotalPrice()));
        boolean approved = ErpAuditStatus.APPROVE.getStatus().equals(ret.getStatus());
        retStep.setState(approved ? STATE_DONE : STATE_ACTIVE);
        retStep.setStatusLabel(approved ? "已审核退货" : "未审核");
        retStep.setStatusColor(approved ? "success" : "processing");
        steps.add(retStep);

        appendApFlow(steps, PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType(), ret.getId(),
                nullToZero(ret.getTotalPrice()), nullToZero(ret.getRefundPrice()),
                false, !approved, "待审核入应付抵扣", "应付抵扣", false);
        resp.setSteps(steps);
    }

    // ========== 4. 机械台班正向轨迹 ==========

    private void buildMachineShiftTrace(Long docId, DocFlowTraceRespVO resp) {
        if (machineShiftMapper == null) {
            return;
        }
        ErpMachineShiftDO shift = machineShiftMapper.selectById(docId);
        if (shift == null) {
            return;
        }
        resp.setLineType("MACHINE_SHIFT_AP");
        List<DocFlowStepVO> steps = new ArrayList<>();
        DocFlowStepVO shiftStep = new DocFlowStepVO();
        shiftStep.setStageKey("MACHINE_SHIFT");
        shiftStep.setStageLabel("机械台班");
        shiftStep.setDocType("MACHINE_SHIFT");
        shiftStep.setDocId(shift.getId());
        shiftStep.setDocNo(shift.getNo());
        shiftStep.setRoutePath(ROUTE_MACHINE_SHIFT);
        shiftStep.setAmountSummary(formatMoney(shift.getAmount()));

        boolean isVoid = Objects.equals(shift.getStatus(), MachineShiftStatusEnum.VOID.getStatus());
        boolean isConfirmed = Objects.equals(shift.getStatus(), MachineShiftStatusEnum.CONFIRMED.getStatus());
        if (isVoid) {
            shiftStep.setState(STATE_VOIDED);
            shiftStep.setStatusLabel("已作废");
            shiftStep.setStatusColor("error");
        } else if (isConfirmed) {
            shiftStep.setState(STATE_DONE);
            shiftStep.setStatusLabel("已确认");
            shiftStep.setStatusColor("success");
        } else {
            shiftStep.setState(STATE_ACTIVE);
            shiftStep.setStatusLabel("草稿");
            shiftStep.setStatusColor("processing");
        }
        steps.add(shiftStep);

        appendApFlow(steps, PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType(), shift.getId(),
                nullToZero(shift.getAmount()), nullToZero(shift.getPaidAmount()),
                isVoid, !isConfirmed && !isVoid, "待确认入应付", "应付台账", false);
        resp.setSteps(steps);
    }

    // ========== 5. 工资单正向轨迹 ==========

    private void buildPayrollTrace(Long docId, DocFlowTraceRespVO resp) {
        if (payrollMapper == null) {
            return;
        }
        ErpPayrollDO payroll = payrollMapper.selectById(docId);
        if (payroll == null) {
            return;
        }
        resp.setLineType("PAYROLL_AP");
        List<DocFlowStepVO> steps = new ArrayList<>();
        steps.add(buildPayrollStep(payroll));

        boolean isVoid = Objects.equals(payroll.getStatus(), PayrollStatusEnum.VOIDED.getStatus());
        boolean isDraft = Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())
                || payroll.getStatus() == null;
        boolean isPaid = Objects.equals(payroll.getStatus(), PayrollStatusEnum.PAID.getStatus());
        appendApFlow(steps, PaymentItemBizTypeEnum.PAYROLL.getBizType(), payroll.getId(),
                nullToZero(payroll.getTotalNetAmount()), nullToZero(payroll.getPaidAmount()),
                isVoid, isDraft, "待确认入应付", "应付台账", isPaid);
        resp.setSteps(steps);
    }

    private DocFlowStepVO buildPayrollStep(ErpPayrollDO payroll) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey("PAYROLL");
        step.setStageLabel("工资单");
        step.setDocType("PAYROLL");
        step.setDocId(payroll.getId());
        step.setDocNo(payroll.getNo());
        step.setRoutePath(ROUTE_PAYROLL);
        step.setAmountSummary(formatMoney(payroll.getTotalNetAmount()));

        Integer status = payroll.getStatus();
        if (Objects.equals(status, PayrollStatusEnum.VOIDED.getStatus())) {
            step.setState(STATE_VOIDED);
            step.setStatusLabel("已作废");
            step.setStatusColor("error");
        } else if (Objects.equals(status, PayrollStatusEnum.PAID.getStatus())) {
            step.setState(STATE_DONE);
            step.setStatusLabel("已发放");
            step.setStatusColor("success");
        } else if (Objects.equals(status, PayrollStatusEnum.CONFIRMED.getStatus())) {
            step.setState(STATE_DONE);
            step.setStatusLabel("已确认");
            step.setStatusColor("success");
        } else {
            step.setState(STATE_ACTIVE);
            step.setStatusLabel("草稿");
            step.setStatusColor("processing");
        }
        return step;
    }

    // ========== 6. 月度计量正向轨迹 ==========

    private void buildMeasurementTrace(Long docId, DocFlowTraceRespVO resp) {
        if (measurementMapper == null) {
            return;
        }
        ErpFinMeasurementDO measurement = measurementMapper.selectById(docId);
        if (measurement == null) {
            return;
        }
        resp.setLineType("MEASUREMENT_AR");
        List<DocFlowStepVO> steps = new ArrayList<>();
        steps.add(buildMeasurementStep(measurement));

        List<DocFlowRefVO> retentionSubDocs = buildRetentionSubDocs(measurement);
        boolean isVoid = Objects.equals(measurement.getStatus(), MeasurementStatusEnum.VOID.getStatus());
        boolean isApproved = Objects.equals(measurement.getStatus(), MeasurementStatusEnum.APPROVED.getStatus());

        ErpFinReceivableDO receivable = null;
        if (isApproved && receivableMapper != null) {
            if (measurement.getReceivableId() != null) {
                receivable = receivableMapper.selectById(measurement.getReceivableId());
            }
            if (receivable == null) {
                receivable = receivableMapper.selectBySource(
                        ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), measurement.getId());
            }
        }
        appendArFlow(steps, receivable, retentionSubDocs, !isApproved && !isVoid, isVoid);
        resp.setSteps(steps);
    }

    private DocFlowStepVO buildMeasurementStep(ErpFinMeasurementDO measurement) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey("MEASUREMENT");
        step.setStageLabel("月度计量");
        step.setDocType("MEASUREMENT");
        step.setDocId(measurement.getId());
        step.setDocNo(measurement.getNo());
        step.setRoutePath(ROUTE_MEASUREMENT);
        BigDecimal displayAmount = firstNonNull(measurement.getNetAmount(),
                measurement.getApprovedAmount(), measurement.getDeclaredAmount());
        step.setAmountSummary(formatMoney(displayAmount));

        Integer status = measurement.getStatus();
        if (Objects.equals(status, MeasurementStatusEnum.VOID.getStatus())) {
            step.setState(STATE_VOIDED);
            step.setStatusLabel("已作废");
            step.setStatusColor("error");
        } else if (Objects.equals(status, MeasurementStatusEnum.APPROVED.getStatus())) {
            step.setState(STATE_DONE);
            step.setStatusLabel("已审定");
            step.setStatusColor("success");
        } else if (Objects.equals(status, MeasurementStatusEnum.DECLARED.getStatus())) {
            step.setState(STATE_ACTIVE);
            step.setStatusLabel("已申报");
            step.setStatusColor("processing");
        } else {
            step.setState(STATE_ACTIVE);
            step.setStatusLabel("草稿");
            step.setStatusColor("processing");
        }
        return step;
    }

    private List<DocFlowRefVO> buildRetentionSubDocs(ErpFinMeasurementDO measurement) {
        if (measurement == null) {
            return Collections.emptyList();
        }
        BigDecimal deductRetention = nullToZero(measurement.getDeductRetentionAmount());
        ErpFinRetentionDO retention = (measurement.getContractId() != null && retentionMapper != null)
                ? retentionMapper.selectByContractIdAndType(
                measurement.getContractId(), RetentionTypeEnum.QUALITY.getRetentionType())
                : null;
        if (deductRetention.signum() <= 0 && retention == null) {
            return Collections.emptyList();
        }
        DocFlowRefVO ref = new DocFlowRefVO();
        ref.setDocType("RETENTION");
        ref.setDocId(retention != null ? retention.getId() : null);
        ref.setDocNo(retention != null && StrUtil.isNotBlank(retention.getNo())
                ? "质保金 " + retention.getNo() : "质保金台账");
        ref.setAmount(deductRetention.signum() > 0
                ? scale2(deductRetention)
                : scale2(retention.getBalanceAmount()));
        ref.setStatusLabel(retention != null ? retentionStatusLabel(retention.getStatus()) : "已扣留");
        ref.setStatusColor("blue");
        ref.setRoutePath(ROUTE_RETENTION);
        return List.of(ref);
    }

    // ========== 7. 应收单轨迹 ==========

    private void buildReceivableTrace(Long docId, DocFlowTraceRespVO resp) {
        if (receivableMapper == null) {
            return;
        }
        ErpFinReceivableDO receivable = receivableMapper.selectById(docId);
        if (receivable == null) {
            return;
        }
        resp.setLineType("RECEIVABLE_AR");
        List<DocFlowStepVO> steps = new ArrayList<>();
        List<DocFlowRefVO> retentionSubDocs = Collections.emptyList();
        if (ReceivableSourceTypeEnum.MEASUREMENT.getSourceType().equals(receivable.getSourceType())
                && receivable.getSourceId() != null) {
            ErpFinMeasurementDO measurement = measurementMapper != null
                    ? measurementMapper.selectById(receivable.getSourceId()) : null;
            if (measurement != null) {
                steps.add(buildMeasurementStep(measurement));
                retentionSubDocs = buildRetentionSubDocs(measurement);
            } else {
                DocFlowStepVO mStep = buildDoneStep("MEASUREMENT", "月度计量", "已审定",
                        formatMoney(receivable.getAmount()), ROUTE_MEASUREMENT);
                mStep.setDocType("MEASUREMENT");
                mStep.setDocId(receivable.getSourceId());
                mStep.setDocNo(receivable.getSourceNo());
                steps.add(mStep);
            }
        }
        boolean isVoid = Objects.equals(receivable.getStatus(), ReceivableStatusEnum.VOID.getStatus());
        appendArFlow(steps, receivable, retentionSubDocs, false, isVoid);
        resp.setSteps(steps);
    }

    // ========== 8. 付款单逆向轨迹 ==========

    private void buildPaymentTrace(Long docId, DocFlowTraceRespVO resp) {
        if (paymentMapper == null) {
            return;
        }
        ErpFinPaymentDO payment = paymentMapper.selectById(docId);
        if (payment == null) {
            return;
        }
        resp.setLineType("PAYMENT_REVERSE");
        List<DocFlowStepVO> steps = new ArrayList<>();

        List<ErpFinPaymentItemDO> items = paymentItemMapper != null
                ? paymentItemMapper.selectListByPaymentId(payment.getId())
                : Collections.emptyList();
        List<DocFlowRefVO> sourceRefs = new ArrayList<>();
        for (ErpFinPaymentItemDO item : items) {
            DocFlowRefVO ref = new DocFlowRefVO();
            ref.setDocType(item.getBizType());
            ref.setDocId(item.getBizId());
            String bizLabel = paymentBizTypeLabel(item.getBizType());
            ref.setDocNo(StrUtil.isNotBlank(item.getBizNo())
                    ? item.getBizNo() : bizLabel + "#" + item.getBizId());
            ref.setStatusLabel(bizLabel);
            ref.setStatusColor("blue");
            ref.setAmount(scale2(item.getAmount()));
            ref.setRoutePath(paymentBizTypeRoute(item.getBizType()));
            sourceRefs.add(ref);
        }

        DocFlowStepVO upstreamStep = new DocFlowStepVO();
        upstreamStep.setStageKey("UPSTREAM_SOURCE");
        upstreamStep.setStageLabel("源业务单据");
        upstreamStep.setState(sourceRefs.isEmpty() ? STATE_PENDING : STATE_DONE);
        upstreamStep.setStatusLabel(sourceRefs.isEmpty() ? "无明细" : "关联 " + sourceRefs.size() + " 笔源单");
        upstreamStep.setStatusColor(sourceRefs.isEmpty() ? "default" : "blue");
        upstreamStep.setAmountSummary(formatMoney(payment.getTotalAmount()));
        upstreamStep.setSubDocs(sourceRefs);
        if (sourceRefs.size() == 1) {
            upstreamStep.setDocType(sourceRefs.get(0).getDocType());
            upstreamStep.setDocId(sourceRefs.get(0).getDocId());
            upstreamStep.setDocNo(sourceRefs.get(0).getDocNo());
            upstreamStep.setRoutePath(sourceRefs.get(0).getRoutePath());
        } else {
            upstreamStep.setRoutePath(ROUTE_PAYABLE);
        }
        steps.add(upstreamStep);

        steps.add(buildDoneStep("PAYABLE", "应付台账", "已推付款",
                formatMoney(payment.getTotalAmount()), ROUTE_PAYABLE));

        DocFlowStepVO paymentStep = new DocFlowStepVO();
        paymentStep.setStageKey("CASH_PAYMENT");
        paymentStep.setStageLabel("出纳付款");
        paymentStep.setDocType("PAYMENT");
        paymentStep.setDocId(payment.getId());
        paymentStep.setDocNo(payment.getNo());
        paymentStep.setRoutePath(ROUTE_CASH_SETTLEMENT);
        paymentStep.setAmountSummary(formatMoney(payment.getTotalAmount()));
        Integer status = payment.getStatus();
        if (Objects.equals(status, PaymentStatusEnum.POSTED.getStatus())) {
            paymentStep.setState(STATE_DONE);
            paymentStep.setStatusLabel("已过账");
            paymentStep.setStatusColor("success");
        } else if (Objects.equals(status, PaymentStatusEnum.VOIDED.getStatus())) {
            paymentStep.setState(STATE_VOIDED);
            paymentStep.setStatusLabel("已退回");
            paymentStep.setStatusColor("error");
        } else if (Objects.equals(status, PaymentStatusEnum.FAILED.getStatus())) {
            paymentStep.setState(STATE_VOIDED);
            paymentStep.setStatusLabel("付款失败");
            paymentStep.setStatusColor("error");
        } else {
            paymentStep.setState(STATE_ACTIVE);
            paymentStep.setStatusLabel("待出纳确认");
            paymentStep.setStatusColor("processing");
        }
        steps.add(paymentStep);

        if (Objects.equals(status, PaymentStatusEnum.POSTED.getStatus())) {
            steps.add(buildDoneStep("FUND_LEDGER", "资金过账", "已入资金台账",
                    formatMoney(payment.getTotalAmount()), ROUTE_CASH_SETTLEMENT));
        } else if (Objects.equals(status, PaymentStatusEnum.VOIDED.getStatus())
                || Objects.equals(status, PaymentStatusEnum.FAILED.getStatus())) {
            steps.add(buildVoidedStep("FUND_LEDGER", "资金过账", ROUTE_CASH_SETTLEMENT));
        } else {
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
        }
        resp.setSteps(steps);
    }

    // ========== 9. 甲方收款逆向轨迹 ==========

    private void buildOwnerReceiptTrace(Long docId, DocFlowTraceRespVO resp) {
        if (ownerReceiptMapper == null) {
            return;
        }
        ErpFinOwnerReceiptDO receipt = ownerReceiptMapper.selectById(docId);
        if (receipt == null) {
            return;
        }
        resp.setLineType("OWNER_RECEIPT_REVERSE");
        List<DocFlowStepVO> steps = new ArrayList<>();

        List<ErpFinReceiptAllocationDO> allocs = receiptAllocationMapper != null
                ? receiptAllocationMapper.selectListByReceiptId(receipt.getId())
                : Collections.emptyList();
        List<ErpFinReceiptAllocationDO> activeAllocs = allocs.stream()
                .filter(a -> a.getStatus() == null
                        || Objects.equals(a.getStatus(), ReceiptAllocationStatusEnum.NORMAL.getStatus()))
                .toList();

        Set<Long> receivableIds = new LinkedHashSet<>();
        for (ErpFinReceiptAllocationDO alloc : activeAllocs) {
            if (alloc.getReceivableId() != null) {
                receivableIds.add(alloc.getReceivableId());
            }
        }
        Map<Long, ErpFinReceivableDO> receivableMap =
                batchSelectMap(receivableMapper, receivableIds, ErpFinReceivableDO::getId);

        // 检查关联应收是否来自月度计量
        Set<Long> measurementIds = new LinkedHashSet<>();
        for (ErpFinReceivableDO r : receivableMap.values()) {
            if (ReceivableSourceTypeEnum.MEASUREMENT.getSourceType().equals(r.getSourceType())
                    && r.getSourceId() != null) {
                measurementIds.add(r.getSourceId());
            }
        }
        if (!measurementIds.isEmpty()) {
            Map<Long, ErpFinMeasurementDO> measurementMap =
                    batchSelectMap(measurementMapper, measurementIds, ErpFinMeasurementDO::getId);
            List<DocFlowRefVO> measurementRefs = new ArrayList<>();
            for (Long mid : measurementIds) {
                ErpFinMeasurementDO m = measurementMap.get(mid);
                DocFlowRefVO ref = new DocFlowRefVO();
                ref.setDocType("MEASUREMENT");
                ref.setDocId(mid);
                ref.setDocNo(m != null && StrUtil.isNotBlank(m.getNo()) ? m.getNo() : "#" + mid);
                ref.setStatusLabel("已审定");
                ref.setStatusColor("success");
                ref.setAmount(m != null ? scale2(m.getNetAmount()) : null);
                ref.setRoutePath(ROUTE_MEASUREMENT);
                measurementRefs.add(ref);
            }
            DocFlowStepVO mStep = new DocFlowStepVO();
            mStep.setStageKey("MEASUREMENT");
            mStep.setStageLabel("月度计量");
            mStep.setState(STATE_DONE);
            mStep.setStatusLabel("已审定生应收");
            mStep.setStatusColor("success");
            mStep.setRoutePath(ROUTE_MEASUREMENT);
            mStep.setSubDocs(measurementRefs);
            if (measurementRefs.size() == 1) {
                mStep.setDocType("MEASUREMENT");
                mStep.setDocId(measurementRefs.get(0).getDocId());
                mStep.setDocNo(measurementRefs.get(0).getDocNo());
            }
            steps.add(mStep);
        }

        List<DocFlowRefVO> receivableRefs = new ArrayList<>();
        for (ErpFinReceiptAllocationDO alloc : activeAllocs) {
            ErpFinReceivableDO r = alloc.getReceivableId() != null
                    ? receivableMap.get(alloc.getReceivableId()) : null;
            DocFlowRefVO ref = new DocFlowRefVO();
            ref.setDocType("RECEIVABLE");
            ref.setDocId(alloc.getReceivableId());
            ref.setDocNo(r != null && StrUtil.isNotBlank(r.getNo()) ? r.getNo() : "#" + alloc.getReceivableId());
            ref.setStatusLabel(r != null ? receivableStatusLabel(r.getStatus()) : "已关联");
            ref.setStatusColor(r != null ? receivableStatusColor(r.getStatus()) : "blue");
            ref.setAmount(scale2(alloc.getAmount()));
            ref.setRoutePath(ROUTE_RECEIVABLE);
            receivableRefs.add(ref);
        }
        DocFlowStepVO receivableStep = new DocFlowStepVO();
        receivableStep.setStageKey("RECEIVABLE");
        receivableStep.setStageLabel("应收台账");
        receivableStep.setRoutePath(ROUTE_RECEIVABLE);
        receivableStep.setSubDocs(receivableRefs);
        if (receivableRefs.isEmpty()) {
            receivableStep.setState(STATE_PENDING);
            receivableStep.setStatusLabel("未核销应收");
            receivableStep.setStatusColor("default");
        } else {
            receivableStep.setState(STATE_DONE);
            receivableStep.setStatusLabel("关联 " + receivableRefs.size() + " 笔应收");
            receivableStep.setStatusColor("success");
            receivableStep.setAmountSummary("核销 " + formatMoney(receipt.getAllocatedAmount()));
            if (receivableRefs.size() == 1) {
                receivableStep.setDocType("RECEIVABLE");
                receivableStep.setDocId(receivableRefs.get(0).getDocId());
                receivableStep.setDocNo(receivableRefs.get(0).getDocNo());
            }
        }
        steps.add(receivableStep);

        DocFlowStepVO receiptStep = new DocFlowStepVO();
        receiptStep.setStageKey("CASH_RECEIPT");
        receiptStep.setStageLabel("甲方收款");
        receiptStep.setDocType("OWNER_RECEIPT");
        receiptStep.setDocId(receipt.getId());
        receiptStep.setDocNo(receipt.getNo());
        receiptStep.setRoutePath(ROUTE_CASH_SETTLEMENT);
        receiptStep.setAmountSummary(formatMoney(receipt.getAmount()));
        Integer status = receipt.getStatus();
        if (Objects.equals(status, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            receiptStep.setState(STATE_DONE);
            receiptStep.setStatusLabel("已过账");
            receiptStep.setStatusColor("success");
        } else if (Objects.equals(status, OwnerReceiptStatusEnum.VOID.getStatus())) {
            receiptStep.setState(STATE_VOIDED);
            receiptStep.setStatusLabel("已退回");
            receiptStep.setStatusColor("error");
        } else {
            receiptStep.setState(STATE_ACTIVE);
            receiptStep.setStatusLabel("待出纳确认");
            receiptStep.setStatusColor("processing");
        }
        steps.add(receiptStep);

        if (Objects.equals(status, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            BigDecimal netCash = firstNonNull(receipt.getNetCashAmount(), receipt.getAmount());
            steps.add(buildDoneStep("FUND_LEDGER", "资金过账", "已入资金台账",
                    formatMoney(netCash), ROUTE_CASH_SETTLEMENT));
        } else if (Objects.equals(status, OwnerReceiptStatusEnum.VOID.getStatus())) {
            steps.add(buildVoidedStep("FUND_LEDGER", "资金过账", ROUTE_CASH_SETTLEMENT));
        } else {
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
        }
        resp.setSteps(steps);
    }

    // ========== AP / AR 共用下游构建 ==========

    private void appendApFlow(List<DocFlowStepVO> steps, String bizType, Long bizId,
                              BigDecimal payableAmount, BigDecimal paidAmount,
                              boolean isVoid, boolean isDraft,
                              String draftHint, String payableStageLabel,
                              boolean sourceFullyPaid) {
        if (isVoid) {
            steps.add(buildVoidedStep("PAYABLE", payableStageLabel, ROUTE_PAYABLE));
            return;
        }
        if (isDraft) {
            steps.add(buildPendingStep("PAYABLE", payableStageLabel, draftHint, ROUTE_PAYABLE));
            steps.add(buildPendingStep("CASH_PAYMENT", "出纳付款", "待发起付款", ROUTE_CASH_SETTLEMENT));
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
            return;
        }

        List<ErpFinPaymentItemDO> items = paymentItemMapper != null
                ? paymentItemMapper.selectListByBiz(bizType, bizId)
                : Collections.emptyList();
        Set<Long> paymentIds = new LinkedHashSet<>();
        for (ErpFinPaymentItemDO item : items) {
            if (item.getPaymentId() != null) {
                paymentIds.add(item.getPaymentId());
            }
        }
        Map<Long, ErpFinPaymentDO> paymentMap = batchSelectMap(paymentMapper, paymentIds, ErpFinPaymentDO::getId);

        BigDecimal pendingAmount = BigDecimal.ZERO;
        BigDecimal postedAmount = BigDecimal.ZERO;
        BigDecimal excludedAmount = BigDecimal.ZERO;
        int pendingCount = 0;
        int postedCount = 0;
        int excludedCount = 0;
        Map<Long, LocalDate> openingDateCache = new HashMap<>();
        List<DocFlowRefVO> paymentRefs = new ArrayList<>();
        for (ErpFinPaymentItemDO item : items) {
            ErpFinPaymentDO payment = item.getPaymentId() != null ? paymentMap.get(item.getPaymentId()) : null;
            if (payment == null) {
                continue;
            }
            Integer pStatus = payment.getStatus();
            BigDecimal itemAbs = nullToZero(item.getAmount()).abs();
            if (Objects.equals(pStatus, PaymentStatusEnum.DRAFT.getStatus())
                    || Objects.equals(pStatus, PaymentStatusEnum.APPROVED.getStatus())) {
                pendingAmount = pendingAmount.add(itemAbs);
                pendingCount++;
            } else if (Objects.equals(pStatus, PaymentStatusEnum.POSTED.getStatus())) {
                postedAmount = postedAmount.add(itemAbs);
                postedCount++;
                if (isBeforeAccountOpening(payment.getAccountId(), payment.getPaymentDate(), openingDateCache)) {
                    excludedCount++;
                    excludedAmount = excludedAmount.add(itemAbs);
                }
            }
            DocFlowRefVO ref = new DocFlowRefVO();
            ref.setDocType("PAYMENT");
            ref.setDocId(payment.getId());
            ref.setDocNo(StrUtil.isNotBlank(payment.getNo()) ? payment.getNo() : "#" + payment.getId());
            ref.setStatusLabel(paymentStatusLabel(pStatus));
            ref.setStatusColor(paymentStatusColor(pStatus));
            ref.setAmount(scale2(item.getAmount()));
            ref.setRoutePath(ROUTE_CASH_SETTLEMENT);
            paymentRefs.add(ref);
        }

        BigDecimal absPayable = nullToZero(payableAmount).abs();
        BigDecimal absPaid = nullToZero(paidAmount).abs();
        BigDecimal available = absPayable.subtract(absPaid).subtract(pendingAmount).max(BigDecimal.ZERO);

        // 应付节点
        DocFlowStepVO payableStep = new DocFlowStepVO();
        payableStep.setStageKey("PAYABLE");
        payableStep.setStageLabel(payableStageLabel);
        payableStep.setRoutePath(ROUTE_PAYABLE);
        if (sourceFullyPaid || absPayable.signum() == 0 || absPaid.compareTo(absPayable) >= 0) {
            payableStep.setState(STATE_DONE);
            payableStep.setStatusLabel("已结清");
            payableStep.setStatusColor("success");
            payableStep.setAmountSummary(formatMoney(absPayable));
        } else if (pendingAmount.signum() > 0 && available.signum() == 0) {
            payableStep.setState(STATE_DONE);
            payableStep.setStatusLabel("待出纳确认");
            payableStep.setStatusColor("processing");
            payableStep.setAmountSummary("在途 " + formatMoney(pendingAmount));
        } else if (absPaid.signum() > 0) {
            payableStep.setState(STATE_ACTIVE);
            payableStep.setStatusLabel("部分付款");
            payableStep.setStatusColor("warning");
            payableStep.setAmountSummary("可付 " + formatMoney(available));
        } else if (pendingAmount.signum() > 0) {
            payableStep.setState(STATE_ACTIVE);
            payableStep.setStatusLabel("部分待确认");
            payableStep.setStatusColor("processing");
            payableStep.setAmountSummary("在途 " + formatMoney(pendingAmount) + " / 可付 " + formatMoney(available));
        } else {
            payableStep.setState(STATE_ACTIVE);
            payableStep.setStatusLabel("待发起付款");
            payableStep.setStatusColor("warning");
            payableStep.setAmountSummary("待付 " + formatMoney(available));
        }
        steps.add(payableStep);

        // 出纳付款节点
        DocFlowStepVO cashStep = new DocFlowStepVO();
        cashStep.setStageKey("CASH_PAYMENT");
        cashStep.setStageLabel("出纳付款");
        cashStep.setRoutePath(ROUTE_CASH_SETTLEMENT);
        cashStep.setSubDocs(paymentRefs);
        if (paymentRefs.size() == 1) {
            cashStep.setDocType("PAYMENT");
            cashStep.setDocId(paymentRefs.get(0).getDocId());
            cashStep.setDocNo(paymentRefs.get(0).getDocNo());
        }
        if (paymentRefs.isEmpty()) {
            if (sourceFullyPaid || (absPayable.signum() > 0 && absPaid.compareTo(absPayable) >= 0)) {
                cashStep.setState(STATE_DONE);
                cashStep.setStatusLabel("已结清");
                cashStep.setStatusColor("success");
                cashStep.setAmountSummary(formatMoney(absPaid));
            } else {
                cashStep.setState(STATE_PENDING);
                cashStep.setStatusLabel("待推送出纳");
                cashStep.setStatusColor("default");
            }
        } else if (pendingCount > 0) {
            cashStep.setState(STATE_ACTIVE);
            cashStep.setStatusLabel("待出纳确认");
            cashStep.setStatusColor("processing");
            cashStep.setAmountSummary("在途 " + formatMoney(pendingAmount));
        } else if (postedCount > 0) {
            boolean done = sourceFullyPaid || absPaid.compareTo(absPayable) >= 0;
            cashStep.setState(done ? STATE_DONE : STATE_ACTIVE);
            cashStep.setStatusLabel(done ? "已付款过账" : "部分已过账");
            cashStep.setStatusColor(done ? "success" : "processing");
            cashStep.setAmountSummary("已付 " + formatMoney(postedAmount));
        } else {
            cashStep.setState(STATE_VOIDED);
            cashStep.setStatusLabel("已退回/失败");
            cashStep.setStatusColor("error");
        }
        steps.add(cashStep);

        // 资金过账节点
        if (excludedCount > 0) {
            DocFlowStepVO ledgerStep = new DocFlowStepVO();
            ledgerStep.setStageKey("FUND_LEDGER");
            ledgerStep.setStageLabel("资金过账");
            ledgerStep.setState(STATE_VOIDED);
            ledgerStep.setStatusLabel("早于期初未入账");
            ledgerStep.setStatusColor("error");
            ledgerStep.setAmountSummary("未入账 " + formatMoney(excludedAmount));
            ledgerStep.setRoutePath(ROUTE_ACCOUNT_LEDGER);
            steps.add(ledgerStep);
        } else if (postedCount > 0 && (sourceFullyPaid || absPaid.compareTo(absPayable) >= 0)) {
            steps.add(buildDoneStep("FUND_LEDGER", "资金过账", "已入资金台账",
                    formatMoney(postedAmount), ROUTE_ACCOUNT_LEDGER));
        } else if (postedCount > 0) {
            DocFlowStepVO ledgerStep = new DocFlowStepVO();
            ledgerStep.setStageKey("FUND_LEDGER");
            ledgerStep.setStageLabel("资金过账");
            ledgerStep.setState(STATE_ACTIVE);
            ledgerStep.setStatusLabel("部分过账");
            ledgerStep.setStatusColor("processing");
            ledgerStep.setAmountSummary(formatMoney(postedAmount));
            ledgerStep.setRoutePath(ROUTE_ACCOUNT_LEDGER);
            steps.add(ledgerStep);
        } else {
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
        }
    }

    private void appendArFlow(List<DocFlowStepVO> steps, ErpFinReceivableDO receivable,
                              List<DocFlowRefVO> retentionSubDocs,
                              boolean pendingApproval, boolean sourceVoid) {
        if (sourceVoid) {
            DocFlowStepVO voidReceivable = buildVoidedStep("RECEIVABLE", "应收台账", ROUTE_RECEIVABLE);
            voidReceivable.setSubDocs(retentionSubDocs);
            steps.add(voidReceivable);
            return;
        }
        if (receivable == null) {
            if (pendingApproval) {
                DocFlowStepVO rStep = buildPendingStep("RECEIVABLE", "应收台账", "待审定生应收", ROUTE_RECEIVABLE);
                rStep.setSubDocs(retentionSubDocs);
                steps.add(rStep);
                steps.add(buildPendingStep("CASH_RECEIPT", "甲方收款", "待收款核销", ROUTE_CASH_SETTLEMENT));
                steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
            } else {
                DocFlowStepVO rStep = buildDoneStep("RECEIVABLE", "应收台账", "净额为0未生应收",
                        formatMoney(BigDecimal.ZERO), ROUTE_RECEIVABLE);
                rStep.setSubDocs(retentionSubDocs);
                steps.add(rStep);
            }
            return;
        }

        DocFlowStepVO rStep = new DocFlowStepVO();
        rStep.setStageKey("RECEIVABLE");
        rStep.setStageLabel("应收台账");
        rStep.setDocType("RECEIVABLE");
        rStep.setDocId(receivable.getId());
        rStep.setDocNo(receivable.getNo());
        rStep.setRoutePath(ROUTE_RECEIVABLE);
        rStep.setSubDocs(retentionSubDocs);
        rStep.setAmountSummary("应收 " + formatMoney(receivable.getAmount()));
        Integer rStatus = receivable.getStatus();
        if (Objects.equals(rStatus, ReceivableStatusEnum.VOID.getStatus())) {
            rStep.setState(STATE_VOIDED);
            rStep.setStatusLabel("已作废");
            rStep.setStatusColor("error");
            steps.add(rStep);
            return;
        } else if (Objects.equals(rStatus, ReceivableStatusEnum.RECEIVED.getStatus())) {
            rStep.setState(STATE_DONE);
            rStep.setStatusLabel("已收清");
            rStep.setStatusColor("success");
        } else if (Objects.equals(rStatus, ReceivableStatusEnum.PARTIAL.getStatus())) {
            rStep.setState(STATE_ACTIVE);
            rStep.setStatusLabel("部分收款");
            rStep.setStatusColor("warning");
        } else {
            rStep.setState(STATE_ACTIVE);
            rStep.setStatusLabel("待收款");
            rStep.setStatusColor("processing");
        }
        steps.add(rStep);

        List<ErpFinReceiptAllocationDO> allocs = receiptAllocationMapper != null
                ? receiptAllocationMapper.selectListByReceivableId(receivable.getId())
                : Collections.emptyList();
        List<ErpFinReceiptAllocationDO> activeAllocs = allocs.stream()
                .filter(a -> a.getStatus() == null
                        || Objects.equals(a.getStatus(), ReceiptAllocationStatusEnum.NORMAL.getStatus()))
                .toList();
        Set<Long> receiptIds = new LinkedHashSet<>();
        for (ErpFinReceiptAllocationDO alloc : activeAllocs) {
            if (alloc.getReceiptId() != null) {
                receiptIds.add(alloc.getReceiptId());
            }
        }
        Map<Long, ErpFinOwnerReceiptDO> receiptMap =
                batchSelectMap(ownerReceiptMapper, receiptIds, ErpFinOwnerReceiptDO::getId);

        BigDecimal draftAmount = BigDecimal.ZERO;
        BigDecimal postedAmount = BigDecimal.ZERO;
        BigDecimal excludedAmount = BigDecimal.ZERO;
        int draftCount = 0;
        int postedCount = 0;
        int excludedCount = 0;
        Map<Long, LocalDate> openingDateCache = new HashMap<>();
        List<DocFlowRefVO> receiptRefs = new ArrayList<>();
        for (ErpFinReceiptAllocationDO alloc : activeAllocs) {
            ErpFinOwnerReceiptDO receipt = alloc.getReceiptId() != null
                    ? receiptMap.get(alloc.getReceiptId()) : null;
            if (receipt == null) {
                continue;
            }
            Integer rcStatus = receipt.getStatus();
            if (Objects.equals(rcStatus, OwnerReceiptStatusEnum.DRAFT.getStatus())) {
                draftAmount = draftAmount.add(nullToZero(alloc.getAmount()));
                draftCount++;
            } else if (Objects.equals(rcStatus, OwnerReceiptStatusEnum.POSTED.getStatus())) {
                postedAmount = postedAmount.add(nullToZero(alloc.getAmount()));
                postedCount++;
                BigDecimal netCash = firstNonNull(receipt.getNetCashAmount(), receipt.getAmount());
                if (SettlementTypeEnum.CASH.getSettlementType().equals(receipt.getSettlementType())
                        && nullToZero(netCash).signum() > 0
                        && isBeforeAccountOpening(receipt.getAccountId(), receipt.getReceiptDate(), openingDateCache)) {
                    excludedCount++;
                    excludedAmount = excludedAmount.add(nullToZero(alloc.getAmount()));
                }
            }
            DocFlowRefVO ref = new DocFlowRefVO();
            ref.setDocType("OWNER_RECEIPT");
            ref.setDocId(receipt.getId());
            ref.setDocNo(StrUtil.isNotBlank(receipt.getNo()) ? receipt.getNo() : "#" + receipt.getId());
            ref.setStatusLabel(ownerReceiptStatusLabel(rcStatus));
            ref.setStatusColor(ownerReceiptStatusColor(rcStatus));
            ref.setAmount(scale2(alloc.getAmount()));
            ref.setRoutePath(ROUTE_CASH_SETTLEMENT);
            receiptRefs.add(ref);
        }

        DocFlowStepVO receiptStep = new DocFlowStepVO();
        receiptStep.setStageKey("CASH_RECEIPT");
        receiptStep.setStageLabel("甲方收款");
        receiptStep.setRoutePath(ROUTE_CASH_SETTLEMENT);
        receiptStep.setSubDocs(receiptRefs);
        if (receiptRefs.size() == 1) {
            receiptStep.setDocType("OWNER_RECEIPT");
            receiptStep.setDocId(receiptRefs.get(0).getDocId());
            receiptStep.setDocNo(receiptRefs.get(0).getDocNo());
        }
        if (receiptRefs.isEmpty()) {
            receiptStep.setState(STATE_PENDING);
            receiptStep.setStatusLabel("待收款核销");
            receiptStep.setStatusColor("default");
        } else if (draftCount > 0) {
            receiptStep.setState(STATE_ACTIVE);
            receiptStep.setStatusLabel("待出纳确认");
            receiptStep.setStatusColor("processing");
            receiptStep.setAmountSummary("待确认 " + formatMoney(draftAmount));
        } else if (postedCount > 0) {
            boolean allReceived = Objects.equals(rStatus, ReceivableStatusEnum.RECEIVED.getStatus());
            receiptStep.setState(allReceived ? STATE_DONE : STATE_ACTIVE);
            receiptStep.setStatusLabel(allReceived ? "已收款过账" : "部分已过账");
            receiptStep.setStatusColor(allReceived ? "success" : "processing");
            receiptStep.setAmountSummary("已收 " + formatMoney(postedAmount));
        } else {
            receiptStep.setState(STATE_VOIDED);
            receiptStep.setStatusLabel("已退回");
            receiptStep.setStatusColor("error");
        }
        steps.add(receiptStep);

        if (excludedCount > 0) {
            DocFlowStepVO ledgerStep = new DocFlowStepVO();
            ledgerStep.setStageKey("FUND_LEDGER");
            ledgerStep.setStageLabel("资金过账");
            ledgerStep.setState(STATE_VOIDED);
            ledgerStep.setStatusLabel("早于期初未入账");
            ledgerStep.setStatusColor("error");
            ledgerStep.setAmountSummary("未入账 " + formatMoney(excludedAmount));
            ledgerStep.setRoutePath(ROUTE_ACCOUNT_LEDGER);
            steps.add(ledgerStep);
        } else if (postedCount > 0 && Objects.equals(rStatus, ReceivableStatusEnum.RECEIVED.getStatus())) {
            steps.add(buildDoneStep("FUND_LEDGER", "资金过账", "已入资金台账",
                    formatMoney(postedAmount), ROUTE_ACCOUNT_LEDGER));
        } else if (postedCount > 0) {
            DocFlowStepVO ledgerStep = new DocFlowStepVO();
            ledgerStep.setStageKey("FUND_LEDGER");
            ledgerStep.setStageLabel("资金过账");
            ledgerStep.setState(STATE_ACTIVE);
            ledgerStep.setStatusLabel("部分过账");
            ledgerStep.setStatusColor("processing");
            ledgerStep.setAmountSummary(formatMoney(postedAmount));
            ledgerStep.setRoutePath(ROUTE_ACCOUNT_LEDGER);
            steps.add(ledgerStep);
        } else {
            steps.add(buildPendingStep("FUND_LEDGER", "资金过账", "待过账", ROUTE_CASH_SETTLEMENT));
        }
    }

    private boolean isBeforeAccountOpening(Long accountId, LocalDate bizDate,
                                           Map<Long, LocalDate> openingDateCache) {
        if (accountOpeningMapper == null || accountId == null || bizDate == null) {
            return false;
        }
        LocalDate openingDate;
        if (openingDateCache.containsKey(accountId)) {
            openingDate = openingDateCache.get(accountId);
        } else {
            ErpFinAccountOpeningDO opening = accountOpeningMapper.selectByAccountId(accountId);
            openingDate = opening != null ? opening.getOpeningDate() : null;
            openingDateCache.put(accountId, openingDate);
        }
        return openingDate != null && bizDate.isBefore(openingDate);
    }

    // ========== 工具方法 ==========

    private static <T> Map<Long, T> batchSelectMap(
            com.baomidou.mybatisplus.core.mapper.BaseMapper<T> mapper,
            Collection<Long> ids,
            Function<T, Long> keyExtractor) {
        if (mapper == null || CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<T> list = mapper.selectBatchIds(ids);
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyMap();
        }
        Map<Long, T> map = new LinkedHashMap<>(list.size());
        for (T item : list) {
            if (item != null) {
                Long key = keyExtractor.apply(item);
                if (key != null) {
                    map.put(key, item);
                }
            }
        }
        return map;
    }

    private static DocFlowStepVO buildPendingStep(String stageKey, String stageLabel,
                                                  String statusLabel, String routePath) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey(stageKey);
        step.setStageLabel(stageLabel);
        step.setState(STATE_PENDING);
        step.setStatusLabel(statusLabel);
        step.setStatusColor("default");
        step.setRoutePath(routePath);
        return step;
    }

    private static DocFlowStepVO buildDoneStep(String stageKey, String stageLabel,
                                               String statusLabel, String amountSummary, String routePath) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey(stageKey);
        step.setStageLabel(stageLabel);
        step.setState(STATE_DONE);
        step.setStatusLabel(statusLabel);
        step.setStatusColor("success");
        step.setAmountSummary(amountSummary);
        step.setRoutePath(routePath);
        return step;
    }

    private static DocFlowStepVO buildVoidedStep(String stageKey, String stageLabel, String routePath) {
        DocFlowStepVO step = new DocFlowStepVO();
        step.setStageKey(stageKey);
        step.setStageLabel(stageLabel);
        step.setState(STATE_VOIDED);
        step.setStatusLabel("已作废");
        step.setStatusColor("error");
        step.setRoutePath(routePath);
        return step;
    }

    private static String paymentStatusLabel(Integer status) {
        if (Objects.equals(status, PaymentStatusEnum.POSTED.getStatus())) {
            return "已过账";
        }
        if (Objects.equals(status, PaymentStatusEnum.VOIDED.getStatus())) {
            return "已退回";
        }
        if (Objects.equals(status, PaymentStatusEnum.FAILED.getStatus())) {
            return "付款失败";
        }
        return "待出纳确认";
    }

    private static String paymentStatusColor(Integer status) {
        if (Objects.equals(status, PaymentStatusEnum.POSTED.getStatus())) {
            return "success";
        }
        if (Objects.equals(status, PaymentStatusEnum.VOIDED.getStatus())
                || Objects.equals(status, PaymentStatusEnum.FAILED.getStatus())) {
            return "error";
        }
        return "processing";
    }

    private static String ownerReceiptStatusLabel(Integer status) {
        if (Objects.equals(status, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            return "已过账";
        }
        if (Objects.equals(status, OwnerReceiptStatusEnum.VOID.getStatus())) {
            return "已退回";
        }
        return "待出纳确认";
    }

    private static String ownerReceiptStatusColor(Integer status) {
        if (Objects.equals(status, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            return "success";
        }
        if (Objects.equals(status, OwnerReceiptStatusEnum.VOID.getStatus())) {
            return "error";
        }
        return "processing";
    }

    private static String receivableStatusLabel(Integer status) {
        if (Objects.equals(status, ReceivableStatusEnum.RECEIVED.getStatus())) {
            return "已收清";
        }
        if (Objects.equals(status, ReceivableStatusEnum.PARTIAL.getStatus())) {
            return "部分收款";
        }
        if (Objects.equals(status, ReceivableStatusEnum.VOID.getStatus())) {
            return "已作废";
        }
        return "待收款";
    }

    private static String receivableStatusColor(Integer status) {
        if (Objects.equals(status, ReceivableStatusEnum.RECEIVED.getStatus())) {
            return "success";
        }
        if (Objects.equals(status, ReceivableStatusEnum.PARTIAL.getStatus())) {
            return "warning";
        }
        if (Objects.equals(status, ReceivableStatusEnum.VOID.getStatus())) {
            return "error";
        }
        return "processing";
    }

    private static String retentionStatusLabel(Integer status) {
        if (Objects.equals(status, RetentionStatusEnum.RELEASED.getStatus())) {
            return "已释放完毕";
        }
        if (Objects.equals(status, RetentionStatusEnum.SETTLED.getStatus())) {
            return "已结算";
        }
        return "计提中";
    }

    private static String paymentBizTypeLabel(String bizType) {
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)) {
            return "采购入库";
        }
        if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType)) {
            return "采购退货";
        }
        if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)) {
            return "机械台班";
        }
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            return "工资单";
        }
        if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            return "报销单";
        }
        if (PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(bizType)) {
            return "机械月结";
        }
        return StrUtil.blankToDefault(bizType, "应付单据");
    }

    private static String paymentBizTypeRoute(String bizType) {
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)) {
            return ROUTE_PURCHASE_IN;
        }
        if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType)) {
            return ROUTE_PURCHASE_RETURN;
        }
        if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)) {
            return ROUTE_MACHINE_SHIFT;
        }
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            return ROUTE_PAYROLL;
        }
        if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            return ROUTE_REIMBURSE;
        }
        return ROUTE_PAYABLE;
    }

    private static String formatMoney(BigDecimal amount) {
        BigDecimal val = scale2(amount);
        if (val.signum() < 0) {
            return "-¥" + val.abs().toPlainString();
        }
        return "¥" + val.toPlainString();
    }

    private static BigDecimal scale2(BigDecimal value) {
        return nullToZero(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static BigDecimal firstNonNull(BigDecimal... values) {
        if (values == null) {
            return BigDecimal.ZERO;
        }
        for (BigDecimal v : values) {
            if (v != null) {
                return v;
            }
        }
        return BigDecimal.ZERO;
    }

}
