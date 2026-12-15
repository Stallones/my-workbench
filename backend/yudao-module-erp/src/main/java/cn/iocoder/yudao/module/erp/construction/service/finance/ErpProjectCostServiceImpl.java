package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinInvoiceDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinInvoiceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_COST_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_SOURCE_VERSION_INVALID;

/**
 * erp 项目成本 Service 实现类
 */
@Service
@Validated
public class ErpProjectCostServiceImpl implements ErpProjectCostService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpProjectCostMapper projectCostMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpCostCodeService costCodeService;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpPayrollMapper payrollMapper;
    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Resource
    private ErpMachineShiftMapper machineShiftMapper;
    @Resource
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Resource
    private ErpFinPaymentMapper paymentMapper;
    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinInvoiceMapper finInvoiceMapper;
    @Resource
    private ErpMealRecordMapper mealRecordMapper;

    @Override
    public Long addCost(ProjectCostSaveReqVO createReqVO) {
        // 1. 校验项目、成本类型、成本科目、金额
        projectService.validateProjectExists(createReqVO.getProjectId());
        if (!CostTypeEnum.isValid(createReqVO.getCostType())) {
            throw exception(PROJECT_COST_COST_TYPE_INVALID, createReqVO.getCostType());
        }
        Long costCodeId = createReqVO.getCostCodeId() != null ? createReqVO.getCostCodeId() : 0L;
        Long sourceItemId = createReqVO.getSourceItemId() != null ? createReqVO.getSourceItemId() : 0L;
        if (costCodeId != 0L) {
            costCodeService.validateCostCodeExists(costCodeId);
        }
        if (createReqVO.getAmount() == null
                || createReqVO.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_COST_AMOUNT_INVALID);
        }
        Integer postingVersion = resolvePostingVersion(createReqVO.getSourceType(),
                createReqVO.getSourceId(), createReqVO.getPostingVersion(), true);
        // 2. 幂等：相同来源 + 明细 + 成本科目 + 项目 + 过账版本已入账时，直接返回已存在的成本编号
        ErpProjectCostDO exists = projectCostMapper.selectOriginByKey(createReqVO.getSourceType(),
                createReqVO.getSourceId(), sourceItemId, costCodeId,
                createReqVO.getProjectId(), postingVersion);
        if (exists != null) {
            return exists.getId();
        }
        // 3. 插入正向原业务成本（reversal_of 恒为空）
        ErpProjectCostDO cost = BeanUtils.toBean(createReqVO, ErpProjectCostDO.class);
        cost.setCostCodeId(costCodeId);
        cost.setSourceItemId(sourceItemId);
        cost.setPostingVersion(postingVersion);
        cost.setDirection(1);
        cost.setReversalOf(null);
        cost.setAmount(scaleAmount(createReqVO.getAmount()));
        projectCostMapper.insert(cost);
        return cost.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long repostCost(ProjectCostSaveReqVO reqVO) {
        Long sourceItemId = reqVO.getSourceItemId() != null ? reqVO.getSourceItemId() : 0L;
        Integer postingVersion = resolvePostingVersion(reqVO.getSourceType(),
                reqVO.getSourceId(), reqVO.getPostingVersion(), true);
        Long costCodeId = reqVO.getCostCodeId() != null ? reqVO.getCostCodeId() : 0L;
        ErpProjectCostDO origin = projectCostMapper.selectOriginByKey(reqVO.getSourceType(),
                reqVO.getSourceId(), sourceItemId, costCodeId, reqVO.getProjectId(), postingVersion);
        if (origin == null) {
            // 项目/成本科目可能已变更：旧版本保持反冲，不再复用；若旧版本仍生效则先补反冲，防止双计。
            insertReversalEntries(projectCostMapper.selectListUnreversedBySourceItem(
                    reqVO.getSourceType(), reqVO.getSourceId(), sourceItemId));
            return addCost(reqVO);
        }
        if (reqVO.getAmount() == null
                || reqVO.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_COST_AMOUNT_INVALID);
        }
        if (costCodeId != 0L) {
            costCodeService.validateCostCodeExists(costCodeId);
        }
        if (!CostTypeEnum.isValid(reqVO.getCostType())) {
            throw exception(PROJECT_COST_COST_TYPE_INVALID, reqVO.getCostType());
        }
        projectService.validateProjectExists(reqVO.getProjectId());
        // 同一来源明细可能在项目/成本科目间切换后重过账：先把除当前原分录外的其他生效版本反冲，避免双计。
        insertReversalEntries(projectCostMapper.selectListUnreversedBySourceItem(
                        reqVO.getSourceType(), reqVO.getSourceId(), sourceItemId).stream()
                .filter(cost -> !origin.getId().equals(cost.getId()))
                .toList());
        // 只重新激活当前匹配的原分录，避免误激活同明细下的旧项目/科目版本。
        projectCostMapper.reactivateByOriginId(origin.getId());
        ErpProjectCostDO updateObj = ErpProjectCostDO.builder()
                .id(origin.getId())
                .costType(reqVO.getCostType())
                .amount(scaleAmount(reqVO.getAmount()))
                .businessDate(reqVO.getBusinessDate())
                .direction(1)
                .remark(reqVO.getRemark())
                .build();
        projectCostMapper.updateById(updateObj);
        return origin.getId();
    }

    @Override
    public Long addOffsetCost(ProjectCostOffsetSaveReqVO reqVO) {
        // 1. 校验项目、成本类型、成本科目、金额（入参传正数）
        projectService.validateProjectExists(reqVO.getProjectId());
        if (!CostTypeEnum.isValid(reqVO.getCostType())) {
            throw exception(PROJECT_COST_COST_TYPE_INVALID, reqVO.getCostType());
        }
        Long costCodeId = reqVO.getCostCodeId() != null ? reqVO.getCostCodeId() : 0L;
        Long sourceItemId = reqVO.getSourceItemId() != null ? reqVO.getSourceItemId() : 0L;
        if (costCodeId != 0L) {
            costCodeService.validateCostCodeExists(costCodeId);
        }
        if (reqVO.getAmount() == null || reqVO.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_COST_AMOUNT_INVALID);
        }
        Integer postingVersion = resolvePostingVersion(reqVO.getSourceType(),
                reqVO.getSourceId(), reqVO.getPostingVersion(), true);
        // 2. 幂等：6 键 + reversal_of 为空（含负向原分录）
        ErpProjectCostDO exists = projectCostMapper.selectOriginByKey(reqVO.getSourceType(),
                reqVO.getSourceId(), sourceItemId, costCodeId, reqVO.getProjectId(), postingVersion);
        if (exists != null) {
            return exists.getId();
        }
        // 3. 插入负向原业务成本：amount = -abs(amount)、direction = -1、reversal_of 为空
        ErpProjectCostDO cost = BeanUtils.toBean(reqVO, ErpProjectCostDO.class);
        cost.setCostCodeId(costCodeId);
        cost.setSourceItemId(sourceItemId);
        cost.setPostingVersion(postingVersion);
        cost.setDirection(-1);
        cost.setReversalOf(null);
        cost.setAmount(scaleAmount(reqVO.getAmount()).abs().negate());
        projectCostMapper.insert(cost);
        return cost.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseCost(String sourceType, Long sourceId) {
        // 1. 查询该来源尚未被反冲的原业务分录（含 direction = -1 的负向原分录）
        List<ErpProjectCostDO> costList = projectCostMapper.selectListUnreversedBySource(sourceType, sourceId);
        insertReversalEntries(costList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseCost(String sourceType, Long sourceId, Integer postingVersion) {
        Integer version = resolvePostingVersion(sourceType, sourceId, postingVersion, false);
        // 仅反冲该版本审核时写入的原业务分录，避免误冲其他版本
        List<ErpProjectCostDO> costList = projectCostMapper.selectListUnreversedBySource(
                sourceType, sourceId, version);
        insertReversalEntries(costList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseCostBySourceItem(String sourceType, Long sourceId, Long sourceItemId) {
        // 仅反冲指定来源明细，避免影响同一付款单的其他明细成本
        List<ErpProjectCostDO> costList = projectCostMapper.selectListUnreversedBySourceItem(
                sourceType, sourceId, sourceItemId);
        insertReversalEntries(costList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reactivateCost(String sourceType, Long sourceId, Long sourceItemId) {
        // 逻辑删除反向分录，使原业务成本重新成为未反冲；首次过账时为 0 行，无副作用
        projectCostMapper.reactivateBySourceItem(sourceType, sourceId, sourceItemId);
    }

    @Override
    public boolean hasUnreversedCost(String sourceType, Long sourceId) {
        return projectCostMapper.existsUnreversedBySource(sourceType, sourceId);
    }

    private void insertReversalEntries(List<ErpProjectCostDO> costList) {
        if (CollUtil.isEmpty(costList)) {
            return;
        }
        // 逐条插入对称反向分录；直接调用 Mapper，绕过 addCost 的正数校验
        for (ErpProjectCostDO original : costList) {
            ErpProjectCostDO reversal = ErpProjectCostDO.builder()
                    .projectId(original.getProjectId())
                    .costType(original.getCostType())
                    .costCodeId(original.getCostCodeId())
                    .sourceType(original.getSourceType())
                    .sourceId(original.getSourceId())
                    .sourceItemId(original.getSourceItemId())
                    .amount(original.getAmount().negate().setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                    .businessDate(original.getBusinessDate())
                    // 负向原分录反冲为正向：direction = -original.direction
                    .direction(-original.getDirection())
                    .reversalOf(original.getId())
                    // 反冲保留原过账版本，重审使用新版本不会误命中
                    .postingVersion(original.getPostingVersion() != null ? original.getPostingVersion() : 0)
                    .remark(original.getRemark())
                    .build();
            projectCostMapper.insert(reversal);
        }
    }

    private static Integer resolvePostingVersion(String sourceType, Long sourceId,
                                                 Integer postingVersion, boolean defaultZero) {
        if (postingVersion == null) {
            if (defaultZero) {
                return 0;
            }
            throw exception(PROJECT_COST_SOURCE_VERSION_INVALID, sourceType, sourceId, null);
        }
        if (postingVersion < 0) {
            throw exception(PROJECT_COST_SOURCE_VERSION_INVALID, sourceType, sourceId, postingVersion);
        }
        return postingVersion;
    }

    private static BigDecimal scaleAmount(BigDecimal amount) {
        return amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    @Override
    public PageResult<ProjectCostRespVO> getProjectCostPage(ProjectCostPageReqVO pageReqVO) {
        PageResult<ErpProjectCostDO> pageResult = projectCostMapper.selectPage(pageReqVO);
        List<ErpProjectCostDO> list = pageResult.getList();
        if (CollUtil.isEmpty(list)) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }
        // 拼接项目名称、成本科目名称
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpProjectCostDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpFinCostCodeDO> costCodeMap = convertMap(
                costCodeService.getCostCodeList(convertSet(list, ErpProjectCostDO::getCostCodeId)),
                ErpFinCostCodeDO::getId);
        List<ProjectCostRespVO> voList = BeanUtils.toBean(list, ProjectCostRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpFinCostCodeDO costCode = costCodeMap.get(vo.getCostCodeId());
            if (costCode != null) {
                vo.setCostCodeName(costCode.getName());
            }
        });
        fillSourceNos(voList);
        return new PageResult<>(voList, pageResult.getTotal());
    }

    /**
     * 批量回填来源单据号：按来源类型分组查询，避免逐行反查。
     */
    private void fillSourceNos(List<ProjectCostRespVO> voList) {
        Map<String, Set<Long>> idsByType = new LinkedHashMap<>();
        for (ProjectCostRespVO vo : voList) {
            if (vo.getSourceType() != null && vo.getSourceId() != null) {
                idsByType.computeIfAbsent(vo.getSourceType(), key -> new LinkedHashSet<>())
                        .add(vo.getSourceId());
            }
        }
        if (idsByType.isEmpty()) {
            return;
        }
        Map<String, Map<Long, String>> noByType = new HashMap<>();
        idsByType.forEach((sourceType, ids) -> noByType.put(sourceType, loadSourceNos(sourceType, ids)));
        for (ProjectCostRespVO vo : voList) {
            Map<Long, String> noMap = noByType.get(vo.getSourceType());
            if (noMap != null) {
                vo.setSourceNo(noMap.get(vo.getSourceId()));
            }
        }
    }

    private Map<Long, String> loadSourceNos(String sourceType, Collection<Long> ids) {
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
            default -> Collections.emptyMap();
        };
    }

}
