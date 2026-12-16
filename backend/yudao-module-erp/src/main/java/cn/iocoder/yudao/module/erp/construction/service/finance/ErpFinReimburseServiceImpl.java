package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseBatchApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseTreeRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.LoanOffsetBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentMethodEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimbursePayChannelEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
 * erp 报销 Service 实现类
 */
@Service
@Validated
public class ErpFinReimburseServiceImpl implements ErpFinReimburseService {

    private static final int AMOUNT_SCALE = 6;
    private static final int ATTACHMENT_FILE_NAME_MAX_LEN = 255;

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
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Resource
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpPayrollMapper payrollMapper;
    @Resource
    private ErpSupplierMapper supplierMapper;
    @Resource
    @Lazy
    private ErpFinPaymentService paymentService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReimburse(ReimburseSaveReqVO createReqVO) {
        // 1. 归一化快捷报销字段并校验申请人/项目/明细
        normalizeQuickFields(createReqVO);
        validateReimburseFields(createReqVO);
        List<ErpFinReimburseItemDO> items = resolveReimburseItems(createReqVO);
        validateMachineIncludedConflicts(items);
        validatePayWithSalaryRules(createReqVO.getApplicantType(),
                Boolean.TRUE.equals(createReqVO.getPayWithSalary()),
                createReqVO.getProjectId(), items);
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(REIMBURSE_TOTAL_AMOUNT_INVALID);
        }
        // 1.1 2A 口径：零星采购报销直接走报销材料成本，不再关联采购入库单
        createReqVO.setPurchaseInIds(Collections.emptyList());
        // 2. 插入单头（草稿）
        ErpFinReimburseDO reimburse = BeanUtils.toBean(createReqVO, ErpFinReimburseDO.class);
        reimburse.setNo(noRedisDAO.generate(ErpNoRedisDAO.REIMBURSE_NO_PREFIX));
        reimburse.setPayWithSalary(Boolean.TRUE.equals(createReqVO.getPayWithSalary()));
        reimburse.setTotalAmount(totalAmount);
        reimburse.setAmount(totalAmount);
        reimburse.setApprovedAmount(zero());
        reimburse.setLoanOffsetAmount(scale(createReqVO.getLoanOffsetAmount()));
        reimburse.setPaidAmount(zero());
        reimburse.setStatus(ReimburseStatusEnum.DRAFT.getStatus());
        applyQuickFields(reimburse, createReqVO);
        reimburseMapper.insert(reimburse);
        // 3. 插入明细与付款截图凭证
        saveReimburseItems(reimburse.getId(), items);
        saveReimburseAttachments(reimburse.getId(), proofAttachments(createReqVO));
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
        // 2. 归一化并校验字段、重建明细
        normalizeQuickFields(updateReqVO);
        validateReimburseFields(updateReqVO);
        List<ErpFinReimburseItemDO> items = resolveReimburseItems(updateReqVO);
        validateMachineIncludedConflicts(items);
        validatePayWithSalaryRules(updateReqVO.getApplicantType(),
                Boolean.TRUE.equals(updateReqVO.getPayWithSalary()),
                updateReqVO.getProjectId(), items);
        BigDecimal totalAmount = sumAmount(items);
        if (totalAmount.signum() <= 0) {
            throw exception(REIMBURSE_TOTAL_AMOUNT_INVALID);
        }
        // 2.1 2A 口径：不再关联采购入库单；保存草稿时清空已有历史关联
        updateReqVO.setPurchaseInIds(Collections.emptyList());
        // 3. 带状态条件更新单头，抢占草稿
        ErpFinReimburseDO updateObj = new ErpFinReimburseDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setApplicantType(updateReqVO.getApplicantType());
        updateObj.setApplicantId(updateReqVO.getApplicantId());
        updateObj.setReimburseDate(updateReqVO.getReimburseDate());
        updateObj.setPayWithSalary(Boolean.TRUE.equals(updateReqVO.getPayWithSalary()));
        updateObj.setTotalAmount(totalAmount);
        updateObj.setAmount(totalAmount);
        updateObj.setLoanOffsetAmount(scale(updateReqVO.getLoanOffsetAmount()));
        updateObj.setRemark(updateReqVO.getRemark());
        applyQuickFields(updateObj, updateReqVO);
        LambdaUpdateWrapper<ErpFinReimburseDO> updateWrapper = new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, updateReqVO.getId())
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus())
                // 可清空字段仅在实体对应字段为 null 时显式置 NULL，避免 PostgreSQL 报 multiple assignments to same column
                .set(updateObj.getProjectId() == null, ErpFinReimburseDO::getProjectId, null)
                .set(updateObj.getClaimantId() == null, ErpFinReimburseDO::getClaimantId, null)
                .set(updateObj.getSummary() == null, ErpFinReimburseDO::getSummary, null)
                .set(updateObj.getOriginalPayChannel() == null, ErpFinReimburseDO::getOriginalPayChannel, null)
                .set(updateObj.getRemark() == null, ErpFinReimburseDO::getRemark, null)
                .set(updateReqVO.getProofImages() != null && updateObj.getProofImages() == null,
                        ErpFinReimburseDO::getProofImages, null);
        int updated = reimburseMapper.update(updateObj, updateWrapper);
        if (updated == 0) {
            throw exception(REIMBURSE_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 4. 整体替换明细
        reimburseItemMapper.deleteByReimburseId(updateReqVO.getId());
        saveReimburseItems(updateReqVO.getId(), items);
        // 4.1 附件：显式传入附件或截图时整体替换，未传（null）保持原附件不被误删
        if (updateReqVO.getAttachments() != null || updateReqVO.getProofImages() != null) {
            attachmentMapper.deleteByBiz(DocumentBizTypeConstants.REIMBURSE, updateReqVO.getId());
            saveReimburseAttachments(updateReqVO.getId(), proofAttachments(updateReqVO));
        }
        // 4.2 2A 口径：清理历史采购入库关联
        reimbursePurchaseInMapper.deleteByReimburseId(updateReqVO.getId());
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
        // 3. 逻辑删除明细、附件与采购入库关联
        reimburseItemMapper.deleteByReimburseId(id);
        attachmentMapper.deleteByBiz(DocumentBizTypeConstants.REIMBURSE, id);
        reimbursePurchaseInMapper.deleteByReimburseId(id);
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
    public List<ReimburseTreeRespVO> getReimburseTree(ReimburseTreeReqVO reqVO) {
        List<ErpProjectDO> simpleProjects = projectService.getProjectSimpleList();
        boolean hasFilter = reqVO != null && (reqVO.getStatus() != null
                || StrUtil.isNotBlank(reqVO.getExpenseCategory())
                || (reqVO.getExpenseDate() != null && reqVO.getExpenseDate().length > 0));
        List<ErpFinReimburseDO> rows = hasFilter
                ? reimburseMapper.selectListForTree(reqVO)
                : reimburseMapper.selectListForTree();

        // 1. 关联档案以 type + id 为准，始终读取当前档案姓名；落库姓名只作自由输入或档案失联兜底
        ClaimantLookup claimantLookup = loadClaimantLookup(rows);

        // 2. 预置项目一级节点，保证新建/筛选时所有启用项目均可见
        Map<Long, String> projectNameMap = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(simpleProjects)) {
            for (ErpProjectDO project : simpleProjects) {
                if (project.getId() != null) {
                    projectNameMap.put(project.getId(), project.getName());
                }
            }
        }
        Set<Long> missingProjectIds = convertSet(rows, row ->
                row.getProjectId() != null && !projectNameMap.containsKey(row.getProjectId())
                        ? row.getProjectId() : null);
        if (CollUtil.isNotEmpty(missingProjectIds)) {
            for (ErpProjectDO project : projectService.getProjectList(missingProjectIds)) {
                if (project.getId() != null) {
                    projectNameMap.put(project.getId(), project.getName());
                }
            }
        }

        Map<Long, Map<ClaimantKey, ClaimantAgg>> projectClaimants = new LinkedHashMap<>();
        for (Long projectId : projectNameMap.keySet()) {
            projectClaimants.put(projectId, new LinkedHashMap<>());
        }
        Map<ClaimantKey, ClaimantAgg> unassignedClaimants = new LinkedHashMap<>();

        for (ErpFinReimburseDO row : rows) {
            ClaimantRef claimant = toClaimantRef(row);
            String claimantName = resolveClaimantDisplayName(claimant, claimantLookup, "未命名");
            BigDecimal rowAmount = row.getAmount() != null ? scale(row.getAmount()) : scale(row.getTotalAmount());
            Map<ClaimantKey, ClaimantAgg> targetMap = row.getProjectId() == null
                    ? unassignedClaimants
                    : projectClaimants.computeIfAbsent(row.getProjectId(), key -> new LinkedHashMap<>());
            ClaimantKey key = ClaimantKey.of(claimant, claimantName);
            ClaimantAgg agg = targetMap.computeIfAbsent(key,
                    ignored -> new ClaimantAgg(claimant.type(), claimant.id(), claimantName));
            agg.count += 1;
            agg.totalAmount = agg.totalAmount.add(rowAmount);
        }

        List<ReimburseTreeRespVO> result = new ArrayList<>();
        for (Map.Entry<Long, Map<ClaimantKey, ClaimantAgg>> entry : projectClaimants.entrySet()) {
            Long projectId = entry.getKey();
            String projectName = projectNameMap.getOrDefault(projectId, "#" + projectId);
            result.add(buildTreeProjectNode(projectId, projectName, false, entry.getValue()));
        }
        if (!unassignedClaimants.isEmpty()) {
            result.add(buildTreeProjectNode(null, "公司公共费用", true, unassignedClaimants));
        }
        return result;
    }

    private static ReimburseTreeRespVO buildTreeProjectNode(Long projectId, String projectName,
                                                              boolean unassignedProject,
                                                              Map<ClaimantKey, ClaimantAgg> claimants) {
        long count = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<ReimburseTreeRespVO.ClaimantNode> children = new ArrayList<>(claimants.size());
        for (ClaimantAgg agg : claimants.values()) {
            count += agg.count;
            totalAmount = totalAmount.add(agg.totalAmount);
            children.add(ReimburseTreeRespVO.ClaimantNode.builder()
                    .claimantType(agg.claimantType)
                    .claimantId(agg.claimantId)
                    .claimantName(agg.claimantName)
                    .count(agg.count)
                    .totalAmount(agg.totalAmount.setScale(2, RoundingMode.HALF_UP))
                    .build());
        }
        return ReimburseTreeRespVO.builder()
                .projectId(projectId)
                .projectName(projectName)
                .unassignedProject(unassignedProject)
                .count(count)
                .totalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP))
                .children(children)
                .build();
    }

    private static ClaimantRef toClaimantRef(ErpFinReimburseDO row) {
        String type = StrUtil.blankToDefault(row.getClaimantType(), row.getApplicantType());
        type = StrUtil.isBlank(type) ? ReimburseApplicantTypeEnum.OTHER.getType()
                : type.trim().toUpperCase();
        Long id = row.getClaimantId() != null ? row.getClaimantId() : row.getApplicantId();
        if (id != null && id <= 0) {
            id = null;
        }
        boolean archiveReference = ReimburseApplicantTypeEnum.WORKER.getType().equals(type)
                || ReimburseApplicantTypeEnum.TEAM.getType().equals(type)
                || ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(type);
        if (!archiveReference) {
            id = null;
        }
        return new ClaimantRef(type, id, StrUtil.trimToNull(row.getClaimantName()));
    }

    private ClaimantLookup loadClaimantLookup(Collection<ErpFinReimburseDO> rows) {
        Set<Long> workerIds = new LinkedHashSet<>();
        Set<Long> teamIds = new LinkedHashSet<>();
        Set<Long> employeeIds = new LinkedHashSet<>();
        for (ErpFinReimburseDO row : rows) {
            ClaimantRef claimant = toClaimantRef(row);
            if (claimant.id() == null) {
                continue;
            }
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimant.type())) {
                workerIds.add(claimant.id());
            } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimant.type())) {
                teamIds.add(claimant.id());
            } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimant.type())) {
                employeeIds.add(claimant.id());
            }
        }
        List<ErpWorkerDO> workers = workerIds.isEmpty() ? Collections.emptyList()
                : workerService.getWorkerList(workerIds);
        List<ErpTeamDO> teams = teamIds.isEmpty() ? Collections.emptyList()
                : teamService.getTeamList(teamIds);
        List<AdminUserDO> employees = employeeIds.isEmpty() ? Collections.emptyList()
                : adminUserService.getUserList(employeeIds);
        return new ClaimantLookup(
                workers == null ? Collections.emptyMap() : convertMap(workers, ErpWorkerDO::getId),
                teams == null ? Collections.emptyMap() : convertMap(teams, ErpTeamDO::getId),
                employees == null ? Collections.emptyMap() : convertMap(employees, AdminUserDO::getId));
    }

    private static String resolveClaimantDisplayName(ClaimantRef claimant, ClaimantLookup lookup,
                                                     String emptyName) {
        String archiveName = null;
        if (claimant.id() != null) {
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimant.type())) {
                ErpWorkerDO worker = lookup.workers().get(claimant.id());
                archiveName = worker != null ? worker.getName() : null;
            } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimant.type())) {
                ErpTeamDO team = lookup.teams().get(claimant.id());
                archiveName = team != null ? team.getName() : null;
            } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimant.type())) {
                AdminUserDO employee = lookup.employees().get(claimant.id());
                archiveName = employee != null ? employee.getNickname() : null;
            }
        }
        if (StrUtil.isNotBlank(archiveName)) {
            return archiveName.trim();
        }
        if (StrUtil.isNotBlank(claimant.fallbackName())) {
            return claimant.fallbackName();
        }
        return emptyName;
    }

    private static final class ClaimantAgg {
        private final String claimantType;
        private final Long claimantId;
        private final String claimantName;
        private long count = 0;
        private BigDecimal totalAmount = BigDecimal.ZERO;

        private ClaimantAgg(String claimantType, Long claimantId, String claimantName) {
            this.claimantType = claimantType;
            this.claimantId = claimantId;
            this.claimantName = claimantName;
        }
    }

    private record ClaimantRef(String type, Long id, String fallbackName) {
    }

    private record ClaimantKey(String type, Long id, String freeTextName) {

        private static ClaimantKey of(ClaimantRef claimant, String displayName) {
            if (claimant.id() != null) {
                return new ClaimantKey(claimant.type(), claimant.id(), null);
            }
            return new ClaimantKey(claimant.type(), null, displayName);
        }
    }

    private record ClaimantLookup(Map<Long, ErpWorkerDO> workers,
                                  Map<Long, ErpTeamDO> teams,
                                  Map<Long, AdminUserDO> employees) {
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveReimburse(ReimburseApproveReqVO approveReqVO) {
        lockPayWithSalary();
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
        // 审批时重新校验含油/含修冲突：以落库的覆盖标记与原因备注为准
        validateMachineIncludedConflicts(items);
        // 2.2 关联采购入库单：审批时复核可核销余额；已关联采购垫付的报销严禁再写项目成本
        List<ErpFinReimbursePurchaseInDO> purchaseLinks =
                reimbursePurchaseInMapper.selectListByReimburseId(approveReqVO.getId());
        if (CollUtil.isNotEmpty(purchaseLinks)) {
            validatePurchaseInLinkAvailability(purchaseLinks, approvedAmount, reimburse.getId());
        }
        boolean payWithSalary = Boolean.TRUE.equals(reimburse.getPayWithSalary());
        validatePayWithSalaryRules(reimburse.getApplicantType(), payWithSalary,
                reimburse.getProjectId(), items);
        if (payWithSalary) {
            validatePayWithSalaryPayrollWindow(reimburse, items);
        }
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
        // 4. 冲借支（FIFO，行锁在借支 Service 内）
        if (loanOffsetAmount.signum() > 0) {
            finLoanService.offsetLoans(reimburse.getApplicantId(),
                    LoanOffsetBizTypeEnum.REIMBURSE.getBizType(), reimburse.getId(),
                    loanOffsetAmount, reimburse.getReimburseDate());
        }
        // 5. 全额冲借支时审批即结清：此时才写采购应付回写/项目成本，避免审批阶段提前记账。
        if (Objects.equals(targetStatus, ReimburseStatusEnum.PAID.getStatus())) {
            reimburse.setStatus(targetStatus);
            reimburse.setApprovedAmount(approvedAmount);
            reimburse.setLoanOffsetAmount(loanOffsetAmount);
            settleOnPaid(reimburse, ReimburseSettlementModeEnum.LOAN_OFFSET.name());
        }
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, reimburse.getId(), "APPROVE",
                ReimburseStatusEnum.DRAFT.getStatus(), targetStatus,
                null, approveReqVO.getComment(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchApproveReimburse(ReimburseBatchApproveReqVO batchApproveReqVO) {
        if (CollUtil.isEmpty(batchApproveReqVO.getIds())) {
            throw exception(REIMBURSE_BATCH_APPROVE_EMPTY);
        }
        // 先逐条校验状态，再审批；任一条失败由外层事务整体回滚
        for (Long id : new LinkedHashSet<>(batchApproveReqVO.getIds())) {
            ErpFinReimburseDO reimburse = validateReimburseExists(id);
            if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
                throw exception(REIMBURSE_BATCH_APPROVE_STATUS, reimburse.getNo());
            }
            ReimburseApproveReqVO approveReqVO = new ReimburseApproveReqVO();
            approveReqVO.setId(id);
            approveReqVO.setApprovedAmount(nullToZero(reimburse.getTotalAmount()));
            // 批量审批按申请全额通过时必须保留草稿中的冲借支金额，否则会多计现金应付。
            approveReqVO.setLoanOffsetAmount(reimburse.getLoanOffsetAmount());
            approveReqVO.setComment("批量审批");
            approveReimburse(approveReqVO);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnReimburse(Long id) {
        // 1. 行锁校验，仅已审批且未进入工资单、未付款/无待确认付款可退回草稿
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        if (reimburse.getPayrollId() != null) {
            throw exception(REIMBURSE_VOID_FAIL_PAYROLL, id);
        }
        if (nullToZero(reimburse.getPaidAmount()).signum() > 0 || reimburse.getPaymentId() != null
                || hasPendingPayment(id)) {
            throw exception(REIMBURSE_VOID_FAIL_PAID, id);
        }
        // 2. 反冲审批时产生的借支冲销等副作用
        revertSettlementEffects(reimburse);
        // 3. 回退为草稿，保留明细与采购入库关联供继续编辑
        int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus())
                .set(ErpFinReimburseDO::getApprovedAmount, BigDecimal.ZERO)
                .set(ErpFinReimburseDO::getSettledTime, null)
                .set(ErpFinReimburseDO::getSettlementMode, null));
        if (updated == 0) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, id, "RETURN",
                ReimburseStatusEnum.APPROVED.getStatus(), ReimburseStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    private boolean hasPendingPayment(Long reimburseId) {
        if (paymentItemMapper == null || paymentMapper == null) {
            return false;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(
                DocumentBizTypeConstants.REIMBURSE, reimburseId);
        if (CollUtil.isEmpty(items)) {
            return false;
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        if (CollUtil.isEmpty(paymentIds)) {
            return false;
        }
        return paymentMapper.selectBatchIds(paymentIds).stream()
                .anyMatch(payment -> !Objects.equals(payment.getStatus(), PaymentStatusEnum.VOIDED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidReimburse(Long id) {
        // 1. 行锁校验，避免与部分付款/工资付款并发
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        if (Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.VOIDED.getStatus())) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        if (reimburse.getPayrollId() != null) {
            throw exception(REIMBURSE_VOID_FAIL_PAYROLL, id);
        }
        // 2. 草稿直接作废，释放采购垫付关联（未核销，无资金/成本影响）
        if (Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
            int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                    .eq(ErpFinReimburseDO::getId, id)
                    .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus())
                    .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.VOIDED.getStatus()));
            if (updated == 0) {
                throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
            }
            reimbursePurchaseInMapper.deleteByReimburseId(id);
            documentEventService.record(DocumentBizTypeConstants.REIMBURSE, id, "VOID",
                    ReimburseStatusEnum.DRAFT.getStatus(), ReimburseStatusEnum.VOIDED.getStatus(),
                    null, null, null);
            return;
        }
        // 3. 允许：已审批未付款；或已付款/已核销且付款明细可回滚
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        if (nullToZero(reimburse.getPaidAmount()).signum() > 0 || reimburse.getPaymentId() != null) {
            if (!reversePaymentItems(reimburse, "报销作废")) {
                throw exception(REIMBURSE_VOID_FAIL_PAID, id);
            }
            if (nullToZero(validateReimburseExists(id).getPaidAmount()).signum() > 0) {
                throw exception(REIMBURSE_VOID_FAIL_PAID, id);
            }
        }
        // 4. 反冲借支冲销；采购应付只在确实核销过时回退，避免“审批阶段作废”误扣其他付款。
        ErpFinReimburseDO latest = validateReimburseExists(id);
        revertSettlementEffects(latest);
        // 5. 带状态条件更新
        int updated = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                        ReimburseStatusEnum.PAID.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.VOIDED.getStatus())
                .set(ErpFinReimburseDO::getSettledTime, null)
                .set(ErpFinReimburseDO::getSettlementMode, null));
        if (updated == 0) {
            throw exception(REIMBURSE_VOID_FAIL_STATUS, id);
        }
        // 作废后释放采购关联；取消核销改回草稿时仍保留关联供重新核销。
        reimbursePurchaseInMapper.deleteByReimburseId(id);
        // 6. 记录单据事件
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
        attachment.setFileName(normalizeAttachmentFileName(attachment.getFileName(), attachment.getFileUrl()));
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
    public List<ErpFinReimburseDO> getApprovedSalaryReimburseList(LocalDate endDate,
                                                                        Long projectId, Long teamId) {
        List<ErpFinReimburseDO> list = reimburseMapper.selectListApprovedPayWithSalary(
                endDate, projectId);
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
    public void lockPayWithSalary() {
        reimburseMapper.lockPayWithSalary();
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
        // 4. 付清即核销结清：关联采购回写或项目成本只在 PAID 时落账，普通付款与批量核销共用。
        if (Objects.equals(newStatus, ReimburseStatusEnum.PAID.getStatus())) {
            reimburse.setStatus(newStatus);
            reimburse.setPaidAmount(newPaidAmount);
            reimburse.setApprovedAmount(scale(reimburse.getApprovedAmount()));
            reimburse.setLoanOffsetAmount(scale(reimburse.getLoanOffsetAmount()));
            String settlementMode = nullToZero(reimburse.getLoanOffsetAmount()).signum() > 0
                    ? ReimburseSettlementModeEnum.MIXED.name()
                    : ReimburseSettlementModeEnum.ACCOUNT.name();
            settleOnPaid(reimburse, settlementMode);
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
        boolean revertSettlement = Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())
                && Objects.equals(newStatus, ReimburseStatusEnum.APPROVED.getStatus())
                && reimburse.getSettledTime() != null;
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
        if (revertSettlement) {
            updateWrapper.set(ErpFinReimburseDO::getSettledTime, null)
                    .set(ErpFinReimburseDO::getSettlementMode, null);
        }
        int updated = reimburseMapper.update(null, updateWrapper);
        if (updated == 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, id);
        }
        // 3. 从已报销退回待报销时，回退采购核销/项目成本；借支冲销仍保留在已审批态，等待重核销。
        if (revertSettlement) {
            revertPaidSettlement(reimburse);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaidByPayroll(Long payrollId) {
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectListByPayrollId(payrollId);
        reimburseMapper.markPaidByPayroll(payrollId);
        for (ErpFinReimburseDO reimburse : reimburses) {
            ErpFinReimburseDO latest = validateReimburseExists(reimburse.getId());
            if (!Objects.equals(latest.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
                continue;
            }
            String settlementMode = nullToZero(latest.getLoanOffsetAmount()).signum() > 0
                    ? ReimburseSettlementModeEnum.MIXED.name()
                    : ReimburseSettlementModeEnum.ACCOUNT.name();
            settleOnPaid(latest, settlementMode);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revertPaidByPayroll(Long payrollId) {
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectListByPayrollId(payrollId);
        for (ErpFinReimburseDO reimburse : reimburses) {
            if (Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())
                    && reimburse.getSettledTime() != null) {
                revertPaidSettlement(reimburse);
                reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                        .eq(ErpFinReimburseDO::getId, reimburse.getId())
                        .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.PAID.getStatus())
                        .set(ErpFinReimburseDO::getSettledTime, null)
                        .set(ErpFinReimburseDO::getSettlementMode, null));
            }
        }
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
            // 3A 口径：关联机械可选，零星机械维修/机械用油直接入机械成本；含油/含修冲突由
            // validateMachineIncludedConflicts 统一校验
            if (reqItem.getMachineId() != null && !machineMap.containsKey(reqItem.getMachineId())) {
                throw exception(MACHINE_NOT_EXISTS);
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
        Set<Long> teamIds = new LinkedHashSet<>();
        for (ErpFinReimburseItemDO item : items) {
            if (item.getWorkerId() == null) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_ITEM_INVALID);
            }
            Long itemProjectId = item.getProjectId() != null ? item.getProjectId() : projectId;
            if (!Objects.equals(itemProjectId, projectId)) {
                throw exception(REIMBURSE_PAY_WITH_SALARY_PROJECT_MISMATCH,
                        itemProjectId, projectId);
            }
            teamIds.add(item.getTeamId());
        }
        if (teamIds.size() > 1) {
            throw exception(REIMBURSE_PAY_WITH_SALARY_TEAM_MISMATCH);
        }
    }

    /**
     * 本月工资若已确认/发放且没有新的可用草稿，则随工资报销不能再审批进入该月，
     * 避免工资确认后产生永久无法付款的漏单。
     */
    private void validatePayWithSalaryPayrollWindow(ErpFinReimburseDO reimburse,
                                                     List<ErpFinReimburseItemDO> items) {
        Long projectId = reimburse.getProjectId();
        Long teamId = null;
        if (CollUtil.isNotEmpty(items)) {
            teamId = items.get(0).getTeamId();
        }
        String periodYm = YearMonth.from(reimburse.getReimburseDate()).toString();
        boolean hasDraft = false;
        boolean hasClosed = false;
        for (ErpPayrollDO payroll : payrollMapper.selectListByPeriod(periodYm)) {
            if (!payrollCoversSalaryReimburse(payroll, projectId, teamId)) {
                continue;
            }
            if (Objects.equals(payroll.getStatus(), PayrollStatusEnum.DRAFT.getStatus())) {
                hasDraft = true;
            } else if (Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())
                    || Objects.equals(payroll.getStatus(), PayrollStatusEnum.PAID.getStatus())) {
                hasClosed = true;
            }
        }
        if (hasClosed && !hasDraft) {
            throw exception(REIMBURSE_PAY_WITH_SALARY_PAYROLL_CLOSED, reimburse.getNo());
        }
    }

    private static boolean payrollCoversSalaryReimburse(ErpPayrollDO payroll,
                                                         Long projectId, Long teamId) {
        if (PayrollScopeTypeEnum.ALL.getType().equals(payroll.getScopeType())) {
            return true;
        }
        if (PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())) {
            return Objects.equals(payroll.getScopeId(), projectId);
        }
        if (PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType())) {
            return teamId != null && Objects.equals(payroll.getScopeId(), teamId);
        }
        return false;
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
            attachment.setFileName(normalizeAttachmentFileName(attachment.getFileName(), attachment.getFileUrl()));
            attachmentMapper.insert(attachment);
        }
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
            boolean fuelCategory = isMachineFuelCategory(item.getExpenseCategory());
            boolean repairCategory = isMachineRepairCategory(item.getExpenseCategory());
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

    private static boolean isMachineFuelCategory(String expenseCategory) {
        return ExpenseCategoryEnum.MACHINE_FUEL.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.FUEL.getCategory().equals(expenseCategory);
    }

    private static boolean isMachineRepairCategory(String expenseCategory) {
        return ExpenseCategoryEnum.MACHINE_REPAIR.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.REPAIR.getCategory().equals(expenseCategory);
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

    // ========== 快捷报销 / 采购垫付联动 / 批量核销 ==========

    /**
     * 流水账式快捷报销字段归一化：claimant* 与历史 applicant* 双向兼容。
     */
    private void normalizeQuickFields(ReimburseSaveReqVO reqVO) {
        String claimantType = StrUtil.blankToDefault(reqVO.getClaimantType(), reqVO.getApplicantType());
        claimantType = StrUtil.isBlank(claimantType) ? ReimburseApplicantTypeEnum.OTHER.getType()
                : claimantType.trim().toUpperCase();
        Long claimantId = reqVO.getClaimantId() != null ? reqVO.getClaimantId() : reqVO.getApplicantId();
        if (claimantId != null && claimantId <= 0) {
            claimantId = null;
        }
        reqVO.setClaimantType(claimantType);
        reqVO.setClaimantId(claimantId);
        reqVO.setApplicantType(claimantType);
        reqVO.setApplicantId(claimantId != null ? claimantId : 0L);
        reqVO.setClaimantName(resolveClaimantName(claimantType, claimantId, reqVO.getClaimantName()));
        // 日期：快捷报销的实际消费日期必填；历史主子表模式兼容缺省回填
        LocalDate today = LocalDate.now();
        boolean quickMode = CollUtil.isEmpty(reqVO.getItems());
        if (quickMode) {
            if (reqVO.getExpenseDate() == null) {
                throw exception(REIMBURSE_EXPENSE_DATE_REQUIRED);
            }
            if (StrUtil.isBlank(reqVO.getSummary())) {
                throw exception(REIMBURSE_SUMMARY_REQUIRED);
            }
            reqVO.setSummary(reqVO.getSummary().trim());
        } else if (reqVO.getExpenseDate() == null) {
            reqVO.setExpenseDate(reqVO.getReimburseDate() != null ? reqVO.getReimburseDate() : today);
        }
        if (reqVO.getReimburseDate() == null) {
            reqVO.setReimburseDate(today);
        }
        // 费用类别：快捷单默认「其他杂费」；历史主子表模式回退取首条明细类别
        if (StrUtil.isBlank(reqVO.getExpenseCategory())) {
            reqVO.setExpenseCategory(CollUtil.isNotEmpty(reqVO.getItems())
                    ? reqVO.getItems().get(0).getExpenseCategory()
                    : ExpenseCategoryEnum.OTHER.getCategory());
        }
        if (StrUtil.isNotBlank(reqVO.getExpenseCategory())) {
            reqVO.setExpenseCategory(reqVO.getExpenseCategory().trim().toUpperCase());
        }
        if (!ExpenseCategoryEnum.isValid(reqVO.getExpenseCategory())) {
            throw exception(REIMBURSE_EXPENSE_CATEGORY_INVALID, reqVO.getExpenseCategory());
        }
        // 原私下支付方式：可空；一旦填写必须合法
        if (StrUtil.isNotBlank(reqVO.getOriginalPayChannel())) {
            reqVO.setOriginalPayChannel(reqVO.getOriginalPayChannel().trim().toUpperCase());
            if (!ReimbursePayChannelEnum.isValid(reqVO.getOriginalPayChannel())) {
                throw exception(REIMBURSE_PAY_CHANNEL_INVALID, reqVO.getOriginalPayChannel());
            }
        } else {
            reqVO.setOriginalPayChannel(null);
        }
    }

    /**
     * 报销人姓名：自由输入优先；选择系统工人/班组/员工时必须与档案姓名一致，缺省时按编号回填。
     */
    private String resolveClaimantName(String claimantType, Long claimantId, String claimantName) {
        String trimmedName = StrUtil.trimToNull(claimantName);
        if (ReimburseApplicantTypeEnum.OTHER.getType().equals(claimantType)) {
            if (trimmedName != null) {
                return trimmedName;
            }
            throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, claimantId);
        }
        if (claimantId == null) {
            if (trimmedName != null) {
                return trimmedName;
            }
            throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, null);
        }
        if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimantType)) {
            ErpWorkerDO worker = workerService.validateWorkerExists(claimantId);
            return resolveAndValidateClaimantName(claimantType, claimantId,
                    worker != null ? worker.getName() : null, trimmedName);
        }
        if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimantType)) {
            ErpTeamDO team = teamService.validateTeamExists(claimantId);
            return resolveAndValidateClaimantName(claimantType, claimantId,
                    team != null ? team.getName() : null, trimmedName);
        }
        if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimantType)) {
            AdminUserDO user = adminUserService.getUser(claimantId);
            return resolveAndValidateClaimantName(claimantType, claimantId,
                    user != null ? user.getNickname() : null, trimmedName);
        }
        throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, claimantId);
    }

    /**
     * 校验输入的报销人姓名与所选档案姓名一致；输入为空时回填档案姓名。
     */
    private static String resolveAndValidateClaimantName(String claimantType, Long claimantId,
                                                          String archiveName, String inputName) {
        if (StrUtil.isBlank(archiveName)) {
            return inputName;
        }
        String normalizedArchiveName = archiveName.trim();
        if (inputName == null) {
            return normalizedArchiveName;
        }
        if (!StrUtil.equals(inputName, normalizedArchiveName)) {
            throw exception(REIMBURSE_CLAIMANT_NAME_MISMATCH,
                    inputName, claimantType, claimantId, normalizedArchiveName);
        }
        return inputName;
    }

    /**
     * 快捷报销单头字段回写；proofImages 为 null 时保持原值不动。
     */
    private void applyQuickFields(ErpFinReimburseDO target, ReimburseSaveReqVO reqVO) {
        target.setExpenseDate(reqVO.getExpenseDate());
        target.setClaimantType(reqVO.getClaimantType());
        target.setClaimantId(reqVO.getClaimantId());
        target.setClaimantName(reqVO.getClaimantName());
        target.setExpenseCategory(reqVO.getExpenseCategory());
        target.setSummary(reqVO.getSummary());
        target.setOriginalPayChannel(reqVO.getOriginalPayChannel());
        if (reqVO.getProofImages() != null) {
            target.setProofImages(CollUtil.isEmpty(reqVO.getProofImages())
                    ? null : JSONUtil.toJsonStr(reqVO.getProofImages()));
        }
    }

    /**
     * 明细解析：主子表模式直接用 items；快捷单按 amount 生成单条明细。
     */
    private List<ErpFinReimburseItemDO> resolveReimburseItems(ReimburseSaveReqVO reqVO) {
        if (CollUtil.isNotEmpty(reqVO.getItems())) {
            return buildReimburseItems(reqVO.getItems(), reqVO.getPayWithSalary());
        }
        if (reqVO.getAmount() == null || reqVO.getAmount().signum() <= 0) {
            throw exception(REIMBURSE_ITEM_EMPTY);
        }
        if (!ExpenseCategoryEnum.isValid(reqVO.getExpenseCategory())) {
            throw exception(REIMBURSE_EXPENSE_CATEGORY_INVALID, reqVO.getExpenseCategory());
        }
        Long workerId = ReimburseApplicantTypeEnum.WORKER.getType().equals(reqVO.getClaimantType())
                ? reqVO.getClaimantId() : null;
        return List.of(ErpFinReimburseItemDO.builder()
                .projectId(reqVO.getProjectId())
                .costCodeId(0L)
                .expenseCategory(reqVO.getExpenseCategory())
                .amount(scale(reqVO.getAmount()))
                .taxAmount(zero())
                .workerId(workerId)
                .machineId(reqVO.getMachineId())
                .allowIncludedOverride(Boolean.TRUE.equals(reqVO.getAllowIncludedOverride()))
                .description(reqVO.getSummary())
                .remark(StrUtil.trimToNull(reqVO.getRemark()))
                .build());
    }

    /**
     * 关联采购入库的报销必须整单为采购垫付，否则未关联部分会被误当作采购核销而跳过项目成本。
     */
    private void validatePurchaseInLinkCategory(boolean hasPurchaseLinks,
                                                List<ErpFinReimburseItemDO> items) {
        if (!hasPurchaseLinks) {
            return;
        }
        boolean allPurchaseAdvance = items.stream().allMatch(item ->
                ExpenseCategoryEnum.PURCHASE_ADVANCE.getCategory().equals(item.getExpenseCategory()));
        if (!allPurchaseAdvance) {
            throw exception(REIMBURSE_PURCHASE_LINK_CATEGORY_INVALID);
        }
    }

    /**
     * 采购垫付关联：按所选入库单顺序分配本次报销金额，必须恰好分配完；
     * 单张入库单可核销额 = 含税总额 - 已付/已核销金额。
     */
    private List<PurchaseInLinkDraft> resolvePurchaseInLinks(List<Long> purchaseInIds, BigDecimal totalAmount) {
        if (CollUtil.isEmpty(purchaseInIds)) {
            return Collections.emptyList();
        }
        List<Long> distinctIds = purchaseInIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (distinctIds.isEmpty()) {
            return Collections.emptyList();
        }
        BigDecimal remainingToAllocate = scale(totalAmount);
        List<PurchaseInLinkDraft> links = new ArrayList<>(distinctIds.size());
        for (Long purchaseInId : distinctIds) {
            ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(purchaseInId);
            if (purchaseIn == null
                    || !Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
                throw exception(REIMBURSE_PURCHASE_IN_INVALID, purchaseInId);
            }
            BigDecimal available = scale(purchaseIn.getTotalPrice())
                    .subtract(scale(purchaseIn.getPaymentPrice()));
            if (available.signum() <= 0) {
                throw exception(REIMBURSE_PURCHASE_IN_AMOUNT_INVALID,
                        remainingToAllocate.toPlainString(), zero().toPlainString());
            }
            BigDecimal allocated = remainingToAllocate.min(available);
            links.add(new PurchaseInLinkDraft(purchaseIn, allocated));
            remainingToAllocate = remainingToAllocate.subtract(allocated);
            if (remainingToAllocate.signum() <= 0) {
                break;
            }
        }
        if (remainingToAllocate.signum() > 0) {
            BigDecimal availableTotal = scale(totalAmount).subtract(remainingToAllocate);
            throw exception(REIMBURSE_PURCHASE_IN_AMOUNT_INVALID,
                    scale(totalAmount).toPlainString(), availableTotal.toPlainString());
        }
        return links;
    }

    private void savePurchaseInLinks(Long reimburseId, List<PurchaseInLinkDraft> links) {
        if (CollUtil.isEmpty(links)) {
            return;
        }
        for (PurchaseInLinkDraft link : links) {
            reimbursePurchaseInMapper.insert(ErpFinReimbursePurchaseInDO.builder()
                    .reimburseId(reimburseId)
                    .purchaseInId(link.purchaseIn().getId())
                    .amount(link.amount())
                    .build());
        }
    }

    /**
     * 付款截图 URL 列表转附件记录；与 attachments 显式附件合并。
     */
    private List<ReimburseAttachmentSaveReqVO> proofAttachments(ReimburseSaveReqVO reqVO) {
        List<ReimburseAttachmentSaveReqVO> result = new ArrayList<>();
        if (reqVO.getAttachments() != null) {
            result.addAll(reqVO.getAttachments());
        }
        if (reqVO.getProofImages() != null) {
            for (String url : reqVO.getProofImages()) {
                if (StrUtil.isBlank(url)) {
                    continue;
                }
                ReimburseAttachmentSaveReqVO attachment = new ReimburseAttachmentSaveReqVO();
                attachment.setFileUrl(url.trim());
                attachment.setFileName(extractFileNameFromUrl(url));
                result.add(attachment);
            }
        }
        return result;
    }

    static String extractFileNameFromUrl(String rawUrl) {
        if (StrUtil.isBlank(rawUrl)) {
            return "";
        }
        String pathPart = rawUrl.trim();
        int queryIndex = pathPart.indexOf('?');
        if (queryIndex >= 0) {
            pathPart = pathPart.substring(0, queryIndex);
        }
        int fragmentIndex = pathPart.indexOf('#');
        if (fragmentIndex >= 0) {
            pathPart = pathPart.substring(0, fragmentIndex);
        }
        while (pathPart.endsWith("/") && pathPart.length() > 1) {
            pathPart = pathPart.substring(0, pathPart.length() - 1);
        }
        String segment = StrUtil.contains(pathPart, '/')
                ? StrUtil.subAfter(pathPart, '/', true)
                : pathPart;
        String decoded = safeUrlDecode(segment);
        return truncateFileName(decoded, ATTACHMENT_FILE_NAME_MAX_LEN);
    }

    static String normalizeAttachmentFileName(String fileName, String fileUrl) {
        String candidate = StrUtil.isNotBlank(fileName)
                ? fileName.trim()
                : extractFileNameFromUrl(fileUrl);
        return truncateFileName(candidate, ATTACHMENT_FILE_NAME_MAX_LEN);
    }

    private static String safeUrlDecode(String segment) {
        if (StrUtil.isBlank(segment)) {
            return "";
        }
        try {
            return URLDecoder.decode(segment.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            return segment;
        }
    }

    private static String truncateFileName(String name, int maxLen) {
        if (name == null || name.length() <= maxLen) {
            return name;
        }
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
            String ext = name.substring(dotIndex);
            if (ext.length() <= 32 && maxLen > ext.length()) {
                return name.substring(0, maxLen - ext.length()) + ext;
            }
        }
        return name.substring(0, maxLen);
    }

    /**
     * 审批前复核关联采购入库单仍可核销（不锁行，最终以核销时行锁复核为准）。
     */
    private void validatePurchaseInLinkAvailability(List<ErpFinReimbursePurchaseInDO> links,
                                                    BigDecimal approvedAmount,
                                                    Long reimburseId) {
        Map<Long, BigDecimal> amountByPurchaseIn =
                ErpReimburseAllocator.allocatePurchaseIns(links, approvedAmount);
        // 已审批未结清的其他报销已经预占采购应付，本次审批必须扣除，避免重复占用同一笔应付。
        Map<Long, BigDecimal> pendingByPurchaseIn = resolvePendingPurchaseTransfers(reimburseId);
        for (Long purchaseInId : amountByPurchaseIn.keySet().stream().sorted().toList()) {
            BigDecimal amount = amountByPurchaseIn.get(purchaseInId);
            if (amount.signum() == 0) {
                continue;
            }
            ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(purchaseInId);
            if (purchaseIn == null
                    || !Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
                throw exception(REIMBURSE_PURCHASE_IN_INVALID, purchaseInId);
            }
            BigDecimal available = scale(purchaseIn.getTotalPrice())
                    .subtract(scale(purchaseIn.getPaymentPrice()))
                    .subtract(pendingByPurchaseIn.getOrDefault(purchaseInId, zero()));
            if (amount.compareTo(available) > 0) {
                throw exception(REIMBURSE_PURCHASE_IN_AMOUNT_INVALID,
                        amount.toPlainString(), available.toPlainString());
            }
        }
    }

    /**
     * 其他已审批未结清报销对采购入库单的预占金额。
     */
    private Map<Long, BigDecimal> resolvePendingPurchaseTransfers(Long excludeReimburseId) {
        List<ErpFinReimbursePurchaseInDO> links = reimbursePurchaseInMapper.selectListAll();
        if (CollUtil.isEmpty(links)) {
            return Collections.emptyMap();
        }
        Map<Long, List<ErpFinReimbursePurchaseInDO>> linksByReimburse = new LinkedHashMap<>();
        links.forEach(link -> {
            if (!Objects.equals(link.getReimburseId(), excludeReimburseId)) {
                linksByReimburse.computeIfAbsent(link.getReimburseId(),
                        key -> new ArrayList<>()).add(link);
            }
        });
        if (linksByReimburse.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(
                reimburseMapper.selectBatchIds(linksByReimburse.keySet()), ErpFinReimburseDO::getId);
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        linksByReimburse.forEach((reimburseId, reimburseLinks) -> {
            ErpFinReimburseDO reimburse = reimburseMap.get(reimburseId);
            if (reimburse == null
                    || !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
                return;
            }
            ErpReimburseAllocator.allocatePurchaseIns(reimburseLinks, reimburse.getApprovedAmount())
                    .forEach((purchaseInId, amount) -> {
                        if (amount.signum() > 0) {
                            result.merge(purchaseInId, amount, BigDecimal::add);
                        }
                    });
        });
        return result;
    }

    /**
     * 核销关联采购入库：只回写 payment_price（= 已付/已核销），绝不写项目成本。
     */
    private void settlePurchaseInLinks(ErpFinReimburseDO reimburse) {
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        if (CollUtil.isEmpty(links)) {
            return;
        }
        Map<Long, BigDecimal> amountByPurchaseIn = ErpReimburseAllocator.allocatePurchaseIns(
                links, scale(reimburse.getApprovedAmount()));
        for (Long purchaseInId : amountByPurchaseIn.keySet().stream().sorted().toList()) {
            BigDecimal amount = amountByPurchaseIn.get(purchaseInId);
            if (amount.signum() <= 0) {
                continue;
            }
            ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(purchaseInId);
            if (purchaseIn == null
                    || !Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
                throw exception(REIMBURSE_PURCHASE_IN_INVALID, purchaseInId);
            }
            BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
            BigDecimal available = scale(purchaseIn.getTotalPrice()).subtract(paidAmount);
            if (amount.compareTo(available) > 0) {
                throw exception(REIMBURSE_PURCHASE_IN_AMOUNT_INVALID,
                        amount.toPlainString(), available.toPlainString());
            }
            purchaseInMapper.updateById(new ErpPurchaseInDO()
                    .setId(purchaseInId)
                    .setPaymentPrice(paidAmount.add(amount))
                    .setAdvanceReimburseId(reimburse.getId()));
        }
    }

    /**
     * 报销结清落账（幂等）：先用 settled_time 原子抢占，再回写采购应付或写项目成本。
     *
     * 同一报销无论走普通付款、批量核销、全额冲借支还是工资代发，都只允许落账一次。
     */
    private void settleOnPaid(ErpFinReimburseDO reimburse, String settlementMode) {
        LocalDateTime settledTime = LocalDateTime.now();
        int claimed = reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, reimburse.getId())
                .eq(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.PAID.getStatus())
                .isNull(ErpFinReimburseDO::getSettledTime)
                .set(ErpFinReimburseDO::getSettledTime, settledTime)
                .set(ErpFinReimburseDO::getSettlementMode, settlementMode));
        if (claimed == 0) {
            return;
        }
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        if (CollUtil.isNotEmpty(links)) {
            // 关联采购入库只回写供应商应付，绝不重复写项目成本。
            settlePurchaseInLinks(reimburse);
            return;
        }
        writeReimburseProjectCosts(reimburse);
    }

    /**
     * 未关联采购入库的报销在结清时按明细项目写成本；项目为空的公共费用不入单项目成本。
     */
    private void writeReimburseProjectCosts(ErpFinReimburseDO reimburse) {
        List<ErpFinReimburseItemDO> items =
                reimburseItemMapper.selectListByReimburseId(reimburse.getId());
        BigDecimal approvedAmount = scale(reimburse.getApprovedAmount());
        if (CollUtil.isEmpty(items) || approvedAmount.signum() <= 0) {
            return;
        }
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
            costReqVO.setCostType(ErpReimburseCostClassifier.resolveCostType(
                    item.getExpenseCategory(), item.getMachineId()));
            costReqVO.setCostCodeId(item.getCostCodeId() != null ? item.getCostCodeId() : 0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.REIMBURSE);
            costReqVO.setSourceId(reimburse.getId());
            costReqVO.setSourceItemId(item.getId());
            costReqVO.setPostingVersion(0);
            costReqVO.setAmount(amount);
            costReqVO.setBusinessDate(reimburse.getReimburseDate());
            costReqVO.setRemark("报销单 " + reimburse.getNo());
            projectCostService.repostCost(costReqVO);
        }
    }

    /**
     * 从已报销退回待报销/付款失败时，回退采购核销或项目成本（不反冲审批时的借支冲销）。
     */
    private void revertPaidSettlement(ErpFinReimburseDO reimburse) {
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        if (CollUtil.isEmpty(links)) {
            projectCostService.reverseCost(DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
        } else {
            revertPurchaseInLinks(reimburse);
        }
    }

    /**
     * 取消核销/作废时回退采购垫付已核销金额，并清空指向本单的 advance_reimburse_id。
     */
    private void revertPurchaseInLinks(ErpFinReimburseDO reimburse) {
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        Map<Long, BigDecimal> amountByPurchaseIn = ErpReimburseAllocator.allocatePurchaseIns(
                links, scale(reimburse.getApprovedAmount()));
        for (Long purchaseInId : amountByPurchaseIn.keySet().stream().sorted().toList()) {
            BigDecimal amount = amountByPurchaseIn.get(purchaseInId);
            if (amount.signum() <= 0) {
                continue;
            }
            ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(purchaseInId);
            if (purchaseIn == null) {
                throw exception(REIMBURSE_PURCHASE_IN_INVALID, purchaseInId);
            }
            BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
            if (paidAmount.compareTo(amount) < 0) {
                throw exception(REIMBURSE_UNSETTLE_FAIL_STATUS, reimburse.getId());
            }
            LambdaUpdateWrapper<ErpPurchaseInDO> updateWrapper = new LambdaUpdateWrapper<ErpPurchaseInDO>()
                    .eq(ErpPurchaseInDO::getId, purchaseInId)
                    .set(ErpPurchaseInDO::getPaymentPrice, paidAmount.subtract(amount));
            if (Objects.equals(purchaseIn.getAdvanceReimburseId(), reimburse.getId())) {
                updateWrapper.set(ErpPurchaseInDO::getAdvanceReimburseId, null);
            }
            purchaseInMapper.update(null, updateWrapper);
        }
    }

    /**
     * 批量核销：同一报销人，账户打款（私户优先）或冲抵个人借支后补付，一次生成一张已过账付款单。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchSettleReimburse(ReimburseBatchSettleReqVO settleReqVO) {
        String settlementMode = settleReqVO.getSettlementMode();
        boolean loanMode = ReimburseSettlementModeEnum.LOAN_OFFSET.name().equals(settlementMode);
        if (!loanMode && !ReimburseSettlementModeEnum.ACCOUNT.name().equals(settlementMode)) {
            throw exception(REIMBURSE_SETTLE_FAIL_STATUS, settleReqVO.getIds());
        }
        List<Long> ids = settleReqVO.getIds().stream()
                .filter(Objects::nonNull).distinct().sorted().toList();
        if (CollUtil.isEmpty(ids)) {
            throw exception(REIMBURSE_SETTLE_FAIL_STATUS, settleReqVO.getIds());
        }
        // 1. 按主键顺序逐行加锁，避免并发核销/作废
        List<ErpFinReimburseDO> reimburses = new ArrayList<>(ids.size());
        for (Long id : ids) {
            reimburses.add(getReimburseForUpdate(id));
        }
        ErpFinReimburseDO first = reimburses.get(0);
        for (ErpFinReimburseDO reimburse : reimburses) {
            if (!sameClaimant(first, reimburse)) {
                throw exception(REIMBURSE_SETTLE_CLAIMANT_MISMATCH);
            }
            if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
                throw exception(REIMBURSE_SETTLE_PAY_WITH_SALARY_NOT_ALLOWED, reimburse.getId());
            }
            if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())
                    && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
                throw exception(REIMBURSE_SETTLE_FAIL_STATUS, reimburse.getId());
            }
            if (nullToZero(reimburse.getPaidAmount()).signum() > 0 || reimburse.getPaymentId() != null) {
                throw exception(REIMBURSE_SETTLE_FAIL_STATUS, reimburse.getId());
            }
        }
        // 2. 草稿先审批；冲借支按主键顺序分摊到各行
        LocalDate settleDate = settleReqVO.getSettleDate() != null ? settleReqVO.getSettleDate() : LocalDate.now();
        BigDecimal requestedOffset = loanMode ? scale(settleReqVO.getLoanOffsetAmount()) : zero();
        BigDecimal draftOffsetCapacity = reimburses.stream()
                .filter(reimburse -> Objects.equals(reimburse.getStatus(),
                        ReimburseStatusEnum.DRAFT.getStatus()))
                .map(reimburse -> scale(reimburse.getTotalAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 已审批待付款的单据不能再追加冲借支；冲借支只能落到本次待审批的草稿上。
        if (requestedOffset.compareTo(draftOffsetCapacity) > 0) {
            throw exception(REIMBURSE_SETTLE_LOAN_OFFSET_INVALID,
                    requestedOffset.toPlainString(), draftOffsetCapacity.toPlainString());
        }
        BigDecimal remainingOffset = requestedOffset;
        Map<Long, BigDecimal> payableByReimburse = new LinkedHashMap<>();
        for (ErpFinReimburseDO reimburse : reimburses) {
            if (Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus())) {
                BigDecimal rowOffset = zero();
                if (remainingOffset.signum() > 0) {
                    rowOffset = remainingOffset.min(scale(reimburse.getTotalAmount()));
                    remainingOffset = remainingOffset.subtract(rowOffset);
                }
                ReimburseApproveReqVO approveReqVO = new ReimburseApproveReqVO();
                approveReqVO.setId(reimburse.getId());
                approveReqVO.setApprovedAmount(scale(reimburse.getTotalAmount()));
                approveReqVO.setLoanOffsetAmount(rowOffset);
                approveReqVO.setComment("批量核销");
                approveReimburse(approveReqVO);
            }
            ErpFinReimburseDO latest = validateReimburseExists(reimburse.getId());
            BigDecimal payable = ErpReimburseAllocator.calculatePayableAmount(
                    latest.getApprovedAmount(), latest.getLoanOffsetAmount())
                    .subtract(nullToZero(latest.getPaidAmount()));
            if (payable.signum() > 0) {
                payableByReimburse.put(latest.getId(), payable);
            }
        }
        if (remainingOffset.signum() > 0) {
            throw exception(REIMBURSE_SETTLE_LOAN_OFFSET_INVALID, requestedOffset.toPlainString(),
                    requestedOffset.subtract(remainingOffset).toPlainString());
        }
        BigDecimal totalPayable = payableByReimburse.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 3. 账户打款：优先私户；一张付款单承载本次全部补付
        if (totalPayable.signum() > 0) {
            if (settleReqVO.getAccountId() == null) {
                throw exception(REIMBURSE_SETTLE_ACCOUNT_REQUIRED);
            }
            PaymentSaveReqVO paymentReqVO = new PaymentSaveReqVO();
            paymentReqVO.setPaymentType(PaymentTypeEnum.REIMBURSE.getType());
            paymentReqVO.setPayeeType(toPayeeType(first.getApplicantType()));
            paymentReqVO.setPayeeId(first.getApplicantId() != null && first.getApplicantId() > 0
                    ? first.getApplicantId() : null);
            paymentReqVO.setAccountId(settleReqVO.getAccountId());
            paymentReqVO.setPaymentMethod(resolvePaymentMethod(first));
            paymentReqVO.setPaymentDate(settleDate);
            paymentReqVO.setRemark(StrUtil.blankToDefault(settleReqVO.getRemark(), "报销批量核销"));
            List<PaymentItemSaveReqVO> paymentItems = new ArrayList<>();
            payableByReimburse.forEach((reimburseId, amount) -> {
                PaymentItemSaveReqVO item = new PaymentItemSaveReqVO();
                item.setBizType(PaymentItemBizTypeEnum.REIMBURSE.getBizType());
                item.setBizId(reimburseId);
                item.setAmount(amount);
                paymentItems.add(item);
            });
            paymentReqVO.setItems(paymentItems);
            paymentService.createAndPostPayment(paymentReqVO);
        }
        // 4. 全部行必须已结清；采购回写/项目成本已在 applyPayment 或全额冲借支审批时完成。
        //    此处仅兜底处理没有付款明细的全额冲借支行，并确保逐行核销方式反映真实构成。
        for (ErpFinReimburseDO reimburse : reimburses) {
            ErpFinReimburseDO latest = validateReimburseExists(reimburse.getId());
            if (!Objects.equals(latest.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
                throw exception(REIMBURSE_SETTLE_FAIL_STATUS, latest.getId());
            }
            if (latest.getSettledTime() == null) {
                BigDecimal offsetAmount = nullToZero(latest.getLoanOffsetAmount());
                BigDecimal paidAmount = nullToZero(latest.getPaidAmount());
                String rowMode = offsetAmount.signum() > 0
                        ? (paidAmount.signum() > 0 ? ReimburseSettlementModeEnum.MIXED.name()
                        : ReimburseSettlementModeEnum.LOAN_OFFSET.name())
                        : ReimburseSettlementModeEnum.ACCOUNT.name();
                settleOnPaid(latest, rowMode);
            }
        }
    }

    /**
     * 取消核销：回退付款、冲借支、采购应付与项目成本，退回待报销草稿。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unsettleReimburse(Long id) {
        ErpFinReimburseDO reimburse = getReimburseForUpdate(id);
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.PAID.getStatus())) {
            throw exception(REIMBURSE_UNSETTLE_FAIL_STATUS, id);
        }
        if (reimburse.getPayrollId() != null) {
            throw exception(REIMBURSE_VOID_FAIL_PAYROLL, id);
        }
        reversePaymentItems(reimburse, "取消报销核销");
        ErpFinReimburseDO reversed = validateReimburseExists(id);
        if (nullToZero(reversed.getPaidAmount()).signum() > 0) {
            throw exception(REIMBURSE_UNSETTLE_FAIL_STATUS, id);
        }
        revertSettlementEffects(reversed);
        reimburseMapper.update(null, new LambdaUpdateWrapper<ErpFinReimburseDO>()
                .eq(ErpFinReimburseDO::getId, id)
                .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.PAID.getStatus(),
                        ReimburseStatusEnum.APPROVED.getStatus())
                .set(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.DRAFT.getStatus())
                .set(ErpFinReimburseDO::getApprovedAmount, zero())
                .set(ErpFinReimburseDO::getLoanOffsetAmount, zero())
                .set(ErpFinReimburseDO::getPaidAmount, zero())
                .set(ErpFinReimburseDO::getPaymentId, null)
                .set(ErpFinReimburseDO::getSettledTime, null)
                .set(ErpFinReimburseDO::getSettlementMode, null));
        documentEventService.record(DocumentBizTypeConstants.REIMBURSE, id, "UNSETTLE",
                reimburse.getStatus(), ReimburseStatusEnum.DRAFT.getStatus(), null, null, null);
    }

    /**
     * 报销可关联的采购垫付入库单（已审核、私户垫付、未结清）。
     */
    @Override
    public List<ReimbursePurchaseInRespVO> getEligiblePurchaseInList(Long projectId, String keyword) {
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectListEligibleForReimburse(
                projectId, StrUtil.trim(keyword));
        if (CollUtil.isEmpty(purchaseIns)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(purchaseIns, ErpPurchaseInDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpSupplierDO> supplierMap = convertMap(
                supplierMapper.selectBatchIds(convertSet(purchaseIns, ErpPurchaseInDO::getSupplierId)),
                ErpSupplierDO::getId);
        return purchaseIns.stream().map(purchaseIn -> {
            ReimbursePurchaseInRespVO vo = new ReimbursePurchaseInRespVO();
            vo.setPurchaseInId(purchaseIn.getId());
            vo.setPurchaseInNo(purchaseIn.getNo());
            vo.setProjectId(purchaseIn.getProjectId());
            vo.setSupplierId(purchaseIn.getSupplierId());
            vo.setInTime(purchaseIn.getInTime());
            vo.setSettlementMode(purchaseIn.getSettlementMode());
            vo.setAdvancePayerName(purchaseIn.getAdvancePayerName());
            vo.setTotalPrice(scale(purchaseIn.getTotalPrice()));
            vo.setPaymentPrice(scale(purchaseIn.getPaymentPrice()));
            vo.setRemainingAmount(scale(purchaseIn.getTotalPrice())
                    .subtract(scale(purchaseIn.getPaymentPrice())));
            ErpProjectDO project = projectMap.get(purchaseIn.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpSupplierDO supplier = supplierMap.get(purchaseIn.getSupplierId());
            if (supplier != null) {
                vo.setSupplierName(supplier.getName());
            }
            return vo;
        }).toList();
    }

    /**
     * 回退本单所有成功的付款明细；返回是否发生过回退。
     */
    private boolean reversePaymentItems(ErpFinReimburseDO reimburse, String reason) {
        if (reimburse.getPaymentId() == null && nullToZero(reimburse.getPaidAmount()).signum() <= 0) {
            return false;
        }
        // 回退该报销全部成功的付款明细（可能存在多笔部分付款），失败明细已回滚过则跳过
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(
                DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
        boolean reversed = false;
        for (ErpFinPaymentItemDO item : items) {
            if (!Objects.equals(item.getStatus(), ErpFinPaymentItemMapper.STATUS_SUCCESS)) {
                continue;
            }
            PaymentFailReqVO failReqVO = new PaymentFailReqVO();
            failReqVO.setItemId(item.getId());
            failReqVO.setFailReason(reason + " " + reimburse.getNo());
            paymentService.markPaymentItemFailed(failReqVO);
            reversed = true;
        }
        return reversed;
    }

    /**
     * 回退核销副作用：借支冲销、采购应付回写或项目成本反冲。
     */
    private void revertSettlementEffects(ErpFinReimburseDO reimburse) {
        finLoanService.reverseOffset(DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        if (CollUtil.isEmpty(links)) {
            // 项目成本反冲本身幂等；兼容历史在审批时已写成本、尚无 settled_time 的单据。
            projectCostService.reverseCost(DocumentBizTypeConstants.REIMBURSE, reimburse.getId());
        } else if (reimburse.getSettledTime() != null) {
            // 关键：审批阶段作废关联采购报销时未回写 payment_price，绝不能在此误扣。
            revertPurchaseInLinks(reimburse);
        }
    }

    private static boolean sameClaimant(ErpFinReimburseDO first, ErpFinReimburseDO candidate) {
        return Objects.equals(first.getClaimantType(), candidate.getClaimantType())
                && Objects.equals(first.getClaimantId(), candidate.getClaimantId())
                && Objects.equals(StrUtil.trim(first.getClaimantName()),
                StrUtil.trim(candidate.getClaimantName()));
    }

    private static String toPayeeType(String applicantType) {
        return PayeeTypeEnum.isValid(applicantType) ? applicantType : PayeeTypeEnum.OTHER.getType();
    }

    private static String resolvePaymentMethod(ErpFinReimburseDO reimburse) {
        String channel = reimburse.getOriginalPayChannel();
        if (ReimbursePayChannelEnum.WECHAT.getChannel().equals(channel)
                || ReimbursePayChannelEnum.ALIPAY.getChannel().equals(channel)
                || ReimbursePayChannelEnum.CASH.getChannel().equals(channel)) {
            return channel;
        }
        if (ReimbursePayChannelEnum.PERSONAL_CARD.getChannel().equals(channel)) {
            return PaymentMethodEnum.BANK.getMethod();
        }
        return PaymentMethodEnum.BANK.getMethod();
    }

    private static List<String> parseProofImages(String proofImages) {
        if (StrUtil.isBlank(proofImages)) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.toList(proofImages, String.class);
        } catch (Exception ex) {
            return Collections.singletonList(proofImages);
        }
    }

    /**
     * 报销关联采购入库单草稿：源单与本次分配金额。
     */
    private record PurchaseInLinkDraft(ErpPurchaseInDO purchaseIn, BigDecimal amount) {
    }

    // ========== 响应转换 ==========

    private List<ReimburseRespVO> buildReimburseRespVOList(List<ErpFinReimburseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinReimburseDO::getProjectId)),
                ErpProjectDO::getId);
        ClaimantLookup claimantLookup = loadClaimantLookup(list);
        // 采购垫付关联批量加载：报销单 -> 关联行 -> 入库单 -> 供应商
        List<ErpFinReimbursePurchaseInDO> links = reimbursePurchaseInMapper.selectListByReimburseIds(
                convertSet(list, ErpFinReimburseDO::getId));
        Map<Long, List<ErpFinReimbursePurchaseInDO>> linksByReimburse = new LinkedHashMap<>();
        links.forEach(link -> linksByReimburse.computeIfAbsent(link.getReimburseId(),
                key -> new ArrayList<>()).add(link));
        Set<Long> purchaseInIds = convertSet(links, ErpFinReimbursePurchaseInDO::getPurchaseInId);
        Map<Long, ErpPurchaseInDO> purchaseInMap = CollUtil.isEmpty(purchaseInIds) ? Collections.emptyMap()
                : convertMap(purchaseInMapper.selectBatchIds(purchaseInIds), ErpPurchaseInDO::getId);
        Map<Long, ErpSupplierDO> supplierMap = purchaseInMap.isEmpty() ? Collections.emptyMap()
                : convertMap(supplierMapper.selectBatchIds(
                        convertSet(purchaseInMap.values(), ErpPurchaseInDO::getSupplierId)),
                ErpSupplierDO::getId);
        Map<Long, ErpProjectDO> purchaseProjectMap = purchaseInMap.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(
                        convertSet(purchaseInMap.values(), ErpPurchaseInDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(list, ErpFinReimburseDO::getId);
        Map<Long, BigDecimal> pendingAmountByReimburse = new LinkedHashMap<>();
        Map<Long, Set<String>> pendingNosByReimburse = new LinkedHashMap<>();
        Set<Long> approvedIds = convertSet(list, reimburse ->
                Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                        ? reimburse.getId() : null);
        if (CollUtil.isNotEmpty(approvedIds) && paymentItemMapper != null && paymentMapper != null) {
            List<ErpFinPaymentItemDO> paymentItems = paymentItemMapper.selectListByBizIds(
                    DocumentBizTypeConstants.REIMBURSE, approvedIds);
            if (CollUtil.isNotEmpty(paymentItems)) {
                Set<Long> paymentIds = convertSet(paymentItems, ErpFinPaymentItemDO::getPaymentId);
                Map<Long, ErpFinPaymentDO> paymentMap = CollUtil.isEmpty(paymentIds) ? Collections.emptyMap()
                        : convertMap(paymentMapper.selectBatchIds(paymentIds), ErpFinPaymentDO::getId);
                for (ErpFinPaymentItemDO item : paymentItems) {
                    ErpFinPaymentDO payment = paymentMap.get(item.getPaymentId());
                    if (payment == null) {
                        continue;
                    }
                    Integer paymentStatus = payment.getStatus();
                    if (!Objects.equals(paymentStatus, PaymentStatusEnum.DRAFT.getStatus())
                            && !Objects.equals(paymentStatus, PaymentStatusEnum.APPROVED.getStatus())) {
                        continue;
                    }
                    pendingAmountByReimburse.merge(item.getBizId(), scale(item.getAmount()).abs(), BigDecimal::add);
                    String docNo = StrUtil.isNotBlank(payment.getNo()) ? payment.getNo() : "#" + payment.getId();
                    pendingNosByReimburse.computeIfAbsent(item.getBizId(), ignored -> new LinkedHashSet<>())
                            .add(docNo);
                }
            }
        }
        return BeanUtils.toBean(list, ReimburseRespVO.class, vo -> {
            ErpFinReimburseDO source = reimburseMap.get(vo.getId());
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            if (source != null) {
                String claimantName = resolveClaimantDisplayName(
                        toClaimantRef(source), claimantLookup, "");
                vo.setClaimantName(claimantName);
                vo.setApplicantName(claimantName);
            }
            vo.setProofImages(source != null ? parseProofImages(source.getProofImages())
                    : Collections.emptyList());
            List<ReimbursePurchaseInRespVO> purchaseIns = new ArrayList<>();
            List<ErpFinReimbursePurchaseInDO> reimburseLinks = linksByReimburse.getOrDefault(
                    vo.getId(), Collections.emptyList());
            Map<Long, BigDecimal> effectiveLinkAmounts =
                    source != null && (Objects.equals(source.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                            || Objects.equals(source.getStatus(), ReimburseStatusEnum.PAID.getStatus()))
                            ? ErpReimburseAllocator.allocatePurchaseIns(reimburseLinks, source.getApprovedAmount())
                            : Collections.emptyMap();
            for (ErpFinReimbursePurchaseInDO link : reimburseLinks) {
                ErpPurchaseInDO purchaseIn = purchaseInMap.get(link.getPurchaseInId());
                if (purchaseIn == null) {
                    continue;
                }
                ReimbursePurchaseInRespVO purchaseInVO = new ReimbursePurchaseInRespVO();
                purchaseInVO.setPurchaseInId(purchaseIn.getId());
                purchaseInVO.setPurchaseInNo(purchaseIn.getNo());
                purchaseInVO.setProjectId(purchaseIn.getProjectId());
                purchaseInVO.setSupplierId(purchaseIn.getSupplierId());
                purchaseInVO.setInTime(purchaseIn.getInTime());
                purchaseInVO.setSettlementMode(purchaseIn.getSettlementMode());
                purchaseInVO.setAdvancePayerName(purchaseIn.getAdvancePayerName());
                purchaseInVO.setTotalPrice(scale(purchaseIn.getTotalPrice()));
                purchaseInVO.setPaymentPrice(scale(purchaseIn.getPaymentPrice()));
                purchaseInVO.setAmount(effectiveLinkAmounts.getOrDefault(
                        link.getPurchaseInId(), scale(link.getAmount())));
                purchaseInVO.setRemainingAmount(scale(purchaseIn.getTotalPrice())
                        .subtract(scale(purchaseIn.getPaymentPrice())));
                ErpProjectDO purchaseProject = purchaseProjectMap.get(purchaseIn.getProjectId());
                if (purchaseProject != null) {
                    purchaseInVO.setProjectName(purchaseProject.getName());
                }
                ErpSupplierDO supplier = supplierMap.get(purchaseIn.getSupplierId());
                if (supplier != null) {
                    purchaseInVO.setSupplierName(supplier.getName());
                }
                purchaseIns.add(purchaseInVO);
            }
            vo.setPurchaseIns(purchaseIns);
            vo.setPurchaseInIds(purchaseIns.stream()
                    .map(ReimbursePurchaseInRespVO::getPurchaseInId).toList());
            BigDecimal pendingAmount = scale(pendingAmountByReimburse.get(vo.getId()));
            Set<String> pendingNos = pendingNosByReimburse.getOrDefault(vo.getId(), Collections.emptySet());
            vo.setPendingPaymentAmount(pendingAmount);
            vo.setPendingPaymentNos(pendingAmount.signum() > 0 && !pendingNos.isEmpty()
                    ? new ArrayList<>(pendingNos) : Collections.emptyList());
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
