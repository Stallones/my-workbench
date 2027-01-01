package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_BIZ_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_BIZ_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_COST_PROJECT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_COST_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_DIRECTION_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_REFUND_BIZ_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_REFUND_EXCEED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_VOID_FAIL_STATUS;

/**
 * erp 其他收入/支出 Service 实现类
 *
 * 保存即生效（status=10），计入资金总账的本期收支；作废后（status=40）重新计算余额。
 *
 * 阶段一扩展：
 * 1. 支出勾选“计入成本”时写项目成本（作废反冲），成本类型限 6 类有效成本；
 * 2. 收入绑定已审核采购退货单时作为供应商现金退款，回写退货单 refund_price（作废扣减）；
 * 3. 阶段三：REWORK_CLAIM 必须绑定返工单，登记/反冲返工单赔款金额（deduct_amount）。
 */
@Service
@Validated
public class ErpFundOtherEntryServiceImpl implements ErpFundOtherEntryService {

    private static final int AMOUNT_SCALE = 6;
    private static final String DIRECTION_IN = "IN";
    private static final String DIRECTION_OUT = "OUT";

    /**
     * 允许计入项目成本的 6 类有效成本（禁用 SUBCONTRACT / REWORK 历史类型）
     */
    private static final Set<String> ALLOWED_COST_TYPES = Set.of(
            CostTypeEnum.LABOR.getCostType(),
            CostTypeEnum.MATERIAL.getCostType(),
            CostTypeEnum.MACHINE.getCostType(),
            CostTypeEnum.EXPENSE.getCostType(),
            CostTypeEnum.TAX.getCostType(),
            CostTypeEnum.OTHER.getCostType());

    /**
     * 返工赔款业务类型（收入绑定 erp_eng_rework，回写 deduct_amount）
     */
    private static final String BIZ_TYPE_REWORK_CLAIM = "REWORK_CLAIM";

    @Resource
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpEngReworkService reworkService;
    @Resource
    private ErpFundBalanceGuard fundBalanceGuard;

