package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.LoanOffsetBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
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
 * erp 报销 Service 实现类
 */
@Service
@Validated
public class ErpFinReimburseServiceImpl implements ErpFinReimburseService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Resource
    private ErpFinAttachmentMapper attachmentMapper;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private ErpMachineService machineService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpCostCodeService costCodeService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpFinLoanService finLoanService;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReimburse(ReimburseSaveReqVO createReqVO) {
        // 1. 校验申请人、项目、明细
        validateReimburseFields(createReqVO);
        List<ErpFinReimburseItemDO> items = buildReimburseItems(createReqVO.getItems(),
                createReqVO.getPayWithSalary());
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(REIMBURSE_TOTAL_AMOUNT_INVALID);
        }
        // 2. 插入单头（草稿）
        ErpFinReimburseDO reimburse = BeanUtils.toBean(createReqVO, ErpFinReimburseDO.class);
        reimburse.setNo(noRedisDAO.generate(ErpNoRedisDAO.REIMBURSE_NO_PREFIX));
        reimburse.setPayWithSalary(Boolean.TRUE.equals(createReqVO.getPayWithSalary()));
        reimburse.setTotalAmount(totalAmount);
        reimburse.setApprovedAmount(zero());
        reimburse.setLoanOffsetAmount(scale(createReqVO.getLoanOffsetAmount()));
        reimburse.setPaidAmount(zero());
        reimburse.setStatus(ReimburseStatusEnum.DRAFT.getStatus());
        reimburseMapper.insert(reimburse);
        // 3. 插入明细与付款截图凭证（新建草稿即允许直接传图）
        saveReimburseItems(reimburse.getId(), items);
        saveReimburseAttachments(reimburse.getId(), createReqVO.getAttachments());
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, reimburse.getId(), "CREATE",
                null, ReimburseStatusEnum.DRAFT.getStatus(), null, null, null);
        return reimburse.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReimburse(ReimburseSaveReqVO updateReqVO) {
        // 1. 校验存在且为草稿
        ErpFinReimburseDO reimburse = validateReimburseExists(updateReqVO.getId());
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
            throw exception(REIMBURSE_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 2. 校验字段并重建明细
        validateReimburseFields(updateReqVO);
        List<ErpFinReimburseItemDO> items = buildReimburseItems(updateReqVO.getItems(),
                updateReqVO.getPayWithSalary());
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(REIMBURSE_TOTAL_AMOUNT_INVALID);
        }
        // 3. 带状态条件更新单头，抢占草稿
        ErpFinReimburseDO updateObj = new ErpFinReimburseDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setApplicantType(updateReqVO.getApplicantType());
        updateObj.setApplicantId(updateReqVO.getApplicantId());
        updateObj.setReimburseDate(updateReqVO.getReimburseDate());
        updateObj.setPayWithSalary(Boolean.TRUE.equals(updateReqVO.getPayWithSalary()));
        updateObj.setTotalAmount(totalAmount);
        updateObj.setLoanOffsetAmount(scale(updateReqVO.getLoanOffsetAmount()));
        updateObj.setRemark(updateReqVO.getRemark());
        int updated = reimburseMapper.update(updateObj, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, updateReqVO.getId())
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus()));
        if (updated == 0) {
            throw exception(REIMBURSE_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 4. 整体替换明细
        reimburseItemMapper.deleteByReimburseId(updateReqVO.getId());
        saveReimburseItems(updateReqVO.getId(), items);
        // 4.1 附件仅在显式传入时整体替换，未传（null）保持原附件不被误删
        if (updateReqVO.getAttachments() != null) {
            attachmentMapper.deleteByBiz(DocumentBizTypeConstants.REIMBURSE, updateReqVO.getId());
            saveReimburseAttachments(updateReqVO.getId(), updateReqVO.getAttachments());
        }
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, updateReqVO.getId(), "UPDATE",
                ReimburseStatusEnum.DRAFT.getStatus(), ReimburseStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReimburse(Long id) {
        // 1. 校验存在且为草稿
        ErpFinReimburseDO reimburse = validateReimburseExists(id);
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
            throw exception(REIMBURSE_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 带状态条件逻辑删除，避免并发审批后仍删除
        int deleted = reimburseMapper.delete(new LambdaQueryWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(REIMBURSE_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 3. 逻辑删除明细与附件
        reimburseItemMapper.deleteByReimburseId(id);
        attachmentMapper.deleteByBiz(DocumentBizTypeConstants.REIMBURSE, id);
    }

    @Override
    public ErpFinReimburseDO validateReimburseExists(Long id) {
        ErpFinReimburseDO reimburse = reimburseMapper.selectById(id);
        if (reimburse == null) {
            throw exception(REIMBURSE_NOT_EXISTS);
        }
        return reimburse;
    }

    @Override
    public ErpFinReimburseDO getReimburseForUpdate(Long id) {
        ErpFinReimburseDO reimburse = reimburseMapper.selectByIdForUpdate(id);
        if (reimburse == null) {
            throw exception(REIMBURSE_NOT_EXISTS);
        }
        return reimburse;
    }

    @Override
    public ReimburseRespVO getReimburse(Long id) {
        ErpFinReimburseDO reimburse = validateReimburseExists(id);
        ReimburseRespVO respVO = buildReimburseRespVOList(Collections.singletonList(reimburse)).get(0);
        respVO.setItems(buildReimburseItemRespVOList(reimburseItemMapper.selectListByReimburseId(id)));
        return respVO;
    }

    @Override
    public PageResult<ReimburseRespVO> getReimbursePage(ReimbursePageReqVO pageReqVO) {
        PageResult<ErpFinReimburseDO> pageResult = reimburseMapper.selectPage(pageReqVO);
        return new PageResult<>(buildReimburseRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveReimburse(ReimburseApproveReqVO approveReqVO) {
        // 1. 行锁校验存在且为草稿，避免与草稿修改并发（updateReimburse 的条件更新会等待本行锁）
        ErpFinReimburseDO reimburse = getReimburseForUpdate(approveReqVO.getId());
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
            throw exception(REIMBURSE_APPROVE_FAIL_STATUS, approveReqVO.getId());
        }
        // 2. 审批金额、冲借支金额校验
        BigDecimal totalAmount = nullToZero(reimburse.getTotalAmount());
        BigDecimal approvedAmount = scale(approveReqVO.getApprovedAmount());
        if (approvedAmount.signum() < 0 || approvedAmount.compareTo(totalAmount) > 0) {
            throw exception(REIMBURSE_APPROVED_AMOUNT_INVALID, approvedAmount, totalAmount);
        }
        BigDecimal loanOffsetAmount = approveReqVO.getLoanOffsetAmount() != null
                ? scale(approveReqVO.getLoanOffsetAmount()) : scale(reimburse.getLoanOffsetAmount());
        if (loanOffsetAmount.signum() < 0 || loanOffsetAmount.compareTo(approvedAmount) > 0) {
            throw exception(REIMBURSE_LOAN_OFFSET_INVALID, loanOffsetAmount, approvedAmount);
        }
        // 2.1 付款截图凭证必备：拿到行锁后、状态更新前强校验，无图严禁审批
        List<ErpFinAttachmentDO> attachments = attachmentMapper.selectListByBiz(
                DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
        if (CollUtil.isEmpty(attachments)) {
            throw exception(REIMBURSE_APPROVE_ATTACHMENT_REQUIRED, reimburse.getNo());
        }
        List<ErpFinReimburseItemDO> items = reimburseItemMapper.selectListByReimburseId(approveReqVO.getId());
        if (CollUtil.isEmpty(items)) {
            throw exception(REIMBURSE_ITEM_EMPTY);
        }
        validatePayWithSalaryRules(reimburse.getApplicantType(), Boolean.TRUE.equals(reimburse.getPayWithSalary()),
                reimburse.getProjectId(), items);
        // 审批时重新校验油修防双计：草稿保存后机械档案的含油/含修可能已变更，
        // 必须使用落库的 allowIncludedOverride 显式覆盖标记 + remark 原因，而不是信任请求参数。
        validateMachineIncludedConflicts(items);
        if (loanOffsetAmount.signum() > 0
                && !ReimburseApplicantTypeEnum.WORKER.getType().equals(reimburse.getApplicantType())) {
            throw exception(REIMBURSE_LOAN_OFFSET_APPLICANT_NOT_WORKER);
        }
        // 审批金额扣除已冲借支后才是可付金额；全额冲借支时审批即完成（无需再付款）
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                approvedAmount, loanOffsetAmount);
        Integer targetStatus = payableAmount.signum() <= 0
                ? ReimburseStatusEnum.PAID.getStatus() : ReimburseStatusEnum.APPROVED.getStatus();
        // 3. 带状态条件更新，防止重复审批并发写成本/冲借支
        int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, approveReqVO.getId())
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus())
                .set(ErpFinReimburseDO::getStatus, targetStatus)
                .set(ErpFinReimburseDO::getApprovedAmount, approvedAmount)
                .set(ErpFinReimburseDO::getLoanOffsetAmount, loanOffsetAmount));
        if (updated == 0) {
            throw exception(REIMBURSE_APPROVE_FAIL_STATUS, approveReqVO.getId());
        }
        // 4. 按明细占比分摊审批金额，逐条写项目成本（有项目归属的明细）
        Map<Long, BigDecimal> allocatedAmounts = ErpReimburseAllocator.allocate(items, approvedAmount);
        for (ErpFinReimburseItemDO item : items) {
            BigDecimal amount = allocatedAmounts.get(item.getId());
            if (amount == null || amount.signum() <= 0) {
                continue;
            }
            Long projectId = item.getProjectId() != null ? item.getProjectId() : reimburse.getProjectId();
            if (projectId == null) {
                continue;
            }
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(projectId);
            costReqVO.setCostType(resolveCostType(item.getExpenseCategory()));
            costReqVO.setCostCodeId(item.getCostCodeId() != null ? item.getCostCodeId() : 0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.REIMBURSE);
            costReqVO.setSourceId(reimburse.getId());
            costReqVO.setSourceItemId(item.getId());
            costReqVO.setAmount(amount);
            costReqVO.setBusinessDate(reimburse.getReimburseDate());
            costReqVO.setRemark("报销单 " + reimburse.getNo());
            projectCostService.addCost(costReqVO);
        }
        // 5. 冲借支（FIFO，行锁在借支 Service 内）
        if (loanOffsetAmount.signum() > 0) {
            finLoanService.offsetLoans(reimburse.getApplicantId(),
                    LoanOffsetBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                    loanOffsetAmount, reimburse.getReimburseDate());
        }
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, reimburse.getId(), "APPROVE",
                ReimburseStatusEnum.DRAFT.getStatus(), targetStatus,
                null, approveReqVO.getComment(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidReimburse(Long id) {
        // 1. 行锁校验，避免与部分付款/工资付款并发
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        // 允许：已审批未付款；或全额冲借支后审批即 PAID 且 paid=0 的单据
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        // 2. 已付款或已进工资单时拒绝作废（行锁内复核，防止并发付款后仍作废）
        if (nullToZero(reimburse.getPaidAmount()).signum() > 0 || reimburse.getPaymentId() != null) {
            throw exception(REIMBURSE_VOID_FAIL_PAID, id);
        }
        if (reimburse.getPayrollId() != null) {
            throw exception(REIMBURSE_VOID_FAIL_PAYROLL, id);
        }
        // 3. 带状态条件更新
        int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                        ReimburseStatusEnum.PAID.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.VOIDED.getStatus()));
        if (updated == 0) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        // 4. 反冲成本与借支冲销（均幂等）
        projectCostService.reverseCost(DocumentBizTypeConstants.REIMBURSE, id);
        finLoanService.reverseOffset(DocumentBizTypeConstants.REIMBURSE, id);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, id, "VOID",
                reimburse.getStatus(), ReimburseStatusEnum.VOIDED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReimburseAttachment(ReimburseAttachmentSaveReqVO createReqVO) {
        // 1. 校验报销单存在，已作废单据禁止补充上传
        if (createReqVO.getBizId() == null) {
            throw exception(REIMBURSE_ATTACHMENT_BIZ_REQUIRED);
        }
        ErpFinReimburseDO reimburse = getReimburseForUpdate(createReqVO.getBizId());
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())
                && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
            throw exception(REIMBURSE_ATTACHMENT_STATUS_INVALID, reimburse.getId());
        }
        // 2. 插入附件，bizType 固定 REIMBURSE
        ErpFinAttachmentDO attachment = BeanUtils.toBean(createReqVO, ErpFinAttachmentDO.class);
        attachment.setBizType(DocumentBizTypeConstants.REIMBURSE);
        attachmentMapper.insert(attachment);
        return attachment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReimburseAttachment(Long id) {
        ErpFinAttachmentDO attachment = attachmentMapper.selectById(id);
        if (attachment == null
                || !DocumentBizTypeConstants.REIMBURSE.equals(attachment.getBizType())) {
            throw exception(REIMBURSE_ATTACHMENT_NOT_EXISTS);
        }
        // 过审即锁定审计底稿：只有草稿允许删除凭证
        ErpFinReimburseDO reimburse = getReimburseForUpdate(attachment.getBizId());
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
            throw exception(REIMBURSE_ATTACHMENT_STATUS_INVALID, reimburse.getId());
        }
        attachmentMapper.deleteById(id);
    }

    @Override
    public List<ReimburseAttachmentRespVO> getReimburseAttachmentList(Long reimburseId) {
        validateReimburseExists(reimburseId);
        return BeanUtils.toBean(attachmentMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, reimburseId),
                ReimburseAttachmentRespVO.class);
    }

    @Override
    public List<ErpFinReimburseDO> getApprovedSalaryReimburseList(LocalDate beginDate, LocalDate endDate,
                                                                        Long projectId, Long teamId) {
        List<ErpFinReimburseDO> list = reimburseMapper.selectListApprovedPayWithSalary(
                beginDate, endDate, projectId);
        if (teamId == null || CollUtil.isEmpty(list)) {
            return list;
        }
        // 按班组筛选：至少有一条明细属于该班组的报销纳入本次工资
        Set<Long> matchedIds = convertSet(reimburseItemMapper.selectListByReimburseIds(
                        convertSet(list, ErpFinReimburseDO::getId)),
                item -> Objects.equals(item.getTeamId(), teamId) ? item.getReimburseId() : null);
        return list.stream().filter(reimburse -> matchedIds.contains(reimburse.getId())).toList();
    }

    @Override
    public List<ErpFinReimburseItemDO> getReimburseItemList(Collection<Long> reimburseIds) {
        if (CollUtil.isEmpty(reimburseIds)) {
            return Collections.emptyList();
        }
        return reimburseItemMapper.selectListByReimburseIds(reimburseIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkPayroll(Collection<Long> reimburseIds, Long payrollId) {
        if (CollUtil.isEmpty(reimburseIds)) {
            return;
        }
        for (Long reimburseId : reimburseIds) {
            if (reimburseMapper.updatePayrollId(reimburseId, payrollId) == 0) {
                throw exception(REIMBURSE_PAYROLL_LINK_FAILED, reimburseId);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releasePayroll(Long payrollId) {
        reimburseMapper.clearPayrollId(payrollId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyPayment(Long id, BigDecimal amount, Long paymentId) {
        // 1. 行锁 + 状态校验，防止与作废/重复付款并发
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, DocumentBizTypeConstants.REIMBURSE, id);
        }
        if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
            throw exception(PAYMENT_REIMBURSE_PAY_WITH_SALARY, id);
        }
        // 2. 可付金额 = 审批金额 - 冲借支金额；全额冲借支时不可再单独付款
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
        if (payableAmount.signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, DocumentBizTypeConstants.REIMBURSE, id);
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal paidAmount = nullToZero(reimburse.getPaidAmount());
        if (payAmount.compareTo(payableAmount.subtract(paidAmount)) > 0) {
            throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, payAmount, payableAmount.subtract(paidAmount));
        }
        // 3. 回写已付金额与状态
        BigDecimal newPaidAmount = paidAmount.add(payAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        int newStatus = newPaidAmount.compareTo(payableAmount) >= 0
                ? ReimburseStatusEnum.PAID.getStatus() : ReimburseStatusEnum.APPROVED.getStatus();
        int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getPaidAmount, newPaidAmount)
                .set(ErpFinReimburseDO::getStatus, newStatus)
                .set(ErpFinReimburseDO::getPaymentId, paymentId));
        if (updated == 0) {
            throw exception(PAYMENT_SOURCE_AMOUNT_CHANGED, DocumentBizTypeConstants.REIMBURSE, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reversePayment(Long id, BigDecimal amount, Long paymentId) {
        // 1. 行锁 + 金额校验
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, id);
        }
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal paidAmount = nullToZero(reimburse.getPaidAmount());
        BigDecimal newPaidAmount = paidAmount.subtract(payAmount)
                .max(BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 2. 回退已付；未付清时回到已审批
        Integer newStatus = newPaidAmount.compareTo(payableAmount) >= 0
                ? ReimburseStatusEnum.PAID.getStatus() : ReimburseStatusEnum.APPROVED.getStatus();
        // 付清金额归零后无条件清空 payment_id：多笔部分付款交错失败时避免残留失效付款单号。
        // 必须用 UpdateWrapper 显式 set：MyBatis-Plus 默认 NOT_NULL 策略下 updateById 会跳过 null 字段。
        LambdaUpdateWrapper<ErpFinReimburseDO> updateWrapper =
                new LambdaUpdateWrapper<ErpFinReimburseDO>()
                        .eq(ErpFinReimburseDO::getId, id)
                        .set(ErpFinReimburseDO::getPaidAmount, newPaidAmount)
                        .set(ErpFinReimburseDO::getStatus, newStatus);
        if (newPaidAmount.signum() == 0) {
            updateWrapper.set(ErpFinReimburseDO::getPaymentId, null);
        }
        reimburseMapper.update(null, updateWrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaidByPayroll(Long payrollId) {
        reimburseMapper.markPaidByPayroll(payrollId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revertPaidByPayroll(Long payrollId) {
        reimburseMapper.revertPaidByPayroll(payrollId);
    }

    // ========== 校验与构建 ==========

    private void validateReimburseFields(ReimburseSaveReqVO reqVO) {
        // 1. 申请人类型与存在性
        if (!ReimburseApplicantTypeEnum.isValid(reqVO.getApplicantType())) {
            throw exception(REIMBURSE_APPLICANT_TYPE_INVALID, reqVO.getApplicantType());
        }
        if (ReimburseApplicantTypeEnum.WORKER.getType().equals(reqVO.getApplicantType())) {
            workerService.validateWorkerExists(reqVO.getApplicantId());
        } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(reqVO.getApplicantType())) {
            teamService.validateTeamExists(reqVO.getApplicantId());
        } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(reqVO.getApplicantType())
                && adminUserService.getUser(reqVO.getApplicantId()) == null) {
            throw exception(REIMBURSE_APPLICANT_INVALID, reqVO.getApplicantType(), reqVO.getApplicantId());
        }
        // 2. 项目
        if (reqVO.getProjectId() != null) {
            projectService.validateProjectExists(reqVO.getProjectId());
        }
        // 3. 随工资发放：申请人必须是工人，且单头必须有项目（明细项目可空，工资归集回退单头项目）
        if (Boolean.TRUE.equals(reqVO.getPayWithSalary())) {
            if (!ReimburseApplicantTypeEnum.WORKER.getType().equals(reqVO.getApplicantType())) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_APPLICANT_INVALID);
            }
            if (reqVO.getProjectId() == null) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_PROJECT_REQUIRED);
            }
        }
    }

    private List<ErpFinReimburseItemDO> buildReimburseItems(List<ReimburseItemSaveReqVO> reqItems,
                                                                 Boolean payWithSalary) {
        if (CollUtil.isEmpty(reqItems)) {
            throw exception(REIMBURSE_ITEM_EMPTY);
        }
        boolean salary = Boolean.TRUE.equals(payWithSalary);
        // 批量加载工人 / 班组 / 成本科目 / 项目 / 机械，减少逐行查询
        Set<Long> workerIds = new LinkedHashSet<>();
        Set<Long> teamIds = new LinkedHashSet<>();
        Set<Long> costCodeIds = new LinkedHashSet<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        Set<Long> machineIds = new LinkedHashSet<>();
        for (ReimburseItemSaveReqVO reqItem : reqItems) {
            if (reqItem.getWorkerId() != null) {
                workerIds.add(reqItem.getWorkerId());
            }
            if (reqItem.getTeamId() != null) {
                teamIds.add(reqItem.getTeamId());
            }
            if (reqItem.getCostCodeId() != null && reqItem.getCostCodeId() != 0L) {
                costCodeIds.add(reqItem.getCostCodeId());
            }
            if (reqItem.getProjectId() != null) {
                projectIds.add(reqItem.getProjectId());
            }
            if (reqItem.getMachineId() != null) {
                machineIds.add(reqItem.getMachineId());
            }
        }
        Map<Long, ErpWorkerDO> workerMap = workerIds.isEmpty() ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = teamIds.isEmpty() ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Map<Long, ErpFinCostCodeDO> costCodeMap = costCodeIds.isEmpty() ? Collections.emptyMap()
                : convertMap(costCodeService.getCostCodeList(costCodeIds), ErpFinCostCodeDO::getId);
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Map<Long, ErpMachineDO> machineMap = machineIds.isEmpty() ? Collections.emptyMap()
                : convertMap(machineService.getMachineList(machineIds), ErpMachineDO::getId);
        // 逐条校验并构建
        return reqItems.stream().map(reqItem -> {
            // 金额与税额
            BigDecimal amount = scale(reqItem.getAmount());
            BigDecimal taxAmount = scale(reqItem.getTaxAmount());
            if (amount.signum() <= 0 || taxAmount.signum() < 0 || taxAmount.compareTo(amount) > 0) {
                throw exception(REIMBURSE_ITEM_AMOUNT_INVALID);
            }
            // 费用类型
            if (!ExpenseCategoryEnum.isValid(reqItem.getExpenseCategory())) {
                throw exception(REIMBURSE_EXPENSE_CATEGORY_INVALID, reqItem.getExpenseCategory());
            }
            // 工人车船杂费必须带工人
            if (ExpenseCategoryEnum.WORKER_TRAVEL.getCategory().equals(reqItem.getExpenseCategory())
                    && reqItem.getWorkerId() == null) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID);
            }
            // 随工资发放：明细必须有工人；项目可空，按单头项目归集
            if (salary && reqItem.getWorkerId() == null) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID);
            }
            // 关联对象存在性
            if (reqItem.getWorkerId() != null && !workerMap.containsKey(reqItem.getWorkerId())) {
                throw exception(WORKER_NOT_EXISTS);
            }
            if (reqItem.getTeamId() != null && !teamMap.containsKey(reqItem.getTeamId())) {
                throw exception(TEAM_NOT_EXISTS);
            }
            if (reqItem.getCostCodeId() != null && reqItem.getCostCodeId() != 0L
                    && !costCodeMap.containsKey(reqItem.getCostCodeId())) {
                throw exception(COST_CODE_NOT_EXISTS);
            }
            if (reqItem.getProjectId() != null && !projectMap.containsKey(reqItem.getProjectId())) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            // 关联机械：非空必须存在；油修报销命中租金含油/含修时执行防双计校验
            boolean fuelCategory = ExpenseCategoryEnum.MACHINE_FUEL.getCategory()
                    .equals(reqItem.getExpenseCategory());
            boolean repairCategory = ExpenseCategoryEnum.MACHINE_REPAIR.getCategory()
                    .equals(reqItem.getExpenseCategory());
            if (reqItem.getMachineId() != null) {
                ErpMachineDO machine = machineMap.get(reqItem.getMachineId());
                if (machine == null) {
                    throw exception(MACHINE_NOT_EXISTS);
                }
                boolean includedConflict = (fuelCategory && Boolean.TRUE.equals(machine.getFuelIncluded()))
                        || (repairCategory && Boolean.TRUE.equals(machine.getRepairIncluded()));
                if (includedConflict) {
                    String itemLabel = StrUtil.isNotBlank(reqItem.getDescription())
                            ? reqItem.getDescription() : "金额 " + amount.toPlainString();
                    if (!Boolean.TRUE.equals(reqItem.getAllowIncludedOverride())) {
                        throw exception(REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT,
                                itemLabel, machineLabel(machine), fuelCategory ? "含油" : "含修");
                    }
                    // 显式覆盖必须留原因，remark 落库作为覆盖原因
                    if (StrUtil.isBlank(reqItem.getRemark())) {
                        throw exception(REIMBURSE_MACHINE_OVERRIDE_REASON_REQUIRED, itemLabel);
                    }
                }
            }
            return ErpFinReimburseItemDO.builder()
                    .projectId(reqItem.getProjectId())
                    .costCodeId(reqItem.getCostCodeId() != null ? reqItem.getCostCodeId() : 0L)
                    .expenseCategory(reqItem.getExpenseCategory())
                    .amount(amount)
                    .taxAmount(taxAmount)
                    .invoiceNo(reqItem.getInvoiceNo())
                    .workerId(reqItem.getWorkerId())
                    .teamId(reqItem.getTeamId())
                    .machineId(reqItem.getMachineId())
                    .allowIncludedOverride(Boolean.TRUE.equals(reqItem.getAllowIncludedOverride()))
                    .description(reqItem.getDescription())
                    .remark(reqItem.getRemark())
                    .build();
        }).toList();
    }

    private void validatePayWithSalaryRules(String applicantType, boolean payWithSalary,
                                            Long projectId, List<ErpFinReimburseItemDO> items) {
        if (!payWithSalary) {
            return;
        }
        if (!ReimburseApplicantTypeEnum.WORKER.getType().equals(applicantType)) {
            throw exception(REIMBURSE_PAY_WITH_SALARY_APPLICANT_INVALID);
        }
        if (projectId == null) {
            throw exception(REIMBURSE_PAY_WITH_SALARY_PROJECT_REQUIRED);
        }
        for (ErpFinReimburseItemDO item : items) {
            if (item.getWorkerId() == null) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID);
            }
        }
    }

    private void saveReimburseItems(Long reimburseId, List<ErpFinReimburseItemDO> items) {
        for (ErpFinReimburseItemDO item : items) {
            item.setReimburseId(reimburseId);
            reimburseItemMapper.insert(item);
        }
    }

    /**
     * 报销单主子表整体提交时落库付款截图凭证，bizId 一律以单头为准。
     */
    private void saveReimburseAttachments(Long reimburseId,
                                          List<ReimburseAttachmentSaveReqVO> attachments) {
        if (CollUtil.isEmpty(attachments)) {
            return;
        }
        for (ReimburseAttachmentSaveReqVO reqVO : attachments) {
            ErpFinAttachmentDO attachment = BeanUtils.toBean(reqVO, ErpFinAttachmentDO.class);
            attachment.setBizId(reimburseId);
            attachment.setBizType(DocumentBizTypeConstants.REIMBURSE);
            attachmentMapper.insert(attachment);
        }
    }

    /**
     * 报销费用分类 → 项目成本类型映射。
     *
     * 机械油料/维修归 MACHINE，材料杂费归 MATERIAL，其余（车船、差旅、餐费、住宿、其他）归 EXPENSE。
     * 随工资发放的报销也只在审批时按本规则写一次成本，工资单确认不重复写 reimburseAmount。
     */
    static String resolveCostType(String expenseCategory) {
        if (ExpenseCategoryEnum.MACHINE_FUEL.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.MACHINE_REPAIR.getCategory().equals(expenseCategory)) {
            return CostTypeEnum.MACHINE.getCostType();
        }
        if (ExpenseCategoryEnum.MATERIAL_MISC.getCategory().equals(expenseCategory)) {
            return CostTypeEnum.MATERIAL.getCostType();
        }
        return CostTypeEnum.EXPENSE.getCostType();
    }

    /**
     * 审批时重新校验油修防双计冲突：以落库的 allowIncludedOverride 为准，且必须保留覆盖原因。
     */
    private void validateMachineIncludedConflicts(List<ErpFinReimburseItemDO> items) {
        Set<Long> machineIds = items.stream()
                .map(ErpFinReimburseItemDO::getMachineId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        if (machineIds.isEmpty()) {
            return;
        }
        Map<Long, ErpMachineDO> machineMap = convertMap(
                machineService.getMachineList(machineIds), ErpMachineDO::getId);
        for (ErpFinReimburseItemDO item : items) {
            if (item.getMachineId() == null) {
                continue;
            }
            ErpMachineDO machine = machineMap.get(item.getMachineId());
            if (machine == null) {
                throw exception(MACHINE_NOT_EXISTS);
            }
            boolean fuelCategory = ExpenseCategoryEnum.MACHINE_FUEL.getCategory()
                    .equals(item.getExpenseCategory());
            boolean repairCategory = ExpenseCategoryEnum.MACHINE_REPAIR.getCategory()
                    .equals(item.getExpenseCategory());
            boolean includedConflict = (fuelCategory && Boolean.TRUE.equals(machine.getFuelIncluded()))
                    || (repairCategory && Boolean.TRUE.equals(machine.getRepairIncluded()));
            if (!includedConflict) {
                continue;
            }
            String itemLabel = StrUtil.isNotBlank(item.getDescription())
                    ? item.getDescription() : "金额 " + nullToZero(item.getAmount()).toPlainString();
            if (!Boolean.TRUE.equals(item.getAllowIncludedOverride())) {
                throw exception(REIMBURSE_MACHINE_COST_INCLUDED_CONFLICT,
                        itemLabel, machineLabel(machine), fuelCategory ? "含油" : "含修");
            }
            if (StrUtil.isBlank(item.getRemark())) {
                throw exception(REIMBURSE_MACHINE_OVERRIDE_REASON_REQUIRED, itemLabel);
            }
        }
    }

    /**
     * 机械名称展示：优先名称，其次编号，最后主键，确保错误提示不出现空值。
     */
    private static String machineLabel(ErpMachineDO machine) {
        if (StrUtil.isNotBlank(machine.getName())) {
            return machine.getName();
        }
        if (StrUtil.isNotBlank(machine.getNo())) {
            return machine.getNo();
        }
        return String.valueOf(machine.getId());
    }

    private static BigDecimal sumAmount(List<ErpFinReimburseItemDO> items) {
        return items.stream()
                .map(item -> nullToZero(item.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal requirePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw exception(PAYMENT_ITEM_AMOUNT_INVALID);
        }
        return amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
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

    // ========== 响应转换 ==========

    private List<ReimburseRespVO> buildReimburseRespVOList(List<ErpFinReimburseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinReimburseDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> workerIds = convertSet(list, reimburse ->
                ReimburseApplicantTypeEnum.WORKER.getType().equals(reimburse.getApplicantType())
                        ? reimburse.getApplicantId() : null);
        Map<Long, ErpWorkerDO> workerMap = CollUtil.isEmpty(workerIds) ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Set<Long> teamIds = convertSet(list, reimburse ->
                ReimburseApplicantTypeEnum.TEAM.getType().equals(reimburse.getApplicantType())
                        ? reimburse.getApplicantId() : null);
        Map<Long, ErpTeamDO> teamMap = CollUtil.isEmpty(teamIds) ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Set<Long> employeeIds = convertSet(list, reimburse ->
                ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(reimburse.getApplicantType())
                        ? reimburse.getApplicantId() : null);
        Map<Long, AdminUserDO> employeeMap = CollUtil.isEmpty(employeeIds) ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
        return BeanUtils.toBean(list, ReimburseRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(vo.getApplicantType())) {
                ErpWorkerDO worker = workerMap.get(vo.getApplicantId());
                if (worker != null) {
                    vo.setApplicantName(worker.getName());
                }
            } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(vo.getApplicantType())) {
                ErpTeamDO team = teamMap.get(vo.getApplicantId());
                if (team != null) {
                    vo.setApplicantName(team.getName());
                }
            } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(vo.getApplicantType())) {
                AdminUserDO employee = employeeMap.get(vo.getApplicantId());
                if (employee != null) {
                    vo.setApplicantName(employee.getNickname());
                }
            }
        });
    }

    private List<ReimburseItemRespVO> buildReimburseItemRespVOList(List<ErpFinReimburseItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(items, ErpFinReimburseItemDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpFinCostCodeDO> costCodeMap = convertMap(
                costCodeService.getCostCodeList(convertSet(items, ErpFinReimburseItemDO::getCostCodeId)),
                ErpFinCostCodeDO::getId);
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(convertSet(items, ErpFinReimburseItemDO::getWorkerId)),
                ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = convertMap(
                teamService.getTeamList(convertSet(items, ErpFinReimburseItemDO::getTeamId)),
                ErpTeamDO::getId);
        Map<Long, ErpMachineDO> machineMap = convertMap(
                machineService.getMachineList(convertSet(items, ErpFinReimburseItemDO::getMachineId)),
                ErpMachineDO::getId);
        return BeanUtils.toBean(items, ReimburseItemRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpFinCostCodeDO costCode = costCodeMap.get(vo.getCostCodeId());
            if (costCode != null) {
                vo.setCostCodeName(costCode.getName());
            }
            ErpWorkerDO worker = workerMap.get(vo.getWorkerId());
            if (worker != null) {
                vo.setWorkerName(worker.getName());
            }
            ErpTeamDO team = teamMap.get(vo.getTeamId());
            if (team != null) {
                vo.setTeamName(team.getName());
            }
            ErpMachineDO machine = machineMap.get(vo.getMachineId());
            if (machine != null) {
                vo.setMachineName(machine.getName());
            }
        });
    }

}
