package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementProjectAmountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.SourcePaymentRecord;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementItemTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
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
 * erp 机械月结 Service 实现类
 */
@Service
@Validated
public class ErpMachineSettlementServiceImpl implements ErpMachineSettlementService {

    private static final int AMOUNT_SCALE = 6;
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    @Resource
    private ErpMachineSettlementMapper settlementMapper;
    @Resource
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Resource
    private ErpMachineShiftMapper shiftMapper;
    @Resource
    private ErpMachineService machineService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private ErpConfirmUserSupport confirmUserSupport;
    @Autowired(required = false)
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSettlement(MachineSettlementSaveReqVO createReqVO) {
        validateSettlementFields(createReqVO);
        List<ErpMachineSettlementItemDO> items = buildSettlementItems(createReqVO, null);
        HeaderAmounts amounts = calculateHeaderAmounts(items);
        validateDraftPayableAmount(amounts);
        ErpMachineSettlementDO settlement = ErpMachineSettlementDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.MACHINE_SETTLEMENT_NO_PREFIX))
                .supplierId(createReqVO.getSupplierId())
                .projectId(resolveSingleProject(items))
                .contractId(createReqVO.getContractId())
                .periodYm(createReqVO.getPeriodYm())
                .settleDate(createReqVO.getSettleDate())
                .shiftAmount(amounts.shiftAmount())
                .adjustAmount(amounts.adjustAmount())
                .payableAmount(amounts.payableAmount())
                .paidAmount(zero())
                .status(MachineSettlementStatusEnum.DRAFT.getStatus())
                .remark(StrUtil.blankToDefault(createReqVO.getRemark(), ""))
                .build();
        settlementMapper.insert(settlement);
        // 先按 shift_id 升序占用台班，再写明细：避免先插明细撞唯一索引，以及并发倒序抢锁死锁
        lockAndAssignShifts(settlement.getId(), createReqVO.getSupplierId(), items);
        insertItems(settlement.getId(), items);
        return settlement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSettlement(MachineSettlementSaveReqVO updateReqVO) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(updateReqVO.getId());
        if (!Objects.equals(settlement.getStatus(), MachineSettlementStatusEnum.DRAFT.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        validateSettlementFields(updateReqVO);
        List<ErpMachineSettlementItemDO> items = buildSettlementItems(updateReqVO, settlement.getId());
        HeaderAmounts amounts = calculateHeaderAmounts(items);
        validateDraftPayableAmount(amounts);
        // 先按 shift_id 升序统一锁定新旧台班并集，再计算释放/新增差异集。
        // 这样与并发新建/修改月结保持同一锁序，避免 AB-BA 死锁。
        Set<Long> oldShiftIds = convertSet(shiftMapper.selectListBySettlementId(settlement.getId()),
                ErpMachineShiftDO::getId);
        Set<Long> newShiftIds = items.stream()
                .filter(item -> MachineSettlementItemTypeEnum.SHIFT.getType().equals(item.getItemType()))
                .map(ErpMachineSettlementItemDO::getShiftId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Set<Long> allShiftIds = new java.util.TreeSet<>(oldShiftIds);
        allShiftIds.addAll(newShiftIds);
        if (!allShiftIds.isEmpty()) {
            shiftMapper.selectListByIdsForUpdate(allShiftIds);
        }
        // 释放被移除的台班
        for (Long shiftId : oldShiftIds) {
            if (!newShiftIds.contains(shiftId)
                    && shiftMapper.releaseSettlement(shiftId, settlement.getId()) == 0) {
                throw exception(MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED, shiftId);
            }
        }
        // 明细整体替换后，再绑定新增台班（保留台班不重复加锁/改写）
        settlementItemMapper.deleteBySettlementId(settlement.getId());
        insertItems(settlement.getId(), items);
        for (Long shiftId : newShiftIds) {
            if (!oldShiftIds.contains(shiftId)
                    && shiftMapper.lockForSettlement(shiftId, settlement.getId(),
                    updateReqVO.getSupplierId()) == 0) {
                throwShiftNotAcquirable(shiftId, updateReqVO.getSupplierId());
            }
        }
        int updated = settlementMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpMachineSettlementDO>()
                        .eq(ErpMachineSettlementDO::getId, settlement.getId())
                        .eq(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.DRAFT.getStatus())
                        .set(ErpMachineSettlementDO::getSupplierId, updateReqVO.getSupplierId())
                        .set(ErpMachineSettlementDO::getProjectId, resolveSingleProject(items))
                        .set(ErpMachineSettlementDO::getContractId, updateReqVO.getContractId())
                        .set(ErpMachineSettlementDO::getPeriodYm, updateReqVO.getPeriodYm())
                        .set(ErpMachineSettlementDO::getSettleDate, updateReqVO.getSettleDate())
                        .set(ErpMachineSettlementDO::getShiftAmount, amounts.shiftAmount())
                        .set(ErpMachineSettlementDO::getAdjustAmount, amounts.adjustAmount())
                        .set(ErpMachineSettlementDO::getPayableAmount, amounts.payableAmount())
                        .set(ErpMachineSettlementDO::getRemark,
                                StrUtil.blankToDefault(updateReqVO.getRemark(), "")));
        if (updated == 0) {
            throw exception(MACHINE_SETTLEMENT_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSettlement(Long id) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(id);
        if (!Objects.equals(settlement.getStatus(), MachineSettlementStatusEnum.DRAFT.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_DELETE_FAIL_STATUS, id);
        }
        shiftMapper.releaseBySettlementId(id);
        settlementItemMapper.deleteBySettlementId(id);
        settlementMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmSettlement(Long id) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(id);
        if (!Objects.equals(settlement.getStatus(), MachineSettlementStatusEnum.DRAFT.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_CONFIRM_FAIL_STATUS, id);
        }
        List<ErpMachineSettlementItemDO> items = settlementItemMapper.selectActiveListBySettlementId(id);
        if (CollUtil.isEmpty(items)) {
            throw exception(MACHINE_SETTLEMENT_ITEMS_EMPTY);
        }
        HeaderAmounts amounts = calculateHeaderAmounts(items);
        if (amounts.payableAmount().signum() <= 0) {
            throw exception(MACHINE_SETTLEMENT_PAYABLE_NOT_POSITIVE);
        }
        // 按明细逐条写 MACHINE 成本：正数 addCost，负数 addOffsetCost；sourceItemId 精确挂明细。
        for (ErpMachineSettlementItemDO item : items) {
            if (item.getAmount().signum() > 0) {
                ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
                costReqVO.setProjectId(item.getProjectId());
                costReqVO.setCostType(CostTypeEnum.MACHINE.getCostType());
                costReqVO.setCostCodeId(0L);
                costReqVO.setSourceType(DocumentBizTypeConstants.MACHINE_SETTLEMENT);
                costReqVO.setSourceId(settlement.getId());
                costReqVO.setSourceItemId(item.getId());
                costReqVO.setAmount(scale(item.getAmount()));
                costReqVO.setBusinessDate(settlement.getSettleDate());
                costReqVO.setPostingVersion(0);
                costReqVO.setRemark(buildCostRemark(settlement, item));
                projectCostService.addCost(costReqVO);
            } else {
                ProjectCostOffsetSaveReqVO costReqVO = new ProjectCostOffsetSaveReqVO();
                costReqVO.setProjectId(item.getProjectId());
                costReqVO.setCostType(CostTypeEnum.MACHINE.getCostType());
                costReqVO.setCostCodeId(0L);
                costReqVO.setSourceType(DocumentBizTypeConstants.MACHINE_SETTLEMENT);
                costReqVO.setSourceId(settlement.getId());
                costReqVO.setSourceItemId(item.getId());
                costReqVO.setAmount(item.getAmount().abs());
                costReqVO.setBusinessDate(settlement.getSettleDate());
                costReqVO.setPostingVersion(0);
                costReqVO.setRemark(buildCostRemark(settlement, item));
                projectCostService.addOffsetCost(costReqVO);
            }
        }
        ErpConfirmUserSupport.ConfirmStamp confirmStamp = confirmUserSupport.currentStamp();
        int updated = settlementMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpMachineSettlementDO>()
                        .eq(ErpMachineSettlementDO::getId, id)
                        .eq(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.DRAFT.getStatus())
                        .set(ErpMachineSettlementDO::getShiftAmount, amounts.shiftAmount())
                        .set(ErpMachineSettlementDO::getAdjustAmount, amounts.adjustAmount())
                        .set(ErpMachineSettlementDO::getPayableAmount, amounts.payableAmount())
                        .set(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.CONFIRMED.getStatus())
                        .set(ErpMachineSettlementDO::getConfirmTime, confirmStamp.confirmTime())
                        .set(ErpMachineSettlementDO::getConfirmUserId, confirmStamp.userId())
                        .set(ErpMachineSettlementDO::getConfirmedBy, confirmStamp.nickname()));
        if (updated == 0) {
            throw exception(MACHINE_SETTLEMENT_CONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidSettlement(Long id) {
        voidSettlement(id, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidSettlement(Long id, String returnReason) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(id);
        if (!Objects.equals(settlement.getStatus(), MachineSettlementStatusEnum.CONFIRMED.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_VOID_FAIL_STATUS, id);
        }
        if (nullToZero(settlement.getPaidAmount()).signum() != 0) {
            throw exception(MACHINE_SETTLEMENT_ALREADY_PAID_CANNOT_VOID, id);
        }
        if (hasActivePayment(id)) {
            throw exception(MACHINE_SETTLEMENT_PAYMENT_EXISTS_CANNOT_VOID, id);
        }
        // 释放占坑锁并恢复台班待结算态；明细保留但 is_active = 0 以便审计。
        settlementItemMapper.deactivateBySettlementId(id);
        shiftMapper.releaseBySettlementId(id);
        projectCostService.reverseCost(DocumentBizTypeConstants.MACHINE_SETTLEMENT, id);
        int updated = settlementMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpMachineSettlementDO>()
                        .eq(ErpMachineSettlementDO::getId, id)
                        .eq(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.CONFIRMED.getStatus())
                        .set(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.VOID.getStatus()));
        if (updated == 0) {
            throw exception(MACHINE_SETTLEMENT_VOID_FAIL_STATUS, id);
        }
        if (documentEventService != null) {
            documentEventService.record(DocumentBizTypeConstants.MACHINE_SETTLEMENT, id, "RETURN",
                    MachineSettlementStatusEnum.CONFIRMED.getStatus(), MachineSettlementStatusEnum.VOID.getStatus(),
                    null, StrUtil.trimToNull(returnReason), null);
        }
    }

    @Override
    public ErpMachineSettlementDO validateSettlementExists(Long id) {
        ErpMachineSettlementDO settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw exception(MACHINE_SETTLEMENT_NOT_EXISTS);
        }
        return settlement;
    }

    @Override
    public ErpMachineSettlementDO getSettlementForUpdate(Long id) {
        ErpMachineSettlementDO settlement = settlementMapper.selectByIdForUpdate(id);
        if (settlement == null) {
            throw exception(MACHINE_SETTLEMENT_NOT_EXISTS);
        }
        return settlement;
    }

    @Override
    public List<ErpMachineSettlementItemDO> getSettlementItemList(Long settlementId) {
        validateSettlementExists(settlementId);
        return settlementItemMapper.selectActiveListBySettlementId(settlementId);
    }

    @Override
    public MachineSettlementRespVO getSettlement(Long id) {
        ErpMachineSettlementDO settlement = validateSettlementExists(id);
        MachineSettlementRespVO vo = buildRespVOList(Collections.singletonList(settlement)).get(0);
        vo.setItems(getSettlementItems(id));
        vo.setProjectAmounts(getSettlementProjectAmounts(id));
        vo.setPayments(buildPaymentRecords(id));
        return vo;
    }

    @Override
    public PageResult<MachineSettlementRespVO> getSettlementPage(MachineSettlementPageReqVO pageReqVO) {
        PageResult<ErpMachineSettlementDO> pageResult = settlementMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<MachineSettlementItemRespVO> getSettlementItems(Long settlementId) {
        validateSettlementExists(settlementId);
        List<ErpMachineSettlementItemDO> items = settlementItemMapper.selectListBySettlementId(settlementId);
        List<MachineSettlementItemRespVO> result = BeanUtils.toBean(items,
                MachineSettlementItemRespVO.class);
        fillItemNames(items, result);
        return result;
    }

    @Override
    public List<MachineSettlementProjectAmountRespVO> getSettlementProjectAmounts(Long settlementId) {
        validateSettlementExists(settlementId);
        // 作废月结明细被置 is_active=0 但保留审计行；详情按全部明细回显原始项目分摊
        List<ErpMachineSettlementItemDO> items = settlementItemMapper.selectListBySettlementId(settlementId);
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        for (ErpMachineSettlementItemDO item : items) {
            if (item.getProjectId() != null) {
                amounts.merge(item.getProjectId(), scale(item.getAmount()), BigDecimal::add);
            }
        }
        Map<Long, ErpProjectDO> projectMap = amounts.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(amounts.keySet()), ErpProjectDO::getId);
        List<MachineSettlementProjectAmountRespVO> result = new ArrayList<>();
        amounts.forEach((projectId, amount) -> {
            MachineSettlementProjectAmountRespVO vo = new MachineSettlementProjectAmountRespVO();
            vo.setProjectId(projectId);
            ErpProjectDO project = projectMap.get(projectId);
            vo.setProjectName(project != null ? project.getName() : null);
            vo.setAmount(scale(amount));
            result.add(vo);
        });
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyPayment(Long settlementId, BigDecimal amount, Long paymentId) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(settlementId);
        if (!MachineSettlementStatusEnum.isPayable(settlement.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal payableAmount = scale(settlement.getPayableAmount());
        BigDecimal paidAmount = nullToZero(settlement.getPaidAmount());
        BigDecimal remaining = payableAmount.subtract(paidAmount);
        if (payAmount.compareTo(remaining) > 0) {
            throw exception(MACHINE_SETTLEMENT_OVER_PAID, settlementId, remaining);
        }
        BigDecimal newPaidAmount = paidAmount.add(payAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        Integer newStatus = newPaidAmount.compareTo(payableAmount) >= 0
                ? MachineSettlementStatusEnum.PAID.getStatus()
                : MachineSettlementStatusEnum.PARTIAL_PAID.getStatus();
        int updated = settlementMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpMachineSettlementDO>()
                        .eq(ErpMachineSettlementDO::getId, settlementId)
                        .in(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                                MachineSettlementStatusEnum.PARTIAL_PAID.getStatus())
                        .set(ErpMachineSettlementDO::getPaidAmount, newPaidAmount)
                        .set(ErpMachineSettlementDO::getStatus, newStatus));
        if (updated == 0) {
            throw exception(MACHINE_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reversePayment(Long settlementId, BigDecimal amount, Long paymentId) {
        ErpMachineSettlementDO settlement = getSettlementForUpdate(settlementId);
        if (!MachineSettlementStatusEnum.isPosted(settlement.getStatus())
                || Objects.equals(settlement.getStatus(), MachineSettlementStatusEnum.VOID.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_REVERSE_PAYMENT_STATUS, settlementId);
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        BigDecimal payableAmount = scale(settlement.getPayableAmount());
        BigDecimal paidAmount = scale(settlement.getPaidAmount());
        // 已付金额不足以回滚时直接拒绝：max(0) 会静默吞掉差额，导致月结已付金额与付款明细不一致
        if (paidAmount.compareTo(payAmount) < 0) {
            throw exception(MACHINE_SETTLEMENT_REVERSE_AMOUNT_INVALID, settlementId,
                    payAmount.toPlainString(), paidAmount.toPlainString());
        }
        BigDecimal newPaidAmount = paidAmount.subtract(payAmount);
        Integer newStatus;
        if (newPaidAmount.signum() == 0) {
            newStatus = MachineSettlementStatusEnum.CONFIRMED.getStatus();
        } else if (newPaidAmount.compareTo(payableAmount) >= 0) {
            newStatus = MachineSettlementStatusEnum.PAID.getStatus();
        } else {
            newStatus = MachineSettlementStatusEnum.PARTIAL_PAID.getStatus();
        }
        int updated = settlementMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpMachineSettlementDO>()
                        .eq(ErpMachineSettlementDO::getId, settlementId)
                        .in(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                                MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                                MachineSettlementStatusEnum.PAID.getStatus())
                        .set(ErpMachineSettlementDO::getPaidAmount, newPaidAmount)
                        .set(ErpMachineSettlementDO::getStatus, newStatus));
        if (updated == 0) {
            throw exception(MACHINE_SETTLEMENT_REVERSE_PAYMENT_STATUS, settlementId);
        }
    }

    @Override
    public boolean hasActivePayment(Long settlementId) {
        return paymentReservationQuery != null
                && paymentReservationQuery.hasActivePayment(DocumentBizTypeConstants.MACHINE_SETTLEMENT, settlementId);
    }

    // ========== 校验与构建 ==========

    private void validateSettlementFields(MachineSettlementSaveReqVO reqVO) {
        erpAdapter.validateSupplier(reqVO.getSupplierId());
        if (StrUtil.isBlank(reqVO.getPeriodYm())) {
            throw exception(MACHINE_SETTLEMENT_PERIOD_INVALID);
        }
        try {
            YearMonth.parse(reqVO.getPeriodYm(), PERIOD_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw exception(MACHINE_SETTLEMENT_PERIOD_INVALID);
        }
        if (reqVO.getSettleDate() == null) {
            throw exception(MACHINE_SETTLEMENT_SETTLE_DATE_REQUIRED);
        }
        if (CollUtil.isEmpty(reqVO.getItems())) {
            throw exception(MACHINE_SETTLEMENT_ITEMS_EMPTY);
        }
        if (reqVO.getContractId() != null) {
            ErpContractDO contract = contractMapper.selectById(reqVO.getContractId());
            if (contract == null || !ContractTypeEnum.LEASE.getType().equals(contract.getContractType())
                    || !Objects.equals(contract.getPartyId(), reqVO.getSupplierId())) {
                throw exception(MACHINE_SETTLEMENT_CONTRACT_INVALID, reqVO.getContractId());
            }
            // 租赁合同必须已生效：草稿/已作废合同不得作为月结依据
            if (!ContractStatusEnum.EFFECTIVE.getStatus().equals(contract.getStatus())) {
                throw exception(MACHINE_SETTLEMENT_CONTRACT_STATUS_INVALID, reqVO.getContractId());
            }
        }
        // 调整项关联的机械必须为外租且供应商与月结一致，避免把自有机械/他家供应商费用混入
        for (MachineSettlementItemSaveReqVO reqItem : reqVO.getItems()) {
            if (!MachineSettlementItemTypeEnum.ADJUST.getType().equals(reqItem.getItemType())
                    || reqItem.getMachineId() == null) {
                continue;
            }
            ErpMachineDO machine = machineService.validateMachineExists(reqItem.getMachineId());
            if (!MachineOwnershipTypeEnum.LEASED.getType().equals(machine.getOwnershipType())
                    || !Objects.equals(machine.getSupplierId(), reqVO.getSupplierId())) {
                throw exception(MACHINE_SETTLEMENT_ADJUST_MACHINE_INVALID,
                        reqItem.getMachineId());
            }
        }
    }

    private List<ErpMachineSettlementItemDO> buildSettlementItems(MachineSettlementSaveReqVO reqVO,
                                                                  Long settlementId) {
        Set<Long> shiftIds = new LinkedHashSet<>();
        List<ErpMachineSettlementItemDO> items = new ArrayList<>();
        for (MachineSettlementItemSaveReqVO reqItem : reqVO.getItems()) {
            if (MachineSettlementItemTypeEnum.SHIFT.getType().equals(reqItem.getItemType())) {
                if (reqItem.getShiftId() == null) {
                    throw exception(MACHINE_SETTLEMENT_ITEM_INVALID, reqItem.getShiftId());
                }
                if (!shiftIds.add(reqItem.getShiftId())) {
                    throw exception(MACHINE_SETTLEMENT_ITEM_DUPLICATE, reqItem.getShiftId());
                }
                ErpMachineShiftDO shift = shiftMapper.selectById(reqItem.getShiftId());
                if (shift == null || !Objects.equals(shift.getStatus(), MachineShiftStatusEnum.CONFIRMED.getStatus())) {
                    throw exception(MACHINE_SETTLEMENT_SHIFT_NOT_SETTLEABLE, reqItem.getShiftId());
                }
                // V53 起台班确认即写 MACHINE_SHIFT 成本；历史月结 API 不得再次消费，避免双计。
                if (projectCostService.hasUnreversedCost(
                        DocumentBizTypeConstants.MACHINE_SHIFT, shift.getId())) {
                    throw exception(MACHINE_SETTLEMENT_SHIFT_NOT_SETTLEABLE, reqItem.getShiftId());
                }
                if (!Objects.equals(shift.getSupplierId(), reqVO.getSupplierId())) {
                    throw exception(MACHINE_SETTLEMENT_SHIFT_SUPPLIER_MISMATCH, reqItem.getShiftId());
                }
                if (shift.getSettlementId() != null && !Objects.equals(shift.getSettlementId(), settlementId)) {
                    throw exception(MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED, reqItem.getShiftId());
                }
                if (reqItem.getProjectId() == null) {
                    throw exception(MACHINE_SETTLEMENT_PROJECT_REQUIRED);
                }
                if (!Objects.equals(reqItem.getProjectId(), shift.getProjectId())) {
                    throw exception(MACHINE_SETTLEMENT_PROJECT_MISMATCH,
                            reqItem.getProjectId(), reqItem.getShiftId());
                }
                projectService.validateProjectExists(shift.getProjectId());
                items.add(ErpMachineSettlementItemDO.builder()
                        .itemType(MachineSettlementItemTypeEnum.SHIFT.getType())
                        .projectId(shift.getProjectId())
                        .shiftId(shift.getId())
                        .machineId(shift.getMachineId())
                        .workDate(shift.getWorkDate())
                        .shiftDays(scale(shift.getShiftDays()))
                        .dailyRate(scale(shift.getDailyRate()))
                        .amount(scale(shift.getAmount()))
                        .description(StrUtil.blankToDefault(shift.getWorkContent(), ""))
                        .isActive(1)
                        .remark(StrUtil.blankToDefault(reqItem.getRemark(), ""))
                        .build());
            } else if (MachineSettlementItemTypeEnum.ADJUST.getType().equals(reqItem.getItemType())) {
                if (reqItem.getProjectId() == null) {
                    throw exception(MACHINE_SETTLEMENT_PROJECT_REQUIRED);
                }
                projectService.validateProjectExists(reqItem.getProjectId());
                BigDecimal amount = scale(reqItem.getAmount());
                if (amount.signum() == 0) {
                    throw exception(MACHINE_SETTLEMENT_ADJUST_AMOUNT_INVALID);
                }
                if (StrUtil.isBlank(reqItem.getDescription())) {
                    throw exception(MACHINE_SETTLEMENT_ITEM_INVALID, reqItem.getProjectId());
                }
                if (reqItem.getMachineId() != null) {
                    machineService.validateMachineExists(reqItem.getMachineId());
                }
                items.add(ErpMachineSettlementItemDO.builder()
                        .itemType(MachineSettlementItemTypeEnum.ADJUST.getType())
                        .projectId(reqItem.getProjectId())
                        .machineId(reqItem.getMachineId())
                        .shiftDays(zero())
                        .dailyRate(zero())
                        .amount(amount)
                        .description(reqItem.getDescription())
                        .isActive(1)
                        .remark(StrUtil.blankToDefault(reqItem.getRemark(), ""))
                        .build());
            } else {
                throw exception(MACHINE_SETTLEMENT_ITEM_INVALID, reqItem.getItemType());
            }
        }
        if (items.isEmpty()) {
            throw exception(MACHINE_SETTLEMENT_ITEMS_EMPTY);
        }
        return items;
    }

    private void insertItems(Long settlementId, List<ErpMachineSettlementItemDO> items) {
        for (ErpMachineSettlementItemDO item : items) {
            item.setSettlementId(settlementId);
            settlementItemMapper.insert(item);
        }
    }

    /**
     * 按 shift_id 升序原子抢占台班；影响行数必须为 1，否则整单回滚。
     */
    private void lockAndAssignShifts(Long settlementId, Long supplierId,
                                     List<ErpMachineSettlementItemDO> items) {
        List<Long> shiftIds = items.stream()
                .filter(item -> MachineSettlementItemTypeEnum.SHIFT.getType().equals(item.getItemType()))
                .map(ErpMachineSettlementItemDO::getShiftId)
                .filter(Objects::nonNull)
                .sorted(Comparator.naturalOrder())
                .toList();
        for (Long shiftId : shiftIds) {
            int locked = shiftMapper.lockForSettlement(shiftId, settlementId, supplierId);
            if (locked == 0) {
                throwShiftNotAcquirable(shiftId, supplierId);
            }
        }
    }

    /**
     * 抢占台班失败时按实际状态抛出可定位的业务异常，避免裸 DuplicateKeyException。
     */
    private void throwShiftNotAcquirable(Long shiftId, Long supplierId) {
        ErpMachineShiftDO shift = shiftMapper.selectById(shiftId);
        if (shift == null
                || !Objects.equals(shift.getStatus(), MachineShiftStatusEnum.CONFIRMED.getStatus())) {
            throw exception(MACHINE_SETTLEMENT_SHIFT_NOT_SETTLEABLE, shiftId);
        }
        if (!Objects.equals(shift.getSupplierId(), supplierId)) {
            throw exception(MACHINE_SETTLEMENT_SHIFT_SUPPLIER_MISMATCH, shiftId);
        }
        throw exception(MACHINE_SETTLEMENT_SHIFT_ALREADY_SETTLED, shiftId);
    }

    /**
     * 草稿保存即校验应付金额非负，避免落库触发 chk_erp_machine_settlement_amounts 裸 500。
     */
    private static void validateDraftPayableAmount(HeaderAmounts amounts) {
        if (amounts.payableAmount().signum() < 0) {
            throw exception(MACHINE_SETTLEMENT_PAYABLE_NEGATIVE,
                    amounts.payableAmount().toPlainString());
        }
    }

    private static HeaderAmounts calculateHeaderAmounts(List<ErpMachineSettlementItemDO> items) {
        BigDecimal shiftAmount = zero();
        BigDecimal adjustAmount = zero();
        for (ErpMachineSettlementItemDO item : items) {
            if (MachineSettlementItemTypeEnum.SHIFT.getType().equals(item.getItemType())) {
                shiftAmount = shiftAmount.add(scale(item.getAmount()));
            } else {
                adjustAmount = adjustAmount.add(scale(item.getAmount()));
            }
        }
        return new HeaderAmounts(scale(shiftAmount), scale(adjustAmount),
                scale(shiftAmount.add(adjustAmount)));
    }

    private static Long resolveSingleProject(List<ErpMachineSettlementItemDO> items) {
        Set<Long> projectIds = new LinkedHashSet<>();
        items.forEach(item -> {
            if (item.getProjectId() != null) {
                projectIds.add(item.getProjectId());
            }
        });
        return projectIds.size() == 1 ? projectIds.iterator().next() : null;
    }

    private static String buildCostRemark(ErpMachineSettlementDO settlement, ErpMachineSettlementItemDO item) {
        String detail = MachineSettlementItemTypeEnum.SHIFT.getType().equals(item.getItemType())
                ? "台班" : StrUtil.blankToDefault(item.getDescription(), "调整");
        return "机械月结-" + settlement.getNo() + "-" + detail;
    }

    // ========== 响应组装 ==========

    private List<MachineSettlementRespVO> buildRespVOList(List<ErpMachineSettlementDO> settlements) {
        if (CollUtil.isEmpty(settlements)) {
            return Collections.emptyList();
        }
        List<MachineSettlementRespVO> result = BeanUtils.toBean(settlements, MachineSettlementRespVO.class);
        Set<Long> supplierIds = new LinkedHashSet<>();
        Set<Long> projectIds = new LinkedHashSet<>();
        Set<Long> contractIds = new LinkedHashSet<>();
        Set<Long> confirmUserIds = new LinkedHashSet<>();
        for (ErpMachineSettlementDO settlement : settlements) {
            if (settlement.getSupplierId() != null) {
                supplierIds.add(settlement.getSupplierId());
            }
            if (settlement.getProjectId() != null) {
                projectIds.add(settlement.getProjectId());
            }
            if (settlement.getContractId() != null) {
                contractIds.add(settlement.getContractId());
            }
            if (settlement.getConfirmUserId() != null) {
                confirmUserIds.add(settlement.getConfirmUserId());
            }
        }
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? Collections.emptyMap()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        Map<Long, String> confirmUserNicknameMap = confirmUserSupport
                .resolveUserNicknameMap(confirmUserIds);
        for (int i = 0; i < settlements.size(); i++) {
            ErpMachineSettlementDO settlement = settlements.get(i);
            MachineSettlementRespVO vo = result.get(i);
            ErpSupplierDO supplier = supplierMap.get(settlement.getSupplierId());
            vo.setSupplierName(supplier != null ? supplier.getName() : null);
            ErpProjectDO project = projectMap.get(settlement.getProjectId());
            vo.setProjectName(project != null ? project.getName() : null);
            ErpContractDO contract = contractMap.get(settlement.getContractId());
            vo.setContractNo(contract != null ? contract.getNo() : null);
            vo.setUnpaidAmount(scale(nullToZero(settlement.getPayableAmount())
                    .subtract(nullToZero(settlement.getPaidAmount()))));
            vo.setConfirmUserId(settlement.getConfirmUserId());
            vo.setConfirmedBy(confirmUserSupport.resolveDisplayConfirmedBy(
                    settlement.getConfirmUserId(), settlement.getConfirmedBy(),
                    confirmUserNicknameMap));
            vo.setStatusName(statusName(settlement.getStatus()));
        }
        return result;
    }

    /**
     * 结算详情附带的付款记录：按付款明细反查付款单，包含失败/作废单以便审计。
     */
    private List<MachineSettlementPaymentRespVO> buildPaymentRecords(Long settlementId) {
        if (paymentReservationQuery == null) {
            return Collections.emptyList();
        }
        List<SourcePaymentRecord> records = paymentReservationQuery.getPaymentRecords(
                DocumentBizTypeConstants.MACHINE_SETTLEMENT, settlementId);
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        List<MachineSettlementPaymentRespVO> result = new ArrayList<>(records.size());
        for (SourcePaymentRecord record : records) {
            MachineSettlementPaymentRespVO vo = new MachineSettlementPaymentRespVO();
            vo.setPaymentId(record.paymentId());
            vo.setPaymentNo(record.paymentNo());
            vo.setPaymentDate(record.paymentDate());
            vo.setAmount(scale(record.amount()));
            vo.setStatus(record.paymentStatus());
            vo.setStatusName(paymentStatusName(record.paymentStatus()));
            vo.setItemStatus(record.itemStatus());
            vo.setFailReason(record.failReason());
            result.add(vo);
        }
        return result;
    }

    private static String paymentStatusName(Integer status) {
        if (status == null) {
            return null;
        }
        for (PaymentStatusEnum value : PaymentStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return String.valueOf(status);
    }

    private void fillItemNames(List<ErpMachineSettlementItemDO> items,
                               List<MachineSettlementItemRespVO> result) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Set<Long> projectIds = new LinkedHashSet<>();
        Set<Long> machineIds = new LinkedHashSet<>();
        Set<Long> shiftIds = new LinkedHashSet<>();
        for (ErpMachineSettlementItemDO item : items) {
            if (item.getProjectId() != null) {
                projectIds.add(item.getProjectId());
            }
            if (item.getMachineId() != null) {
                machineIds.add(item.getMachineId());
            }
            if (item.getShiftId() != null) {
                shiftIds.add(item.getShiftId());
            }
        }
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Map<Long, ErpMachineDO> machineMap = machineIds.isEmpty() ? Collections.emptyMap()
                : convertMap(machineService.getMachineList(machineIds), ErpMachineDO::getId);
        Map<Long, ErpMachineShiftDO> shiftMap = shiftIds.isEmpty() ? Collections.emptyMap()
                : convertMap(shiftMapper.selectBatchIds(shiftIds), ErpMachineShiftDO::getId);
        for (int i = 0; i < items.size(); i++) {
            ErpMachineSettlementItemDO item = items.get(i);
            MachineSettlementItemRespVO vo = result.get(i);
            ErpProjectDO project = projectMap.get(item.getProjectId());
            vo.setProjectName(project != null ? project.getName() : null);
            ErpMachineDO machine = machineMap.get(item.getMachineId());
            if (machine != null) {
                vo.setMachineNo(machine.getNo());
                vo.setMachineName(machine.getName());
            }
            ErpMachineShiftDO shift = shiftMap.get(item.getShiftId());
            vo.setShiftNo(shift != null ? shift.getNo() : null);
            vo.setItemTypeName(MachineSettlementItemTypeEnum.SHIFT.getType().equals(item.getItemType())
                    ? "台班明细" : "调整扣减");
        }
    }

    private static String statusName(Integer status) {
        if (status == null) {
            return null;
        }
        for (MachineSettlementStatusEnum value : MachineSettlementStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return String.valueOf(status);
    }

    private static BigDecimal requirePositiveAmount(BigDecimal amount) {
        BigDecimal value = scale(amount);
        if (value.signum() <= 0) {
            throw exception(MACHINE_SETTLEMENT_ITEM_INVALID, amount);
        }
        return value;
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

    private record HeaderAmounts(BigDecimal shiftAmount, BigDecimal adjustAmount, BigDecimal payableAmount) {
    }

}