    @Override
    public PageResult<FundOtherEntryRespVO> getFundOtherEntryPage(FundOtherEntryPageReqVO pageReqVO) {
        PageResult<ErpFinOtherEntryDO> pageResult = otherEntryMapper.selectPage(pageReqVO);
        return new PageResult<>(buildOtherEntryRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFundOtherEntry(FundOtherEntrySaveReqVO createReqVO) {
        // 1. 方向必须为 IN/OUT，金额必须大于 0
        if (!DIRECTION_IN.equals(createReqVO.getDirection())
                && !DIRECTION_OUT.equals(createReqVO.getDirection())) {
            throw exception(FIN_OTHER_ENTRY_DIRECTION_INVALID, createReqVO.getDirection());
        }
        // 先按落库精度归一化再校验，避免极小正数落成 0 元生效收支
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        if (createReqVO.getAmount() == null || amount.signum() <= 0) {
            throw exception(FIN_OTHER_ENTRY_AMOUNT_INVALID);
        }
        // 2. 账户存在且启用；项目存在（如填写）
        erpAdapter.validateAccount(createReqVO.getAccountId());
        if (DIRECTION_OUT.equals(createReqVO.getDirection())) {
            fundBalanceGuard.validateSufficient(createReqVO.getAccountId(), amount,
                    createReqVO.getEntryDate());
        } else {
            fundBalanceGuard.validateAccountFlowDate(createReqVO.getAccountId(),
                    createReqVO.getEntryDate());
        }
        if (createReqVO.getProjectId() != null) {
            projectService.validateProjectExists(createReqVO.getProjectId());
        }
        // 3. 入成本开关只对支出生效；收入一律不入成本（退货现金退款不写成本）
        boolean includeInCost = DIRECTION_OUT.equals(createReqVO.getDirection())
                && Boolean.TRUE.equals(createReqVO.getIncludeInCost());
        String costType = includeInCost ? createReqVO.getCostType() : null;
        validateCostFields(includeInCost, createReqVO.getProjectId(), costType);
        // 4. 关联业务字段校验与退货退款行锁校验
        String bizType = trimToNull(createReqVO.getBizType());
        Long bizId = createReqVO.getBizId();
        validateBizFields(createReqVO.getDirection(), bizType, bizId);
        ErpPurchaseReturnDO refundPurchaseReturn = null;
        if (DIRECTION_IN.equals(createReqVO.getDirection())
                && DocumentBizTypeConstants.PURCHASE_RETURN.equals(bizType)) {
            refundPurchaseReturn = validateAndLockPurchaseReturnRefund(bizId, amount);
        }
        // 5. 插入其他收支，保存即生效
        ErpFinOtherEntryDO entry = new ErpFinOtherEntryDO();
        entry.setNo(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX));
        entry.setAccountId(createReqVO.getAccountId());
        entry.setEntryDate(createReqVO.getEntryDate());
        entry.setDirection(createReqVO.getDirection());
        entry.setCategory(createReqVO.getCategory());
        entry.setAmount(amount);
        entry.setProjectId(createReqVO.getProjectId());
        entry.setIncludeInCost(includeInCost);
        entry.setCostType(costType);
        entry.setBizType(bizType);
        entry.setBizId(bizId);
        entry.setCounterparty(createReqVO.getCounterparty());
        entry.setStatus(ErpFinOtherEntryMapper.STATUS_ACTIVE);
        entry.setRemark(createReqVO.getRemark());
        otherEntryMapper.insert(entry);
        // 5.1 返工赔款收入：回写返工单累计赔款/扣款
        if (BIZ_TYPE_REWORK_CLAIM.equals(bizType)) {
            reworkService.addDeductClaim(bizId, DocumentBizTypeConstants.OTHER_ENTRY, entry.getId(), amount);
        }
        // 6. 采购退货现金退款：递增回写退货单已退金额
        if (refundPurchaseReturn != null) {
            BigDecimal newRefundPrice = normalizeAmount(refundPurchaseReturn.getRefundPrice()).add(amount);
            purchaseReturnMapper.updateById(new ErpPurchaseReturnDO()
                    .setId(refundPurchaseReturn.getId())
                    .setRefundPrice(newRefundPrice));
        }
        // 7. 计入项目成本：生效即写成本（作废时按来源反冲）
        if (includeInCost) {
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(entry.getProjectId());
            costReqVO.setCostType(costType);
            costReqVO.setCostCodeId(0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.OTHER_ENTRY);
            costReqVO.setSourceId(entry.getId());
            costReqVO.setSourceItemId(0L);
            costReqVO.setPostingVersion(0);
            costReqVO.setAmount(entry.getAmount());
            costReqVO.setBusinessDate(entry.getEntryDate());
            costReqVO.setRemark("其他支出 " + entry.getNo());
            projectCostService.addCost(costReqVO);
        }
        // 8. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OTHER_ENTRY, entry.getId(), "CREATE",
                null, ErpFinOtherEntryMapper.STATUS_ACTIVE, null, null, null);
        return entry.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidFundOtherEntry(Long id) {
        // 1. 行锁其他收支，仅已生效可作废
        ErpFinOtherEntryDO entry = otherEntryMapper.selectByIdForUpdate(id);
        if (entry == null) {
            throw exception(FIN_OTHER_ENTRY_NOT_EXISTS);
        }
        Integer fromStatus = entry.getStatus();
        if (!Objects.equals(fromStatus, ErpFinOtherEntryMapper.STATUS_ACTIVE)) {
            throw exception(FIN_OTHER_ENTRY_VOID_FAIL_STATUS, id);
        }
        // 2. 采购退货现金退款：锁退货单并校验已退金额足够扣减
        ErpPurchaseReturnDO refundPurchaseReturn = null;
        if (DIRECTION_IN.equals(entry.getDirection())
                && DocumentBizTypeConstants.PURCHASE_RETURN.equals(entry.getBizType())
                && entry.getBizId() != null) {
            refundPurchaseReturn = purchaseReturnMapper.selectByIdForUpdate(entry.getBizId());
            if (refundPurchaseReturn == null) {
                throw exception(FIN_OTHER_ENTRY_REFUND_BIZ_INVALID, entry.getBizId());
            }
            BigDecimal refundPrice = normalizeAmount(refundPurchaseReturn.getRefundPrice());
            if (refundPrice.compareTo(normalizeAmount(entry.getAmount())) < 0) {
                throw exception(FIN_OTHER_ENTRY_REFUND_EXCEED, entry.getAmount(), refundPrice);
            }
        }
        // 3. 反冲返工赔款 / 成本 / 退款后再撤回软删除（不保留作废状态）
        // 3.1 返工赔款收入撤回：反冲返工单累计赔款/扣款
        if (BIZ_TYPE_REWORK_CLAIM.equals(entry.getBizType()) && entry.getBizId() != null) {
            reworkService.reverseDeductClaim(entry.getBizId(), DocumentBizTypeConstants.OTHER_ENTRY,
                    entry.getId(), normalizeAmount(entry.getAmount()));
        }
        // 4. 入成本支出撤回：反冲成本（幂等）
        if (DIRECTION_OUT.equals(entry.getDirection())
                && Boolean.TRUE.equals(entry.getIncludeInCost())
                && entry.getProjectId() != null) {
            projectCostService.reverseCost(DocumentBizTypeConstants.OTHER_ENTRY, id);
        }
        // 5. 现金退款撤回：扣减退货单已退金额
        if (refundPurchaseReturn != null) {
            BigDecimal newRefundPrice = normalizeAmount(refundPurchaseReturn.getRefundPrice())
                    .subtract(normalizeAmount(entry.getAmount()));
            purchaseReturnMapper.updateById(new ErpPurchaseReturnDO()
                    .setId(refundPurchaseReturn.getId())
                    .setRefundPrice(normalizeAmount(newRefundPrice)));
        }
        otherEntryMapper.deleteById(id);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OTHER_ENTRY, id, "DELETE",
                fromStatus, null, null, null, null);
    }

