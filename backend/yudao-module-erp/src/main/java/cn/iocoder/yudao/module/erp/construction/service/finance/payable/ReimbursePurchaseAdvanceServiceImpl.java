package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PURCHASE_IN_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PURCHASE_IN_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_UNSETTLE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_PROCESS_FAIL_EXISTS_REIMBURSE;

/**
 * 报销单关联私户采购入库服务实现：集中管理预占口径、DB-1 升序行锁、核销/回退与列表填充。
 */
@Service
public class ReimbursePurchaseAdvanceServiceImpl implements ReimbursePurchaseAdvanceService {

    private final ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpPurchaseInMapper purchaseInMapper;
    private final ErpSupplierMapper supplierMapper;
    private final ErpProjectService projectService;

    public ReimbursePurchaseAdvanceServiceImpl(
            ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper,
            ErpFinReimburseMapper reimburseMapper,
            ErpPurchaseInMapper purchaseInMapper,
            ErpSupplierMapper supplierMapper,
            ErpProjectService projectService) {
        this.reimbursePurchaseInMapper = reimbursePurchaseInMapper;
        this.reimburseMapper = reimburseMapper;
        this.purchaseInMapper = purchaseInMapper;
        this.supplierMapper = supplierMapper;
        this.projectService = projectService;
    }

    @Override
    public boolean hasLinks(Long reimburseId) {
        return CollUtil.isNotEmpty(reimbursePurchaseInMapper.selectListByReimburseId(reimburseId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteLinksByReimburseId(Long reimburseId) {
        reimbursePurchaseInMapper.deleteByReimburseId(reimburseId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void validateAvailabilityForApproval(Long reimburseId, BigDecimal approvedAmount) {
        List<ErpFinReimbursePurchaseInDO> links = reimbursePurchaseInMapper.selectListByReimburseId(reimburseId);
        if (CollUtil.isEmpty(links)) {
            return;
        }
        Map<Long, BigDecimal> amountByPurchaseIn =
                ErpReimburseAllocator.allocatePurchaseIns(links, scale(approvedAmount));
        // 已审批未结清的其他报销已经预占采购应付，本次审批必须扣除，避免重复占用同一笔应付。
        Map<Long, BigDecimal> pendingByPurchaseIn = resolvePendingTransfers(reimburseId);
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
                    .subtract(pendingByPurchaseIn.getOrDefault(purchaseInId, BigDecimal.ZERO));
            if (amount.compareTo(available) > 0) {
                throw exception(REIMBURSE_PURCHASE_IN_AMOUNT_INVALID,
                        amount.toPlainString(), available.toPlainString());
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean settleLinksIfPresent(ErpFinReimburseDO reimburse) {
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseId(reimburse.getId());
        if (CollUtil.isEmpty(links)) {
            return false;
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
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revertLinks(ErpFinReimburseDO reimburse) {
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

    @Override
    public Map<Long, BigDecimal> resolvePendingTransfers(Long excludeReimburseId) {
        List<ErpFinReimburseDO> approvedReimburses =
                reimburseMapper.selectListByStatus(ReimburseStatusEnum.APPROVED.getStatus());
        if (CollUtil.isEmpty(approvedReimburses)) {
            return Collections.emptyMap();
        }
        Map<Long, ErpFinReimburseDO> approvedMap = new LinkedHashMap<>();
        for (ErpFinReimburseDO reimburse : approvedReimburses) {
            if (reimburse != null && !Objects.equals(reimburse.getId(), excludeReimburseId)) {
                approvedMap.put(reimburse.getId(), reimburse);
            }
        }
        if (approvedMap.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByReimburseIds(approvedMap.keySet());
        if (CollUtil.isEmpty(links)) {
            return Collections.emptyMap();
        }
        Map<Long, List<ErpFinReimbursePurchaseInDO>> linksByReimburse = new LinkedHashMap<>();
        for (ErpFinReimbursePurchaseInDO link : links) {
            linksByReimburse.computeIfAbsent(link.getReimburseId(), ignored -> new ArrayList<>()).add(link);
        }
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        linksByReimburse.forEach((reimburseId, reimburseLinks) -> {
            ErpFinReimburseDO reimburse = approvedMap.get(reimburseId);
            if (reimburse == null) {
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

    @Override
    public Map<Long, List<ReimbursePurchaseInRespVO>> buildPurchaseInRespVOMap(List<ErpFinReimburseDO> reimburses) {
        if (CollUtil.isEmpty(reimburses)) {
            return Collections.emptyMap();
        }
        List<ErpFinReimbursePurchaseInDO> links = reimbursePurchaseInMapper.selectListByReimburseIds(
                convertSet(reimburses, ErpFinReimburseDO::getId));
        if (CollUtil.isEmpty(links)) {
            return Collections.emptyMap();
        }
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

        Map<Long, List<ReimbursePurchaseInRespVO>> result = new LinkedHashMap<>(reimburses.size());
        for (ErpFinReimburseDO source : reimburses) {
            List<ErpFinReimbursePurchaseInDO> reimburseLinks = linksByReimburse.get(source.getId());
            if (CollUtil.isEmpty(reimburseLinks)) {
                continue;
            }
            Map<Long, BigDecimal> effectiveLinkAmounts =
                    (Objects.equals(source.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())
                            || Objects.equals(source.getStatus(), ReimburseStatusEnum.PAID.getStatus()))
                            ? ErpReimburseAllocator.allocatePurchaseIns(reimburseLinks, source.getApprovedAmount())
                            : Collections.emptyMap();
            List<ReimbursePurchaseInRespVO> purchaseIns = new ArrayList<>(reimburseLinks.size());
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
            result.put(source.getId(), purchaseIns);
        }
        return result;
    }

    @Override
    public void validateNoActiveReimburseLink(Long purchaseInId) {
        List<ErpFinReimbursePurchaseInDO> links =
                reimbursePurchaseInMapper.selectListByPurchaseInId(purchaseInId);
        if (CollUtil.isEmpty(links)) {
            return;
        }
        Set<Long> reimburseIds = convertSet(links, ErpFinReimbursePurchaseInDO::getReimburseId);
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(
                reimburseMapper.selectBatchIds(reimburseIds), ErpFinReimburseDO::getId);
        boolean active = links.stream().anyMatch(link -> {
            ErpFinReimburseDO reimburse = reimburseMap.get(link.getReimburseId());
            return reimburse != null
                    && !Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.VOIDED.getStatus());
        });
        if (active) {
            throw exception(PURCHASE_IN_PROCESS_FAIL_EXISTS_REIMBURSE, purchaseInId);
        }
    }

}
