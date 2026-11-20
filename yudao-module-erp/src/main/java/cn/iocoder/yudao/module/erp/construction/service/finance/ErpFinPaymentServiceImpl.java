package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentMethodEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 付款 Service 实现类
 *
 * 失败重发方案：标记失败时反向回滚源单（工资/报销已付金额、借支放款、税金/其他成本），
 * 重发时重置失败明细为待处理并重新过账；已成功明细保持不变，避免重复扣款。
 */
@Service
@Validated
public class ErpFinPaymentServiceImpl implements ErpFinPaymentService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpPayrollService payrollService;
    @Resource
    private ErpFinReimburseService reimburseService;
    @Resource
    private ErpFinLoanService finLoanService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPayment(PaymentSaveReqVO createReqVO) {
        // 1. 校验单头与明细（明细从源单读取应付/已付）
        validatePaymentFields(createReqVO);
        List<ErpFinPaymentItemDO> items = buildPaymentItems(createReqVO.getItems());
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(PAYMENT_TOTAL_AMOUNT_INVALID);
        }
        // 2. 插入单头（草稿）
        ErpFinPaymentDO payment = BeanUtils.toBean(createReqVO, ErpFinPaymentDO.class);
        payment.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYMENT_NO_PREFIX));
        payment.setPaymentMethod(normalizePaymentMethod(createReqVO.getPaymentMethod()));
        payment.setTotalAmount(totalAmount);
        payment.setStatus(PaymentStatusEnum.DRAFT.getStatus());
        paymentMapper.insert(payment);
        // 3. 插入明细
        savePaymentItems(payment.getId(), items);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, payment.getId(), "CREATE",
                null, PaymentStatusEnum.DRAFT.getStatus(), null, null, null);
        return payment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndPostPayment(PaymentSaveReqVO createReqVO) {
        // 自调用即可：外层事务已开启，创建/审批/过账共享同一事务，任一步失败整体回滚
        Long id = createPayment(createReqVO);
        approvePayment(id);
        postPayment(id);
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePayment(PaymentSaveReqVO updateReqVO) {
        // 1. 校验存在且为草稿
        ErpFinPaymentDO payment = validatePaymentExists(updateReqVO.getId());
        if (!Objects.equals(payment.getStatus(), PaymentStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYMENT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 2. 校验单头与明细
        validatePaymentFields(updateReqVO);
        List<ErpFinPaymentItemDO> items = buildPaymentItems(updateReqVO.getItems());
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(PAYMENT_TOTAL_AMOUNT_INVALID);
        }
        // 3. 带状态条件更新单头，抢占草稿
        ErpFinPaymentDO updateObj = new ErpFinPaymentDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setPaymentType(updateReqVO.getPaymentType());
        updateObj.setPayeeType(updateReqVO.getPayeeType());
        updateObj.setPayeeId(updateReqVO.getPayeeId());
        updateObj.setAccountId(updateReqVO.getAccountId());
        updateObj.setPaymentMethod(normalizePaymentMethod(updateReqVO.getPaymentMethod()));
        updateObj.setPaymentDate(updateReqVO.getPaymentDate());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setBatchNo(updateReqVO.getBatchNo());
        updateObj.setTotalAmount(totalAmount);
        updateObj.setRemark(updateReqVO.getRemark());
        int updated = paymentMapper.update(updateObj, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, updateReqVO.getId())
                .eq(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 4. 整体替换明细
        paymentItemMapper.deleteByPaymentId(updateReqVO.getId());
        savePaymentItems(updateReqVO.getId(), items);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, updateReqVO.getId(), "UPDATE",
                PaymentStatusEnum.DRAFT.getStatus(), PaymentStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePayment(Long id) {
        // 1. 校验存在且为草稿
        ErpFinPaymentDO payment = validatePaymentExists(id);
        if (!Objects.equals(payment.getStatus(), PaymentStatusEnum.DRAFT.getStatus())) {
            throw exception(PAYMENT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 带状态条件逻辑删除单头
        int deleted = paymentMapper.delete(new LambdaQueryWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, id)
                .eq(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(PAYMENT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 3. 逻辑删除明细
        paymentItemMapper.deleteByPaymentId(id);
    }

    @Override
    public ErpFinPaymentDO validatePaymentExists(Long id) {
        ErpFinPaymentDO payment = paymentMapper.selectById(id);
        if (payment == null) {
            throw exception(PAYMENT_NOT_EXISTS);
        }
        return payment;
    }

    private ErpFinPaymentDO validatePaymentExistsForUpdate(Long id) {
        ErpFinPaymentDO payment = paymentMapper.selectByIdForUpdate(id);
        if (payment == null) {
            throw exception(PAYMENT_NOT_EXISTS);
        }
        return payment;
    }

    @Override
    public PaymentRespVO getPayment(Long id) {
        ErpFinPaymentDO payment = validatePaymentExists(id);
        PaymentRespVO respVO = buildPaymentRespVOList(Collections.singletonList(payment)).get(0);
        respVO.setItems(buildPaymentItemRespVOList(paymentItemMapper.selectListByPaymentId(id)));
        return respVO;
    }

    @Override
    public PageResult<PaymentRespVO> getPaymentPage(PaymentPageReqVO pageReqVO) {
        PageResult<ErpFinPaymentDO> pageResult = paymentMapper.selectPage(pageReqVO);
        return new PageResult<>(buildPaymentRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approvePayment(Long id) {
        // 1. 校验存在
        validatePaymentExists(id);
        // 2. 带状态条件更新：草稿 -> 已审批
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, id)
                .eq(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.APPROVED.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_APPROVE_FAIL_STATUS, id);
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, id, "APPROVE",
                PaymentStatusEnum.DRAFT.getStatus(), PaymentStatusEnum.APPROVED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void postPayment(Long id) {
        // 1. 行锁校验；仅已审批可首次过账，失败(30)可原单重试
        ErpFinPaymentDO payment = validatePaymentExistsForUpdate(id);
        Integer fromStatus = payment.getStatus();
        boolean retry = Objects.equals(fromStatus, PaymentStatusEnum.FAILED.getStatus());
        if (!retry && !Objects.equals(fromStatus, PaymentStatusEnum.APPROVED.getStatus())) {
            throw exception(PAYMENT_POST_FAIL_STATUS, id);
        }
        // 2. 重试时仅重置失败明细，已成功明细保持不动
        if (retry) {
            paymentItemMapper.resetFailedItems(id);
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentId(id);
        if (CollUtil.isEmpty(items)) {
            throw exception(PAYMENT_ITEM_EMPTY);
        }
        List<ErpFinPaymentItemDO> pendingItems = items.stream()
                .filter(item -> Objects.equals(item.getStatus(), ErpFinPaymentItemMapper.STATUS_PENDING))
                .toList();
        if (pendingItems.isEmpty()) {
            throw exception(PAYMENT_POST_NO_RETRY_ITEM, id);
        }
        // 3. 带状态条件更新单头，抢占过账；受影响行数为 0 说明并发已处理
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, id)
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.APPROVED.getStatus(),
                        PaymentStatusEnum.FAILED.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.POSTED.getStatus())
                .set(ErpFinPaymentDO::getPostedTime, LocalDateTime.now()));
        if (updated == 0) {
            throw exception(PAYMENT_POST_FAIL_STATUS, id);
        }
        // 4. 逐条再次校验源单可付金额并回写；任一条失败整体回滚
        for (ErpFinPaymentItemDO item : pendingItems) {
            processPaymentItem(payment, item);
            item.setStatus(ErpFinPaymentItemMapper.STATUS_SUCCESS);
            paymentItemMapper.updateById(item);
        }
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, id, "POST",
                fromStatus, PaymentStatusEnum.POSTED.getStatus(), null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaymentItemFailed(PaymentFailReqVO failReqVO) {
        // 1. 先读明细拿到付款单编号，再锁付款单头
        ErpFinPaymentItemDO item = paymentItemMapper.selectById(failReqVO.getItemId());
        if (item == null) {
            throw exception(PAYMENT_ITEM_NOT_EXISTS);
        }
        ErpFinPaymentDO payment = validatePaymentExistsForUpdate(item.getPaymentId());
        if (!Objects.equals(payment.getStatus(), PaymentStatusEnum.POSTED.getStatus())
                && !Objects.equals(payment.getStatus(), PaymentStatusEnum.FAILED.getStatus())) {
            throw exception(PAYMENT_ITEM_FAIL_STATUS, item.getId());
        }
        // 2. 锁单头后重新读取明细，避免并发两个请求都基于旧 SUCCESS 状态二次反冲
        item = paymentItemMapper.selectById(failReqVO.getItemId());
        if (item == null) {
            throw exception(PAYMENT_ITEM_NOT_EXISTS);
        }
        if (!Objects.equals(item.getStatus(), ErpFinPaymentItemMapper.STATUS_SUCCESS)) {
            throw exception(PAYMENT_ITEM_FAIL_STATUS, item.getId());
        }
        // 3. 反向回滚源单，避免重发时重复扣款
        reversePaymentItem(payment, item);
        // 4. 明细标记失败
        item.setStatus(ErpFinPaymentItemMapper.STATUS_FAILED);
        item.setFailReason(failReqVO.getFailReason());
        paymentItemMapper.updateById(item);
        // 5. 带状态条件更新单头为失败
        Integer fromStatus = payment.getStatus();
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, payment.getId())
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.POSTED.getStatus(),
                        PaymentStatusEnum.FAILED.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.FAILED.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_POST_FAIL_STATUS, payment.getId());
        }
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, payment.getId(), "FAIL",
                fromStatus, PaymentStatusEnum.FAILED.getStatus(), null, failReqVO.getFailReason(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidPayment(Long id) {
        // 1. 校验存在
        ErpFinPaymentDO payment = validatePaymentExists(id);
        if (Objects.equals(payment.getStatus(), PaymentStatusEnum.POSTED.getStatus())) {
            throw exception(PAYMENT_VOID_FAIL_POSTED, id);
        }
        // 2. 仅草稿/已审批可作废；带状态条件更新
        if (!Objects.equals(payment.getStatus(), PaymentStatusEnum.DRAFT.getStatus())
                && !Objects.equals(payment.getStatus(), PaymentStatusEnum.APPROVED.getStatus())) {
            throw exception(PAYMENT_VOID_FAIL_STATUS, id);
        }
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, id)
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus(),
                        PaymentStatusEnum.APPROVED.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.VOIDED.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_VOID_FAIL_STATUS, id);
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, id, "VOID",
                payment.getStatus(), PaymentStatusEnum.VOIDED.getStatus(), null, null, null);
    }

    // ========== 过账处理 ==========

    private void processPaymentItem(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        String bizType = item.getBizType();
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            // 工资：重新读取可付金额，由工资 Service 行锁内再次校验并回写
            ErpPayrollDO payroll = payrollService.validatePayrollExists(item.getBizId());
            item.setPayableAmount(scale(payroll.getTotalNetAmount()));
            item.setPaidAmount(scale(payroll.getPaidAmount()));
            payrollService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            // 报销：随工资发放的报销禁止单独付款；可付金额需扣除已冲借支
            ErpFinReimburseDO reimburse = reimburseService.validateReimburseExists(item.getBizId());
            if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
                throw exception(PAYMENT_REIMBURSE_PAY_WITH_SALARY, item.getBizId());
            }
            BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            if (payableAmount.signum() <= 0) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, item.getBizId());
            }
            item.setPayableAmount(payableAmount);
            item.setPaidAmount(scale(reimburse.getPaidAmount()));
            reimburseService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.LOAN.getBizType().equals(bizType)) {
            // 借支：只允许待放款；不支持部分放款，金额必须等于借支金额
            ErpFinLoanDO loan = finLoanService.getLoanForUpdate(item.getBizId());
            if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, item.getBizId());
            }
            if (scale(item.getAmount()).compareTo(scale(loan.getAmount())) != 0) {
                throw exception(PAYMENT_LOAN_AMOUNT_MISMATCH, item.getBizId(), scale(loan.getAmount()));
            }
            item.setPayableAmount(scale(loan.getAmount()));
            item.setPaidAmount(zero());
            finLoanService.payLoanWithPayment(item.getBizId(), payment.getId());
        } else if (PaymentItemBizTypeEnum.TAX.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.OTHER.getBizType().equals(bizType)) {
            // 税金/其他：过账写成本；工资/报销/借支不重复写成本
            item.setPayableAmount(scale(item.getAmount()));
            item.setPaidAmount(zero());
            writePaymentCost(payment, item);
        } else {
            // 分包结算/预付：P1b 无源单回写，过账不写成本（P2 接入）
            item.setPayableAmount(scale(item.getAmount()));
            item.setPaidAmount(zero());
        }
    }

    private void reversePaymentItem(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        String bizType = item.getBizType();
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            payrollService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            reimburseService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.LOAN.getBizType().equals(bizType)) {
            finLoanService.reverseLoanPayment(item.getBizId(), payment.getId());
        } else if (PaymentItemBizTypeEnum.TAX.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.OTHER.getBizType().equals(bizType)) {
            projectCostService.reverseCostBySourceItem(DocumentBizTypeConstants.PAYMENT,
                    payment.getId(), item.getId());
        }
    }

    private void writePaymentCost(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        if (payment.getProjectId() == null) {
            throw exception(PAYMENT_PROJECT_REQUIRED_FOR_COST, payment.getId());
        }
        ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
        costReqVO.setProjectId(payment.getProjectId());
        costReqVO.setCostType(PaymentItemBizTypeEnum.TAX.getBizType().equals(item.getBizType())
                ? CostTypeEnum.TAX.getCostType() : CostTypeEnum.EXPENSE.getCostType());
        costReqVO.setCostCodeId(0L);
        costReqVO.setSourceType(DocumentBizTypeConstants.PAYMENT);
        costReqVO.setSourceId(payment.getId());
        costReqVO.setSourceItemId(item.getId());
        costReqVO.setAmount(scale(item.getAmount()));
        costReqVO.setBusinessDate(payment.getPaymentDate());
        costReqVO.setRemark("付款单 " + payment.getNo());
        // 重发前重新激活该明细已被反冲的正向成本，避免唯一索引 (source_type,source_id,source_item_id,cost_code_id) 冲突
        projectCostService.reactivateCost(DocumentBizTypeConstants.PAYMENT, payment.getId(), item.getId());
        projectCostService.addCost(costReqVO);
    }

    // ========== 校验与构建 ==========

    private void validatePaymentFields(PaymentSaveReqVO reqVO) {
        // 1. 类型与方式
        if (!PaymentTypeEnum.isValid(reqVO.getPaymentType())) {
            throw exception(PAYMENT_TYPE_INVALID, reqVO.getPaymentType());
        }
        if (!PayeeTypeEnum.isValid(reqVO.getPayeeType())) {
            throw exception(PAYEE_TYPE_INVALID, reqVO.getPayeeType());
        }
        String paymentMethod = normalizePaymentMethod(reqVO.getPaymentMethod());
        if (!PaymentMethodEnum.isValid(paymentMethod)) {
            throw exception(PAYMENT_METHOD_INVALID, paymentMethod);
        }
        // 2. 结算账户（ERP 只读校验走 adapter）
        erpAdapter.validateAccount(reqVO.getAccountId());
        // 3. 项目
        if (reqVO.getProjectId() != null) {
            projectService.validateProjectExists(reqVO.getProjectId());
        }
    }

    private List<ErpFinPaymentItemDO> buildPaymentItems(List<PaymentItemSaveReqVO> reqItems) {
        if (CollUtil.isEmpty(reqItems)) {
            throw exception(PAYMENT_ITEM_EMPTY);
        }
        Set<String> keys = new LinkedHashSet<>();
        return reqItems.stream().map(reqItem -> {
            // 1. 业务类型与重复校验
            if (!PaymentItemBizTypeEnum.isValid(reqItem.getBizType())) {
                throw exception(PAYMENT_ITEM_BIZ_TYPE_INVALID, reqItem.getBizType());
            }
            if (!keys.add(reqItem.getBizType() + ":" + reqItem.getBizId())) {
                throw exception(PAYMENT_ITEM_DUPLICATE, reqItem.getBizType(), reqItem.getBizId());
            }
            // 2. 金额
            BigDecimal amount = scale(reqItem.getAmount());
            if (amount.signum() <= 0) {
                throw exception(PAYMENT_ITEM_AMOUNT_INVALID);
            }
            // 3. 从源单读取应付/已付并校验可付金额
            SourceSnapshot snapshot = resolveSource(reqItem.getBizType(), reqItem.getBizId(), amount);
            BigDecimal payableAmount = snapshot.payableAmount();
            BigDecimal paidAmount = snapshot.paidAmount();
            if (amount.compareTo(payableAmount.subtract(paidAmount)) > 0) {
                throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, amount,
                        payableAmount.subtract(paidAmount));
            }
            return ErpFinPaymentItemDO.builder()
                    .bizType(reqItem.getBizType())
                    .bizId(reqItem.getBizId())
                    .payableAmount(payableAmount)
                    .paidAmount(paidAmount)
                    .amount(amount)
                    .status(ErpFinPaymentItemMapper.STATUS_PENDING)
                    .bankTxnNo(reqItem.getBankTxnNo())
                    .remark(reqItem.getRemark())
                    .build();
        }).toList();
    }

    private SourceSnapshot resolveSource(String bizType, Long bizId, BigDecimal amount) {
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            ErpPayrollDO payroll = payrollService.validatePayrollExists(bizId);
            if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(scale(payroll.getTotalNetAmount()), scale(payroll.getPaidAmount()));
        }
        if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            ErpFinReimburseDO reimburse = reimburseService.validateReimburseExists(bizId);
            if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
                throw exception(PAYMENT_REIMBURSE_PAY_WITH_SALARY, bizId);
            }
            if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            if (payableAmount.signum() <= 0) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(payableAmount, scale(reimburse.getPaidAmount()));
        }
        if (PaymentItemBizTypeEnum.LOAN.getBizType().equals(bizType)) {
            ErpFinLoanDO loan = finLoanService.validateLoanExists(bizId);
            if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            if (amount.compareTo(scale(loan.getAmount())) != 0) {
                throw exception(PAYMENT_LOAN_AMOUNT_MISMATCH, bizId, scale(loan.getAmount()));
            }
            return new SourceSnapshot(scale(loan.getAmount()), zero());
        }
        // SUBCONTRACT_SETTLEMENT / PREPAY / TAX / OTHER：P1b 无源单，按本次金额手工挂账
        return new SourceSnapshot(amount, zero());
    }

    private void savePaymentItems(Long paymentId, List<ErpFinPaymentItemDO> items) {
        for (ErpFinPaymentItemDO item : items) {
            item.setPaymentId(paymentId);
            paymentItemMapper.insert(item);
        }
    }

    private static String normalizePaymentMethod(String paymentMethod) {
        return StrUtil.blankToDefault(paymentMethod, PaymentMethodEnum.BANK.getMethod());
    }

    private static BigDecimal sumAmount(List<ErpFinPaymentItemDO> items) {
        return items.stream()
                .map(item -> nullToZero(item.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private record SourceSnapshot(BigDecimal payableAmount, BigDecimal paidAmount) {
    }

    // ========== 响应转换 ==========

    private List<PaymentRespVO> buildPaymentRespVOList(List<ErpFinPaymentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpAccountDO> accountMap = erpAdapter.getAccountMap(
                convertSet(list, ErpFinPaymentDO::getAccountId));
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinPaymentDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> workerIds = convertSet(list, payment ->
                PayeeTypeEnum.WORKER.getType().equals(payment.getPayeeType()) ? payment.getPayeeId() : null);
        Map<Long, ErpWorkerDO> workerMap = CollUtil.isEmpty(workerIds) ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Set<Long> teamIds = convertSet(list, payment ->
                PayeeTypeEnum.TEAM.getType().equals(payment.getPayeeType()) ? payment.getPayeeId() : null);
        Map<Long, ErpTeamDO> teamMap = CollUtil.isEmpty(teamIds) ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Set<Long> employeeIds = convertSet(list, payment ->
                PayeeTypeEnum.EMPLOYEE.getType().equals(payment.getPayeeType()) ? payment.getPayeeId() : null);
        Map<Long, AdminUserDO> employeeMap = CollUtil.isEmpty(employeeIds) ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
        Set<Long> supplierIds = convertSet(list, payment ->
                PayeeTypeEnum.SUPPLIER.getType().equals(payment.getPayeeType()) ? payment.getPayeeId() : null);
        Map<Long, ErpSupplierDO> supplierMap = CollUtil.isEmpty(supplierIds) ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        return BeanUtils.toBean(list, PaymentRespVO.class, vo -> {
            ErpAccountDO account = accountMap.get(vo.getAccountId());
            if (account != null) {
                vo.setAccountName(account.getName());
            }
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            if (PayeeTypeEnum.WORKER.getType().equals(vo.getPayeeType())) {
                ErpWorkerDO worker = workerMap.get(vo.getPayeeId());
                if (worker != null) {
                    vo.setPayeeName(worker.getName());
                }
            } else if (PayeeTypeEnum.TEAM.getType().equals(vo.getPayeeType())) {
                ErpTeamDO team = teamMap.get(vo.getPayeeId());
                if (team != null) {
                    vo.setPayeeName(team.getName());
                }
            } else if (PayeeTypeEnum.EMPLOYEE.getType().equals(vo.getPayeeType())) {
                AdminUserDO employee = employeeMap.get(vo.getPayeeId());
                if (employee != null) {
                    vo.setPayeeName(employee.getNickname());
                }
            } else if (PayeeTypeEnum.SUPPLIER.getType().equals(vo.getPayeeType())) {
                ErpSupplierDO supplier = supplierMap.get(vo.getPayeeId());
                if (supplier != null) {
                    vo.setPayeeName(supplier.getName());
                }
            }
        });
    }

    private List<PaymentItemRespVO> buildPaymentItemRespVOList(List<ErpFinPaymentItemDO> items) {
        return BeanUtils.toBean(items, PaymentItemRespVO.class);
    }

}
