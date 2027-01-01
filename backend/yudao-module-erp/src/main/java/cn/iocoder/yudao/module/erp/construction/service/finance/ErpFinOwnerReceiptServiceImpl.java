package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.SettlementTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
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
import java.util.HashSet;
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
 * erp 甲方收款 Service 实现类
 *
 * 锁顺序：收款头 -> 应收（id 升序）。草稿分配行落库但不更新应收；
 * 过账/追加核销在锁内逐行复核应收状态与未收金额后应用分配；
 * 作废已过账收款按应收 id 升序反冲全部有效分配。
 */
@Service
@Validated
public class ErpFinOwnerReceiptServiceImpl implements ErpFinOwnerReceiptService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpFinReceivableService receivableService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpFundBalanceGuard fundBalanceGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOwnerReceipt(OwnerReceiptSaveReqVO createReqVO) {
        // 1. 项目/合同/类型/结算方式/金额校验（毛额、净额、资质扣点三轨对齐）
        ReceiptAmounts amounts = resolveReceiptAmounts(createReqVO);
        ErpContractDO contract = validateReceiptFields(createReqVO, amounts);
        BigDecimal amount = amounts.amount();
        // 2. 草稿分配校验：只校验不应用，不更新应收
        List<ReceiptAllocationSaveReqVO> allocations = nullToEmpty(createReqVO.getAllocations());
        BigDecimal allocatedAmount = validateDraftAllocations(createReqVO.getProjectId(),
                createReqVO.getContractId(), amount, allocations, null);
        // 3. 插入收款头：单号后端生成，草稿状态
        ErpFinOwnerReceiptDO receipt = new ErpFinOwnerReceiptDO();
        receipt.setNo(noRedisDAO.generate(ErpNoRedisDAO.OWNER_RECEIPT_NO_PREFIX));
        receipt.setProjectId(createReqVO.getProjectId());
        receipt.setContractId(createReqVO.getContractId());
        receipt.setCustomerId(resolveCustomerId(createReqVO.getCustomerId(), contract));
        receipt.setReceiptType(createReqVO.getReceiptType());
        receipt.setSettlementType(createReqVO.getSettlementType());
        receipt.setAccountId(createReqVO.getAccountId());
        receipt.setReceiptDate(createReqVO.getReceiptDate());
        receipt.setAmount(amount);
        receipt.setNetCashAmount(amounts.netCash());
        receipt.setQualTaxDeductAmount(amounts.qualTaxDeduct());
        receipt.setQualMgmtFeeAmount(amounts.qualMgmt());
        receipt.setAllocatedAmount(allocatedAmount);
        receipt.setUnallocatedAmount(normalizeAmount(amount.subtract(allocatedAmount)));
        receipt.setBankTxnNo(createReqVO.getBankTxnNo());
        receipt.setStatus(OwnerReceiptStatusEnum.DRAFT.getStatus());
        receipt.setRemark(createReqVO.getRemark());
        ownerReceiptMapper.insert(receipt);
        // 4. 落库草稿分配行（status=0），过账时才应用
        saveAllocations(receipt.getId(), receipt.getProjectId(), allocations);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), "CREATE",
                null, receipt.getStatus(), null, null, null);
        return receipt.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndPostOwnerReceipt(OwnerReceiptSaveReqVO createReqVO) {
        // 自调用即可：外层事务已开启，创建/过账共享同一事务，任一步失败整体回滚
        Long id = createOwnerReceipt(createReqVO);
        postOwnerReceipt(id);
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerReceipt(OwnerReceiptSaveReqVO updateReqVO) {
        // 1. 锁收款头，仅草稿可改
        ErpFinOwnerReceiptDO oldReceipt = validateOwnerReceiptForUpdate(updateReqVO.getId());
        if (!Objects.equals(oldReceipt.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus())) {
            throw exception(OWNER_RECEIPT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 2. 同 create 校验
        ReceiptAmounts amounts = resolveReceiptAmounts(updateReqVO);
        ErpContractDO contract = validateReceiptFields(updateReqVO, amounts);
        BigDecimal amount = amounts.amount();
        List<ReceiptAllocationSaveReqVO> allocations = nullToEmpty(updateReqVO.getAllocations());
        BigDecimal allocatedAmount = validateDraftAllocations(updateReqVO.getProjectId(),
                updateReqVO.getContractId(), amount, allocations, updateReqVO.getId());
        Long customerId = resolveCustomerId(updateReqVO.getCustomerId(), contract);
        // 3. 带状态条件更新头；可空字段用 UpdateWrapper 显式置空（updateById 不写 null）
        ErpFinOwnerReceiptDO updateObj = new ErpFinOwnerReceiptDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setContractId(updateReqVO.getContractId());
        updateObj.setCustomerId(customerId);
        updateObj.setReceiptType(updateReqVO.getReceiptType());
        updateObj.setSettlementType(updateReqVO.getSettlementType());
        updateObj.setAccountId(updateReqVO.getAccountId());
        updateObj.setReceiptDate(updateReqVO.getReceiptDate());
        updateObj.setAmount(amount);
        updateObj.setNetCashAmount(amounts.netCash());
        updateObj.setQualTaxDeductAmount(amounts.qualTaxDeduct());
        updateObj.setQualMgmtFeeAmount(amounts.qualMgmt());
        updateObj.setAllocatedAmount(allocatedAmount);
        updateObj.setUnallocatedAmount(normalizeAmount(amount.subtract(allocatedAmount)));
        updateObj.setBankTxnNo(updateReqVO.getBankTxnNo());
        updateObj.setRemark(updateReqVO.getRemark());
        LambdaUpdateWrapper<ErpFinOwnerReceiptDO> updateWrapper =
                new LambdaUpdateWrapper<ErpFinOwnerReceiptDO>()
                        .eq(ErpFinOwnerReceiptDO::getId, updateReqVO.getId())
                        .eq(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.DRAFT.getStatus())
                        .set(updateReqVO.getContractId() == null,
                                ErpFinOwnerReceiptDO::getContractId, null)
                        .set(customerId == null, ErpFinOwnerReceiptDO::getCustomerId, null)
                        .set(updateReqVO.getAccountId() == null,
                                ErpFinOwnerReceiptDO::getAccountId, null)
                        .set(updateReqVO.getBankTxnNo() == null,
                                ErpFinOwnerReceiptDO::getBankTxnNo, null)
                        .set(updateReqVO.getRemark() == null, ErpFinOwnerReceiptDO::getRemark, null);
        int updated = ownerReceiptMapper.update(updateObj, updateWrapper);
        if (updated == 0) {
            throw exception(OWNER_RECEIPT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 4. 逻辑删除旧分配行后重建；不影响应收
        receiptAllocationMapper.deleteByReceiptId(updateReqVO.getId());
        saveAllocations(updateReqVO.getId(), updateReqVO.getProjectId(), allocations);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, updateReqVO.getId(), "UPDATE",
                OwnerReceiptStatusEnum.DRAFT.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnerReceipt(Long id) {
        // 1. 锁收款头，仅草稿可删
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(id);
        if (!Objects.equals(receipt.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus())) {
            throw exception(OWNER_RECEIPT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 先逻辑删除分配行（满足 V74 复合外键 fk_ralloc_rec_live），再带状态条件删除收款头；并发下 deleted == 0 触发事务回滚
        receiptAllocationMapper.deleteByReceiptId(id);
        int deleted = ownerReceiptMapper.delete(new LambdaQueryWrapper<ErpFinOwnerReceiptDO>()
                .eq(ErpFinOwnerReceiptDO::getId, id)
                .eq(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(OWNER_RECEIPT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, id, "DELETE",
                receipt.getStatus(), null, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void postOwnerReceipt(Long id) {
        // 1. 锁收款头，仅草稿可过账
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(id);
        if (!Objects.equals(receipt.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus())) {
            throw exception(OWNER_RECEIPT_POST_FAIL_STATUS, id);
        }
        // 2. 重新校验 CASH 账户（全额资质抵扣即净额为 0 时允许不填账户）
        BigDecimal netCashAmount = receipt.getNetCashAmount() != null
                ? receipt.getNetCashAmount() : receipt.getAmount();
        validateSettlementAccount(receipt.getSettlementType(), receipt.getAccountId(),
                netCashAmount, true);
        if (SettlementTypeEnum.CASH.getSettlementType().equals(receipt.getSettlementType())
                && normalizeAmount(netCashAmount).signum() > 0
                && receipt.getAccountId() != null) {
            fundBalanceGuard.validateAccountFlowDate(receipt.getAccountId(), receipt.getReceiptDate());
        }
        // 3. 读取有效分配，按应收 id 升序加锁并逐行复核
        BigDecimal amount = normalizeAmount(receipt.getAmount());
        List<ErpFinReceiptAllocationDO> allocations = sortByReceivableId(
                selectActiveAllocations(id));
        validateNoDuplicateReceivable(allocations);
        BigDecimal allocatedAmount = zero();
        for (ErpFinReceiptAllocationDO allocation : allocations) {
            BigDecimal lineAmount = normalizeAmount(allocation.getAmount());
            if (lineAmount.signum() <= 0) {
                throw exception(RECEIPT_ALLOCATION_AMOUNT_INVALID);
            }
            ErpFinReceivableDO receivable = receivableMapper
                    .selectByIdForUpdate(allocation.getReceivableId());
            validateReceivableAllocation(receipt.getProjectId(), receipt.getContractId(),
                    allocation.getReceivableId(), receivable, lineAmount);
            // 4. 应用分配：应收 received += amount、unreceived -= amount、状态重算
            receivableService.applyReceiptAllocation(allocation.getReceivableId(), lineAmount);
            allocatedAmount = allocatedAmount.add(lineAmount);
        }
        if (allocatedAmount.compareTo(amount) > 0) {
            throw exception(RECEIPT_ALLOCATION_EXCEED_UNALLOCATED);
        }
        // 5. 收款置已过账；允许 0 分配预收
        receipt.setAllocatedAmount(allocatedAmount);
        receipt.setUnallocatedAmount(normalizeAmount(amount.subtract(allocatedAmount)));
        receipt.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        receipt.setPostedTime(LocalDateTime.now());
        ownerReceiptMapper.updateById(receipt);
        // 6. 资质扣税与管理费写项目成本（应收核销仍按毛额 amount）
        postQualDeductionCosts(receipt);
        // 7. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, id, "POST",
                OwnerReceiptStatusEnum.DRAFT.getStatus(), OwnerReceiptStatusEnum.POSTED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPostOwnerReceipt(OwnerReceiptConfirmReqVO reqVO) {
        // 1. 锁单，仅待确认草稿可由出纳确认
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(reqVO.getId());
        if (!Objects.equals(receipt.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus())) {
            throw exception(OWNER_RECEIPT_CONFIRM_POST_FAIL_STATUS, reqVO.getId());
        }
        // 2. 合并出纳字段：未传字段保留草稿原值
        String settlementType = reqVO.getSettlementType() != null
                ? reqVO.getSettlementType() : receipt.getSettlementType();
        if (!SettlementTypeEnum.isValid(settlementType)) {
            throw exception(OWNER_RECEIPT_SETTLEMENT_TYPE_INVALID, settlementType);
        }
        Long accountId = reqVO.getAccountId() != null ? reqVO.getAccountId() : receipt.getAccountId();
        LocalDate receiptDate = reqVO.getReceiptDate() != null
                ? reqVO.getReceiptDate() : receipt.getReceiptDate();
        String bankTxnNo = reqVO.getBankTxnNo() != null ? reqVO.getBankTxnNo() : receipt.getBankTxnNo();
        String remark = reqVO.getRemark() != null ? reqVO.getRemark() : receipt.getRemark();
        BigDecimal qualTaxDeduct = reqVO.getQualTaxDeductAmount() != null
                ? normalizeAmount(reqVO.getQualTaxDeductAmount())
                : normalizeAmount(receipt.getQualTaxDeductAmount());
        BigDecimal qualMgmtFee = reqVO.getQualMgmtFeeAmount() != null
                ? normalizeAmount(reqVO.getQualMgmtFeeAmount())
                : normalizeAmount(receipt.getQualMgmtFeeAmount());
        BigDecimal amount = normalizeAmount(receipt.getAmount());
        if (qualTaxDeduct.signum() < 0 || qualMgmtFee.signum() < 0) {
            throw exception(OWNER_RECEIPT_QUAL_DEDUCT_INVALID, amount, receipt.getNetCashAmount(),
                    qualTaxDeduct, qualMgmtFee);
        }
        BigDecimal netCashAmount = normalizeAmount(amount.subtract(qualTaxDeduct).subtract(qualMgmtFee));
        if (netCashAmount.signum() < 0
                || amount.compareTo(netCashAmount.add(qualTaxDeduct).add(qualMgmtFee)) != 0) {
            throw exception(OWNER_RECEIPT_QUAL_DEDUCT_INVALID, amount, netCashAmount,
                    qualTaxDeduct, qualMgmtFee);
        }
        // 3. 确认前校验账户；过账方法会再次校验，保证直接过账入口也安全
        validateSettlementAccount(settlementType, accountId, netCashAmount, true);
        receipt.setSettlementType(settlementType);
        receipt.setAccountId(accountId);
        receipt.setReceiptDate(receiptDate);
        receipt.setBankTxnNo(bankTxnNo);
        receipt.setQualTaxDeductAmount(qualTaxDeduct);
        receipt.setQualMgmtFeeAmount(qualMgmtFee);
        receipt.setNetCashAmount(netCashAmount);
        receipt.setRemark(remark);
        receipt.setReturnReason("");
        ownerReceiptMapper.updateById(receipt);
        // 4. 复用现有过账：资金流水、核销、成本与状态在同一事务内完成
        postOwnerReceipt(reqVO.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnOwnerReceipt(CashSettlementReturnReqVO reqVO) {
        // 1. 锁单，待确认草稿或已过账均可退回
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(reqVO.getId());
        Integer fromStatus = receipt.getStatus();
        boolean fromDraft = Objects.equals(fromStatus, OwnerReceiptStatusEnum.DRAFT.getStatus());
        boolean fromPosted = Objects.equals(fromStatus, OwnerReceiptStatusEnum.POSTED.getStatus());
        if (!fromDraft && !fromPosted) {
            throw exception(OWNER_RECEIPT_RETURN_FAIL_STATUS, reqVO.getId());
        }
        if (fromDraft) {
            // 2a. 待确认退回：直接释放分配并软删除收款草稿（不保留作废脏单）
            receiptAllocationMapper.deleteByReceiptId(reqVO.getId());
            int deleted = ownerReceiptMapper.delete(new LambdaQueryWrapper<ErpFinOwnerReceiptDO>()
                    .eq(ErpFinOwnerReceiptDO::getId, reqVO.getId())
                    .eq(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.DRAFT.getStatus()));
            if (deleted == 0) {
                throw exception(OWNER_RECEIPT_RETURN_FAIL_STATUS, reqVO.getId());
            }
            documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), "RETURN",
                    OwnerReceiptStatusEnum.DRAFT.getStatus(), null,
                    null, reqVO.getReturnReason(), null);
            return;
        }
        // 2b. 已过账退回待确认：按应收 id 升序反冲有效分配与资质扣点成本，保留草稿供出纳修改或二次退回删除
        List<ErpFinReceiptAllocationDO> sortedAllocations =
                sortByReceivableId(selectActiveAllocations(reqVO.getId()));
        for (ErpFinReceiptAllocationDO allocation : sortedAllocations) {
            receivableService.reverseReceiptAllocation(allocation.getReceivableId(),
                    normalizeAmount(allocation.getAmount()));
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId());
        int updated = ownerReceiptMapper.update(null, new LambdaUpdateWrapper<ErpFinOwnerReceiptDO>()
                .eq(ErpFinOwnerReceiptDO::getId, receipt.getId())
                .eq(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.POSTED.getStatus())
                .set(ErpFinOwnerReceiptDO::getStatus, OwnerReceiptStatusEnum.DRAFT.getStatus())
                .set(ErpFinOwnerReceiptDO::getPostedTime, null)
                .set(ErpFinOwnerReceiptDO::getAllocatedAmount, zero())
                .set(ErpFinOwnerReceiptDO::getUnallocatedAmount, normalizeAmount(receipt.getAmount()))
                .set(ErpFinOwnerReceiptDO::getReturnReason, reqVO.getReturnReason()));
        if (updated == 0) {
            throw exception(OWNER_RECEIPT_RETURN_FAIL_STATUS, reqVO.getId());
        }
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), "RETURN",
                OwnerReceiptStatusEnum.POSTED.getStatus(), OwnerReceiptStatusEnum.DRAFT.getStatus(),
                null, reqVO.getReturnReason(), null);
    }

    /**
     * 收款过账写资质扣点成本：扣税 → TAX（sourceItemId=1），管理费 → EXPENSE（sourceItemId=2）。
     */
    private void postQualDeductionCosts(ErpFinOwnerReceiptDO receipt) {
        BigDecimal qualTaxDeduct = normalizeAmount(receipt.getQualTaxDeductAmount());
        if (qualTaxDeduct.signum() > 0) {
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(receipt.getProjectId());
            costReqVO.setCostType(CostTypeEnum.TAX.getCostType());
            costReqVO.setCostCodeId(0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.OWNER_RECEIPT);
            costReqVO.setSourceId(receipt.getId());
            costReqVO.setSourceItemId(1L);
            costReqVO.setPostingVersion(0);
            costReqVO.setAmount(qualTaxDeduct);
            costReqVO.setBusinessDate(receipt.getReceiptDate());
            costReqVO.setRemark("收款资质扣税 " + receipt.getNo());
            projectCostService.repostCost(costReqVO);
        } else {
            projectCostService.reverseCostBySourceItem(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), 1L);
        }
        BigDecimal qualMgmtFee = normalizeAmount(receipt.getQualMgmtFeeAmount());
        if (qualMgmtFee.signum() > 0) {
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(receipt.getProjectId());
            costReqVO.setCostType(CostTypeEnum.EXPENSE.getCostType());
            costReqVO.setCostCodeId(0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.OWNER_RECEIPT);
            costReqVO.setSourceId(receipt.getId());
            costReqVO.setSourceItemId(2L);
            costReqVO.setPostingVersion(0);
            costReqVO.setAmount(qualMgmtFee);
            costReqVO.setBusinessDate(receipt.getReceiptDate());
            costReqVO.setRemark("收款资质管理费 " + receipt.getNo());
            projectCostService.repostCost(costReqVO);
        } else {
            projectCostService.reverseCostBySourceItem(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), 2L);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void allocateOwnerReceipt(ReceiptAllocationReqVO reqVO) {
        // 1. 锁收款头，仅已过账可追加核销
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(reqVO.getReceiptId());
        if (!Objects.equals(receipt.getStatus(), OwnerReceiptStatusEnum.POSTED.getStatus())) {
            throw exception(OWNER_RECEIPT_POST_FAIL_STATUS, reqVO.getReceiptId());
        }
        if (CollUtil.isEmpty(reqVO.getItems())) {
            throw exception(RECEIPT_ALLOCATION_EMPTY);
        }
        // 2. 已有有效分配占用的应收不允许重复
        List<ErpFinReceiptAllocationDO> activeAllocations = selectActiveAllocations(receipt.getId());
        Set<Long> occupiedReceivableIds = convertSet(activeAllocations,
                ErpFinReceiptAllocationDO::getReceivableId);
        Set<Long> requestReceivableIds = new HashSet<>();
        List<ErpFinReceiptAllocationDO> newAllocations = new ArrayList<>();
        BigDecimal totalAmount = zero();
        for (ReceiptAllocationSaveReqVO item : reqVO.getItems()) {
            Long receivableId = item.getReceivableId();
            if (receivableId == null) {
                throw exception(RECEIPT_ALLOCATION_RECEIVABLE_INVALID, (Long) null);
            }
            BigDecimal lineAmount = normalizeAmount(item.getAmount());
            if (lineAmount.signum() <= 0) {
                throw exception(RECEIPT_ALLOCATION_AMOUNT_INVALID);
            }
            if (!requestReceivableIds.add(receivableId) || occupiedReceivableIds.contains(receivableId)) {
                throw exception(RECEIPT_ALLOCATION_DUPLICATE, receivableId);
            }
            totalAmount = totalAmount.add(lineAmount);
            newAllocations.add(ErpFinReceiptAllocationDO.builder()
                    .receiptId(receipt.getId())
                    .receivableId(receivableId)
                    .projectId(receipt.getProjectId())
                    .amount(lineAmount)
                    .status(ReceiptAllocationStatusEnum.NORMAL.getStatus())
                    .remark(item.getRemark())
                    .build());
        }
        // 3. 本次核销不得超过收款未分配余额
        BigDecimal unallocatedAmount = normalizeAmount(receipt.getUnallocatedAmount());
        if (totalAmount.compareTo(unallocatedAmount) > 0) {
            throw exception(RECEIPT_ALLOCATION_EXCEED_UNALLOCATED);
        }
        // 4. 按应收 id 升序加锁并复核
        List<ErpFinReceiptAllocationDO> sortedAllocations = sortByReceivableId(newAllocations);
        for (ErpFinReceiptAllocationDO allocation : sortedAllocations) {
            ErpFinReceivableDO receivable = receivableMapper
                    .selectByIdForUpdate(allocation.getReceivableId());
            validateReceivableAllocation(receipt.getProjectId(), receipt.getContractId(),
                    allocation.getReceivableId(), receivable, allocation.getAmount());
        }
        // 5. 插入分配行并立即应用
        for (ErpFinReceiptAllocationDO allocation : sortedAllocations) {
            try {
                receiptAllocationMapper.insert(allocation);
            } catch (DuplicateKeyException ex) {
                throw exception(RECEIPT_ALLOCATION_DUPLICATE, allocation.getReceivableId());
            }
            receivableService.applyReceiptAllocation(allocation.getReceivableId(), allocation.getAmount());
        }
        // 6. 更新收款汇总
        BigDecimal allocatedAmount = normalizeAmount(receipt.getAllocatedAmount()).add(totalAmount);
        receipt.setAllocatedAmount(allocatedAmount);
        receipt.setUnallocatedAmount(normalizeAmount(normalizeAmount(receipt.getAmount())
                .subtract(allocatedAmount)));
        ownerReceiptMapper.updateById(receipt);
        // 7. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId(), "ALLOCATE",
                OwnerReceiptStatusEnum.POSTED.getStatus(), OwnerReceiptStatusEnum.POSTED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidOwnerReceipt(Long id) {
        // 1. 锁收款头，0/10 可作废，40 再作废报错
        ErpFinOwnerReceiptDO receipt = validateOwnerReceiptForUpdate(id);
        Integer fromStatus = receipt.getStatus();
        if (!Objects.equals(fromStatus, OwnerReceiptStatusEnum.DRAFT.getStatus())
                && !Objects.equals(fromStatus, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            throw exception(OWNER_RECEIPT_VOID_FAIL_STATUS, id);
        }
        // 2. 有效分配行置作废（草稿作废也保留审计行）
        List<ErpFinReceiptAllocationDO> sortedAllocations =
                sortByReceivableId(selectActiveAllocations(id));
        for (ErpFinReceiptAllocationDO allocation : sortedAllocations) {
            allocation.setStatus(ReceiptAllocationStatusEnum.VOID.getStatus());
            receiptAllocationMapper.updateById(allocation);
        }
        // 3. 已过账：按应收 id 升序反冲有效分配，并精确反冲资质扣税/管理费成本
        if (Objects.equals(fromStatus, OwnerReceiptStatusEnum.POSTED.getStatus())) {
            for (ErpFinReceiptAllocationDO allocation : sortedAllocations) {
                receivableService.reverseReceiptAllocation(allocation.getReceivableId(),
                        normalizeAmount(allocation.getAmount()));
            }
            projectCostService.reverseCost(DocumentBizTypeConstants.OWNER_RECEIPT, receipt.getId());
        }
        // 4. 收款置作废
        receipt.setStatus(OwnerReceiptStatusEnum.VOID.getStatus());
        ownerReceiptMapper.updateById(receipt);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.OWNER_RECEIPT, id, "VOID",
                fromStatus, OwnerReceiptStatusEnum.VOID.getStatus(), null, null, null);
    }

    @Override
    public OwnerReceiptRespVO getOwnerReceipt(Long id) {
        ErpFinOwnerReceiptDO receipt = ownerReceiptMapper.selectById(id);
        if (receipt == null) {
            throw exception(OWNER_RECEIPT_NOT_EXISTS);
        }
        OwnerReceiptRespVO respVO = buildOwnerReceiptRespVOList(
                Collections.singletonList(receipt)).get(0);
        respVO.setAllocations(buildAllocationRespVOList(
                receiptAllocationMapper.selectListByReceiptId(id)));
        return respVO;
    }

    @Override
    public PageResult<OwnerReceiptRespVO> getOwnerReceiptPage(OwnerReceiptPageReqVO pageReqVO) {
        PageResult<ErpFinOwnerReceiptDO> pageResult = ownerReceiptMapper.selectPage(pageReqVO);
        return new PageResult<>(buildOwnerReceiptRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    // ========== 校验 ==========

    private ErpFinOwnerReceiptDO validateOwnerReceiptForUpdate(Long id) {
        ErpFinOwnerReceiptDO receipt = ownerReceiptMapper.selectByIdForUpdate(id);
        if (receipt == null) {
            throw exception(OWNER_RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    private ErpContractDO validateReceiptFields(OwnerReceiptSaveReqVO reqVO, ReceiptAmounts amounts) {
        // 1. 项目必须存在；合同存在且同项目
        projectService.validateProjectExists(reqVO.getProjectId());
        ErpContractDO contract = null;
        if (reqVO.getContractId() != null) {
            contract = contractMapper.selectById(reqVO.getContractId());
            if (contract == null) {
                throw exception(CONTRACT_NOT_EXISTS);
            }
            if (!Objects.equals(contract.getProjectId(), reqVO.getProjectId())) {
                throw exception(RECEIVABLE_PROJECT_MISMATCH);
            }
        }
        // 2. 收款类型/结算方式合法
        if (!OwnerReceiptTypeEnum.isValid(reqVO.getReceiptType())) {
            throw exception(OWNER_RECEIPT_TYPE_INVALID, reqVO.getReceiptType());
        }
        if (!SettlementTypeEnum.isValid(reqVO.getSettlementType())) {
            throw exception(OWNER_RECEIPT_SETTLEMENT_TYPE_INVALID, reqVO.getSettlementType());
        }
        // 3. CASH 且净额 > 0 才必填账户；全额资质抵扣净额为 0 允许无账户
        validateSettlementAccount(reqVO.getSettlementType(), reqVO.getAccountId(), amounts.netCash(), false);
        // 4. 毛额必须 > 0，且严格等于净额 + 资质扣税 + 管理费
        if (amounts.amount().signum() <= 0) {
            throw exception(OWNER_RECEIPT_AMOUNT_INVALID);
        }
        if (amounts.amount().compareTo(amounts.netCash()
                .add(amounts.qualTaxDeduct()).add(amounts.qualMgmt())) != 0) {
            throw exception(OWNER_RECEIPT_QUAL_DEDUCT_INVALID, amounts.amount(), amounts.netCash(),
                    amounts.qualTaxDeduct(), amounts.qualMgmt());
        }
        return contract;
    }

    private void validateSettlementAccount(String settlementType, Long accountId,
                                           BigDecimal netCashAmount, boolean requireCashAccount) {
        boolean hasCash = normalizeAmount(netCashAmount).signum() > 0;
        if (SettlementTypeEnum.CASH.getSettlementType().equals(settlementType)) {
            if (requireCashAccount && hasCash && accountId == null) {
                throw exception(OWNER_RECEIPT_ACCOUNT_REQUIRED);
            }
            if (accountId != null) {
                erpAdapter.validateAccount(accountId);
            }
        } else if (accountId != null) {
            throw exception(OWNER_RECEIPT_ACCOUNT_NOT_ALLOWED);
        }
    }

    /**
     * 解析收款三轨金额，100% 兼容旧调用：
     * - 只传 amount：净额 = amount，扣税/管理费 = 0；
     * - 传净额与扣费：毛额可省略，按三项求和；
     * - 同时传毛额：强校验 amount = net + tax + mgmt。
     */
    private static ReceiptAmounts resolveReceiptAmounts(OwnerReceiptSaveReqVO reqVO) {
        BigDecimal amount = reqVO.getAmount() != null ? normalizeAmount(reqVO.getAmount()) : null;
        BigDecimal netCash = reqVO.getNetCashAmount() != null
                ? normalizeAmount(reqVO.getNetCashAmount()) : null;
        BigDecimal qualTaxDeduct = reqVO.getQualTaxDeductAmount() != null
                ? normalizeAmount(reqVO.getQualTaxDeductAmount()) : null;
        BigDecimal qualMgmtFee = reqVO.getQualMgmtFeeAmount() != null
                ? normalizeAmount(reqVO.getQualMgmtFeeAmount()) : null;
        if (amount == null) {
            if (netCash == null) {
                throw exception(OWNER_RECEIPT_AMOUNT_INVALID);
            }
            qualTaxDeduct = qualTaxDeduct != null ? qualTaxDeduct : zero();
            qualMgmtFee = qualMgmtFee != null ? qualMgmtFee : zero();
            amount = normalizeAmount(netCash.add(qualTaxDeduct).add(qualMgmtFee));
        } else {
            if (netCash == null) {
                qualTaxDeduct = qualTaxDeduct != null ? qualTaxDeduct : zero();
                qualMgmtFee = qualMgmtFee != null ? qualMgmtFee : zero();
                netCash = normalizeAmount(amount.subtract(qualTaxDeduct).subtract(qualMgmtFee));
            } else {
                qualTaxDeduct = qualTaxDeduct != null ? qualTaxDeduct : zero();
                qualMgmtFee = qualMgmtFee != null ? qualMgmtFee : zero();
            }
        }
        if (netCash.signum() < 0 || qualTaxDeduct.signum() < 0 || qualMgmtFee.signum() < 0) {
            throw exception(OWNER_RECEIPT_QUAL_DEDUCT_INVALID, amount, netCash,
                    qualTaxDeduct, qualMgmtFee);
        }
        return new ReceiptAmounts(amount, netCash, qualTaxDeduct, qualMgmtFee);
    }

    /**
     * 收款金额三轨规范值
     */
    private record ReceiptAmounts(BigDecimal amount, BigDecimal netCash,
                                  BigDecimal qualTaxDeduct, BigDecimal qualMgmt) {
    }

    /**
     * 草稿分配校验：同一请求应收不重复、金额>0、应收存在且状态/项目/合同/未收金额合法、Σ分配<=收款金额。
     *
     * @return 分配合计
     */
    private BigDecimal validateDraftAllocations(Long projectId, Long contractId, BigDecimal receiptAmount,
                                                List<ReceiptAllocationSaveReqVO> allocations,
                                                Long currentReceiptId) {
        if (CollUtil.isEmpty(allocations)) {
            return zero();
        }
        Set<Long> receivableIds = new HashSet<>();
        BigDecimal totalAmount = zero();
        for (ReceiptAllocationSaveReqVO item : allocations) {
            Long receivableId = item.getReceivableId();
            if (receivableId == null) {
                throw exception(RECEIPT_ALLOCATION_RECEIVABLE_INVALID, (Long) null);
            }
            BigDecimal lineAmount = normalizeAmount(item.getAmount());
            if (lineAmount.signum() <= 0) {
                throw exception(RECEIPT_ALLOCATION_AMOUNT_INVALID);
            }
            if (!receivableIds.add(receivableId)) {
                throw exception(RECEIPT_ALLOCATION_DUPLICATE, receivableId);
            }
            ErpFinReceivableDO receivable = receivableMapper.selectById(receivableId);
            validateReceivableAllocation(projectId, contractId, receivableId, receivable, lineAmount);
            // 其他待确认收款草稿对同一应收的占用也不得超过未收金额；更新时排除自身
            DraftReservation reservation = resolveOtherDraftReservation(receivableId, currentReceiptId);
            BigDecimal unreceivedAmount = normalizeAmount(receivable.getUnreceivedAmount());
            if (lineAmount.add(reservation.amount()).compareTo(unreceivedAmount) > 0) {
                String receivableLabel = StrUtil.blankToDefault(receivable.getNo(), String.valueOf(receivableId));
                String receiptNos = String.join("、", reservation.receiptNos());
                throw exception(RECEIPT_ALLOCATION_DRAFT_RESERVED_EXCEED, receivableLabel, receiptNos,
                        lineAmount.setScale(2, RoundingMode.HALF_UP),
                        reservation.amount().setScale(2, RoundingMode.HALF_UP),
                        unreceivedAmount.setScale(2, RoundingMode.HALF_UP));
            }
            totalAmount = totalAmount.add(lineAmount);
        }
        if (totalAmount.compareTo(receiptAmount) > 0) {
            throw exception(RECEIPT_ALLOCATION_EXCEED_UNALLOCATED);
        }
        return totalAmount;
    }

    /**
     * 汇总同应收下其他待确认收款草稿的占用金额与单号。
     */
    private DraftReservation resolveOtherDraftReservation(Long receivableId, Long currentReceiptId) {
        List<ErpFinReceiptAllocationDO> allocations = receiptAllocationMapper
                .selectListByReceivableId(receivableId).stream()
                .filter(allocation -> Objects.equals(allocation.getStatus(),
                        ReceiptAllocationStatusEnum.NORMAL.getStatus()))
                .filter(allocation -> !Objects.equals(allocation.getReceiptId(), currentReceiptId))
                .toList();
        if (CollUtil.isEmpty(allocations)) {
            return new DraftReservation(zero(), Collections.emptyList());
        }
        Set<Long> receiptIds = convertSet(allocations, ErpFinReceiptAllocationDO::getReceiptId);
        Map<Long, ErpFinOwnerReceiptDO> receiptMap = convertMap(
                ownerReceiptMapper.selectBatchIds(receiptIds), ErpFinOwnerReceiptDO::getId);
        BigDecimal reserved = zero();
        Set<String> receiptNos = new LinkedHashSet<>();
        for (ErpFinReceiptAllocationDO allocation : allocations) {
            ErpFinOwnerReceiptDO receipt = receiptMap.get(allocation.getReceiptId());
            if (receipt == null || !Objects.equals(receipt.getStatus(),
                    OwnerReceiptStatusEnum.DRAFT.getStatus())) {
                continue;
            }
            reserved = reserved.add(normalizeAmount(allocation.getAmount()));
            receiptNos.add(StrUtil.isNotBlank(receipt.getNo())
                    ? receipt.getNo() : "#" + receipt.getId());
        }
        return new DraftReservation(reserved, new ArrayList<>(receiptNos));
    }

    private record DraftReservation(BigDecimal amount, List<String> receiptNos) {
    }

    private static void validateReceivableAllocation(Long projectId, Long contractId, Long receivableId,
                                                     ErpFinReceivableDO receivable, BigDecimal amount) {
        // 1. 应收存在、状态允许核销且仍有未收
        if (receivable == null || !isAllocatableStatus(receivable.getStatus())
                || normalizeAmount(receivable.getUnreceivedAmount()).signum() <= 0) {
            throw exception(RECEIPT_ALLOCATION_RECEIVABLE_INVALID, receivableId);
        }
        // 2. 同项目；收款合同非空时同合同
        if (!Objects.equals(receivable.getProjectId(), projectId)) {
            throw exception(RECEIPT_ALLOCATION_PROJECT_MISMATCH, receivableId);
        }
        if (contractId != null && !Objects.equals(receivable.getContractId(), contractId)) {
            throw exception(RECEIPT_ALLOCATION_CONTRACT_MISMATCH, receivableId);
        }
        // 3. 单行金额不得超过应收未收
        if (normalizeAmount(amount).compareTo(normalizeAmount(receivable.getUnreceivedAmount())) > 0) {
            throw exception(RECEIPT_ALLOCATION_EXCEED_UNRECEIVED, receivableId);
        }
    }

    private static boolean isAllocatableStatus(Integer status) {
        return Objects.equals(status, ReceivableStatusEnum.PENDING.getStatus())
                || Objects.equals(status, ReceivableStatusEnum.PARTIAL.getStatus());
    }

    private static void validateNoDuplicateReceivable(List<ErpFinReceiptAllocationDO> allocations) {
        Set<Long> receivableIds = new HashSet<>();
        for (ErpFinReceiptAllocationDO allocation : allocations) {
            if (!receivableIds.add(allocation.getReceivableId())) {
                throw exception(RECEIPT_ALLOCATION_DUPLICATE, allocation.getReceivableId());
            }
        }
    }

    private static List<ErpFinReceiptAllocationDO> sortByReceivableId(
            List<ErpFinReceiptAllocationDO> allocations) {
        return allocations.stream()
                .sorted(Comparator.comparing(ErpFinReceiptAllocationDO::getReceivableId))
                .toList();
    }

    private List<ErpFinReceiptAllocationDO> selectActiveAllocations(Long receiptId) {
        return receiptAllocationMapper.selectListByReceiptId(receiptId).stream()
                .filter(allocation -> Objects.equals(allocation.getStatus(),
                        ReceiptAllocationStatusEnum.NORMAL.getStatus()))
                .toList();
    }

    private void saveAllocations(Long receiptId, Long projectId,
                                 List<ReceiptAllocationSaveReqVO> allocations) {
        for (ReceiptAllocationSaveReqVO item : allocations) {
            receiptAllocationMapper.insert(ErpFinReceiptAllocationDO.builder()
                    .receiptId(receiptId)
                    .receivableId(item.getReceivableId())
                    .projectId(projectId)
                    .amount(normalizeAmount(item.getAmount()))
                    .status(ReceiptAllocationStatusEnum.NORMAL.getStatus())
                    .remark(item.getRemark())
                    .build());
        }
    }

    private static Long resolveCustomerId(Long requestedCustomerId, ErpContractDO contract) {
        if (requestedCustomerId != null) {
            return requestedCustomerId;
        }
        if (contract != null && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())) {
            return contract.getPartyId();
        }
        return null;
    }

    // ========== 响应转换 ==========

    private List<OwnerReceiptRespVO> buildOwnerReceiptRespVOList(List<ErpFinOwnerReceiptDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinOwnerReceiptDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> contractIds = convertSet(list, ErpFinOwnerReceiptDO::getContractId);
        Map<Long, ErpContractDO> contractMap = CollUtil.isEmpty(contractIds)
                ? Collections.emptyMap()
                : convertMap(contractMapper.selectByIds(contractIds), ErpContractDO::getId);
        Set<Long> customerIds = convertSet(list, ErpFinOwnerReceiptDO::getCustomerId);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap()
                : erpAdapter.getCustomerMap(customerIds);
        return BeanUtils.toBean(list, OwnerReceiptRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            ErpCustomerDO customer = customerMap.get(vo.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
            if (vo.getAccountId() != null) {
                ErpAccountDO account = erpAdapter.getAccount(vo.getAccountId());
                if (account != null) {
                    vo.setAccountName(account.getName());
                }
            }
        });
    }

    private List<ReceiptAllocationRespVO> buildAllocationRespVOList(
            List<ErpFinReceiptAllocationDO> allocations) {
        if (CollUtil.isEmpty(allocations)) {
            return Collections.emptyList();
        }
        Set<Long> receivableIds = convertSet(allocations,
                ErpFinReceiptAllocationDO::getReceivableId);
        if (CollUtil.isEmpty(receivableIds)) {
            return BeanUtils.toBean(allocations, ReceiptAllocationRespVO.class);
        }
        Map<Long, ErpFinReceivableDO> receivableMap = convertMap(
                receivableMapper.selectByIds(receivableIds), ErpFinReceivableDO::getId);
        return BeanUtils.toBean(allocations, ReceiptAllocationRespVO.class, vo -> {
            ErpFinReceivableDO receivable = receivableMap.get(vo.getReceivableId());
            if (receivable != null) {
                vo.setReceivableNo(receivable.getNo());
                vo.setDueDate(receivable.getDueDate());
            }
        });
    }

    private static List<ReceiptAllocationSaveReqVO> nullToEmpty(
            List<ReceiptAllocationSaveReqVO> allocations) {
        return allocations != null ? allocations : Collections.emptyList();
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
