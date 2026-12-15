package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentMethodEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
 * 失败重发方案：标记失败时反向回滚源单（采购入/退已付、工资/报销已付金额、借支放款、税金/其他成本），
 * 并逻辑删除该明细的项目分摊；重发时重置失败明细为待处理并重新过账，已成功明细保持不变，避免重复扣款。
 *
 * 项目分摊：采购入库/退货写 1 条 EXACT；单项目工资/报销/税金及其他支出写 1 条 EXACT；
 * 跨项目工资/报销按源单明细净额占比拆分多条 PROPORTIONAL，尾差落最大占比项目。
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
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpPayrollItemMapper payrollItemMapper;
    @Resource
    private ErpPayrollService payrollService;
    @Resource
    private ErpFinReimburseService reimburseService;
    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpFinLoanService finLoanService;
    @Resource
    private ErpMachineSettlementService machineSettlementService;
    @Resource
    private ErpMachineShiftService machineShiftService;
    @Resource
    private ErpMealRecordService mealRecordService;
    @Resource
    private ErpMealRecordMapper mealRecordMapper;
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
    @Resource
    private ErpFundBalanceGuard fundBalanceGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPayment(PaymentSaveReqVO createReqVO) {
        // 1. 校验单头与明细（明细从源单读取应付/已付）
        validatePaymentFields(createReqVO);
        List<ErpFinPaymentItemDO> items = buildPaymentItems(createReqVO, null);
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
        List<ErpFinPaymentItemDO> items = buildPaymentItems(updateReqVO, updateReqVO.getId());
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
        // 4. 整体替换明细与分摊
        paymentItemMapper.deleteByPaymentId(updateReqVO.getId());
        paymentItemProjectMapper.deleteByPaymentId(updateReqVO.getId());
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
        // 3. 逻辑删除明细与分摊
        paymentItemMapper.deleteByPaymentId(id);
        paymentItemProjectMapper.deleteByPaymentId(id);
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
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentId(id);
        List<PaymentItemRespVO> itemVOs = buildPaymentItemRespVOList(items);
        // 分摊明细仅详情返回，避免分页 N+1；无分摊时返回空列表而不是 null
        List<ErpFinPaymentItemProjectDO> allocations = paymentItemProjectMapper.selectListByPaymentId(id);
        Map<Long, List<PaymentItemProjectRespVO>> allocationMap = new LinkedHashMap<>();
        for (ErpFinPaymentItemProjectDO allocation : allocations) {
            allocationMap.computeIfAbsent(allocation.getPaymentItemId(), key -> new ArrayList<>())
                    .add(BeanUtils.toBean(allocation, PaymentItemProjectRespVO.class));
        }
        itemVOs.forEach(itemVO -> itemVO.setAllocations(
                allocationMap.getOrDefault(itemVO.getId(), Collections.emptyList())));
        respVO.setItems(itemVOs);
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
        // 重试后参与过账的明细净额必须大于 0：防止采购入库成功明细被标记失败后，
        // 只剩采购退货负数明细也能重发过账，形成负向现金支出。
        BigDecimal postNetAmount = sumAmount(items);
        if (postNetAmount.signum() <= 0) {
            throw exception(PAYMENT_NET_AMOUNT_NOT_POSITIVE, id, postNetAmount.toPlainString());
        }
        List<ErpFinPaymentItemDO> pendingItems = items.stream()
                .filter(item -> Objects.equals(item.getStatus(), ErpFinPaymentItemMapper.STATUS_PENDING))
                .sorted(Comparator.comparing(ErpFinPaymentItemDO::getBizType,
                                Comparator.<String>nullsFirst(Comparator.<String>naturalOrder()))
                        .thenComparing(ErpFinPaymentItemDO::getBizId,
                                Comparator.<Long>nullsFirst(Comparator.<Long>naturalOrder())))
                .toList();
        if (pendingItems.isEmpty()) {
            throw exception(PAYMENT_POST_NO_RETRY_ITEM, id);
        }
        // 2.1 公户对外支付前校验可用余额；私户允许负余额，重试只校验本次待处理净额。
        if (payment.getAccountId() == null) {
            throw exception(PAYMENT_ACCOUNT_REQUIRED, id);
        }
        BigDecimal pendingCashOut = pendingItems.stream()
                .map(item -> nullToZero(item.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        fundBalanceGuard.validateSufficient(payment.getAccountId(), pendingCashOut, payment.getPaymentDate());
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
        // 4. 按 (bizType, bizId) 升序逐条加源单锁、复核并回写；任一条失败整体回滚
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
        // 2.1 采购付款含退货负数明细时，失败后剩余成功净额必须大于 0；
        //     否则重发只剩退货退款，付款单会变成负向支出/无法过账。
        List<ErpFinPaymentItemDO> allItems = paymentItemMapper.selectListByPaymentId(payment.getId());
        Long failedItemId = item.getId();
        boolean hasNegativeSuccess = allItems.stream()
                .anyMatch(candidate -> Objects.equals(candidate.getStatus(),
                        ErpFinPaymentItemMapper.STATUS_SUCCESS)
                        && nullToZero(candidate.getAmount()).signum() < 0);
        BigDecimal remainingNet = allItems.stream()
                .filter(candidate -> Objects.equals(candidate.getStatus(),
                        ErpFinPaymentItemMapper.STATUS_SUCCESS))
                .filter(candidate -> !Objects.equals(candidate.getId(), failedItemId))
                .map(candidate -> nullToZero(candidate.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (hasNegativeSuccess && remainingNet.signum() <= 0) {
            throw exception(PAYMENT_NET_AMOUNT_NOT_POSITIVE, payment.getId(),
                    remainingNet.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP).toPlainString());
        }
        // 3. 失效该明细的项目分摊，重发成功后会重建
        paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
        // 4. 反向回滚源单，避免重发时重复扣款
        reversePaymentItem(payment, item);
        // 5. 明细标记失败
        item.setStatus(ErpFinPaymentItemMapper.STATUS_FAILED);
        item.setFailReason(failReqVO.getFailReason());
        paymentItemMapper.updateById(item);
        // 6. 带状态条件更新单头为失败
        Integer fromStatus = payment.getStatus();
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, payment.getId())
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.POSTED.getStatus(),
                        PaymentStatusEnum.FAILED.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.FAILED.getStatus()));
        if (updated == 0) {
            throw exception(PAYMENT_POST_FAIL_STATUS, payment.getId());
        }
        // 7. 记录单据事件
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPostPayment(PaymentConfirmReqVO confirmReqVO) {
        // 1. 行锁且仅待确认（草稿或历史已审批未过账）可操作
        ErpFinPaymentDO payment = validatePaymentExistsForUpdate(confirmReqVO.getId());
        Integer fromStatus = payment.getStatus();
        boolean draft = Objects.equals(fromStatus, PaymentStatusEnum.DRAFT.getStatus());
        if (!draft && !Objects.equals(fromStatus, PaymentStatusEnum.APPROVED.getStatus())) {
            throw exception(PAYMENT_CONFIRM_POST_FAIL_STATUS, confirmReqVO.getId());
        }
        // 2. 出纳补全账户/日期/方式；未填写的字段保留原值
        Long accountId = confirmReqVO.getAccountId() != null
                ? confirmReqVO.getAccountId() : payment.getAccountId();
        if (accountId == null) {
            throw exception(PAYMENT_ACCOUNT_REQUIRED, payment.getId());
        }
        erpAdapter.validateAccount(accountId);
        String paymentMethod = normalizePaymentMethod(StrUtil.blankToDefault(
                confirmReqVO.getPaymentMethod(), payment.getPaymentMethod()));
        if (!PaymentMethodEnum.isValid(paymentMethod)) {
            throw exception(PAYMENT_METHOD_INVALID, paymentMethod);
        }
        LocalDate paymentDate = confirmReqVO.getPaymentDate() != null
                ? confirmReqVO.getPaymentDate() : payment.getPaymentDate();
        if (paymentDate == null) {
            paymentDate = LocalDate.now();
        }
        String remark = StrUtil.isNotBlank(confirmReqVO.getRemark())
                ? confirmReqVO.getRemark() : payment.getRemark();
        // 3. 更新待确认信息并清理历史退回原因
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, payment.getId())
                .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus(),
                        PaymentStatusEnum.APPROVED.getStatus())
                .set(ErpFinPaymentDO::getAccountId, accountId)
                .set(ErpFinPaymentDO::getPaymentMethod, paymentMethod)
                .set(ErpFinPaymentDO::getPaymentDate, paymentDate)
                .set(ErpFinPaymentDO::getRemark, remark)
                .set(ErpFinPaymentDO::getReturnReason, null));
        if (updated == 0) {
            throw exception(PAYMENT_CONFIRM_POST_FAIL_STATUS, payment.getId());
        }
        // 4. 草稿在同一事务内补审批；历史已审批单直接过账。任一失败整体回滚。
        if (draft) {
            approvePayment(payment.getId());
        }
        postPayment(payment.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPayment(CashSettlementReturnReqVO returnReqVO) {
        ErpFinPaymentDO payment = validatePaymentExistsForUpdate(returnReqVO.getId());
        Integer fromStatus = payment.getStatus();
        boolean fromDraftOrApproved = Objects.equals(fromStatus, PaymentStatusEnum.DRAFT.getStatus())
                || Objects.equals(fromStatus, PaymentStatusEnum.APPROVED.getStatus());
        boolean fromPosted = Objects.equals(fromStatus, PaymentStatusEnum.POSTED.getStatus());
        if (!fromDraftOrApproved && !fromPosted) {
            throw exception(PAYMENT_RETURN_FAIL_STATUS, returnReqVO.getId());
        }
        if (fromDraftOrApproved) {
            paymentItemProjectMapper.deleteByPaymentId(payment.getId());
            paymentItemMapper.deleteByPaymentId(payment.getId());
            int deleted = paymentMapper.delete(new LambdaQueryWrapper<ErpFinPaymentDO>()
                    .eq(ErpFinPaymentDO::getId, payment.getId())
                    .in(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus(),
                            PaymentStatusEnum.APPROVED.getStatus()));
            if (deleted == 0) {
                throw exception(PAYMENT_RETURN_FAIL_STATUS, payment.getId());
            }
            documentEventService.record(DocumentBizTypeConstants.PAYMENT, payment.getId(), "RETURN",
                    fromStatus, null, null, returnReqVO.getReturnReason(), null);
            return;
        }
        // 已过账退回待确认：先按明细反冲源单与项目成本，再回退为草稿供出纳核验或二次退回删除
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentId(payment.getId());
        for (ErpFinPaymentItemDO item : items) {
            if (Objects.equals(item.getStatus(), ErpFinPaymentItemMapper.STATUS_SUCCESS)) {
                reversePaymentItem(payment, item);
            }
        }
        paymentItemProjectMapper.deleteByPaymentId(payment.getId());
        paymentItemMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentItemDO>()
                .eq(ErpFinPaymentItemDO::getPaymentId, payment.getId())
                .set(ErpFinPaymentItemDO::getStatus, ErpFinPaymentItemMapper.STATUS_PENDING)
                .set(ErpFinPaymentItemDO::getFailReason, null));
        int updated = paymentMapper.update(null, new LambdaUpdateWrapper<ErpFinPaymentDO>()
                .eq(ErpFinPaymentDO::getId, payment.getId())
                .eq(ErpFinPaymentDO::getStatus, PaymentStatusEnum.POSTED.getStatus())
                .set(ErpFinPaymentDO::getStatus, PaymentStatusEnum.DRAFT.getStatus())
                .set(ErpFinPaymentDO::getPostedTime, null)
                .set(ErpFinPaymentDO::getReturnReason, returnReqVO.getReturnReason()));
        if (updated == 0) {
            throw exception(PAYMENT_RETURN_FAIL_STATUS, payment.getId());
        }
        documentEventService.record(DocumentBizTypeConstants.PAYMENT, payment.getId(), "RETURN",
                fromStatus, PaymentStatusEnum.DRAFT.getStatus(),
                null, returnReqVO.getReturnReason(), null);
    }

    // ========== 过账处理 ==========

    private void processPaymentItem(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        String bizType = item.getBizType();
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)) {
            processPurchaseIn(payment, item);
        } else if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType)) {
            processPurchaseReturn(payment, item);
        } else if (PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(bizType)) {
            // 机械月结：确认时已写成本，付款只回写已付金额，不重复写成本；先加行锁再复核可付状态
            ErpMachineSettlementDO settlement = machineSettlementService.getSettlementForUpdate(item.getBizId());
            if (!MachineSettlementStatusEnum.isPayable(settlement.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, item.getBizId());
            }
            if (!PayeeTypeEnum.SUPPLIER.getType().equals(payment.getPayeeType())
                    || !Objects.equals(settlement.getSupplierId(), payment.getPayeeId())) {
                throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
            }
            BigDecimal payableAmount = scale(settlement.getPayableAmount());
            BigDecimal paidAmount = scale(settlement.getPaidAmount());
            item.setPayableAmount(payableAmount);
            item.setPaidAmount(paidAmount);
            item.setProjectId(settlement.getProjectId());
            item.setBizNo(settlement.getNo());
            machineSettlementService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
            writeMachineSettlementAllocation(payment, item, settlement);
        } else if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)) {
            // 机械台班：确认时已写成本，付款仅回写已付金额，并按台班项目写精确分摊
            ErpMachineShiftDO shift = machineShiftService.getShiftForUpdate(item.getBizId());
            if (!PayeeTypeEnum.SUPPLIER.getType().equals(payment.getPayeeType())
                    || !Objects.equals(shift.getSupplierId(), payment.getPayeeId())) {
                throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
            }
            item.setPayableAmount(scale(shift.getAmount()));
            item.setPaidAmount(scale(shift.getPaidAmount()));
            item.setProjectId(shift.getProjectId());
            item.setBizNo(shift.getNo());
            machineShiftService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
            writeExactAllocation(payment, item, shift.getProjectId());
        } else if (PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(bizType)) {
            // 餐费统计：确认时已写成本，付款仅回写已付金额，并按餐费所属项目写精确分摊
            ErpMealRecordDO mealRecord = mealRecordService.getMealRecordForUpdate(item.getBizId());
            item.setPayableAmount(scale(mealRecord.getTotalAmount()));
            item.setPaidAmount(scale(mealRecord.getPaidAmount()));
            item.setProjectId(mealRecord.getProjectId());
            item.setBizNo(mealRecord.getNo());
            mealRecordService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
            writeExactAllocation(payment, item, mealRecord.getProjectId());
        } else if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            // 工资：重新读取可付金额，由工资 Service 行锁内再次校验并回写
            ErpPayrollDO payroll = payrollService.validatePayrollExists(item.getBizId());
            item.setPayableAmount(scale(payroll.getTotalNetAmount()));
            item.setPaidAmount(scale(payroll.getPaidAmount()));
            payrollService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
            writePayrollAllocation(payment, item, payroll);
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
            writeReimburseAllocation(payment, item, reimburse);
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
            // 单项目支出写 EXACT；无项目时 writePaymentCost 已抛错
            writeExactAllocation(payment, item, payment.getProjectId());
        } else {
            // 分包结算/预付：P1b 无源单回写，过账不写成本（P2 接入）
            item.setPayableAmount(scale(item.getAmount()));
            item.setPaidAmount(zero());
        }
    }

    private void processPurchaseIn(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        // 1. 锁源单并复核状态与供应商
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseIn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseIn.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH, item.getBizType(), item.getBizId());
        }
        // 1.1 私户垫付采购只能通过报销管理核销回写，禁止再对供应商重复付款
        if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, item.getBizType(), item.getBizId());
        }
        // 2. 复核金额不超应付余额（正明细）
        BigDecimal amount = scale(item.getAmount());
        if (amount.signum() <= 0) {
            throw exception(PAYMENT_ITEM_NEGATIVE_NOT_ALLOWED, item.getBizType(), item.getBizId());
        }
        BigDecimal totalAmount = scale(purchaseIn.getTotalPrice());
        BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
        BigDecimal remaining = totalAmount.subtract(paidAmount);
        if (amount.compareTo(remaining) > 0) {
            throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, amount, remaining);
        }
        // 3. 回写已付并落分摊
        item.setPayableAmount(totalAmount);
        item.setPaidAmount(paidAmount);
        item.setProjectId(purchaseIn.getProjectId());
        item.setBizNo(purchaseIn.getNo());
        purchaseInMapper.updateById(new ErpPurchaseInDO().setId(purchaseIn.getId())
                .setPaymentPrice(paidAmount.add(amount)));
        writeExactAllocation(payment, item, resolveAllocationProject(purchaseIn.getProjectId(), payment));
    }

    private void processPurchaseReturn(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        // 1. 锁源单并复核状态与供应商
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseReturn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseReturn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseReturn.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH, item.getBizType(), item.getBizId());
        }
        // 2. 复核金额为负且不超可退余额（负明细轧差）
        BigDecimal amount = scale(item.getAmount());
        BigDecimal refundable = scale(purchaseReturn.getTotalPrice())
                .subtract(scale(purchaseReturn.getRefundPrice()));
        if (amount.signum() >= 0 || amount.abs().compareTo(refundable) > 0) {
            throw exception(PAYMENT_ITEM_RETURN_AMOUNT_INVALID, refundable);
        }
        // 3. 回写已退并落分摊（分摊金额与明细同为负）
        item.setPayableAmount(scale(purchaseReturn.getTotalPrice()));
        item.setPaidAmount(scale(purchaseReturn.getRefundPrice()));
        item.setProjectId(purchaseReturn.getProjectId());
        item.setBizNo(purchaseReturn.getNo());
        purchaseReturnMapper.updateById(new ErpPurchaseReturnDO().setId(purchaseReturn.getId())
                .setRefundPrice(scale(purchaseReturn.getRefundPrice()).add(amount.abs())));
        writeExactAllocation(payment, item,
                resolveAllocationProject(purchaseReturn.getProjectId(), payment));
    }

    private void reversePaymentItem(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        String bizType = item.getBizType();
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)) {
            reversePurchaseIn(item);
        } else if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType)) {
            reversePurchaseReturn(item);
        } else if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            payrollService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)) {
            reimburseService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.LOAN.getBizType().equals(bizType)) {
            finLoanService.reverseLoanPayment(item.getBizId(), payment.getId());
        } else if (PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(bizType)) {
            machineSettlementService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)) {
            machineShiftService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(bizType)) {
            mealRecordService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
        } else if (PaymentItemBizTypeEnum.TAX.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.OTHER.getBizType().equals(bizType)) {
            projectCostService.reverseCostBySourceItem(DocumentBizTypeConstants.PAYMENT,
                    payment.getId(), item.getId());
        }
    }

    private void reversePurchaseIn(ErpFinPaymentItemDO item) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseIn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
        BigDecimal amount = scale(item.getAmount()).abs();
        if (paidAmount.compareTo(amount) < 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, item.getId());
        }
        purchaseInMapper.updateById(new ErpPurchaseInDO().setId(purchaseIn.getId())
                .setPaymentPrice(paidAmount.subtract(amount)));
    }

    private void reversePurchaseReturn(ErpFinPaymentItemDO item) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseReturn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        BigDecimal refundPrice = scale(purchaseReturn.getRefundPrice());
        BigDecimal amount = scale(item.getAmount()).abs();
        if (refundPrice.compareTo(amount) < 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, item.getId());
        }
        purchaseReturnMapper.updateById(new ErpPurchaseReturnDO().setId(purchaseReturn.getId())
                .setRefundPrice(refundPrice.subtract(amount)));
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

    // ========== 项目分摊 ==========

    private Long resolveAllocationProject(Long sourceProjectId, ErpFinPaymentDO payment) {
        return sourceProjectId != null ? sourceProjectId : payment.getProjectId();
    }

    /**
     * 写 1 条 EXACT 分摊；projectId 为空表示无法归属，不写分摊
     */
    private void writeExactAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item, Long projectId) {
        if (projectId == null) {
            // 无法归属项目时不写分摊，但仍清理旧分摊保证重发幂等
            paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
            return;
        }
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        allocations.put(projectId, scale(item.getAmount()));
        replaceAllocations(payment, item, allocations, ErpFinPaymentItemProjectDO.BASIS_EXACT);
    }

    /**
     * 工资分摊：始终按工资明细行项目归集，单头项目不劫持跨项目工资。
     * 源单无项目信息时才回退单头项目；公司级工资（均无项目）跳过项目分摊，不阻断付款。
     */
    private void writePayrollAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item, ErpPayrollDO payroll) {
        Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        List<ErpPayrollItemDO> sourceItems = payrollItemMapper.selectListByPayrollId(item.getBizId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpPayrollItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : fallbackProjectId;
                BigDecimal weight = scale(sourceItem.getNetAmount());
                if (projectId != null && weight.signum() > 0) {
                    weights.merge(projectId, weight, BigDecimal::add);
                }
            }
        }
        if (weights.isEmpty()) {
            Long projectId = fallbackProjectId != null ? fallbackProjectId : payment.getProjectId();
            if (projectId != null) {
                writeExactAllocation(payment, item, projectId);
                return;
            }
            paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
            return;
        }
        if (weights.size() == 1) {
            writeExactAllocation(payment, item, weights.keySet().iterator().next());
            return;
        }
        writeProportionalAllocation(payment, item, weights);
    }

    /**
     * 报销分摊：始终按报销明细行项目归集，单头项目不劫持跨项目报销。
     * 公司级报销（均无项目）跳过项目分摊，不阻断付款。
     */
    private void writeReimburseAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                          ErpFinReimburseDO reimburse) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        List<ErpFinReimburseItemDO> sourceItems = reimburseService.getReimburseItemList(
                Collections.singletonList(item.getBizId()));
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpFinReimburseItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : reimburse.getProjectId();
                BigDecimal weight = scale(sourceItem.getAmount());
                if (projectId != null && weight.signum() > 0) {
                    weights.merge(projectId, weight, BigDecimal::add);
                }
            }
        }
        if (weights.isEmpty()) {
            Long projectId = reimburse.getProjectId() != null
                    ? reimburse.getProjectId() : payment.getProjectId();
            if (projectId != null) {
                writeExactAllocation(payment, item, projectId);
                return;
            }
            paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
            return;
        }
        if (weights.size() == 1) {
            writeExactAllocation(payment, item, weights.keySet().iterator().next());
            return;
        }
        writeProportionalAllocation(payment, item, weights);
    }

    /**
     * 机械月结分摊：始终按有效结算明细净额归集，单头项目不劫持跨项目月结。
     * 调整扣减可能形成负权重，但结算单应付为正，整体权重和仍大于 0。
     */
    private void writeMachineSettlementAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                                  ErpMachineSettlementDO settlement) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        List<ErpMachineSettlementItemDO> sourceItems =
                machineSettlementService.getSettlementItemList(item.getBizId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpMachineSettlementItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : settlement.getProjectId();
                BigDecimal weight = scale(sourceItem.getAmount());
                if (projectId != null && weight.signum() != 0) {
                    weights.merge(projectId, weight, BigDecimal::add);
                }
            }
        }
        if (weights.isEmpty()) {
            Long projectId = settlement.getProjectId() != null
                    ? settlement.getProjectId() : payment.getProjectId();
            if (projectId != null) {
                writeExactAllocation(payment, item, projectId);
                return;
            }
            throw exception(PAYMENT_ALLOCATION_AMOUNT_INVALID);
        }
        if (weights.size() == 1) {
            writeExactAllocation(payment, item, weights.keySet().iterator().next());
            return;
        }
        writeProportionalAllocation(payment, item, weights);
    }

    /**
     * 按源单明细净额占比拆分，尾差落最大占比项目
     */
    private void writeProportionalAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                             Map<Long, BigDecimal> weights) {
        BigDecimal totalWeight = weights.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalWeight.signum() <= 0) {
            throw exception(PAYMENT_ALLOCATION_AMOUNT_INVALID);
        }
        // 最大占比项目兜底尾差；占比相同按项目编号升序保证结果稳定
        List<Map.Entry<Long, BigDecimal>> entries = new ArrayList<>(weights.entrySet());
        entries.sort(Map.Entry.<Long, BigDecimal>comparingByValue().reversed()
                .thenComparing(Map.Entry.<Long, BigDecimal>comparingByKey()));
        Long largestProjectId = entries.get(0).getKey();
        BigDecimal amount = scale(item.getAmount());
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        BigDecimal allocatedSum = zero();
        for (int i = 1; i < entries.size(); i++) {
            Map.Entry<Long, BigDecimal> entry = entries.get(i);
            BigDecimal share = amount.multiply(entry.getValue())
                    .divide(totalWeight, AMOUNT_SCALE, RoundingMode.HALF_UP);
            if (share.signum() != 0) {
                allocations.put(entry.getKey(), share);
                allocatedSum = allocatedSum.add(share);
            }
        }
        BigDecimal largestShare = amount.subtract(allocatedSum).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (largestShare.signum() != 0 || allocations.isEmpty()) {
            allocations.put(largestProjectId, largestShare);
        }
        replaceAllocations(payment, item, allocations, ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL);
    }

    /**
     * 先删除旧分摊再写入，保证失败重发幂等；校验 SUM(分摊) == 明细金额
     */
    private void replaceAllocations(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                    Map<Long, BigDecimal> allocations, String allocationBasis) {
        paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
        if (CollUtil.isEmpty(allocations)) {
            return;
        }
        BigDecimal allocatedSum = allocations.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal itemAmount = scale(item.getAmount());
        if (allocatedSum.compareTo(itemAmount) != 0) {
            throw exception(PAYMENT_ALLOCATION_SUM_MISMATCH, item.getId(), allocatedSum, itemAmount);
        }
        allocations.forEach((projectId, amount) -> paymentItemProjectMapper.insert(
                ErpFinPaymentItemProjectDO.builder()
                        .paymentId(payment.getId())
                        .paymentItemId(item.getId())
                        .projectId(projectId)
                        .amount(scale(amount))
                        .allocationBasis(allocationBasis)
                        .build()));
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
        // 2. 采购/机械付款必须指定供应商收款
        boolean supplierPayee = PayeeTypeEnum.SUPPLIER.getType().equals(reqVO.getPayeeType())
                && reqVO.getPayeeId() != null;
        if (PaymentTypeEnum.PURCHASE.getType().equals(reqVO.getPaymentType()) && !supplierPayee) {
            throw exception(PAYMENT_PURCHASE_PAYEE_INVALID);
        }
        if (PaymentTypeEnum.MACHINE.getType().equals(reqVO.getPaymentType()) && !supplierPayee) {
            throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
        }
        // 3. 结算账户（草稿可空，出纳确认过账前强校验）
        if (reqVO.getAccountId() != null) {
            erpAdapter.validateAccount(reqVO.getAccountId());
        }
        // 4. 项目
        if (reqVO.getProjectId() != null) {
            projectService.validateProjectExists(reqVO.getProjectId());
        }
    }

    private List<ErpFinPaymentItemDO> buildPaymentItems(PaymentSaveReqVO reqVO, Long currentPaymentId) {
        List<PaymentItemSaveReqVO> reqItems = reqVO.getItems();
        if (CollUtil.isEmpty(reqItems)) {
            throw exception(PAYMENT_ITEM_EMPTY);
        }
        boolean purchasePayment = PaymentTypeEnum.PURCHASE.getType().equals(reqVO.getPaymentType());
        boolean machinePayment = PaymentTypeEnum.MACHINE.getType().equals(reqVO.getPaymentType());
        boolean mealPayment = PaymentTypeEnum.MEAL.getType().equals(reqVO.getPaymentType());
        Set<String> keys = new LinkedHashSet<>();
        List<ErpFinPaymentItemDO> items = new ArrayList<>(reqItems.size());
        for (PaymentItemSaveReqVO reqItem : reqItems) {
            // 1. 业务类型与重复校验
            if (!PaymentItemBizTypeEnum.isValid(reqItem.getBizType())) {
                throw exception(PAYMENT_ITEM_BIZ_TYPE_INVALID, reqItem.getBizType());
            }
            // 仅源单绑定类型要求 bizId > 0 且不可重复；税金/其他等手工明细允许 bizId 为空、可多行
            boolean sourceBound = requiresSourceBizId(reqItem.getBizType());
            if (sourceBound && (reqItem.getBizId() == null || reqItem.getBizId() <= 0)) {
                throw exception(PAYMENT_SOURCE_INVALID, reqItem.getBizType(), reqItem.getBizId());
            }
            if (sourceBound && !keys.add(reqItem.getBizType() + ":" + reqItem.getBizId())) {
                throw exception(PAYMENT_ITEM_DUPLICATE, reqItem.getBizType(), reqItem.getBizId());
            }
            boolean purchaseItem = isPurchaseItem(reqItem.getBizType());
            boolean machineItem = PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType()
                    .equals(reqItem.getBizType())
                    || PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(reqItem.getBizType());
            boolean mealItem = PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(reqItem.getBizType());
            if (purchasePayment != purchaseItem) {
                throw exception(PAYMENT_PURCHASE_ITEM_TYPE_INVALID);
            }
            if (machinePayment != machineItem) {
                throw exception(PAYMENT_MACHINE_ITEM_TYPE_INVALID);
            }
            if (mealPayment != mealItem) {
                throw exception(PAYMENT_MEAL_ITEM_TYPE_INVALID);
            }
            // 2. 金额符号：仅采购退货允许负数，其余必须大于 0
            BigDecimal amount = scale(reqItem.getAmount());
            boolean purchaseReturn = PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType()
                    .equals(reqItem.getBizType());
            if (!purchaseReturn && amount.signum() <= 0) {
                throw exception(PAYMENT_ITEM_NEGATIVE_NOT_ALLOWED, reqItem.getBizType(), reqItem.getBizId());
            }
            // 3. 从源单读取应付/已付/项目快照
            SourceSnapshot snapshot = resolveSource(reqItem.getBizType(), reqItem.getBizId(), amount);
            BigDecimal payableAmount = snapshot.payableAmount();
            BigDecimal paidAmount = snapshot.paidAmount();
            BigDecimal remaining = payableAmount.subtract(paidAmount);
            if (purchaseReturn) {
                if (amount.signum() >= 0 || amount.abs().compareTo(remaining) > 0) {
                    throw exception(PAYMENT_ITEM_RETURN_AMOUNT_INVALID, remaining);
                }
            } else if (amount.compareTo(remaining) > 0) {
                throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, amount, remaining);
            }
            // 3.1 草稿占用量：同一源单的其他待确认付款明细不得与本单重复占用未付余额
            if (sourceBound && reqItem.getBizId() != null) {
                validateDraftReservation(reqItem.getBizType(), reqItem.getBizId(), snapshot.bizNo(),
                        amount, remaining, purchaseReturn, currentPaymentId);
            }
            // 4. 源单项目与单头项目一致性：单头项目只能声明单一项目，
            //    跨项目工资/报销/机械月结必须清空单头项目，由源单明细分摊，避免单头项目劫持分摊。
            if (reqVO.getProjectId() != null && !snapshot.projectIds().isEmpty()
                    && snapshot.projectIds().stream()
                    .anyMatch(projectId -> !Objects.equals(projectId, reqVO.getProjectId()))) {
                throw exception(PAYMENT_SOURCE_PROJECT_MISMATCH,
                        reqItem.getBizType(), reqItem.getBizId(), reqVO.getProjectId());
            }
            // 5. 采购/机械明细：供应商一致性校验
            if (purchaseItem) {
                if (!Objects.equals(snapshot.supplierId(), reqVO.getPayeeId())) {
                    throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH,
                            reqItem.getBizType(), reqItem.getBizId());
                }
            }
            if (machineItem) {
                if (!Objects.equals(snapshot.supplierId(), reqVO.getPayeeId())) {
                    throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
                }
            }
            items.add(ErpFinPaymentItemDO.builder()
                    .bizType(reqItem.getBizType())
                    .bizId(reqItem.getBizId())
                    .payableAmount(payableAmount)
                    .paidAmount(paidAmount)
                    .amount(amount)
                    .projectId(snapshot.projectId())
                    .bizNo(snapshot.bizNo())
                    .status(ErpFinPaymentItemMapper.STATUS_PENDING)
                    .bankTxnNo(reqItem.getBankTxnNo())
                    .remark(reqItem.getRemark())
                    .build());
        }
        return items;
    }

    private static boolean isPurchaseItem(String bizType) {
        return PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType);
    }

    /**
     * 是否必须绑定源单编号的付款明细业务类型。
     */
    private static boolean requiresSourceBizId(String bizType) {
        return isPurchaseItem(bizType)
                || PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.REIMBURSE.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)
                || PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(bizType);
    }

    private SourceSnapshot resolveSource(String bizType, Long bizId, BigDecimal amount) {
        if (PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(bizType)) {
            ErpPurchaseInDO purchaseIn = purchaseInMapper.selectById(bizId);
            if (purchaseIn == null) {
                throw exception(PAYMENT_SOURCE_INVALID, bizType, bizId);
            }
            if (!Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_APPROVED, bizType, bizId);
            }
            if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(scale(purchaseIn.getTotalPrice()),
                    scale(purchaseIn.getPaymentPrice()), purchaseIn.getProjectId(),
                    purchaseIn.getNo(), purchaseIn.getSupplierId(),
                    projectIdSet(purchaseIn.getProjectId()));
        }
        if (PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType().equals(bizType)) {
            ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectById(bizId);
            if (purchaseReturn == null) {
                throw exception(PAYMENT_SOURCE_INVALID, bizType, bizId);
            }
            if (!Objects.equals(purchaseReturn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_APPROVED, bizType, bizId);
            }
            // 退货应付快照按正数记录，明细金额为负
            return new SourceSnapshot(scale(purchaseReturn.getTotalPrice()),
                    scale(purchaseReturn.getRefundPrice()), purchaseReturn.getProjectId(),
                    purchaseReturn.getNo(), purchaseReturn.getSupplierId(),
                    projectIdSet(purchaseReturn.getProjectId()));
        }
        if (PaymentItemBizTypeEnum.PAYROLL.getBizType().equals(bizType)) {
            ErpPayrollDO payroll = payrollService.validatePayrollExists(bizId);
            if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            Long projectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                    ? payroll.getScopeId() : null;
            return new SourceSnapshot(scale(payroll.getTotalNetAmount()), scale(payroll.getPaidAmount()),
                    projectId, payroll.getNo(), null, resolvePayrollProjectIds(payroll, projectId));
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
            return new SourceSnapshot(payableAmount, scale(reimburse.getPaidAmount()),
                    reimburse.getProjectId(), reimburse.getNo(), null,
                    resolveReimburseProjectIds(reimburse));
        }
        if (PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType().equals(bizType)) {
            // 建单/改单即锁定月结行，避免并发付款把同一应付余额重复占用
            ErpMachineSettlementDO settlement = machineSettlementService.getSettlementForUpdate(bizId);
            if (!MachineSettlementStatusEnum.isPayable(settlement.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            BigDecimal payableAmount = scale(settlement.getPayableAmount());
            BigDecimal paidAmount = scale(settlement.getPaidAmount());
            if (payableAmount.subtract(paidAmount).signum() <= 0) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(payableAmount, paidAmount, settlement.getProjectId(),
                    settlement.getNo(), settlement.getSupplierId(),
                    resolveSettlementProjectIds(settlement));
        }
        if (PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType().equals(bizType)) {
            // 新流程：台班确认即进应付，不再经过机械月结
            ErpMachineShiftDO shift = machineShiftService.getShiftForUpdate(bizId);
            if (!MachineShiftStatusEnum.CONFIRMED.getStatus().equals(shift.getStatus())
                    || shift.getSettlementId() != null) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            BigDecimal payableAmount = scale(shift.getAmount());
            BigDecimal paidAmount = scale(shift.getPaidAmount());
            if (payableAmount.subtract(paidAmount).signum() <= 0) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(payableAmount, paidAmount, shift.getProjectId(),
                    shift.getNo(), shift.getSupplierId(), projectIdSet(shift.getProjectId()));
        }
        if (PaymentItemBizTypeEnum.MEAL_RECORD.getBizType().equals(bizType)) {
            ErpMealRecordDO mealRecord = mealRecordService.getMealRecordForUpdate(bizId);
            if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(mealRecord.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            BigDecimal payableAmount = scale(mealRecord.getTotalAmount());
            BigDecimal paidAmount = scale(mealRecord.getPaidAmount());
            if (payableAmount.subtract(paidAmount).signum() <= 0) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            return new SourceSnapshot(payableAmount, paidAmount, mealRecord.getProjectId(),
                    mealRecord.getNo(), null, projectIdSet(mealRecord.getProjectId()));
        }
        if (PaymentItemBizTypeEnum.LOAN.getBizType().equals(bizType)) {
            ErpFinLoanDO loan = finLoanService.validateLoanExists(bizId);
            if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
                throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType, bizId);
            }
            if (amount.compareTo(scale(loan.getAmount())) != 0) {
                throw exception(PAYMENT_LOAN_AMOUNT_MISMATCH, bizId, scale(loan.getAmount()));
            }
            return new SourceSnapshot(scale(loan.getAmount()), zero(), null, loan.getNo(), null,
                    Collections.emptySet());
        }
        // SUBCONTRACT_SETTLEMENT / PREPAY / TAX / OTHER：P1b 无源单，按本次金额手工挂账
        return new SourceSnapshot(amount, zero(), null, null, null, Collections.emptySet());
    }

    /**
     * 待确认占用校验：草稿/历史已审批付款、同源单明细的绝对值 + 本次不得超过未付余额。
     */
    private void validateDraftReservation(String bizType, Long bizId, String bizNo,
                                          BigDecimal amount, BigDecimal remaining,
                                          boolean negativeAmount, Long currentPaymentId) {
        List<ErpFinPaymentItemDO> existingItems = paymentItemMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(existingItems)) {
            return;
        }
        Set<Long> paymentIds = convertSet(existingItems, ErpFinPaymentItemDO::getPaymentId);
        Map<Long, ErpFinPaymentDO> paymentMap = convertMap(
                paymentMapper.selectBatchIds(paymentIds), ErpFinPaymentDO::getId);
        BigDecimal reserved = zero();
        Set<String> occupyingNos = new LinkedHashSet<>();
        for (ErpFinPaymentItemDO existing : existingItems) {
            ErpFinPaymentDO existingPayment = paymentMap.get(existing.getPaymentId());
            if (existingPayment == null
                    || Objects.equals(existingPayment.getId(), currentPaymentId)) {
                continue;
            }
            Integer existingStatus = existingPayment.getStatus();
            if (!Objects.equals(existingStatus, PaymentStatusEnum.DRAFT.getStatus())
                    && !Objects.equals(existingStatus, PaymentStatusEnum.APPROVED.getStatus())) {
                continue;
            }
            reserved = reserved.add(scale(existing.getAmount()).abs());
            occupyingNos.add(StrUtil.isNotBlank(existingPayment.getNo())
                    ? existingPayment.getNo() : "#" + existingPayment.getId());
        }
        BigDecimal currentAmount = negativeAmount ? scale(amount).abs() : scale(amount);
        if (reserved.add(currentAmount).compareTo(remaining) > 0) {
            String sourceLabel = StrUtil.isNotBlank(bizNo) ? bizNo : (bizType + "/" + bizId);
            String paymentNos = String.join("、", occupyingNos);
            throw exception(PAYMENT_DRAFT_RESERVED_EXCEED, sourceLabel, paymentNos,
                    currentAmount.setScale(2, RoundingMode.HALF_UP),
                    reserved.setScale(2, RoundingMode.HALF_UP),
                    remaining.setScale(2, RoundingMode.HALF_UP));
        }
    }

    /**
     * 工资单涉及的项目集合：优先取工资明细行项目，其次回退项目制工资单的 scope 项目。
     */
    private Set<Long> resolvePayrollProjectIds(ErpPayrollDO payroll, Long scopeProjectId) {
        Set<Long> projectIds = new LinkedHashSet<>();
        List<ErpPayrollItemDO> sourceItems = payrollItemMapper.selectListByPayrollId(payroll.getId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpPayrollItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : scopeProjectId;
                if (projectId != null) {
                    projectIds.add(projectId);
                }
            }
        }
        if (projectIds.isEmpty() && scopeProjectId != null) {
            projectIds.add(scopeProjectId);
        }
        return projectIds;
    }

    /**
     * 报销单涉及的项目集合：优先取报销明细行项目，其次回退报销单头项目。
     */
    private Set<Long> resolveReimburseProjectIds(ErpFinReimburseDO reimburse) {
        Set<Long> projectIds = new LinkedHashSet<>();
        List<ErpFinReimburseItemDO> sourceItems = reimburseService.getReimburseItemList(
                Collections.singletonList(reimburse.getId()));
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpFinReimburseItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : reimburse.getProjectId();
                if (projectId != null) {
                    projectIds.add(projectId);
                }
            }
        }
        if (projectIds.isEmpty() && reimburse.getProjectId() != null) {
            projectIds.add(reimburse.getProjectId());
        }
        return projectIds;
    }

    /**
     * 机械月结涉及的项目集合：月结单头项目优先，缺失时取有效明细行项目。
     */
    private Set<Long> resolveSettlementProjectIds(ErpMachineSettlementDO settlement) {
        Set<Long> projectIds = new LinkedHashSet<>();
        if (settlement.getProjectId() != null) {
            projectIds.add(settlement.getProjectId());
            return projectIds;
        }
        List<ErpMachineSettlementItemDO> sourceItems =
                machineSettlementService.getSettlementItemList(settlement.getId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpMachineSettlementItemDO sourceItem : sourceItems) {
                if (sourceItem.getProjectId() != null) {
                    projectIds.add(sourceItem.getProjectId());
                }
            }
        }
        return projectIds;
    }

    private static Set<Long> projectIdSet(Long projectId) {
        return projectId != null ? Collections.singleton(projectId) : Collections.emptySet();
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

    private record SourceSnapshot(BigDecimal payableAmount, BigDecimal paidAmount,
                                  Long projectId, String bizNo, Long supplierId,
                                  Set<Long> projectIds) {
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
        List<PaymentRespVO> result = BeanUtils.toBean(list, PaymentRespVO.class, vo -> {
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
        fillMissingReimbursePayeeNames(result);
        fillMissingMealPayeeNames(result);
        return result;
    }

    /**
     * 对于餐费付款单，从关联餐费统计的 payeeName 回填收款方名称；未填时兜底展示为"餐费"。
     */
    private void fillMissingMealPayeeNames(List<PaymentRespVO> list) {
        Set<Long> missingPaymentIds = convertSet(list, vo ->
                StrUtil.isBlank(vo.getPayeeName())
                        && PaymentTypeEnum.MEAL.getType().equals(vo.getPaymentType())
                        ? vo.getId() : null);
        if (CollUtil.isEmpty(missingPaymentIds)) {
            return;
        }
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        if (mealRecordMapper != null) {
            List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                    new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                            .in(ErpFinPaymentItemDO::getPaymentId, missingPaymentIds)
                            .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.MEAL_RECORD.getBizType())
                            .orderByAsc(ErpFinPaymentItemDO::getId));
            Set<Long> mealRecordIds = convertSet(items, ErpFinPaymentItemDO::getBizId);
            if (CollUtil.isNotEmpty(mealRecordIds)) {
                Map<Long, ErpMealRecordDO> recordMap = convertMap(
                        mealRecordMapper.selectBatchIds(mealRecordIds), ErpMealRecordDO::getId);
                for (ErpFinPaymentItemDO item : items) {
                    ErpMealRecordDO record = recordMap.get(item.getBizId());
                    if (record != null && StrUtil.isNotBlank(record.getPayeeName())) {
                        namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                                .add(record.getPayeeName().trim());
                    }
                }
            }
        }
        for (PaymentRespVO vo : list) {
            if (StrUtil.isBlank(vo.getPayeeName())
                    && PaymentTypeEnum.MEAL.getType().equals(vo.getPaymentType())) {
                LinkedHashSet<String> names = namesByPayment.get(vo.getId());
                vo.setPayeeName(CollUtil.isNotEmpty(names) ? String.join("、", names) : "餐费");
            }
        }
    }

    /**
     * 对于 payeeType=OTHER 的报销付款单，从关联报销单的 claimantName 回填收款方名称。
     */
    private void fillMissingReimbursePayeeNames(List<PaymentRespVO> list) {
        if (reimburseMapper == null) {
            return;
        }
        Set<Long> missingPaymentIds = convertSet(list, vo ->
                StrUtil.isBlank(vo.getPayeeName())
                        && PaymentTypeEnum.REIMBURSE.getType().equals(vo.getPaymentType())
                        ? vo.getId() : null);
        if (CollUtil.isEmpty(missingPaymentIds)) {
            return;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                        .in(ErpFinPaymentItemDO::getPaymentId, missingPaymentIds)
                        .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.REIMBURSE.getBizType())
                        .orderByAsc(ErpFinPaymentItemDO::getId));
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Set<Long> reimburseIds = convertSet(items, ErpFinPaymentItemDO::getBizId);
        if (CollUtil.isEmpty(reimburseIds)) {
            return;
        }
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(
                reimburseMapper.selectBatchIds(reimburseIds), ErpFinReimburseDO::getId);
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            ErpFinReimburseDO reimburse = reimburseMap.get(item.getBizId());
            if (reimburse != null && StrUtil.isNotBlank(reimburse.getClaimantName())) {
                namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(reimburse.getClaimantName().trim());
            }
        }
        for (PaymentRespVO vo : list) {
            if (StrUtil.isBlank(vo.getPayeeName())) {
                LinkedHashSet<String> names = namesByPayment.get(vo.getId());
                if (CollUtil.isNotEmpty(names)) {
                    vo.setPayeeName(String.join("、", names));
                }
            }
        }
    }

    private List<PaymentItemRespVO> buildPaymentItemRespVOList(List<ErpFinPaymentItemDO> items) {
        return BeanUtils.toBean(items, PaymentItemRespVO.class);
    }

}