    /**
     * 入成本字段校验：项目必填、成本类型限 6 类有效成本。
     */
    private static void validateCostFields(boolean includeInCost, Long projectId, String costType) {
        if (!includeInCost) {
            return;
        }
        if (projectId == null) {
            throw exception(FIN_OTHER_ENTRY_COST_PROJECT_REQUIRED);
        }
        if (costType == null || !ALLOWED_COST_TYPES.contains(costType)) {
            throw exception(FIN_OTHER_ENTRY_COST_TYPE_INVALID, costType);
        }
    }

    /**
     * 关联业务字段校验：仅 PURCHASE_RETURN / REWORK_CLAIM；退款绑定只允许收入。
     */
    private static void validateBizFields(String direction, String bizType, Long bizId) {
        if (bizType == null) {
            if (bizId != null) {
                throw exception(FIN_OTHER_ENTRY_BIZ_TYPE_INVALID, (Object) null);
            }
            return;
        }
        if (!DocumentBizTypeConstants.PURCHASE_RETURN.equals(bizType)
                && !BIZ_TYPE_REWORK_CLAIM.equals(bizType)) {
            throw exception(FIN_OTHER_ENTRY_BIZ_TYPE_INVALID, bizType);
        }
        if (DIRECTION_OUT.equals(direction)) {
            // 支出不允许绑定退款/赔款业务
            throw exception(FIN_OTHER_ENTRY_BIZ_TYPE_INVALID, bizType);
        }
        if ((DocumentBizTypeConstants.PURCHASE_RETURN.equals(bizType)
                || BIZ_TYPE_REWORK_CLAIM.equals(bizType)) && bizId == null) {
            throw exception(FIN_OTHER_ENTRY_BIZ_REQUIRED, bizType);
        }
    }

    /**
     * 现金退款：锁采购退货单，校验已审核且累计退款不超过退货单总额。
     *
     * @return 锁定的采购退货单（调用方负责回写 refund_price）
     */
    private ErpPurchaseReturnDO validateAndLockPurchaseReturnRefund(Long bizId, BigDecimal amount) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(bizId);
        if (purchaseReturn == null
                || !ErpAuditStatus.APPROVE.getStatus().equals(purchaseReturn.getStatus())) {
            throw exception(FIN_OTHER_ENTRY_REFUND_BIZ_INVALID, bizId);
        }
        BigDecimal refundPrice = normalizeAmount(purchaseReturn.getRefundPrice());
        BigDecimal totalPrice = normalizeAmount(purchaseReturn.getTotalPrice());
        BigDecimal availableAmount = normalizeAmount(totalPrice.subtract(refundPrice));
        if (amount.compareTo(availableAmount) > 0) {
            throw exception(FIN_OTHER_ENTRY_REFUND_EXCEED, amount, availableAmount);
        }
        return purchaseReturn;
    }

    private List<FundOtherEntryRespVO> buildOtherEntryRespVOList(List<ErpFinOtherEntryDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Set<Long> accountIds = convertSet(list, ErpFinOtherEntryDO::getAccountId);
        Map<Long, ErpAccountDO> accountMap = accountIds.isEmpty()
                ? Collections.emptyMap() : erpAdapter.getAccountMap(accountIds);
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinOtherEntryDO::getProjectId)),
                ErpProjectDO::getId);
        return BeanUtils.toBean(list, FundOtherEntryRespVO.class, vo -> {
            ErpAccountDO account = accountMap.get(vo.getAccountId());
            if (account != null) {
                vo.setAccountName(account.getName());
            }
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
        });
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
