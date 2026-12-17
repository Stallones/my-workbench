package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoicePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceReceiverTypeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinInvoiceDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinInvoiceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceDirectionEnum;
import cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceReceiverTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 发票与税费台账 Service 实现类
 *
 * 三类票：
 * - QUAL_TO_OWNER 资质→甲方：不写成本，用于未开票额与资质对外已开票统计；
 * - SELF_TO_QUAL 个体→资质：免税额内 selfTaxPaid = 0；超免税额实缴且 includeInCost 时写 TAX 成本；
 * - SUPPLIER_IN 供应商进项：采购入库自动同步（金额/票号只读），手工补录可改抬头。
 */
@Service
@Validated
public class ErpFinInvoiceServiceImpl implements ErpFinInvoiceService {

    private static final int AMOUNT_SCALE = 6;
    private static final int PERCENT_SCALE = 4;
    private static final Pattern PERIOD_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    @Resource
    private ErpFinInvoiceMapper invoiceMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpSupplierMapper supplierMapper;
    @Resource
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpProjectCostMapper projectCostMapper;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public PageResult<FinInvoiceRespVO> getFinInvoicePage(FinInvoicePageReqVO pageReqVO) {
        PageResult<ErpFinInvoiceDO> pageResult = invoiceMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public FinInvoiceRespVO getFinInvoice(Long id) {
        ErpFinInvoiceDO invoice = invoiceMapper.selectById(id);
        if (invoice == null) {
            throw exception(FIN_INVOICE_NOT_EXISTS);
        }
        return buildRespVOList(Collections.singletonList(invoice)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFinInvoice(FinInvoiceSaveReqVO createReqVO) {
        ValidatedInvoice values = validateInvoiceFields(createReqVO);
        ErpFinInvoiceDO invoice = new ErpFinInvoiceDO();
        invoice.setNo(noRedisDAO.generate(ErpNoRedisDAO.FIN_INVOICE_NO_PREFIX));
        fillInvoice(invoice, values);
        invoice.setSourceBizType(null);
        invoice.setSourceBizId(null);
        invoice.setStatus(FinInvoiceStatusEnum.ACTIVE.getStatus());
        invoiceMapper.insert(invoice);
        // 个体实缴税计入成本时写一次 TAX 分录
        postSelfTaxCost(invoice);
        documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, invoice.getId(), "CREATE",
                null, invoice.getStatus(), null, null, null);
        return invoice.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFinInvoice(FinInvoiceSaveReqVO updateReqVO) {
        // 1. 行锁校验存在且已生效
        ErpFinInvoiceDO oldInvoice = validateInvoiceForUpdate(updateReqVO.getId());
        if (!Objects.equals(oldInvoice.getStatus(), FinInvoiceStatusEnum.ACTIVE.getStatus())) {
            throw exception(FIN_INVOICE_STATUS_INVALID, updateReqVO.getId());
        }
        // 2. 全字段校验：先归一化缺省税额与空合同，避免同步发票表单未回传计算字段时误报变更
        ValidatedInvoice values = validateInvoiceFields(updateReqVO);
        // 3. 采购入库同步发票：只允许修改抬头归属，金额/票号必须回到采购入库操作
        if (DocumentBizTypeConstants.PURCHASE_IN.equals(oldInvoice.getSourceBizType())) {
            if (!isSyncedContentUnchanged(oldInvoice, values)) {
                throw exception(FIN_INVOICE_SYNCED_LOCKED, oldInvoice.getNo());
            }
            invoiceMapper.update(null, new LambdaUpdateWrapper<ErpFinInvoiceDO>()
                    .eq(ErpFinInvoiceDO::getId, oldInvoice.getId())
                    .eq(ErpFinInvoiceDO::getStatus, FinInvoiceStatusEnum.ACTIVE.getStatus())
                    .set(ErpFinInvoiceDO::getReceiverType, values.receiverType())
                    .set(ErpFinInvoiceDO::getReceiverName, values.receiverName()));
            documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, oldInvoice.getId(),
                    "UPDATE_RECEIVER", oldInvoice.getStatus(), oldInvoice.getStatus(),
                    null, values.receiverType(), null);
            return;
        }
        // 4. 手工发票：全字段更新；contractId 为空时显式置 NULL
        ErpFinInvoiceDO updateObj = new ErpFinInvoiceDO();
        updateObj.setId(oldInvoice.getId());
        fillInvoice(updateObj, values);
        updateObj.setStatus(FinInvoiceStatusEnum.ACTIVE.getStatus());
        invoiceMapper.update(updateObj, new LambdaUpdateWrapper<ErpFinInvoiceDO>()
                .eq(ErpFinInvoiceDO::getId, oldInvoice.getId())
                .eq(ErpFinInvoiceDO::getStatus, FinInvoiceStatusEnum.ACTIVE.getStatus())
                .set(values.contractId() == null, ErpFinInvoiceDO::getContractId, null));
        // 5. 成本重算：先反冲旧版本，再以新版本写入（若新发票不计成本则保持已反冲）
        projectCostService.reverseCost(DocumentBizTypeConstants.FIN_INVOICE, oldInvoice.getId());
        postSelfTaxCost(oldInvoice.getId(), values);
        documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, oldInvoice.getId(), "UPDATE",
                oldInvoice.getStatus(), oldInvoice.getStatus(), null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFinInvoice(Long id) {
        ErpFinInvoiceDO invoice = validateInvoiceForUpdate(id);
        if (DocumentBizTypeConstants.PURCHASE_IN.equals(invoice.getSourceBizType())) {
            throw exception(FIN_INVOICE_SYNCED_CANNOT_VOID, invoice.getNo());
        }
        // 逻辑删除前反冲可能存在的个体实缴税成本
        projectCostService.reverseCost(DocumentBizTypeConstants.FIN_INVOICE, id);
        invoiceMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, id, "DELETE",
                invoice.getStatus(), null, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidFinInvoice(Long id) {
        ErpFinInvoiceDO invoice = validateInvoiceForUpdate(id);
        if (!Objects.equals(invoice.getStatus(), FinInvoiceStatusEnum.ACTIVE.getStatus())) {
            throw exception(FIN_INVOICE_STATUS_INVALID, id);
        }
        if (DocumentBizTypeConstants.PURCHASE_IN.equals(invoice.getSourceBizType())) {
            throw exception(FIN_INVOICE_SYNCED_CANNOT_VOID, invoice.getNo());
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.FIN_INVOICE, id);
        invoiceMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, id, "DELETE",
                FinInvoiceStatusEnum.ACTIVE.getStatus(), null, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceiverType(FinInvoiceReceiverTypeReqVO reqVO) {
        ErpFinInvoiceDO invoice = validateInvoiceForUpdate(reqVO.getId());
        if (!Objects.equals(invoice.getStatus(), FinInvoiceStatusEnum.ACTIVE.getStatus())) {
            throw exception(FIN_INVOICE_STATUS_INVALID, reqVO.getId());
        }
        FinInvoiceDirectionEnum direction = FinInvoiceDirectionEnum.find(invoice.getDirection());
        if (direction == null) {
            throw exception(FIN_INVOICE_DIRECTION_INVALID, invoice.getDirection());
        }
        validateReceiverType(direction, reqVO.getReceiverType());
        invoiceMapper.update(null, new LambdaUpdateWrapper<ErpFinInvoiceDO>()
                .eq(ErpFinInvoiceDO::getId, invoice.getId())
                .eq(ErpFinInvoiceDO::getStatus, FinInvoiceStatusEnum.ACTIVE.getStatus())
                .set(ErpFinInvoiceDO::getReceiverType, reqVO.getReceiverType()));
        documentEventService.record(DocumentBizTypeConstants.FIN_INVOICE, invoice.getId(),
                "UPDATE_RECEIVER", invoice.getStatus(), invoice.getStatus(),
                null, reqVO.getReceiverType(), null);
    }

    // ==================== 采购入库自动同步 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncPurchaseInInvoice(ErpPurchaseInDO purchaseIn) {
        if (purchaseIn == null || purchaseIn.getId() == null) {
            return;
        }
        // 仅已收票且归属项目时同步；其余情况同步作废旧发票
        boolean received = ErpInvoiceStatusEnum.RECEIVED.getStatus()
                .equals(purchaseIn.getInvoiceStatus());
        BigDecimal totalPrice = normalizeAmount(purchaseIn.getTotalPrice());
        if (!received || purchaseIn.getProjectId() == null || totalPrice.signum() <= 0) {
            voidPurchaseInInvoice(purchaseIn.getId());
            return;
        }
        ErpFinInvoiceDO existing = invoiceMapper.selectBySource(
                DocumentBizTypeConstants.PURCHASE_IN, purchaseIn.getId());
        ErpFinInvoiceDO invoice = existing != null ? existing : new ErpFinInvoiceDO();
        if (existing == null) {
            invoice.setNo(noRedisDAO.generate(ErpNoRedisDAO.FIN_INVOICE_NO_PREFIX));
            invoice.setReceiverType(FinInvoiceReceiverTypeEnum.QUAL_COMPANY.getReceiverType());
            invoice.setReceiverName("");
        }
        // 金额按票税字段同步：含税总额 = 入库最终合计价，税额 = 合计税额（钳位到 [0, totalPrice]）
        BigDecimal taxAmount = normalizeAmount(purchaseIn.getTotalTaxPrice());
        if (taxAmount.signum() < 0) {
            taxAmount = zero();
        } else if (taxAmount.compareTo(totalPrice) > 0) {
            taxAmount = totalPrice;
        }
        BigDecimal amountTaxExcl = totalPrice.subtract(taxAmount);
        String invoiceType = ErpInvoiceTypeEnum.SPECIAL.getType().equals(purchaseIn.getInvoiceType())
                ? ErpInvoiceTypeEnum.SPECIAL.getType() : ErpInvoiceTypeEnum.NORMAL.getType();
        LocalDate invoiceDate = purchaseIn.getInvoiceDate() != null
                ? purchaseIn.getInvoiceDate()
                : purchaseIn.getArrivalDate() != null ? purchaseIn.getArrivalDate() : LocalDate.now();
        Long contractId = normalizeContractId(purchaseIn.getContractId());
        invoice.setProjectId(purchaseIn.getProjectId());
        invoice.setContractId(contractId);
        invoice.setDirection(FinInvoiceDirectionEnum.SUPPLIER_IN.getDirection());
        invoice.setIssuerName(resolveSupplierName(purchaseIn.getSupplierId()));
        invoice.setInvoiceType(invoiceType);
        invoice.setInvoiceNo(StrUtil.trimToEmpty(purchaseIn.getInvoiceNo()));
        invoice.setInvoiceDate(invoiceDate);
        invoice.setPeriodYm(invoiceDate.format(PERIOD_FORMATTER));
        invoice.setAmountTaxIncl(totalPrice);
        invoice.setTaxAmount(taxAmount);
        invoice.setAmountTaxExcl(amountTaxExcl);
        BigDecimal rawTaxPercent = amountTaxExcl.signum() > 0
                ? taxAmount.multiply(BigDecimal.valueOf(100))
                        .divide(amountTaxExcl, PERCENT_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        invoice.setTaxPercent(rawTaxPercent
                .min(BigDecimal.valueOf(100))
                .max(BigDecimal.ZERO)
                .setScale(PERCENT_SCALE, RoundingMode.HALF_UP));
        invoice.setSelfTaxPaid(zero());
        invoice.setIncludeInCost(false);
        invoice.setSourceBizType(DocumentBizTypeConstants.PURCHASE_IN);
        invoice.setSourceBizId(purchaseIn.getId());
        invoice.setFileUrl(StrUtil.trimToEmpty(purchaseIn.getInvoiceFileUrl()));
        invoice.setStatus(FinInvoiceStatusEnum.ACTIVE.getStatus());
        invoice.setRemark("采购入库 " + purchaseIn.getNo());
        if (existing == null) {
            invoiceMapper.insert(invoice);
        } else {
            // contractId 为空时显式置 NULL，避免旧同步行重同步清空合同时遗留旧值
            invoiceMapper.update(invoice, new LambdaUpdateWrapper<ErpFinInvoiceDO>()
                    .eq(ErpFinInvoiceDO::getId, existing.getId())
                    .set(contractId == null, ErpFinInvoiceDO::getContractId, null));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidPurchaseInInvoice(Long purchaseInId) {
        if (purchaseInId == null) {
            return;
        }
        ErpFinInvoiceDO invoice = invoiceMapper.selectBySource(
                DocumentBizTypeConstants.PURCHASE_IN, purchaseInId);
        if (invoice == null || !Objects.equals(invoice.getStatus(), FinInvoiceStatusEnum.ACTIVE.getStatus())) {
            return;
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.FIN_INVOICE, invoice.getId());
        invoiceMapper.deleteById(invoice.getId());
    }

    // ==================== 项目开票与税费汇总 ====================

    @Override
    public List<FinInvoiceProjectSummaryRespVO> getProjectSummary(FinInvoiceProjectSummaryReqVO reqVO) {
        String periodYm = StrUtil.trimToNull(reqVO.getPeriodYm());
        if (StrUtil.isNotBlank(periodYm) && !PERIOD_PATTERN.matcher(periodYm).matches()) {
            throw exception(FIN_INVOICE_PERIOD_INVALID, periodYm);
        }
        Collection<Long> projectFilter = reqVO.getProjectId() != null
                ? Collections.singletonList(reqVO.getProjectId()) : null;
        boolean cumulative = StrUtil.isBlank(periodYm);
        // 1. 各类聚合
        List<ErpFinInvoiceMapper.InvoiceSumRow> invoiceSums =
                invoiceMapper.selectProjectInvoiceSums(projectFilter, periodYm);
        List<ErpFinInvoiceMapper.ProjectAmountRow> outputAmounts =
                invoiceMapper.selectApprovedOutputAmounts(projectFilter, periodYm);
        List<ErpFinInvoiceMapper.ReceiptQualSumRow> receiptSums =
                invoiceMapper.selectReceiptQualSums(projectFilter, periodYm);
        List<ErpFinInvoiceMapper.ProjectAmountRow> otherTaxCostAmounts =
                invoiceMapper.selectOtherTaxCostAmounts(projectFilter, periodYm);
        List<ErpFinInvoiceMapper.ProjectAmountRow> taxCostAmounts = cumulative
                ? invoiceMapper.selectTaxCostAmounts(projectFilter, periodYm)
                : Collections.emptyList();
        // 2. 汇总涉及的项目
        Set<Long> projectIds = new LinkedHashSet<>();
        if (reqVO.getProjectId() != null) {
            projectIds.add(reqVO.getProjectId());
        }
        invoiceSums.stream().map(ErpFinInvoiceMapper.InvoiceSumRow::getProjectId).filter(Objects::nonNull)
                .forEach(projectIds::add);
        outputAmounts.stream().map(ErpFinInvoiceMapper.ProjectAmountRow::getProjectId).filter(Objects::nonNull)
                .forEach(projectIds::add);
        receiptSums.stream().map(ErpFinInvoiceMapper.ReceiptQualSumRow::getProjectId).filter(Objects::nonNull)
                .forEach(projectIds::add);
        otherTaxCostAmounts.stream().map(ErpFinInvoiceMapper.ProjectAmountRow::getProjectId).filter(Objects::nonNull)
                .forEach(projectIds::add);
        taxCostAmounts.stream().map(ErpFinInvoiceMapper.ProjectAmountRow::getProjectId).filter(Objects::nonNull)
                .forEach(projectIds::add);
        if (projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 3. 名称
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(projectIds), ErpProjectDO::getId);
        // 4. 逐项目汇总
        List<FinInvoiceProjectSummaryRespVO> result = new ArrayList<>();
        for (Long projectId : projectIds) {
            FinInvoiceProjectSummaryRespVO vo = new FinInvoiceProjectSummaryRespVO();
            vo.setProjectId(projectId);
            ErpProjectDO project = projectMap.get(projectId);
            vo.setProjectName(project != null ? project.getName() : null);
            vo.setPeriodYm(periodYm);
            // 4.1 发票维度
            BigDecimal qualToOwner = zero();
            BigDecimal qualToOwnerTax = zero();
            BigDecimal selfToQual = zero();
            BigDecimal supplierToQual = zero();
            BigDecimal supplierToSelf = zero();
            BigDecimal supplierSpecialTax = zero();
            BigDecimal selfTaxPaid = zero();
            for (ErpFinInvoiceMapper.InvoiceSumRow row : invoiceSums) {
                if (!Objects.equals(row.getProjectId(), projectId)) {
                    continue;
                }
                BigDecimal amount = normalizeAmount(row.getAmount());
                if (FinInvoiceDirectionEnum.QUAL_TO_OWNER.getDirection().equals(row.getDirection())) {
                    qualToOwner = qualToOwner.add(amount);
                    qualToOwnerTax = qualToOwnerTax.add(normalizeAmount(row.getTaxAmount()));
                } else if (FinInvoiceDirectionEnum.SELF_TO_QUAL.getDirection().equals(row.getDirection())) {
                    selfToQual = selfToQual.add(amount);
                    selfTaxPaid = selfTaxPaid.add(normalizeAmount(row.getSelfTaxPaidInCost()));
                } else if (FinInvoiceDirectionEnum.SUPPLIER_IN.getDirection().equals(row.getDirection())) {
                    if (FinInvoiceReceiverTypeEnum.QUAL_COMPANY.getReceiverType()
                            .equals(row.getReceiverType())) {
                        supplierToQual = supplierToQual.add(amount);
                    } else if (FinInvoiceReceiverTypeEnum.SELF.getReceiverType()
                            .equals(row.getReceiverType())) {
                        supplierToSelf = supplierToSelf.add(amount);
                    }
                    if (ErpInvoiceTypeEnum.SPECIAL.getType().equals(row.getInvoiceType())) {
                        supplierSpecialTax = supplierSpecialTax.add(normalizeAmount(row.getTaxAmount()));
                    }
                }
            }
            BigDecimal approvedOutput = zero();
            for (ErpFinInvoiceMapper.ProjectAmountRow row : outputAmounts) {
                if (Objects.equals(row.getProjectId(), projectId)) {
                    approvedOutput = approvedOutput.add(normalizeAmount(row.getAmount()));
                }
            }
            BigDecimal qualTaxDeduct = zero();
            BigDecimal qualMgmtFee = zero();
            for (ErpFinInvoiceMapper.ReceiptQualSumRow row : receiptSums) {
                if (Objects.equals(row.getProjectId(), projectId)) {
                    qualTaxDeduct = qualTaxDeduct.add(normalizeAmount(row.getQualTaxDeductAmount()));
                    qualMgmtFee = qualMgmtFee.add(normalizeAmount(row.getQualMgmtFeeAmount()));
                }
            }
            BigDecimal otherTaxCost = zero();
            for (ErpFinInvoiceMapper.ProjectAmountRow row : otherTaxCostAmounts) {
                if (Objects.equals(row.getProjectId(), projectId)) {
                    otherTaxCost = otherTaxCost.add(normalizeAmount(row.getAmount()));
                }
            }
            BigDecimal totalTaxCost;
            if (cumulative) {
                totalTaxCost = zero();
                for (ErpFinInvoiceMapper.ProjectAmountRow row : taxCostAmounts) {
                    if (Objects.equals(row.getProjectId(), projectId)) {
                        totalTaxCost = totalTaxCost.add(normalizeAmount(row.getAmount()));
                    }
                }
            } else {
                // 按月查询时发票按 period_ym 归集、成本按 business_date 归集，按分项求和避免跨月倒减出负值或错归为其他税金
                totalTaxCost = selfTaxPaid.add(qualTaxDeduct).add(otherTaxCost);
            }
            // 4.2 派生指标
            vo.setApprovedOutputAmount(approvedOutput);
            vo.setQualToOwnerAmount(qualToOwner);
            vo.setUnbilledOwnerAmount(approvedOutput.subtract(qualToOwner));
            vo.setQualToOwnerTaxAmount(qualToOwnerTax);
            vo.setSelfToQualAmount(selfToQual);
            vo.setSupplierToQualAmount(supplierToQual);
            vo.setSupplierToSelfAmount(supplierToSelf);
            vo.setSupplierSpecialTaxAmount(supplierSpecialTax);
            // 资质缺票只认抬头为资质公司的供应商票
            vo.setQualInvoiceGapAmount(qualToOwner.subtract(selfToQual).subtract(supplierToQual));
            vo.setSelfTaxPaidAmount(selfTaxPaid);
            vo.setQualTaxDeductAmount(qualTaxDeduct);
            vo.setQualMgmtFeeAmount(qualMgmtFee);
            vo.setTotalTaxCostAmount(totalTaxCost);
            vo.setOtherTaxCostAmount(otherTaxCost);
            result.add(vo);
        }
        result.sort((a, b) -> Long.compare(a.getProjectId(), b.getProjectId()));
        return result;
    }

    // ==================== 校验与构建 ====================

    private ErpFinInvoiceDO validateInvoiceForUpdate(Long id) {
        ErpFinInvoiceDO invoice = invoiceMapper.selectByIdForUpdate(id);
        if (invoice == null) {
            throw exception(FIN_INVOICE_NOT_EXISTS);
        }
        return invoice;
    }

    private ValidatedInvoice validateInvoiceFields(FinInvoiceSaveReqVO reqVO) {
        // 1. 项目/合同
        projectService.validateProjectExists(reqVO.getProjectId());
        Long contractId = normalizeContractId(reqVO.getContractId());
        if (contractId != null) {
            ErpContractDO contract = contractMapper.selectById(contractId);
            if (contract == null || !Objects.equals(contract.getProjectId(), reqVO.getProjectId())) {
                throw exception(FIN_INVOICE_CONTRACT_MISMATCH, contractId);
            }
        }
        // 2. 方向与受票方
        FinInvoiceDirectionEnum direction = FinInvoiceDirectionEnum.find(reqVO.getDirection());
        if (direction == null) {
            throw exception(FIN_INVOICE_DIRECTION_INVALID, reqVO.getDirection());
        }
        String receiverType = StrUtil.blankToDefault(reqVO.getReceiverType(),
                direction.getDefaultReceiverType().getReceiverType());
        validateReceiverType(direction, receiverType);
        // 3. 发票类型
        String invoiceType = StrUtil.trim(reqVO.getInvoiceType());
        if (!ErpInvoiceTypeEnum.isInvoice(invoiceType)) {
            throw exception(FIN_INVOICE_TYPE_INVALID, reqVO.getInvoiceType());
        }
        // 4. 归属月份
        String periodYm = StrUtil.trimToEmpty(reqVO.getPeriodYm());
        if (StrUtil.isBlank(periodYm)) {
            periodYm = reqVO.getInvoiceDate().format(PERIOD_FORMATTER);
        } else if (!PERIOD_PATTERN.matcher(periodYm).matches()) {
            throw exception(FIN_INVOICE_PERIOD_INVALID, periodYm);
        }
        // 5. 金额与税额
        BigDecimal amountTaxIncl = normalizeAmount(reqVO.getAmountTaxIncl());
        if (amountTaxIncl.signum() <= 0) {
            throw exception(FIN_INVOICE_AMOUNT_INVALID);
        }
        BigDecimal taxPercent = normalizePercent(reqVO.getTaxPercent());
        if (taxPercent.signum() < 0 || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw exception(FIN_INVOICE_AMOUNT_INVALID);
        }
        BigDecimal amountTaxExcl = reqVO.getAmountTaxExcl() != null
                ? normalizeAmount(reqVO.getAmountTaxExcl()) : null;
        BigDecimal taxAmount = reqVO.getTaxAmount() != null
                ? normalizeAmount(reqVO.getTaxAmount()) : null;
        if (amountTaxExcl == null && taxAmount == null) {
            if (taxPercent.signum() == 0) {
                amountTaxExcl = amountTaxIncl;
                taxAmount = zero();
            } else {
                taxAmount = amountTaxIncl.multiply(taxPercent)
                        .divide(BigDecimal.valueOf(100).add(taxPercent), AMOUNT_SCALE, RoundingMode.HALF_UP);
                amountTaxExcl = amountTaxIncl.subtract(taxAmount);
            }
        } else if (amountTaxExcl == null) {
            amountTaxExcl = amountTaxIncl.subtract(taxAmount);
        } else if (taxAmount == null) {
            taxAmount = amountTaxIncl.subtract(amountTaxExcl);
        }
        if (amountTaxExcl.signum() < 0 || taxAmount.signum() < 0
                || amountTaxIncl.compareTo(amountTaxExcl.add(taxAmount)) != 0) {
            throw exception(FIN_INVOICE_AMOUNT_INVALID);
        }
        // 6. 个体实缴税与成本标记
        BigDecimal selfTaxPaid = normalizeAmount(reqVO.getSelfTaxPaid());
        if (selfTaxPaid.signum() < 0) {
            throw exception(FIN_INVOICE_SELF_TAX_INVALID, selfTaxPaid.toPlainString());
        }
        if (selfTaxPaid.signum() > 0
                && !FinInvoiceDirectionEnum.SELF_TO_QUAL.getDirection().equals(direction.getDirection())) {
            throw exception(FIN_INVOICE_SELF_TAX_INVALID, selfTaxPaid.toPlainString());
        }
        boolean includeInCost = Boolean.TRUE.equals(reqVO.getIncludeInCost());
        if (includeInCost && (selfTaxPaid.signum() <= 0
                || !FinInvoiceDirectionEnum.SELF_TO_QUAL.getDirection().equals(direction.getDirection()))) {
            throw exception(FIN_INVOICE_COST_FLAG_INVALID);
        }
        return new ValidatedInvoice(reqVO.getProjectId(), contractId,
                direction.getDirection(), receiverType,
                StrUtil.trimToEmpty(reqVO.getIssuerName()), StrUtil.trimToEmpty(reqVO.getReceiverName()),
                invoiceType, StrUtil.trimToEmpty(reqVO.getInvoiceNo()), reqVO.getInvoiceDate(), periodYm,
                amountTaxIncl, taxPercent, amountTaxExcl, taxAmount, selfTaxPaid, includeInCost,
                StrUtil.trimToEmpty(reqVO.getFileUrl()), StrUtil.trimToEmpty(reqVO.getRemark()));
    }

    private static void validateReceiverType(FinInvoiceDirectionEnum direction, String receiverType) {
        if (!FinInvoiceReceiverTypeEnum.isValid(receiverType)) {
            throw exception(FIN_INVOICE_RECEIVER_INVALID, direction.getDirection(), receiverType);
        }
        boolean valid = switch (direction) {
            case QUAL_TO_OWNER -> FinInvoiceReceiverTypeEnum.OWNER.getReceiverType().equals(receiverType);
            case SELF_TO_QUAL -> FinInvoiceReceiverTypeEnum.QUAL_COMPANY.getReceiverType().equals(receiverType);
            case SUPPLIER_IN -> !FinInvoiceReceiverTypeEnum.OWNER.getReceiverType().equals(receiverType);
        };
        if (!valid) {
            throw exception(FIN_INVOICE_RECEIVER_INVALID, direction.getDirection(), receiverType);
        }
    }

    private static void fillInvoice(ErpFinInvoiceDO invoice, ValidatedInvoice values) {
        invoice.setProjectId(values.projectId());
        invoice.setContractId(values.contractId());
        invoice.setDirection(values.direction());
        invoice.setReceiverType(values.receiverType());
        invoice.setIssuerName(values.issuerName());
        invoice.setReceiverName(values.receiverName());
        invoice.setInvoiceType(values.invoiceType());
        invoice.setInvoiceNo(values.invoiceNo());
        invoice.setInvoiceDate(values.invoiceDate());
        invoice.setPeriodYm(values.periodYm());
        invoice.setAmountTaxIncl(values.amountTaxIncl());
        invoice.setTaxPercent(values.taxPercent());
        invoice.setAmountTaxExcl(values.amountTaxExcl());
        invoice.setTaxAmount(values.taxAmount());
        invoice.setSelfTaxPaid(values.selfTaxPaid());
        invoice.setIncludeInCost(values.includeInCost());
        invoice.setFileUrl(values.fileUrl());
        invoice.setRemark(values.remark());
    }

    /**
     * 校验采购入库同步发票的非抬头字段未被手工修改。
     */
    private static boolean isSyncedContentUnchanged(ErpFinInvoiceDO oldInvoice, ValidatedInvoice values) {
        return Objects.equals(oldInvoice.getProjectId(), values.projectId())
                && Objects.equals(normalizeContractId(oldInvoice.getContractId()),
                        normalizeContractId(values.contractId()))
                && Objects.equals(oldInvoice.getDirection(), values.direction())
                && Objects.equals(oldInvoice.getInvoiceType(), values.invoiceType())
                && Objects.equals(StrUtil.trimToEmpty(oldInvoice.getInvoiceNo()),
                        StrUtil.trimToEmpty(values.invoiceNo()))
                && Objects.equals(oldInvoice.getInvoiceDate(), values.invoiceDate())
                && normalizeAmount(oldInvoice.getAmountTaxIncl()).compareTo(values.amountTaxIncl()) == 0
                && normalizeAmount(oldInvoice.getTaxAmount()).compareTo(values.taxAmount()) == 0;
    }

    // ==================== 成本过账 ====================

    private void postSelfTaxCost(ErpFinInvoiceDO invoice) {
        if (!Boolean.TRUE.equals(invoice.getIncludeInCost())
                || normalizeAmount(invoice.getSelfTaxPaid()).signum() <= 0) {
            return;
        }
        ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
        costReqVO.setProjectId(invoice.getProjectId());
        costReqVO.setCostType(CostTypeEnum.TAX.getCostType());
        costReqVO.setCostCodeId(0L);
        costReqVO.setSourceType(DocumentBizTypeConstants.FIN_INVOICE);
        costReqVO.setSourceId(invoice.getId());
        costReqVO.setSourceItemId(0L);
        costReqVO.setPostingVersion(nextPostingVersion(invoice.getId()));
        costReqVO.setAmount(normalizeAmount(invoice.getSelfTaxPaid()));
        costReqVO.setBusinessDate(invoice.getInvoiceDate());
        costReqVO.setRemark("个体开票实缴税 " + invoice.getNo());
        projectCostService.addCost(costReqVO);
    }

    private void postSelfTaxCost(Long invoiceId, ValidatedInvoice values) {
        if (!values.includeInCost() || values.selfTaxPaid().signum() <= 0) {
            return;
        }
        ErpFinInvoiceDO existing = invoiceMapper.selectById(invoiceId);
        ErpFinInvoiceDO invoice = new ErpFinInvoiceDO();
        invoice.setId(invoiceId);
        invoice.setNo(existing != null ? existing.getNo() : String.valueOf(invoiceId));
        invoice.setProjectId(values.projectId());
        invoice.setInvoiceDate(values.invoiceDate());
        invoice.setSelfTaxPaid(values.selfTaxPaid());
        invoice.setIncludeInCost(true);
        postSelfTaxCost(invoice);
    }

    /**
     * 成本更新使用递增过账版本，避免同 6 键幂等命中旧金额；旧版本已整体反冲。
     */
    private Integer nextPostingVersion(Long invoiceId) {
        List<ErpProjectCostDO> costs = projectCostMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ErpProjectCostDO>()
                        .eq(ErpProjectCostDO::getSourceType, DocumentBizTypeConstants.FIN_INVOICE)
                        .eq(ErpProjectCostDO::getSourceId, invoiceId));
        return costs.stream()
                .map(ErpProjectCostDO::getPostingVersion)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(-1) + 1;
    }

    private String resolveSupplierName(Long supplierId) {
        if (supplierId == null) {
            return "";
        }
        ErpSupplierDO supplier = supplierMapper.selectById(supplierId);
        return supplier != null && supplier.getName() != null ? supplier.getName() : "";
    }

    // ==================== 响应转换 ====================

    private List<FinInvoiceRespVO> buildRespVOList(List<ErpFinInvoiceDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinInvoiceDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> contractIds = convertSet(list, ErpFinInvoiceDO::getContractId);
        Map<Long, ErpContractDO> contractMap = CollUtil.isEmpty(contractIds)
                ? Collections.emptyMap()
                : convertMap(contractMapper.selectByIds(contractIds), ErpContractDO::getId);
        Set<Long> purchaseInIds = convertSet(list, invoice ->
                DocumentBizTypeConstants.PURCHASE_IN.equals(invoice.getSourceBizType())
                        ? invoice.getSourceBizId() : null);
        Map<Long, ErpPurchaseInDO> purchaseInMap = CollUtil.isEmpty(purchaseInIds)
                ? Collections.emptyMap()
                : convertMap(purchaseInMapper.selectBatchIds(purchaseInIds), ErpPurchaseInDO::getId);
        Set<Long> supplierIds = convertSet(purchaseInMap.values(), ErpPurchaseInDO::getSupplierId);
        Map<Long, ErpArchiveLookupMapper.ArchiveNameRow> supplierMap = CollUtil.isEmpty(supplierIds)
                ? Collections.emptyMap()
                : convertMap(archiveLookupMapper.selectSuppliersIncludingDeleted(supplierIds),
                ErpArchiveLookupMapper.ArchiveNameRow::getId);
        return BeanUtils.toBean(list, FinInvoiceRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            ErpPurchaseInDO purchaseIn = purchaseInMap.get(vo.getSourceBizId());
            if (purchaseIn != null && DocumentBizTypeConstants.PURCHASE_IN.equals(vo.getSourceBizType())) {
                vo.setSourceBizNo(purchaseIn.getNo());
                ErpArchiveLookupMapper.ArchiveNameRow supplier = supplierMap.get(purchaseIn.getSupplierId());
                if (supplier != null) {
                    vo.setIssuerName(supplier.getName());
                }
            }
            vo.setPurchaseInSynced(DocumentBizTypeConstants.PURCHASE_IN.equals(vo.getSourceBizType()));
        });
    }

    // ==================== 工具 ====================

    private static Long normalizeContractId(Long contractId) {
        return (contractId != null && contractId > 0) ? contractId : null;
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizePercent(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 校验通过后的发票规范值
     */
    private record ValidatedInvoice(Long projectId, Long contractId, String direction, String receiverType,
                                    String issuerName, String receiverName, String invoiceType,
                                    String invoiceNo, LocalDate invoiceDate, String periodYm,
                                    BigDecimal amountTaxIncl, BigDecimal taxPercent,
                                    BigDecimal amountTaxExcl, BigDecimal taxAmount,
                                    BigDecimal selfTaxPaid, boolean includeInCost,
                                    String fileUrl, String remark) {
    }

}
