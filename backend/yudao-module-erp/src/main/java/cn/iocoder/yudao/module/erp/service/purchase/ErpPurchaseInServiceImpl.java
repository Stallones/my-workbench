package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinInvoiceService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.ReimbursePurchaseAdvanceService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInInvoiceSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRegisterInvoiceReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpPreviousBStockRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockAuxConsumeService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_SOURCE_ITEM_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

// TODO 芋艿：记录操作日志

/**
 * ERP 采购入库 Service 实现类
 *
 * 一车一验收单：头带项目/合同/现场仓/到场日/车号，行维度为 BOQ MATERIAL 材料项；
 * 审核经 {@link ErpStockLedgerService} 生成 B 批次并写 70 流水，同一事务写 MATERIAL 成本；
 * 反审核写 71 并作废批次，同时按原过账版本反冲成本。
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpPurchaseInServiceImpl implements ErpPurchaseInService {

    private static final int AMOUNT_SCALE = 6;
    private static final String OWNER_TYPE_B = "B";

    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;

    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpPurchaseOrderService purchaseOrderService;
    @Resource
    private ErpAccountService accountService;
    @Resource
    private ReimbursePurchaseAdvanceService purchaseAdvanceService;
    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpStockAuxConsumeService stockAuxConsumeService;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpFinInvoiceService finInvoiceService;
    @Resource
    private ErpDocumentAttachmentService documentAttachmentService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Autowired(required = false)
    private PaymentReservationQuery paymentReservationQuery;
    @Autowired(required = false)
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseIn(ErpPurchaseInSaveReqVO createReqVO) {
        Long contractId = normalizeContractId(createReqVO.getContractId());
        // 1.1 校验采购订单已审核
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderService.validatePurchaseOrder(createReqVO.getOrderId());
        // 1.1.1 1:1 约束：采购订单只能对应一张采购入库单
        validateOrderHasNoPurchaseIn(purchaseOrder);
        // 1.2 校验表头与采购订单一致
        validateHeaderMatchesOrder(createReqVO.getProjectId(), contractId,
                createReqVO.getWarehouseId(), purchaseOrder);
        // 1.3 校验入库项的有效性
        List<ErpPurchaseInItemDO> purchaseInItems = validatePurchaseInItems(
                createReqVO.getItems(), purchaseOrder, contractId);
        // 1.4 校验结算账户与结算方式
        if (createReqVO.getAccountId() != null) {
            accountService.validateAccount(createReqVO.getAccountId());
        }
        validateSettlementMode(createReqVO);
        // 1.5 生成入库单号，并校验唯一性
        String no = noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX);
        if (purchaseInMapper.selectByNo(no) != null) {
            throw exception(PURCHASE_IN_NO_EXISTS);
        }
        assignAndValidateInKeys(no, purchaseInItems);

        // 2.1 插入入库
        List<String> attachmentUrls = PurchaseAttachmentSupport.resolveIncomingUrls(
                createReqVO.getProofImages(), createReqVO.getFileUrl());
        List<String> paymentProofUrls = PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(
                createReqVO.getPaymentProofImages());
        if (paymentProofUrls == null && documentAttachmentService != null) {
            paymentProofUrls = documentAttachmentService.listUrlsByBiz(
                    DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, purchaseOrder.getId());
        }
        ErpPurchaseInDO purchaseIn = BeanUtils.toBean(createReqVO, ErpPurchaseInDO.class, in -> in
                .setNo(no).setStatus(ErpAuditStatus.PROCESS.getStatus()).setContractId(contractId))
                .setOrderNo(purchaseOrder.getNo()).setSupplierId(purchaseOrder.getSupplierId())
                .setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(attachmentUrls));
        applyInvoiceFields(purchaseIn, createReqVO, purchaseOrder);
        calculateTotalPrice(purchaseIn, purchaseInItems, createReqVO.getDiscountPrice() != null);
        purchaseInMapper.insert(purchaseIn);
        if (documentAttachmentService != null && CollUtil.isNotEmpty(attachmentUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN,
                    purchaseIn.getId(), PurchaseAttachmentSupport.toCreateReqs(attachmentUrls));
        }
        if (documentAttachmentService != null && CollUtil.isNotEmpty(paymentProofUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF,
                    purchaseIn.getId(), PurchaseAttachmentSupport.toCreateReqs(paymentProofUrls));
        }
        // 2.2 插入入库项
        purchaseInItems.forEach(o -> o.setInId(purchaseIn.getId()));
        purchaseInItemMapper.insertBatch(purchaseInItems);

        // 3. 更新采购订单的入库数量
        updatePurchaseOrderInCount(createReqVO.getOrderId());
        return purchaseIn.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseIn(ErpPurchaseInSaveReqVO updateReqVO) {
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        // 1.1 校验存在
        ErpPurchaseInDO purchaseIn = validatePurchaseInExists(updateReqVO.getId());
        if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseIn.getStatus())) {
            throw exception(PURCHASE_IN_UPDATE_FAIL_APPROVE, purchaseIn.getNo());
        }
        // 1.2 校验采购订单已审核
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderService.validatePurchaseOrder(updateReqVO.getOrderId());
        // 1.2.1 变更来源采购订单时，校验目标订单未关联其他采购入库单
        if (ObjectUtil.notEqual(purchaseIn.getOrderId(), purchaseOrder.getId())) {
            validateOrderHasNoPurchaseIn(purchaseOrder);
        }
        // 1.3 校验表头与采购订单一致
        validateHeaderMatchesOrder(updateReqVO.getProjectId(), contractId,
                updateReqVO.getWarehouseId(), purchaseOrder);
        // 1.4 校验结算账户与结算方式
        if (updateReqVO.getAccountId() != null) {
            accountService.validateAccount(updateReqVO.getAccountId());
        }
        validateSettlementMode(updateReqVO);
        // 1.5 校验入库项的有效性
        List<ErpPurchaseInItemDO> purchaseInItems = validatePurchaseInItems(
                updateReqVO.getItems(), purchaseOrder, contractId);
        assignAndValidateInKeys(purchaseIn.getNo(), purchaseInItems);

        // 2.1 更新入库；可空字段显式置空，避免 updateById 忽略 null 导致清空失效
        List<String> incomingAttachments = PurchaseAttachmentSupport.resolveIncomingUrls(
                updateReqVO.getProofImages(), updateReqVO.getFileUrl());
        List<String> incomingPaymentProofs = PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(
                updateReqVO.getPaymentProofImages());
        ErpPurchaseInDO updateObj = BeanUtils.toBean(updateReqVO, ErpPurchaseInDO.class)
                .setContractId(contractId)
                .setOrderNo(purchaseOrder.getNo()).setSupplierId(purchaseOrder.getSupplierId());
        if (incomingAttachments != null) {
            updateObj.setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(incomingAttachments));
        }
        applyInvoiceFields(updateObj, updateReqVO, purchaseOrder);
        calculateTotalPrice(updateObj, purchaseInItems, updateReqVO.getDiscountPrice() != null);
        LambdaUpdateWrapper<ErpPurchaseInDO> updateWrapper = new LambdaUpdateWrapper<ErpPurchaseInDO>()
                .eq(ErpPurchaseInDO::getId, updateReqVO.getId())
                .set(updateObj.getAccountId() == null, ErpPurchaseInDO::getAccountId, null)
                .set(updateObj.getArrivalDate() == null, ErpPurchaseInDO::getArrivalDate, null)
                .set(updateObj.getTruckNo() == null, ErpPurchaseInDO::getTruckNo, null)
                .set(updateObj.getInvoiceDate() == null, ErpPurchaseInDO::getInvoiceDate, null)
                .set(updateObj.getOtherPrice() == null, ErpPurchaseInDO::getOtherPrice, null)
                .set(updateObj.getFileUrl() == null, ErpPurchaseInDO::getFileUrl, null)
                .set(updateObj.getAdvancePayerName() == null, ErpPurchaseInDO::getAdvancePayerName, null)
                .set(updateObj.getRemark() == null, ErpPurchaseInDO::getRemark, null);
        purchaseInMapper.update(updateObj, updateWrapper);
        if (documentAttachmentService != null) {
            if (incomingAttachments != null) {
                documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN,
                        updateReqVO.getId(), PurchaseAttachmentSupport.toCreateReqs(incomingAttachments));
            } else if (updateObj.getFileUrl() == null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN,
                        updateReqVO.getId());
            }
            if (incomingPaymentProofs != null) {
                documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF,
                        updateReqVO.getId(), PurchaseAttachmentSupport.toCreateReqs(incomingPaymentProofs));
            }
        }
        // 2.2 更新入库项
        updatePurchaseInItemList(updateReqVO.getId(), purchaseInItems);

        // 3.1 更新采购订单的入库数量
        updatePurchaseOrderInCount(updateObj.getOrderId());
        // 3.2 注意：如果采购订单编号变更了，需要更新“老”采购订单的入库数量
        if (ObjectUtil.notEqual(purchaseIn.getOrderId(), updateObj.getOrderId())) {
            updatePurchaseOrderInCount(purchaseIn.getOrderId());
        }
    }

    /**
     * 结算方式统一强制为对公应付，不再产生私户垫付待报销入库单（2A 口径）。
     */
    private static void validateSettlementMode(ErpPurchaseInSaveReqVO reqVO) {
        reqVO.setSettlementMode(PurchaseSettlementModeEnum.PAYABLE.getMode());
        reqVO.setAdvancePayerName(null);
    }

    /**
     * 入库票税初始化：发票类型为空继承采购订单；收票状态按类型与发票号推导。
     */
    private void applyInvoiceFields(ErpPurchaseInDO target, ErpPurchaseInSaveReqVO reqVO,
                                    ErpPurchaseOrderDO purchaseOrder) {
        String invoiceType = StrUtil.isBlank(reqVO.getInvoiceType())
                ? purchaseOrder.getInvoiceType() : reqVO.getInvoiceType().trim();
        if (StrUtil.isBlank(invoiceType)) {
            invoiceType = ErpInvoiceTypeEnum.NONE.getType();
        }
        validateInvoiceType(invoiceType);
        String invoiceStatus;
        if (ErpInvoiceTypeEnum.NONE.getType().equals(invoiceType)) {
            invoiceStatus = ErpInvoiceStatusEnum.NOT_REQUIRED.getStatus();
        } else {
            invoiceStatus = StrUtil.isNotBlank(reqVO.getInvoiceNo())
                    ? ErpInvoiceStatusEnum.RECEIVED.getStatus()
                    : ErpInvoiceStatusEnum.UNRECEIVED.getStatus();
        }
        target.setInvoiceType(invoiceType);
        target.setInvoiceStatus(invoiceStatus);
        target.setInvoiceNo(StrUtil.trimToEmpty(reqVO.getInvoiceNo()));
        target.setInvoiceDate(reqVO.getInvoiceDate());
        target.setInvoiceFileUrl(StrUtil.trimToEmpty(reqVO.getInvoiceFileUrl()));
    }

    private void calculateTotalPrice(ErpPurchaseInDO purchaseIn, List<ErpPurchaseInItemDO> purchaseInItems,
                                     boolean useExplicitDiscountPrice) {
        purchaseIn.setTotalCount(getSumValue(purchaseInItems, ErpPurchaseInItemDO::getCount, BigDecimal::add));
        purchaseIn.setTotalProductPrice(getSumValue(purchaseInItems, ErpPurchaseInItemDO::getTotalPrice, BigDecimal::add, BigDecimal.ZERO));
        purchaseIn.setTotalTaxPrice(getSumValue(purchaseInItems, ErpPurchaseInItemDO::getTaxPrice, BigDecimal::add, BigDecimal.ZERO));
        BigDecimal gross = purchaseIn.getTotalProductPrice().add(purchaseIn.getTotalTaxPrice());
        // 计算优惠/抹零价格
        if (useExplicitDiscountPrice) {
            BigDecimal discountPrice = nullToZero(purchaseIn.getDiscountPrice()).setScale(2, RoundingMode.HALF_UP);
            if (discountPrice.signum() < 0 || discountPrice.compareTo(gross) > 0) {
                throw exception(PURCHASE_IN_DISCOUNT_PRICE_INVALID, discountPrice, gross);
            }
            purchaseIn.setDiscountPrice(discountPrice);
            purchaseIn.setDiscountPercent(gross.signum() > 0 && discountPrice.signum() > 0
                    ? discountPrice.multiply(BigDecimal.valueOf(100)).divide(gross, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO);
        } else {
            if (purchaseIn.getDiscountPercent() == null) {
                purchaseIn.setDiscountPercent(BigDecimal.ZERO);
            }
            purchaseIn.setDiscountPrice(MoneyUtils.priceMultiplyPercent(gross, purchaseIn.getDiscountPercent()));
        }
        purchaseIn.setTotalPrice(gross.subtract(purchaseIn.getDiscountPrice())
                .add(nullToZero(purchaseIn.getOtherPrice())));
    }

    private void updatePurchaseOrderInCount(Long orderId) {
        // 1.1 查询已审核入库单，计算入库进度
        List<ErpPurchaseInDO> approvedIns = purchaseInMapper.selectListByOrderIdAndStatus(
                orderId, ErpAuditStatus.APPROVE.getStatus());
        Map<Long, BigDecimal> inCountMap = purchaseInItemMapper.selectOrderItemCountSumMapByInIds(
                convertList(approvedIns, ErpPurchaseInDO::getId));
        // 1.2 查询全部入库单，计算占用数量
        List<ErpPurchaseInDO> allIns = purchaseInMapper.selectListByOrderId(orderId);
        Map<Long, BigDecimal> allCountMap = purchaseInItemMapper.selectOrderItemCountSumMapByInIds(
                convertList(allIns, ErpPurchaseInDO::getId));
        // 1.3 校验全部入库数量未超过采购订单项数量
        List<ErpPurchaseOrderItemDO> orderItems = purchaseOrderService.getPurchaseOrderItemListByOrderId(orderId);
        for (ErpPurchaseOrderItemDO item : orderItems) {
            BigDecimal allCount = allCountMap.getOrDefault(item.getId(), BigDecimal.ZERO);
            if (allCount.compareTo(item.getCount()) > 0) {
                throw exception(PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED,
                        item.getItemName(), item.getCount());
            }
        }

        // 2. 更新采购订单的入库数量
        purchaseOrderService.updatePurchaseOrderInCount(orderId, inCountMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseInStatus(Long id, Integer status) {
        updatePurchaseInStatus(id, status, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseInStatus(Long id, Integer status, List<Long> clearPreviousBoqItemIds) {
        boolean approve = ErpAuditStatus.APPROVE.getStatus().equals(status);
        // 1.1 行锁校验存在：防止与统一付款回写 payment_price / 其他审核并发产生 TOCTOU
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(id);
        if (purchaseIn == null) {
            throw exception(PURCHASE_IN_NOT_EXISTS);
        }
        // 1.2 校验状态
        if (purchaseIn.getStatus().equals(status)) {
            throw exception(approve ? PURCHASE_IN_APPROVE_FAIL : PURCHASE_IN_PROCESS_FAIL);
        }
        // 1.2.1 审核前校验父采购订单仍为已审核状态
        if (approve) {
            purchaseOrderService.validatePurchaseOrder(purchaseIn.getOrderId());
        }
        // 1.3 校验已付款与待出纳确认付款单
        if (!approve && purchaseIn.getPaymentPrice().compareTo(BigDecimal.ZERO) > 0) {
            throw exception(PURCHASE_IN_PROCESS_FAIL_EXISTS_PAYMENT);
        }
        if (!approve && paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(DocumentBizTypeConstants.PURCHASE_IN, id)) {
            throw exception(PURCHASE_IN_PROCESS_FAIL_PENDING_PAYMENT, purchaseIn.getNo());
        }
        // 1.3.1 已关联报销的采购入库不允许反审核，否则后续报销结清无法回写供应商应付
        if (!approve) {
            validateNoActiveReimburseLink(id);
        }
        // 1.3.2 存在关联采购退货单时不允许反审核，避免退货批次脱离原入库批次
        if (!approve) {
            validateNoActivePurchaseReturn(purchaseIn);
        }
        List<ErpPurchaseInItemDO> purchaseInItems = purchaseInItemMapper.selectListByInId(id);

        // 2. 更新状态；审核时递增过账版本
        int nextVersion = nullToZeroInt(purchaseIn.getPostingVersion()) + 1;
        ErpPurchaseInDO updateObj = new ErpPurchaseInDO().setStatus(status);
        if (approve) {
            updateObj.setPostingVersion(nextVersion);
        }
        int updateCount = purchaseInMapper.updateByIdAndStatus(id, purchaseIn.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(approve ? PURCHASE_IN_APPROVE_FAIL : PURCHASE_IN_PROCESS_FAIL);
        }

        // 3. 库存过账 / 反冲
        if (approve) {
            // 3.1 同一事务内先核销前批 B 料（130），再入新批次（70），严格保证 FIFO 时间顺序
            clearPreviousBStock(purchaseIn, purchaseInItems, clearPreviousBoqItemIds);
            postPurchaseIn(purchaseIn, purchaseInItems, nextVersion);
            // 成本过账：批次成本 == totalPrice，同一事务写 MATERIAL 成本（v 为本次审核版本）
            postPurchaseInCost(purchaseIn, nextVersion);
            // 已收票时自动同步 SUPPLIER_IN 发票台账（未收票则作废旧同步票）
            finInvoiceService.syncPurchaseInInvoice(purchaseIn);
        } else {
            reversePurchaseIn(purchaseIn);
            // 成本反冲：使用单据当前 postingVersion（审核时写入的版本），不能使用 nextVersion
            projectCostService.reverseCost(DocumentBizTypeConstants.PURCHASE_IN, purchaseIn.getId(),
                    nullToZeroInt(purchaseIn.getPostingVersion()));
            // 反审核同步作废采购入库发票（无同步票时为空操作）
            finInvoiceService.voidPurchaseInInvoice(purchaseIn.getId());
        }

        // 4. 更新采购订单的入库数量
        updatePurchaseOrderInCount(purchaseIn.getOrderId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPurchaseInToOrder(Long id) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(id);
        if (purchaseIn == null) {
            throw exception(PURCHASE_IN_NOT_EXISTS);
        }
        validateNoActivePurchaseReturn(purchaseIn);
        // 1. 已入库单先反审核（校验未付款、未关联报销，反冲库存、成本与同步票，并重算订单 inCount）
        if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseIn.getStatus())) {
            updatePurchaseInStatus(id, ErpAuditStatus.PROCESS.getStatus(), null);
        } else {
            if (nullToZero(purchaseIn.getPaymentPrice()).signum() > 0) {
                throw exception(PURCHASE_IN_PROCESS_FAIL_EXISTS_PAYMENT);
            }
            validateNoActiveReimburseLink(id);
        }
        // 2. 删除该入库单及其明细/附件并同步订单入库数量
        purchaseInItemMapper.deleteByInId(id);
        if (documentAttachmentService != null) {
            documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN, id);
            documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF, id);
        }
        purchaseInMapper.deleteById(id);
        Long orderId = purchaseIn.getOrderId();
        if (orderId != null) {
            updatePurchaseOrderInCount(orderId);
            // 3. 若关联采购订单下已无其他入库单且仍为已确认状态，则连带反审批回待确认草稿
            if (CollUtil.isEmpty(purchaseInMapper.selectListByOrderId(orderId))) {
                ErpPurchaseOrderDO order = purchaseOrderService.getPurchaseOrder(orderId);
                if (order != null && ErpAuditStatus.APPROVE.getStatus().equals(order.getStatus())) {
                    purchaseOrderService.updatePurchaseOrderStatus(orderId, ErpAuditStatus.PROCESS.getStatus());
                }
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPendingPurchaseInToOrder(Long id) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(id);
        if (purchaseIn == null) {
            throw exception(PURCHASE_IN_NOT_EXISTS);
        }
        if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseIn.getStatus())) {
            throw exception(cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
        }
        returnPurchaseInToOrder(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPurchaseInFromPayable(Long id, String returnReason) {
        updatePurchaseInStatus(id, ErpAuditStatus.PROCESS.getStatus(), null);
        if (documentEventService != null) {
            documentEventService.record(DocumentBizTypeConstants.PURCHASE_IN, id, "RETURN",
                    ErpAuditStatus.APPROVE.getStatus(), ErpAuditStatus.PROCESS.getStatus(),
                    null, StrUtil.trimToNull(returnReason), null);
        }
    }

    /**
     * 采购入库被未作废报销单关联时禁止反审核；需先删除草稿或退回已审批单据。
     */
    private void validateNoActiveReimburseLink(Long purchaseInId) {
        if (purchaseAdvanceService != null) {
            purchaseAdvanceService.validateNoActiveReimburseLink(purchaseInId);
        }
    }

    private void validateNoActivePurchaseReturn(ErpPurchaseInDO purchaseIn) {
        if (purchaseIn.getOrderId() == null) {
            return;
        }
        ErpPurchaseReturnDO firstReturn = purchaseReturnMapper.selectListByOrderId(purchaseIn.getOrderId())
                .stream()
                .min(Comparator.comparing(ErpPurchaseReturnDO::getId))
                .orElse(null);
        if (firstReturn != null) {
            throw exception(PURCHASE_IN_REFERENCED_BY_RETURN, purchaseIn.getNo(), firstReturn.getNo());
        }
    }

    /**
     * 采购入库审核前批 B 料核销：仅处理本次入库物料在当前现场仓的旧结存。
     *
     * 必须先于新批次入库执行，避免新批次被 FIFO 当成旧料扣掉。
     */
    private void clearPreviousBStock(ErpPurchaseInDO purchaseIn,
                                     List<ErpPurchaseInItemDO> purchaseInItems,
                                     List<Long> clearPreviousItemIds) {
        if (CollUtil.isEmpty(clearPreviousItemIds)) {
            return;
        }
        Set<Long> purchaseCatalogIds = new HashSet<>();
        purchaseInItems.forEach(item -> {
            if (item.getCatalogId() != null) {
                purchaseCatalogIds.add(item.getCatalogId());
            }
        });
        Set<Long> clearIds = new HashSet<>(clearPreviousItemIds);
        for (Long catalogId : clearIds) {
            if (!purchaseCatalogIds.contains(catalogId)) {
                throw exception(STOCK_AUX_CONSUME_ITEM_INVALID, catalogId);
            }
        }
        ErpStockAuxConsumeSaveReqVO clearReqVO = new ErpStockAuxConsumeSaveReqVO();
        clearReqVO.setProjectId(purchaseIn.getProjectId());
        clearReqVO.setWarehouseId(purchaseIn.getWarehouseId());
        clearReqVO.setBizDate(resolveBusinessDate(purchaseIn));
        clearReqVO.setOpType(ErpStockAuxConsumeOpTypeEnum.RESTOCK_CLEAR.getType());
        clearReqVO.setSourcePurchaseInId(purchaseIn.getId());
        clearReqVO.setRemark("采购入库 " + purchaseIn.getNo() + " 顺手核销前批");
        clearReqVO.setItems(new ArrayList<>());
        for (Long catalogId : clearIds) {
            ErpStockAuxConsumeSaveReqVO.Item item = new ErpStockAuxConsumeSaveReqVO.Item();
            item.setCatalogId(catalogId);
            item.setActualRemainCount(BigDecimal.ZERO);
            clearReqVO.getItems().add(item);
        }
        stockAuxConsumeService.createAuxConsume(clearReqVO);
    }

    @Override
    public List<ErpPreviousBStockRespVO> getPreviousBStock(Long id) {
        ErpPurchaseInDO purchaseIn = validatePurchaseInExists(id);
        List<ErpPurchaseInItemDO> items = purchaseInItemMapper.selectListByInId(id);
        Set<Long> seenCatalogIds = new HashSet<>();
        List<ErpPreviousBStockRespVO> result = new ArrayList<>();
        for (ErpPurchaseInItemDO item : items) {
            Long catalogId = item.getCatalogId();
            if (catalogId == null || !seenCatalogIds.add(catalogId)) {
                continue;
            }
            BigDecimal remainCount = nullToZero(stockLedgerService.getAvailable(
                    purchaseIn.getProjectId(), purchaseIn.getWarehouseId(),
                    OWNER_TYPE_B, ErpStockItemSourceEnum.CATALOG.getSource(), catalogId));
            if (remainCount.signum() <= 0) {
                continue;
            }
            ErpPreviousBStockRespVO vo = new ErpPreviousBStockRespVO();
            vo.setCatalogId(catalogId);
            vo.setBoqItemId(catalogId);
            vo.setItemCode(item.getItemCode());
            vo.setItemName(item.getItemName());
            vo.setSpec(StrUtil.nullToEmpty(item.getSpec()));
            vo.setUnit(item.getUnit());
            vo.setRemainCount(remainCount);
            if (StrUtil.isBlank(vo.getSpec()) && purchaseCatalogService != null) {
                ErpPurchaseCatalogDO catalog = purchaseCatalogService.getPurchaseCatalog(catalogId);
                if (catalog != null && catalog.getSpec() != null) {
                    vo.setSpec(catalog.getSpec());
                }
            }
            result.add(vo);
        }
        return result;
    }

    /**
     * 采购入库成本过账：仅当最终含税金额 > 0 时写 MATERIAL 成本。
     *
     * 成本金额与库存 B 批次成本同源（均为 totalPrice），项目必填。
     */
    private void postPurchaseInCost(ErpPurchaseInDO purchaseIn, int postingVersion) {
        BigDecimal totalPrice = nullToZero(purchaseIn.getTotalPrice());
        if (totalPrice.signum() <= 0) {
            return;
        }
        if (purchaseIn.getProjectId() == null) {
            // 采购入库必然属于项目现场仓，项目缺失属于来源数据不完整
            throw exception(PROJECT_COST_SOURCE_ITEM_INVALID, purchaseIn.getId());
        }
        ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
        costReqVO.setProjectId(purchaseIn.getProjectId());
        costReqVO.setCostType(CostTypeEnum.MATERIAL.getCostType());
        costReqVO.setCostCodeId(0L);
        costReqVO.setSourceType(DocumentBizTypeConstants.PURCHASE_IN);
        costReqVO.setSourceId(purchaseIn.getId());
        costReqVO.setSourceItemId(0L);
        costReqVO.setPostingVersion(postingVersion);
        costReqVO.setAmount(totalPrice);
        costReqVO.setBusinessDate(resolveBusinessDate(purchaseIn));
        costReqVO.setRemark("采购入库 " + purchaseIn.getNo());
        projectCostService.addCost(costReqVO);
    }

    private static LocalDate resolveBusinessDate(ErpPurchaseInDO purchaseIn) {
        if (purchaseIn.getArrivalDate() != null) {
            return purchaseIn.getArrivalDate();
        }
        return purchaseIn.getInTime() != null ? purchaseIn.getInTime().toLocalDate() : LocalDate.now();
    }

    /**
     * 审核过账：一条入库单一个批次；头级优惠/其它费用按行含税毛额分摊，尾差落最大行。
     */
    private void postPurchaseIn(ErpPurchaseInDO purchaseIn, List<ErpPurchaseInItemDO> items, int postingVersion) {
        BigDecimal netTotal = nullToZero(purchaseIn.getTotalPrice())
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (netTotal.signum() < 0) {
            throw exception(PURCHASE_IN_COST_INVALID);
        }
        // 1. 按行含税毛额分摊最终含税金额
        List<BigDecimal> grossList = new ArrayList<>(items.size());
        BigDecimal grossTotal = BigDecimal.ZERO;
        int largestIndex = 0;
        for (int i = 0; i < items.size(); i++) {
            BigDecimal gross = nullToZero(items.get(i).getTotalPrice())
                    .add(nullToZero(items.get(i).getTaxPrice()));
            grossList.add(gross);
            grossTotal = grossTotal.add(gross);
            if (gross.compareTo(grossList.get(largestIndex)) > 0) {
                largestIndex = i;
            }
        }
        List<BigDecimal> amounts = new ArrayList<>(items.size());
        BigDecimal allocated = BigDecimal.ZERO;
        for (BigDecimal gross : grossList) {
            BigDecimal amount = grossTotal.signum() == 0 ? BigDecimal.ZERO
                    : netTotal.multiply(gross).divide(grossTotal, AMOUNT_SCALE, RoundingMode.HALF_UP);
            amounts.add(amount);
            allocated = allocated.add(amount);
        }
        // 尾差落最大行
        amounts.set(largestIndex, amounts.get(largestIndex).add(netTotal.subtract(allocated)));
        BigDecimal allocatedTotal = BigDecimal.ZERO;
        for (BigDecimal amount : amounts) {
            allocatedTotal = allocatedTotal.add(amount);
        }
        if (allocatedTotal.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP).compareTo(netTotal) != 0) {
            throw exception(PURCHASE_IN_COST_INVALID);
        }

        // 2. 组装过账明细
        List<ErpStockPostItem> postItems = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ErpPurchaseInItemDO item = items.get(i);
            BigDecimal quantity = item.getCount();
            BigDecimal amount = amounts.get(i);
            BigDecimal unitCost = quantity.signum() == 0 ? BigDecimal.ZERO
                    : amount.divide(quantity, AMOUNT_SCALE, RoundingMode.HALF_UP);
            postItems.add(ErpStockPostItem.builder()
                    .itemSource(ErpStockItemSourceEnum.CATALOG.getSource())
                    .itemId(item.getCatalogId())
                    .boqItemId(null)
                    .sourceItemId(item.getId())
                    .quantity(quantity)
                    .unit(item.getUnit())
                    .unitCostTaxIncl(unitCost)
                    .amountTaxIncl(amount)
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .build());
        }

        // 3. 过账：生成 B 批次 + 70 流水 + 聚合投影
        stockLedgerService.post(ErpStockPostCmd.builder()
                .direction("IN")
                .sourceType(ErpStockSourceTypeEnum.PURCHASE_IN.getType())
                .sourceId(purchaseIn.getId())
                .sourceNo(purchaseIn.getNo())
                .postingVersion(postingVersion)
                .bizType(ErpStockRecordBizTypeEnum.PURCHASE_IN.getType())
                .bizTime(purchaseIn.getArrivalDate() != null
                        ? purchaseIn.getArrivalDate().atStartOfDay() : purchaseIn.getInTime())
                .projectId(purchaseIn.getProjectId())
                .contractId(normalizeContractId(purchaseIn.getContractId()))
                .warehouseId(purchaseIn.getWarehouseId())
                .ownerType(OWNER_TYPE_B)
                .arrivalDate(purchaseIn.getArrivalDate())
                .truckNo(purchaseIn.getTruckNo())
                .costBasis("PURCHASE")
                .batchRemark(purchaseIn.getRemark())
                .items(postItems)
                .build());
    }

    /**
     * 反审核：按原版本流水精确回补；批次仍被消耗/退货引用时 ledger 会拒绝。
     */
    private void reversePurchaseIn(ErpPurchaseInDO purchaseIn) {
        stockLedgerService.reverse(ErpStockReverseCmd.builder()
                .sourceType(ErpStockSourceTypeEnum.PURCHASE_IN.getType())
                .sourceId(purchaseIn.getId())
                .sourceNo(purchaseIn.getNo())
                .originalBizType(ErpStockRecordBizTypeEnum.PURCHASE_IN.getType())
                .reverseBizType(ErpStockRecordBizTypeEnum.PURCHASE_IN_CANCEL.getType())
                .postingVersion(nullToZeroInt(purchaseIn.getPostingVersion()))
                .bizTime(LocalDateTime.now())
                .build());
    }

    @Override
    public void updatePurchaseInPaymentPrice(Long id, BigDecimal paymentPrice) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectById(id);
        if (purchaseIn.getPaymentPrice().equals(paymentPrice)) {
            return;
        }
        if (paymentPrice.compareTo(purchaseIn.getTotalPrice()) > 0) {
            throw exception(PURCHASE_IN_FAIL_PAYMENT_PRICE_EXCEED, paymentPrice, purchaseIn.getTotalPrice());
        }
        purchaseInMapper.updateById(new ErpPurchaseInDO().setId(id).setPaymentPrice(paymentPrice));
    }

    private List<ErpPurchaseInItemDO> validatePurchaseInItems(List<ErpPurchaseInSaveReqVO.Item> list,
                                                              ErpPurchaseOrderDO purchaseOrder, Long contractId) {
        if (CollUtil.isEmpty(list)) {
            throw exception(PURCHASE_IN_ITEM_EMPTY);
        }
        // 1. 采购订单行 Map
        Map<Long, ErpPurchaseOrderItemDO> orderItemMap = convertMap(
                purchaseOrderService.getPurchaseOrderItemListByOrderId(purchaseOrder.getId()),
                ErpPurchaseOrderItemDO::getId);
        // 2. 逐行校验
        Set<Long> catalogIds = new HashSet<>();
        List<ErpPurchaseInItemDO> result = new ArrayList<>(list.size());
        for (ErpPurchaseInSaveReqVO.Item reqItem : list) {
            ErpPurchaseOrderItemDO orderItem = orderItemMap.get(reqItem.getOrderItemId());
            if (orderItem == null || orderItem.getCatalogId() == null
                    || (reqItem.getCatalogId() != null && !Objects.equals(orderItem.getCatalogId(), reqItem.getCatalogId()))) {
                throw exception(PURCHASE_IN_ITEM_ORDER_MISMATCH, reqItem.getOrderItemId());
            }
            Long catalogId = orderItem.getCatalogId();
            if (!catalogIds.add(catalogId)) {
                throw exception(PURCHASE_IN_ITEM_BOQ_DUPLICATE, catalogId);
            }
            if (reqItem.getWarehouseId() != null
                    && !Objects.equals(reqItem.getWarehouseId(), purchaseOrder.getWarehouseId())) {
                throw exception(PURCHASE_IN_ORDER_HEADER_MISMATCH);
            }
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.validatePurchaseCatalogUsable(catalogId);
            ErpPurchaseInItemDO item = BeanUtils.toBean(reqItem, ErpPurchaseInItemDO.class);
            item.setCatalogId(catalogId);
            item.setBoqItemId(null);
            item.setWarehouseId(purchaseOrder.getWarehouseId());
            item.setProductId(null);
            item.setProductUnitId(null);
            item.setUnit(StrUtil.nullToEmpty(catalog.getUnit()));
            item.setItemCode(StrUtil.nullToEmpty(catalog.getCode()));
            item.setItemName(StrUtil.nullToEmpty(catalog.getName()));
            item.setSpec(StrUtil.subPre(StrUtil.nullToEmpty(catalog.getSpec()), 128));
            BigDecimal purchasePrice = reqItem.getPurchasePrice() != null ? reqItem.getPurchasePrice()
                    : (orderItem.getPurchasePrice() != null ? orderItem.getPurchasePrice()
                    : nullToZero(catalog.getRefUnitPrice()));
            item.setPurchasePrice(purchasePrice);
            item.setTotalPrice(MoneyUtils.priceMultiply(purchasePrice, item.getCount()));
            if (item.getTotalPrice() != null && item.getTaxPercent() != null) {
                item.setTaxPrice(MoneyUtils.priceMultiplyPercent(item.getTotalPrice(), item.getTaxPercent()));
            }
            result.add(item);
        }
        return result;
    }

    private void validateHeaderMatchesOrder(Long projectId, Long contractId, Long warehouseId,
                                            ErpPurchaseOrderDO purchaseOrder) {
        if (ObjectUtil.notEqual(projectId, purchaseOrder.getProjectId())
                || ObjectUtil.notEqual(contractId, normalizeContractId(purchaseOrder.getContractId()))
                || ObjectUtil.notEqual(warehouseId, purchaseOrder.getWarehouseId())) {
            throw exception(PURCHASE_IN_ORDER_HEADER_MISMATCH);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
    }

    private void updatePurchaseInItemList(Long id, List<ErpPurchaseInItemDO> newList) {
        // 第一步，对比新老数据，获得添加、修改、删除的列表
        List<ErpPurchaseInItemDO> oldList = purchaseInItemMapper.selectListByInId(id);
        List<List<ErpPurchaseInItemDO>> diffList = diffList(oldList, newList, // id 不同，就认为是不同的记录
                (oldVal, newVal) -> oldVal.getId().equals(newVal.getId()));

        // 第二步，批量添加、修改、删除
        if (CollUtil.isNotEmpty(diffList.get(0))) {
            diffList.get(0).forEach(o -> o.setInId(id));
            purchaseInItemMapper.insertBatch(diffList.get(0));
        }
        if (CollUtil.isNotEmpty(diffList.get(1))) {
            purchaseInItemMapper.updateBatch(diffList.get(1));
        }
        if (CollUtil.isNotEmpty(diffList.get(2))) {
            purchaseInItemMapper.deleteByIds(convertList(diffList.get(2), ErpPurchaseInItemDO::getId));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePurchaseIn(List<Long> ids) {
        // 1. 校验不处于已审批
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectByIds(ids);
        if (CollUtil.isEmpty(purchaseIns)) {
            return;
        }
        purchaseIns.forEach(purchaseIn -> {
            if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseIn.getStatus())) {
                throw exception(PURCHASE_IN_DELETE_FAIL_APPROVE, purchaseIn.getNo());
            }
            validateNoActivePurchaseReturn(purchaseIn);
        });

        // 2. 遍历删除，并记录操作日志
        purchaseIns.forEach(purchaseIn -> {
            // 2.1 先删除订单项与附件，避免活跃子项阻止表头软删
            purchaseInItemMapper.deleteByInId(purchaseIn.getId());
            if (documentAttachmentService != null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN,
                        purchaseIn.getId());
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF,
                        purchaseIn.getId());
            }
            // 2.2 删除订单
            purchaseInMapper.deleteById(purchaseIn.getId());

            // 2.3 更新采购订单的入库数量
            updatePurchaseOrderInCount(purchaseIn.getOrderId());
        });

    }

    private ErpPurchaseInDO validatePurchaseInExists(Long id) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectById(id);
        if (purchaseIn == null) {
            throw exception(PURCHASE_IN_NOT_EXISTS);
        }
        return purchaseIn;
    }

    @Override
    public ErpPurchaseInDO getPurchaseIn(Long id) {
        return purchaseInMapper.selectById(id);
    }

    @Override
    public ErpPurchaseInDO validatePurchaseIn(Long id) {
        ErpPurchaseInDO purchaseIn = validatePurchaseInExists(id);
        if (ObjectUtil.notEqual(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PURCHASE_IN_NOT_APPROVE);
        }
        return purchaseIn;
    }

    @Override
    public PageResult<ErpPurchaseInDO> getPurchaseInPage(ErpPurchaseInPageReqVO pageReqVO) {
        return purchaseInMapper.selectPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void registerPurchaseInInvoice(ErpPurchaseInRegisterInvoiceReqVO reqVO) {
        // 1. 行锁校验存在且已审核
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(reqVO.getId());
        if (purchaseIn == null) {
            throw exception(PURCHASE_IN_NOT_EXISTS);
        }
        if (!ErpAuditStatus.APPROVE.getStatus().equals(purchaseIn.getStatus())) {
            throw exception(PURCHASE_IN_REGISTER_INVOICE_FAIL_STATUS, purchaseIn.getNo());
        }
        // 2. 发票类型：未传沿用；无票补录默认普票；只允许普票/专票
        String invoiceType = StrUtil.trim(reqVO.getInvoiceType());
        if (StrUtil.isBlank(invoiceType)) {
            invoiceType = purchaseIn.getInvoiceType();
        }
        if (StrUtil.isBlank(invoiceType) || ErpInvoiceTypeEnum.NONE.getType().equals(invoiceType)) {
            invoiceType = ErpInvoiceTypeEnum.NORMAL.getType();
        }
        if (!ErpInvoiceTypeEnum.isInvoice(invoiceType)) {
            throw exception(PURCHASE_IN_INVOICE_TYPE_INVALID, invoiceType);
        }
        // 3. 发票号/状态：未传发票号沿用；状态未传按发票号推导
        String invoiceNo = reqVO.getInvoiceNo() != null
                ? StrUtil.trimToEmpty(reqVO.getInvoiceNo()) : StrUtil.trimToEmpty(purchaseIn.getInvoiceNo());
        String invoiceStatus = StrUtil.trim(reqVO.getInvoiceStatus());
        if (StrUtil.isBlank(invoiceStatus)) {
            invoiceStatus = StrUtil.isNotBlank(invoiceNo)
                    ? ErpInvoiceStatusEnum.RECEIVED.getStatus()
                    : ErpInvoiceStatusEnum.UNRECEIVED.getStatus();
        }
        validateInvoiceStatus(invoiceStatus);
        if (!ErpInvoiceTypeEnum.NONE.getType().equals(invoiceType)
                && ErpInvoiceStatusEnum.NOT_REQUIRED.getStatus().equals(invoiceStatus)) {
            throw exception(PURCHASE_IN_INVOICE_STATUS_INVALID, invoiceStatus);
        }
        // 4. 仅更新票税字段，不动库存/成本/金额；改为待收票且未传开票日期时显式置空
        ErpPurchaseInDO updateObj = new ErpPurchaseInDO()
                .setId(purchaseIn.getId())
                .setInvoiceType(invoiceType)
                .setInvoiceStatus(invoiceStatus)
                .setInvoiceNo(invoiceNo)
                .setInvoiceDate(reqVO.getInvoiceDate())
                .setInvoiceFileUrl(reqVO.getInvoiceFileUrl() != null
                        ? StrUtil.trimToEmpty(reqVO.getInvoiceFileUrl()) : null);
        LambdaUpdateWrapper<ErpPurchaseInDO> updateWrapper = new LambdaUpdateWrapper<ErpPurchaseInDO>()
                .eq(ErpPurchaseInDO::getId, purchaseIn.getId())
                .set(reqVO.getInvoiceDate() == null
                                && ErpInvoiceStatusEnum.UNRECEIVED.getStatus().equals(invoiceStatus),
                        ErpPurchaseInDO::getInvoiceDate, null);
        purchaseInMapper.update(updateObj, updateWrapper);
        // 5. 发票台账单向同步：登记为已收票则 upsert，改为未收票则作废
        finInvoiceService.syncPurchaseInInvoice(purchaseInMapper.selectById(purchaseIn.getId()));
    }

    @Override
    public ErpPurchaseInInvoiceSummaryRespVO getPurchaseInInvoiceSummary(ErpPurchaseInPageReqVO pageReqVO) {
        Map<String, Object> summary = purchaseInMapper.selectInvoiceSummary(pageReqVO);
        ErpPurchaseInInvoiceSummaryRespVO respVO = new ErpPurchaseInInvoiceSummaryRespVO();
        respVO.setTotalAmount(toAmount(summary, "totalAmount"));
        respVO.setDeductibleTax(toAmount(summary, "deductibleTax"));
        respVO.setPendingInvoiceAmount(toAmount(summary, "pendingInvoiceAmount"));
        return respVO;
    }

    private static BigDecimal toAmount(Map<String, Object> summary, String key) {
        Object value = summary != null ? summary.get(key) : null;
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
    }

    private static void validateInvoiceType(String invoiceType) {
        if (!ErpInvoiceTypeEnum.isValid(invoiceType)) {
            throw exception(PURCHASE_IN_INVOICE_TYPE_INVALID, invoiceType);
        }
    }

    private static void validateInvoiceStatus(String invoiceStatus) {
        if (!ErpInvoiceStatusEnum.isValid(invoiceStatus)) {
            throw exception(PURCHASE_IN_INVOICE_STATUS_INVALID, invoiceStatus);
        }
    }

    // ==================== 采购入库项 ====================

    @Override
    public List<ErpPurchaseInItemDO> getPurchaseInItemListByInId(Long inId) {
        return purchaseInItemMapper.selectListByInId(inId);
    }

    @Override
    public List<ErpPurchaseInItemDO> getPurchaseInItemListByInIds(Collection<Long> inIds) {
        if (CollUtil.isEmpty(inIds)) {
            return Collections.emptyList();
        }
        return purchaseInItemMapper.selectListByInIds(inIds);
    }

    @Override
    public Long getPurchaseInItemCountByProductId(Long productId) {
        return purchaseInItemMapper.selectCount(ErpPurchaseInItemDO::getProductId, productId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createDraftFromApprovedOrder(ErpPurchaseOrderDO purchaseOrder,
                                             List<ErpPurchaseOrderItemDO> orderItems) {
        validateOrderHasNoPurchaseIn(purchaseOrder);
        if (CollUtil.isEmpty(orderItems)) {
            throw exception(PURCHASE_IN_ITEM_EMPTY);
        }
        String no = noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX);
        if (purchaseInMapper.selectByNo(no) != null) {
            throw exception(PURCHASE_IN_NO_EXISTS);
        }

        LocalDateTime inTime = purchaseOrder.getArrivalDate() != null
                ? purchaseOrder.getArrivalDate().atStartOfDay()
                : (purchaseOrder.getOrderTime() != null ? purchaseOrder.getOrderTime() : LocalDateTime.now());
        List<String> orderAttachmentUrls = PurchaseAttachmentSupport.resolveDisplayUrls(
                documentAttachmentService != null
                        ? documentAttachmentService.listUrlsByBiz(DocumentBizTypeConstants.PURCHASE_ORDER, purchaseOrder.getId())
                        : Collections.emptyList(),
                purchaseOrder.getFileUrl());
        List<String> orderPaymentProofUrls = documentAttachmentService != null
                ? documentAttachmentService.listUrlsByBiz(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, purchaseOrder.getId())
                : Collections.emptyList();
        ErpPurchaseInDO purchaseIn = new ErpPurchaseInDO()
                .setNo(no)
                .setStatus(ErpAuditStatus.PROCESS.getStatus())
                .setOrderId(purchaseOrder.getId())
                .setOrderNo(purchaseOrder.getNo())
                .setProjectId(purchaseOrder.getProjectId())
                .setContractId(normalizeContractId(purchaseOrder.getContractId()))
                .setWarehouseId(purchaseOrder.getWarehouseId())
                .setSupplierId(purchaseOrder.getSupplierId())
                .setAccountId(purchaseOrder.getAccountId())
                .setArrivalDate(purchaseOrder.getArrivalDate())
                .setTruckNo(purchaseOrder.getTruckNo())
                .setInTime(inTime)
                .setDiscountPercent(nullToZero(purchaseOrder.getDiscountPercent()))
                .setDiscountPrice(nullToZero(purchaseOrder.getDiscountPrice()))
                .setOtherPrice(BigDecimal.ZERO)
                .setPaymentPrice(BigDecimal.ZERO)
                .setPostingVersion(0)
                .setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(orderAttachmentUrls))
                .setRemark(purchaseOrder.getRemark());
        applyInvoiceFields(purchaseIn, new ErpPurchaseInSaveReqVO(), purchaseOrder);

        List<ErpPurchaseInItemDO> inItems = new ArrayList<>(orderItems.size());
        for (ErpPurchaseOrderItemDO orderItem : orderItems) {
            inItems.add(new ErpPurchaseInItemDO()
                    .setOrderItemId(orderItem.getId())
                    .setWarehouseId(purchaseOrder.getWarehouseId())
                    .setCatalogId(orderItem.getCatalogId())
                    .setBoqItemId(null)
                    .setItemCode(orderItem.getItemCode())
                    .setItemName(orderItem.getItemName())
                    .setSpec(StrUtil.subPre(StrUtil.nullToEmpty(orderItem.getSpec()), 128))
                    .setUnit(orderItem.getUnit())
                    .setProductPrice(BigDecimal.ZERO)
                    .setPurchasePrice(orderItem.getPurchasePrice())
                    .setCount(orderItem.getCount())
                    .setTotalPrice(orderItem.getTotalPrice())
                    .setTaxPercent(orderItem.getTaxPercent())
                    .setTaxPrice(orderItem.getTaxPrice())
                    .setRemark(orderItem.getRemark()));
        }
        assignAndValidateInKeys(no, inItems);
        calculateTotalPrice(purchaseIn, inItems, purchaseOrder.getDiscountPrice() != null);
        purchaseInMapper.insert(purchaseIn);
        if (documentAttachmentService != null && CollUtil.isNotEmpty(orderAttachmentUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN,
                    purchaseIn.getId(), PurchaseAttachmentSupport.toCreateReqs(orderAttachmentUrls));
        }
        if (documentAttachmentService != null && CollUtil.isNotEmpty(orderPaymentProofUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF,
                    purchaseIn.getId(), PurchaseAttachmentSupport.toCreateReqs(orderPaymentProofUrls));
        }
        inItems.forEach(item -> item.setInId(purchaseIn.getId()));
        purchaseInItemMapper.insertBatch(inItems);
        return purchaseIn.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDraftByOrderIdOnOrderUnapprove(Long orderId) {
        List<ErpPurchaseInDO> list = purchaseInMapper.selectListByOrderId(orderId);
        if (CollUtil.isEmpty(list)) {
            return;
        }
        for (ErpPurchaseInDO in : list) {
            if (ErpAuditStatus.APPROVE.getStatus().equals(in.getStatus())) {
                throw exception(PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED, in.getNo());
            }
            if (nullToZero(in.getPaymentPrice()).signum() > 0
                    || ErpInvoiceStatusEnum.RECEIVED.getStatus().equals(in.getInvoiceStatus())) {
                throw exception(PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN);
            }
        }
        for (ErpPurchaseInDO in : list) {
            purchaseInItemMapper.deleteByInId(in.getId());
            if (documentAttachmentService != null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN, in.getId());
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF, in.getId());
            }
            purchaseInMapper.deleteById(in.getId());
        }
        purchaseOrderService.updatePurchaseOrderInCount(orderId, Collections.emptyMap());
    }

    private void validateOrderHasNoPurchaseIn(ErpPurchaseOrderDO purchaseOrder) {
        List<ErpPurchaseInDO> existing = purchaseInMapper.selectListByOrderId(purchaseOrder.getId());
        if (CollUtil.isNotEmpty(existing)) {
            throw exception(PURCHASE_IN_ORDER_ALREADY_EXISTS, purchaseOrder.getNo(), existing.get(0).getNo());
        }
    }

    private void assignAndValidateInKeys(String inNo, List<ErpPurchaseInItemDO> items) {
        Set<String> seenKeys = new HashSet<>();
        for (ErpPurchaseInItemDO item : items) {
            String inKey = buildInKey(inNo, item.getItemCode(), item.getCatalogId());
            if (!seenKeys.add(inKey)) {
                throw exception(PURCHASE_IN_ITEM_IN_KEY_DUPLICATE, inKey);
            }
            item.setInKey(inKey);
        }
    }

    private static String buildInKey(String inNo, String itemCode, Long fallbackCatalogId) {
        String code = StrUtil.isNotBlank(itemCode) ? itemCode.trim() : "CAT" + fallbackCatalogId;
        return StrUtil.subPre(inNo + "-" + code, 128);
    }

    private static Long normalizeContractId(Long contractId) {
        return contractId != null ? contractId : 0L;
    }

    private static int nullToZeroInt(Integer value) {
        return value != null ? value : 0;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
