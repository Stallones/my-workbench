package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.returns.ErpPurchaseReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.returns.ErpPurchaseReturnSaveReqVO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

// TODO 芋艿：记录操作日志

/**
 * ERP 采购退货 Service 实现类
 *
 * 退货必须选择原采购入库行：项目/合同/现场仓/MATERIAL/批次均从原行派生，
 * 审核按原批次扣减并写 80 流水，按 80 流水批次成本冲减 MATERIAL、退货价差单列 OTHER；
 * 反审核写 81 精确回补，并对称反冲两个 sourceType 的成本分录。
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpPurchaseReturnServiceImpl implements ErpPurchaseReturnService {

    private static final String OWNER_TYPE_B = "B";
    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;

    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ErpPurchaseOrderService purchaseOrderService;
    @Resource
    private ErpPurchaseInService purchaseInService;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Resource
    private ErpAccountService accountService;
    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Autowired(required = false)
    private PaymentReservationQuery paymentReservationQuery;
    @Autowired(required = false)
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpStockBatchMapper stockBatchMapper;
    @Resource
    private ErpStockBatchItemMapper stockBatchItemMapper;
    @Resource
    private ErpStockRecordMapper stockRecordMapper;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpDocumentAttachmentService documentAttachmentService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseReturn(ErpPurchaseReturnSaveReqVO createReqVO) {
        Long contractId = normalizeContractId(createReqVO.getContractId());
        // 1.1 校验采购订单已审核
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderService.validatePurchaseOrder(createReqVO.getOrderId());
        // 1.2 校验退货项（从原采购入库行派生）
        List<ErpPurchaseReturnItemDO> purchaseReturnItems = validatePurchaseReturnItems(
                createReqVO.getItems(), purchaseOrder, createReqVO.getProjectId(), contractId,
                createReqVO.getWarehouseId());
        // 1.3 校验结算账户
        accountService.validateAccount(createReqVO.getAccountId());
        // 1.4 生成退货单号，并校验唯一性
        String no = noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_RETURN_NO_PREFIX);
        if (purchaseReturnMapper.selectByNo(no) != null) {
            throw exception(PURCHASE_RETURN_NO_EXISTS);
        }

        // 2.1 插入退货
        List<String> attachmentUrls = PurchaseAttachmentSupport.resolveIncomingUrls(
                createReqVO.getProofImages(), createReqVO.getFileUrl());
        ErpPurchaseReturnDO purchaseReturn = BeanUtils.toBean(createReqVO, ErpPurchaseReturnDO.class, in -> in
                .setNo(no).setStatus(ErpAuditStatus.PROCESS.getStatus()).setContractId(contractId))
                .setOrderNo(purchaseOrder.getNo()).setSupplierId(purchaseOrder.getSupplierId())
                .setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(attachmentUrls));
        calculateTotalPrice(purchaseReturn, purchaseReturnItems);
        purchaseReturnMapper.insert(purchaseReturn);
        if (documentAttachmentService != null && CollUtil.isNotEmpty(attachmentUrls)) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_RETURN,
                    purchaseReturn.getId(), PurchaseAttachmentSupport.toCreateReqs(attachmentUrls));
        }
        // 2.2 插入退货项
        purchaseReturnItems.forEach(o -> o.setReturnId(purchaseReturn.getId()));
        purchaseReturnItemMapper.insertBatch(purchaseReturnItems);

        // 3. 更新采购订单的退货数量
        updatePurchaseOrderReturnCount(createReqVO.getOrderId());
        return purchaseReturn.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseReturn(ErpPurchaseReturnSaveReqVO updateReqVO) {
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        // 1.1 校验存在
        ErpPurchaseReturnDO purchaseReturn = validatePurchaseReturnExists(updateReqVO.getId());
        if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseReturn.getStatus())) {
            throw exception(PURCHASE_RETURN_UPDATE_FAIL_APPROVE, purchaseReturn.getNo());
        }
        // 1.2 校验采购订单已审核
        ErpPurchaseOrderDO purchaseOrder = purchaseOrderService.validatePurchaseOrder(updateReqVO.getOrderId());
        // 1.3 校验退货项（从原采购入库行派生）
        List<ErpPurchaseReturnItemDO> purchaseReturnItems = validatePurchaseReturnItems(
                updateReqVO.getItems(), purchaseOrder, updateReqVO.getProjectId(), contractId,
                updateReqVO.getWarehouseId());
        // 1.4 校验结算账户
        accountService.validateAccount(updateReqVO.getAccountId());

        // 2.1 更新退货
        List<String> incomingAttachments = PurchaseAttachmentSupport.resolveIncomingUrls(
                updateReqVO.getProofImages(), updateReqVO.getFileUrl());
        ErpPurchaseReturnDO updateObj = BeanUtils.toBean(updateReqVO, ErpPurchaseReturnDO.class)
                .setContractId(contractId)
                .setOrderNo(purchaseOrder.getNo()).setSupplierId(purchaseOrder.getSupplierId());
        if (incomingAttachments != null) {
            updateObj.setFileUrl(PurchaseAttachmentSupport.firstUrlOrNull(incomingAttachments));
        }
        calculateTotalPrice(updateObj, purchaseReturnItems);
        LambdaUpdateWrapper<ErpPurchaseReturnDO> updateWrapper = new LambdaUpdateWrapper<ErpPurchaseReturnDO>()
                .eq(ErpPurchaseReturnDO::getId, updateReqVO.getId())
                .set(incomingAttachments != null && incomingAttachments.isEmpty(),
                        ErpPurchaseReturnDO::getFileUrl, null);
        purchaseReturnMapper.update(updateObj, updateWrapper);
        if (documentAttachmentService != null && incomingAttachments != null) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.PURCHASE_RETURN,
                    updateReqVO.getId(), PurchaseAttachmentSupport.toCreateReqs(incomingAttachments));
        }
        // 2.2 更新退货项
        updatePurchaseReturnItemList(updateReqVO.getId(), purchaseReturnItems);

        // 3.1 更新采购订单的退货数量
        updatePurchaseOrderReturnCount(updateObj.getOrderId());
        // 3.2 注意：如果采购订单编号变更了，需要更新“老”采购订单的退货数量
        if (ObjectUtil.notEqual(purchaseReturn.getOrderId(), updateObj.getOrderId())) {
            updatePurchaseOrderReturnCount(purchaseReturn.getOrderId());
        }
    }

    private void calculateTotalPrice(ErpPurchaseReturnDO purchaseReturn, List<ErpPurchaseReturnItemDO> purchaseReturnItems) {
        purchaseReturn.setTotalCount(getSumValue(purchaseReturnItems, ErpPurchaseReturnItemDO::getCount, BigDecimal::add));
        purchaseReturn.setTotalProductPrice(getSumValue(purchaseReturnItems, ErpPurchaseReturnItemDO::getTotalPrice, BigDecimal::add, BigDecimal.ZERO));
        purchaseReturn.setTotalTaxPrice(getSumValue(purchaseReturnItems, ErpPurchaseReturnItemDO::getTaxPrice, BigDecimal::add, BigDecimal.ZERO));
        purchaseReturn.setTotalPrice(purchaseReturn.getTotalProductPrice().add(purchaseReturn.getTotalTaxPrice()));
        // 计算优惠价格
        if (purchaseReturn.getDiscountPercent() == null) {
            purchaseReturn.setDiscountPercent(BigDecimal.ZERO);
        }
        purchaseReturn.setDiscountPrice(MoneyUtils.priceMultiplyPercent(purchaseReturn.getTotalPrice(), purchaseReturn.getDiscountPercent()));
        purchaseReturn.setTotalPrice(purchaseReturn.getTotalPrice().subtract(purchaseReturn.getDiscountPrice())
                .add(nullToZero(purchaseReturn.getOtherPrice())));
    }

    private void updatePurchaseOrderReturnCount(Long orderId) {
        // 1.1 查询采购订单对应的采购退货单列表
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectListByOrderId(orderId);
        // 1.2 查询对应的采购订单项的退货数量
        Map<Long, BigDecimal> returnCountMap = purchaseReturnItemMapper.selectOrderItemCountSumMapByReturnIds(
                convertList(purchaseReturns, ErpPurchaseReturnDO::getId));
        // 2. 更新采购订单的退货数量
        purchaseOrderService.updatePurchaseOrderReturnCount(orderId, returnCountMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseReturnStatus(Long id, Integer status) {
        boolean approve = ErpAuditStatus.APPROVE.getStatus().equals(status);
        // 1.1 行锁校验存在：防止与统一付款回写 refund_price / 其他审核并发产生 TOCTOU
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(id);
        if (purchaseReturn == null) {
            throw exception(PURCHASE_RETURN_NOT_EXISTS);
        }
        // 1.2 校验状态
        if (purchaseReturn.getStatus().equals(status)) {
            throw exception(approve ? PURCHASE_RETURN_APPROVE_FAIL : PURCHASE_RETURN_PROCESS_FAIL);
        }
        // 1.3 校验已退款与待出纳确认付款单
        if (!approve && purchaseReturn.getRefundPrice().compareTo(BigDecimal.ZERO) > 0) {
            throw exception(PURCHASE_RETURN_PROCESS_FAIL_EXISTS_REFUND);
        }
        if (!approve && paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(DocumentBizTypeConstants.PURCHASE_RETURN, id)) {
            throw exception(PURCHASE_RETURN_PROCESS_FAIL_PENDING_PAYMENT, purchaseReturn.getNo());
        }
        List<ErpPurchaseReturnItemDO> purchaseReturnItems = purchaseReturnItemMapper.selectListByReturnId(id);

        // 2. 更新状态；审核时递增过账版本
        int nextVersion = nullToZeroInt(purchaseReturn.getPostingVersion()) + 1;
        ErpPurchaseReturnDO updateObj = new ErpPurchaseReturnDO().setStatus(status);
        if (approve) {
            updateObj.setPostingVersion(nextVersion);
        }
        int updateCount = purchaseReturnMapper.updateByIdAndStatus(id, purchaseReturn.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(approve ? PURCHASE_RETURN_APPROVE_FAIL : PURCHASE_RETURN_PROCESS_FAIL);
        }

        // 3. 库存过账 / 反冲
        if (approve) {
            postPurchaseReturn(purchaseReturn, purchaseReturnItems, nextVersion);
            // 成本过账：按 80 流水原批次成本冲减 MATERIAL，退货价差单列 OTHER
            postPurchaseReturnCost(purchaseReturn, nextVersion);
        } else {
            reversePurchaseReturn(purchaseReturn);
            // 成本反冲：使用单据当前 postingVersion（审核时写入的版本），分别反冲批次成本与价差分录
            int currentVersion = nullToZeroInt(purchaseReturn.getPostingVersion());
            projectCostService.reverseCost(DocumentBizTypeConstants.PURCHASE_RETURN,
                    purchaseReturn.getId(), currentVersion);
            projectCostService.reverseCost(DocumentBizTypeConstants.PURCHASE_RETURN_DIFF,
                    purchaseReturn.getId(), currentVersion);
        }

        // 4. 更新采购订单的退货数量
        updatePurchaseOrderReturnCount(purchaseReturn.getOrderId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPurchaseReturnFromPayable(Long id, String returnReason) {
        updatePurchaseReturnStatus(id, ErpAuditStatus.PROCESS.getStatus());
        if (documentEventService != null) {
            documentEventService.record(DocumentBizTypeConstants.PURCHASE_RETURN, id, "RETURN",
                    ErpAuditStatus.APPROVE.getStatus(), ErpAuditStatus.PROCESS.getStatus(),
                    null, StrUtil.trimToNull(returnReason), null);
        }
    }

    /**
     * 采购退货成本过账（方案 B — 批次成本同源对齐）：
     * 1. MATERIAL 冲减额 = 本次 80 出库流水实际扣减原批次成本之和，保证与库存 B 料估值减少额严格相等；
     * 2. 退货单金额与原批次成本的差额 priceDiff = totalPrice - batchCostTotal 单列 OTHER：
     *    priceDiff > 0 → 负向 OTHER（减少项目成本）；priceDiff < 0 → 正向 OTHER（增加项目成本）。
     */
    private void postPurchaseReturnCost(ErpPurchaseReturnDO purchaseReturn, int postingVersion) {
        List<ErpStockRecordDO> records = stockRecordMapper.selectListForReverse(
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType(), purchaseReturn.getId(), postingVersion);
        BigDecimal batchCostTotal = BigDecimal.ZERO;
        for (ErpStockRecordDO record : records) {
            batchCostTotal = batchCostTotal.add(nullToZero(record.getAmountTaxIncl()).abs());
        }
        batchCostTotal = batchCostTotal.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        LocalDate businessDate = resolveBusinessDate(purchaseReturn);

        // 1. 按原批次成本冲减 MATERIAL
        if (batchCostTotal.signum() > 0) {
            ProjectCostOffsetSaveReqVO materialReqVO = buildOffsetReqVO(purchaseReturn, postingVersion,
                    CostTypeEnum.MATERIAL.getCostType(), DocumentBizTypeConstants.PURCHASE_RETURN,
                    batchCostTotal, businessDate, "采购退货 " + purchaseReturn.getNo());
            projectCostService.addOffsetCost(materialReqVO);
        }

        // 2. 退货价差单列 OTHER，与 MATERIAL 分录以 sourceType 区分，保证反冲可定位
        BigDecimal priceDiff = nullToZero(purchaseReturn.getTotalPrice()).subtract(batchCostTotal)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (priceDiff.signum() > 0) {
            projectCostService.addOffsetCost(buildOffsetReqVO(purchaseReturn, postingVersion,
                    CostTypeEnum.OTHER.getCostType(), DocumentBizTypeConstants.PURCHASE_RETURN_DIFF,
                    priceDiff, businessDate, "采购退货价差 " + purchaseReturn.getNo()));
        } else if (priceDiff.signum() < 0) {
            ProjectCostSaveReqVO diffReqVO = buildCostReqVO(purchaseReturn, postingVersion,
                    CostTypeEnum.OTHER.getCostType(), DocumentBizTypeConstants.PURCHASE_RETURN_DIFF,
                    priceDiff.abs(), businessDate, "采购退货价差 " + purchaseReturn.getNo());
            projectCostService.addCost(diffReqVO);
        }
    }

    private static ProjectCostOffsetSaveReqVO buildOffsetReqVO(ErpPurchaseReturnDO purchaseReturn,
                                                               int postingVersion, String costType,
                                                               String sourceType, BigDecimal amount,
                                                               LocalDate businessDate, String remark) {
        ProjectCostOffsetSaveReqVO reqVO = new ProjectCostOffsetSaveReqVO();
        fillCostReqVO(reqVO, purchaseReturn, postingVersion, costType, sourceType, amount, businessDate, remark);
        return reqVO;
    }

    private static ProjectCostSaveReqVO buildCostReqVO(ErpPurchaseReturnDO purchaseReturn,
                                                       int postingVersion, String costType,
                                                       String sourceType, BigDecimal amount,
                                                       LocalDate businessDate, String remark) {
        ProjectCostSaveReqVO reqVO = new ProjectCostSaveReqVO();
        fillCostReqVO(reqVO, purchaseReturn, postingVersion, costType, sourceType, amount, businessDate, remark);
        return reqVO;
    }

    private static void fillCostReqVO(ProjectCostSaveReqVO reqVO, ErpPurchaseReturnDO purchaseReturn,
                                      int postingVersion, String costType, String sourceType,
                                      BigDecimal amount, LocalDate businessDate, String remark) {
        reqVO.setProjectId(purchaseReturn.getProjectId());
        reqVO.setCostType(costType);
        reqVO.setCostCodeId(0L);
        reqVO.setSourceType(sourceType);
        reqVO.setSourceId(purchaseReturn.getId());
        reqVO.setSourceItemId(0L);
        reqVO.setPostingVersion(postingVersion);
        reqVO.setAmount(amount);
        reqVO.setBusinessDate(businessDate);
        reqVO.setRemark(remark);
    }

    private static LocalDate resolveBusinessDate(ErpPurchaseReturnDO purchaseReturn) {
        return purchaseReturn.getReturnTime() != null
                ? purchaseReturn.getReturnTime().toLocalDate() : LocalDate.now();
    }

    /**
     * 审核：按原采购入库行所在的有效批次扣减，成本取批次成本，写 80 流水。
     */
    private void postPurchaseReturn(ErpPurchaseReturnDO purchaseReturn,
                                    List<ErpPurchaseReturnItemDO> items, int postingVersion) {
        List<ErpStockPostItem> postItems = new ArrayList<>(items.size());
        for (ErpPurchaseReturnItemDO item : items) {
            ErpPurchaseInItemDO sourceItem = purchaseInItemMapper.selectById(item.getSourcePurchaseInItemId());
            if (sourceItem == null) {
                throw exception(PURCHASE_RETURN_SOURCE_INVALID, item.getSourcePurchaseInItemId());
            }
            ErpStockBatchDO batch = stockBatchMapper.selectActiveBySource(
                    ErpStockSourceTypeEnum.PURCHASE_IN.getType(), sourceItem.getInId());
            if (batch == null) {
                throw exception(STOCK_BATCH_NOT_EXISTS, sourceItem.getInId());
            }
            Long catalogId = item.getCatalogId() != null ? item.getCatalogId() : sourceItem.getCatalogId();
            ErpStockBatchItemDO batchItem = stockBatchItemMapper.selectByBatchIdAndItemKey(
                    batch.getId(), ErpStockItemSourceEnum.CATALOG.getSource(), catalogId);
            if (batchItem == null) {
                throw exception(STOCK_BATCH_NOT_EXISTS, batch.getId());
            }
            postItems.add(ErpStockPostItem.builder()
                    .itemSource(ErpStockItemSourceEnum.CATALOG.getSource())
                    .itemId(catalogId)
                    .boqItemId(null)
                    .sourceItemId(item.getId())
                    .quantity(item.getCount())
                    .unit(item.getUnit())
                    .batchItemId(batchItem.getId())
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .build());
        }
        stockLedgerService.post(ErpStockPostCmd.builder()
                .direction("OUT")
                .sourceType(ErpStockSourceTypeEnum.PURCHASE_RETURN.getType())
                .sourceId(purchaseReturn.getId())
                .sourceNo(purchaseReturn.getNo())
                .postingVersion(postingVersion)
                .bizType(ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType())
                .bizTime(purchaseReturn.getReturnTime())
                .projectId(purchaseReturn.getProjectId())
                .contractId(normalizeContractId(purchaseReturn.getContractId()))
                .warehouseId(purchaseReturn.getWarehouseId())
                .ownerType(OWNER_TYPE_B)
                .items(postItems)
                .build());
    }

    /**
     * 反审核：按原 80 流水精确回补批次，写 81 流水。
     */
    private void reversePurchaseReturn(ErpPurchaseReturnDO purchaseReturn) {
        stockLedgerService.reverse(ErpStockReverseCmd.builder()
                .sourceType(ErpStockSourceTypeEnum.PURCHASE_RETURN.getType())
                .sourceId(purchaseReturn.getId())
                .sourceNo(purchaseReturn.getNo())
                .originalBizType(ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType())
                .reverseBizType(ErpStockRecordBizTypeEnum.PURCHASE_RETURN_CANCEL.getType())
                .postingVersion(nullToZeroInt(purchaseReturn.getPostingVersion()))
                .bizTime(LocalDateTime.now())
                .build());
    }

    @Override
    public void updatePurchaseReturnRefundPrice(Long id, BigDecimal refundPrice) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectById(id);
        if (purchaseReturn.getRefundPrice().compareTo(refundPrice) == 0) {
            return;
        }
        if (refundPrice.compareTo(purchaseReturn.getTotalPrice()) > 0) {
            throw exception(PURCHASE_RETURN_FAIL_REFUND_PRICE_EXCEED, refundPrice, purchaseReturn.getTotalPrice());
        }
        purchaseReturnMapper.updateById(new ErpPurchaseReturnDO().setId(id).setRefundPrice(refundPrice));
    }

    /**
     * 退货行只接受原采购入库行：项目/合同/现场仓/MATERIAL/单位/价格/订单行全部从原行派生。
     */
    private List<ErpPurchaseReturnItemDO> validatePurchaseReturnItems(List<ErpPurchaseReturnSaveReqVO.Item> list,
                                                                      ErpPurchaseOrderDO purchaseOrder,
                                                                      Long projectId, Long contractId,
                                                                      Long warehouseId) {
        if (CollUtil.isEmpty(list)) {
            throw exception(PURCHASE_RETURN_ITEM_EMPTY);
        }
        Set<Long> catalogIds = new HashSet<>();
        List<ErpPurchaseReturnItemDO> result = new ArrayList<>(list.size());
        for (ErpPurchaseReturnSaveReqVO.Item reqItem : list) {
            // 1. 原采购入库行必须存在且已审核
            ErpPurchaseInItemDO sourceItem = purchaseInItemMapper.selectById(reqItem.getSourcePurchaseInItemId());
            if (sourceItem == null) {
                throw exception(PURCHASE_RETURN_SOURCE_INVALID, reqItem.getSourcePurchaseInItemId());
            }
            ErpPurchaseInDO sourceIn = purchaseInService.validatePurchaseIn(sourceItem.getInId());
            // 2. 订单、表头、物料清单项必须与原入库一致
            Long catalogId = sourceItem.getCatalogId();
            if (!Objects.equals(sourceIn.getOrderId(), purchaseOrder.getId())
                    || catalogId == null
                    || (reqItem.getCatalogId() != null && !Objects.equals(catalogId, reqItem.getCatalogId()))) {
                throw exception(PURCHASE_RETURN_SOURCE_INVALID, reqItem.getSourcePurchaseInItemId());
            }
            if (ObjectUtil.notEqual(projectId, sourceIn.getProjectId())
                    || ObjectUtil.notEqual(contractId, normalizeContractId(sourceIn.getContractId()))
                    || ObjectUtil.notEqual(warehouseId, sourceIn.getWarehouseId())) {
                throw exception(PURCHASE_RETURN_HEADER_MISMATCH);
            }
            if (!catalogIds.add(catalogId)) {
                throw exception(PURCHASE_RETURN_ITEM_BOQ_DUPLICATE, catalogId);
            }
            // 3. 物料清单仍为启用状态
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.validatePurchaseCatalogUsable(catalogId);
            // 4. 转化为退货项，全部按原入库行快照
            ErpPurchaseReturnItemDO item = BeanUtils.toBean(reqItem, ErpPurchaseReturnItemDO.class);
            item.setOrderItemId(sourceItem.getOrderItemId());
            item.setCatalogId(catalogId);
            item.setBoqItemId(null);
            item.setWarehouseId(sourceIn.getWarehouseId());
            item.setProductId(null);
            item.setProductUnitId(null);
            item.setUnit(StrUtil.isNotBlank(sourceItem.getUnit())
                    ? sourceItem.getUnit() : StrUtil.nullToEmpty(catalog.getUnit()));
            item.setItemCode(StrUtil.isNotBlank(sourceItem.getItemCode())
                    ? sourceItem.getItemCode() : catalog.getCode());
            item.setItemName(StrUtil.isNotBlank(sourceItem.getItemName())
                    ? sourceItem.getItemName() : catalog.getName());
            item.setSpec(StrUtil.subPre(StrUtil.isNotBlank(sourceItem.getSpec())
                    ? sourceItem.getSpec() : StrUtil.nullToEmpty(catalog.getSpec()), 128));
            // 议价退货：请求显式填写采购单价/税率时以请求为准，未填写才回退原入库行快照
            BigDecimal purchasePrice = reqItem.getPurchasePrice() != null
                    ? reqItem.getPurchasePrice() : sourceItem.getPurchasePrice();
            BigDecimal taxPercent = reqItem.getTaxPercent() != null
                    ? reqItem.getTaxPercent() : sourceItem.getTaxPercent();
            item.setPurchasePrice(purchasePrice);
            item.setTaxPercent(taxPercent);
            item.setTotalPrice(MoneyUtils.priceMultiply(purchasePrice, item.getCount()));
            if (item.getTotalPrice() != null && taxPercent != null) {
                item.setTaxPrice(MoneyUtils.priceMultiplyPercent(item.getTotalPrice(), taxPercent));
            }
            result.add(item);
        }
        return result;
    }

    private void updatePurchaseReturnItemList(Long id, List<ErpPurchaseReturnItemDO> newList) {
        // 第一步，对比新老数据，获得添加、修改、删除的列表
        List<ErpPurchaseReturnItemDO> oldList = purchaseReturnItemMapper.selectListByReturnId(id);
        List<List<ErpPurchaseReturnItemDO>> diffList = diffList(oldList, newList, // id 不同，就认为是不同的记录
                (oldVal, newVal) -> oldVal.getId().equals(newVal.getId()));

        // 第二步，批量添加、修改、删除
        if (CollUtil.isNotEmpty(diffList.get(0))) {
            diffList.get(0).forEach(o -> o.setReturnId(id));
            purchaseReturnItemMapper.insertBatch(diffList.get(0));
        }
        if (CollUtil.isNotEmpty(diffList.get(1))) {
            purchaseReturnItemMapper.updateBatch(diffList.get(1));
        }
        if (CollUtil.isNotEmpty(diffList.get(2))) {
            purchaseReturnItemMapper.deleteByIds(convertList(diffList.get(2), ErpPurchaseReturnItemDO::getId));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePurchaseReturn(List<Long> ids) {
        // 1. 校验不处于已审批
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectByIds(ids);
        if (CollUtil.isEmpty(purchaseReturns)) {
            return;
        }
        purchaseReturns.forEach(purchaseReturn -> {
            if (ErpAuditStatus.APPROVE.getStatus().equals(purchaseReturn.getStatus())) {
                throw exception(PURCHASE_RETURN_DELETE_FAIL_APPROVE, purchaseReturn.getNo());
            }
        });

        // 2. 遍历删除，并记录操作日志
        purchaseReturns.forEach(purchaseReturn -> {
            // 2.1 先删除订单项与附件，避免活跃子项阻止表头软删
            purchaseReturnItemMapper.deleteByReturnId(purchaseReturn.getId());
            if (documentAttachmentService != null) {
                documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.PURCHASE_RETURN,
                        purchaseReturn.getId());
            }
            // 2.2 删除订单
            purchaseReturnMapper.deleteById(purchaseReturn.getId());

            // 2.3 更新采购订单的出库数量
            updatePurchaseOrderReturnCount(purchaseReturn.getOrderId());
        });

    }

    private ErpPurchaseReturnDO validatePurchaseReturnExists(Long id) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectById(id);
        if (purchaseReturn == null) {
            throw exception(PURCHASE_RETURN_NOT_EXISTS);
        }
        return purchaseReturn;
    }

    @Override
    public ErpPurchaseReturnDO getPurchaseReturn(Long id) {
        return purchaseReturnMapper.selectById(id);
    }

    @Override
    public ErpPurchaseReturnDO validatePurchaseReturn(Long id) {
        ErpPurchaseReturnDO purchaseReturn = getPurchaseReturn(id);
        if (ObjectUtil.notEqual(purchaseReturn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PURCHASE_RETURN_NOT_APPROVE);
        }
        return purchaseReturn;
    }

    @Override
    public PageResult<ErpPurchaseReturnDO> getPurchaseReturnPage(ErpPurchaseReturnPageReqVO pageReqVO) {
        return purchaseReturnMapper.selectPage(pageReqVO);
    }

    // ==================== 采购退货项 ====================

    @Override
    public List<ErpPurchaseReturnItemDO> getPurchaseReturnItemListByReturnId(Long returnId) {
        return purchaseReturnItemMapper.selectListByReturnId(returnId);
    }

    @Override
    public List<ErpPurchaseReturnItemDO> getPurchaseReturnItemListByReturnIds(Collection<Long> returnIds) {
        if (CollUtil.isEmpty(returnIds)) {
            return Collections.emptyList();
        }
        return purchaseReturnItemMapper.selectListByReturnIds(returnIds);
    }

    @Override
    public Long getPurchaseReturnItemCountByProductId(Long productId) {
        return purchaseReturnItemMapper.selectCount(ErpPurchaseReturnItemDO::getProductId, productId);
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
