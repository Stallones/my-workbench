package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSceneEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * 甲供退回 Service 实现类
 */
@Service
@Validated
public class ErpOwnerReturnServiceImpl implements ErpOwnerReturnService {

    private static final String OWNER_TYPE_A = "A";
    private static final Integer BATCH_STATUS_ACTIVE = 20;

    @Resource
    private ErpStockOutMapper stockOutMapper;
    @Resource
    private ErpStockOutItemMapper stockOutItemMapper;
    @Resource
    private ErpStockBatchMapper stockBatchMapper;
    @Resource
    private ErpStockBatchItemMapper stockBatchItemMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpCustomerService customerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOwnerReturn(ErpOwnerReturnSaveReqVO createReqVO) {
        Long contractId = normalizeContractId(createReqVO.getContractId());
        validateHeader(createReqVO.getProjectId(), createReqVO.getWarehouseId(), createReqVO.getCustomerId());
        List<ErpStockOutItemDO> items = validateItems(createReqVO.getItems(),
                createReqVO.getProjectId(), contractId, createReqVO.getWarehouseId());
        String no = noRedisDAO.generate(ErpNoRedisDAO.OWNER_RETURN_NO_PREFIX);
        if (stockOutMapper.selectByNo(no) != null) {
            throw exception(STOCK_OUT_NO_EXISTS);
        }
        ErpStockOutDO stockOut = BeanUtils.toBean(createReqVO, ErpStockOutDO.class, in -> in
                .setNo(no)
                .setContractId(contractId)
                .setScene(ErpStockSceneEnum.OWNER_RETURN.getScene())
                .setSourceType(ErpStockSourceTypeEnum.OWNER_RETURN.getType())
                .setPostingVersion(0)
                .setStatus(ErpAuditStatus.PROCESS.getStatus())
                .setTotalCount(sumCount(items))
                .setTotalPrice(BigDecimal.ZERO));
        stockOutMapper.insert(stockOut);
        stockOut.setSourceId(stockOut.getId());
        stockOut.setSourceNo(no);
        stockOutMapper.updateById(stockOut);
        items.forEach(item -> item.setOutId(stockOut.getId()));
        stockOutItemMapper.insertBatch(items);
        return stockOut.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerReturn(ErpOwnerReturnSaveReqVO updateReqVO) {
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        ErpStockOutDO stockOut = validateExists(updateReqVO.getId());
        if (ErpAuditStatus.APPROVE.getStatus().equals(stockOut.getStatus())) {
            throw exception(STOCK_OUT_UPDATE_FAIL_APPROVE, stockOut.getNo());
        }
        validateHeader(updateReqVO.getProjectId(), updateReqVO.getWarehouseId(), updateReqVO.getCustomerId());
        List<ErpStockOutItemDO> items = validateItems(updateReqVO.getItems(),
                updateReqVO.getProjectId(), contractId, updateReqVO.getWarehouseId());
        ErpStockOutDO updateObj = BeanUtils.toBean(updateReqVO, ErpStockOutDO.class, in -> in
                .setContractId(contractId)
                .setTotalCount(sumCount(items))
                .setTotalPrice(BigDecimal.ZERO));
        stockOutMapper.updateById(updateObj);
        stockOutItemMapper.deleteByOutId(updateReqVO.getId());
        items.forEach(item -> item.setOutId(updateReqVO.getId()));
        stockOutItemMapper.insertBatch(items);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerReturnStatus(Long id, Integer status) {
        boolean approve = ErpAuditStatus.APPROVE.getStatus().equals(status);
        ErpStockOutDO stockOut = validateExists(id);
        if (Objects.equals(stockOut.getStatus(), status)) {
            throw exception(approve ? STOCK_OUT_APPROVE_FAIL : STOCK_OUT_PROCESS_FAIL);
        }
        List<ErpStockOutItemDO> items = stockOutItemMapper.selectListByOutId(id);
        int nextVersion = nullToZeroInt(stockOut.getPostingVersion()) + 1;
        ErpStockOutDO updateObj = new ErpStockOutDO().setStatus(status);
        if (approve) {
            updateObj.setPostingVersion(nextVersion);
        }
        int updated = stockOutMapper.updateByIdAndStatus(id, stockOut.getStatus(), updateObj);
        if (updated == 0) {
            throw exception(approve ? STOCK_OUT_APPROVE_FAIL : STOCK_OUT_PROCESS_FAIL);
        }
        if (approve) {
            postOwnerReturn(stockOut, items, nextVersion);
        } else {
            stockLedgerService.reverse(ErpStockReverseCmd.builder()
                    .sourceType(ErpStockSourceTypeEnum.OWNER_RETURN.getType())
                    .sourceId(stockOut.getId())
                    .sourceNo(stockOut.getNo())
                    .originalBizType(ErpStockRecordBizTypeEnum.OWNER_RETURN.getType())
                    .reverseBizType(ErpStockRecordBizTypeEnum.OWNER_RETURN_CANCEL.getType())
                    .postingVersion(nullToZeroInt(stockOut.getPostingVersion()))
                    .bizTime(LocalDateTime.now())
                    .build());
        }
    }

    private void postOwnerReturn(ErpStockOutDO stockOut, List<ErpStockOutItemDO> items, int postingVersion) {
        List<ErpStockPostItem> postItems = new ArrayList<>(items.size());
        for (ErpStockOutItemDO item : items) {
            Long pricingItemId = item.getPricingItemId() != null ? item.getPricingItemId() : item.getBoqItemId();
            if (item.getBatchItemId() != null) {
                validateBatchItem(item.getBatchItemId(), stockOut.getProjectId(),
                        stockOut.getWarehouseId(), pricingItemId);
            }
            postItems.add(ErpStockPostItem.builder()
                    .itemSource(ErpStockItemSourceEnum.PRICING.getSource())
                    .itemId(pricingItemId)
                    .boqItemId(item.getBoqItemId())
                    .sourceItemId(item.getId())
                    .quantity(item.getCount())
                    .unit(item.getUnit())
                    .batchItemId(item.getBatchItemId())
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .build());
        }
        stockLedgerService.post(ErpStockPostCmd.builder()
                .direction("OUT")
                .sourceType(ErpStockSourceTypeEnum.OWNER_RETURN.getType())
                .sourceId(stockOut.getId())
                .sourceNo(stockOut.getNo())
                .postingVersion(postingVersion)
                .bizType(ErpStockRecordBizTypeEnum.OWNER_RETURN.getType())
                .bizTime(stockOut.getOutTime())
                .projectId(stockOut.getProjectId())
                .contractId(normalizeContractId(stockOut.getContractId()))
                .warehouseId(stockOut.getWarehouseId())
                .ownerType(OWNER_TYPE_A)
                .items(postItems)
                .build());
    }

    private void validateHeader(Long projectId, Long warehouseId, Long customerId) {
        projectService.validateConstructionProject(projectId);
        // V30 口径：甲方 = 项目主体，客户为可选历史字段，仅在显式传入时校验
        if (customerId != null && customerId > 0) {
            customerService.validateCustomer(customerId);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
    }

    private List<ErpStockOutItemDO> validateItems(List<ErpOwnerReturnSaveReqVO.Item> list,
                                                  Long projectId, Long contractId, Long warehouseId) {
        if (CollUtil.isEmpty(list)) {
            throw exception(OWNER_STOCK_ITEM_EMPTY);
        }
        Long validContractId = contractId != null && contractId > 0 ? contractId : null;
        Set<Long> pricingItemIds = new HashSet<>();
        List<ErpStockOutItemDO> result = new ArrayList<>(list.size());
        for (ErpOwnerReturnSaveReqVO.Item reqItem : list) {
            if (!pricingItemIds.add(reqItem.getPricingItemId())) {
                throw exception(OWNER_STOCK_ITEM_DUPLICATE, reqItem.getPricingItemId());
            }
            ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                    reqItem.getPricingItemId(), projectId, validContractId);
            if (reqItem.getBatchItemId() != null) {
                validateBatchItem(reqItem.getBatchItemId(), projectId, warehouseId, reqItem.getPricingItemId());
            }
            ErpStockOutItemDO item = BeanUtils.toBean(reqItem, ErpStockOutItemDO.class);
            item.setPricingItemId(pricingItem.getId());
            item.setBoqItemId(pricingItem.getBoqItemId());
            item.setWarehouseId(warehouseId);
            item.setProductId(null);
            item.setProductUnitId(null);
            item.setProductPrice(BigDecimal.ZERO);
            item.setTotalPrice(BigDecimal.ZERO);
            item.setOwnerType(OWNER_TYPE_A);
            item.setUnit(StrUtil.nullToEmpty(pricingItem.getUnit()));
            item.setItemCode(StrUtil.nullToEmpty(pricingItem.getCode()));
            item.setItemName(StrUtil.nullToEmpty(pricingItem.getName()));
            item.setSpec(ErpPricingItemService.buildSnapshotSpec(pricingItem));
            item.setMaterial(StrUtil.nullToEmpty(pricingItem.getMaterial()));
            item.setCategory(StrUtil.nullToEmpty(pricingItem.getCategory()));
            result.add(item);
        }
        return result;
    }

    private void validateBatchItem(Long batchItemId, Long projectId, Long warehouseId, Long pricingItemId) {
        ErpStockBatchItemDO batchItem = stockBatchItemMapper.selectById(batchItemId);
        if (batchItem == null || !matchesBatchPricingItem(batchItem, pricingItemId)) {
            throw exception(OWNER_STOCK_BATCH_INVALID, batchItemId);
        }
        ErpStockBatchDO batch = stockBatchMapper.selectById(batchItem.getBatchId());
        if (batch == null || !Objects.equals(batch.getStatus(), BATCH_STATUS_ACTIVE)
                || !Objects.equals(batch.getProjectId(), projectId)
                || !Objects.equals(batch.getWarehouseId(), warehouseId)
                || !Objects.equals(batch.getOwnerType(), OWNER_TYPE_A)) {
            throw exception(OWNER_STOCK_BATCH_INVALID, batchItemId);
        }
    }

    private static boolean matchesBatchPricingItem(ErpStockBatchItemDO batchItem, Long pricingItemId) {
        if (Objects.equals(ErpStockItemSourceEnum.PRICING.getSource(), batchItem.getItemSource())
                && Objects.equals(batchItem.getItemId(), pricingItemId)) {
            return true;
        }
        return batchItem.getItemSource() == null && Objects.equals(batchItem.getBoqItemId(), pricingItemId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnerReturn(List<Long> ids) {
        List<ErpStockOutDO> docs = stockOutMapper.selectByIds(ids);
        if (CollUtil.isEmpty(docs)) {
            return;
        }
        docs.forEach(doc -> {
            if (!Objects.equals(doc.getScene(), ErpStockSceneEnum.OWNER_RETURN.getScene())) {
                throw exception(STOCK_OUT_NOT_EXISTS);
            }
            if (ErpAuditStatus.APPROVE.getStatus().equals(doc.getStatus())) {
                throw exception(STOCK_OUT_DELETE_FAIL_APPROVE, doc.getNo());
            }
        });
        docs.forEach(doc -> {
            // 先删除明细再软删单头，满足 V74 复合外键 fk_souti_hdr_live
            stockOutItemMapper.deleteByOutId(doc.getId());
            stockOutMapper.deleteById(doc.getId());
        });
    }

    private ErpStockOutDO validateExists(Long id) {
        ErpStockOutDO stockOut = stockOutMapper.selectById(id);
        if (stockOut == null
                || !Objects.equals(stockOut.getScene(), ErpStockSceneEnum.OWNER_RETURN.getScene())) {
            throw exception(STOCK_OUT_NOT_EXISTS);
        }
        return stockOut;
    }

    @Override
    public ErpStockOutDO getOwnerReturn(Long id) {
        return validateExists(id);
    }

    @Override
    public PageResult<ErpStockOutDO> getOwnerReturnPage(ErpOwnerReturnPageReqVO pageReqVO) {
        return stockOutMapper.selectOwnerReturnPage(pageReqVO);
    }

    @Override
    public List<ErpStockOutItemDO> getOwnerReturnItemListByOutId(Long outId) {
        return stockOutItemMapper.selectListByOutId(outId);
    }

    private static BigDecimal sumCount(List<ErpStockOutItemDO> items) {
        return items.stream().map(ErpStockOutItemDO::getCount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Long normalizeContractId(Long contractId) {
        return contractId != null ? contractId : 0L;
    }

    private static int nullToZeroInt(Integer value) {
        return value != null ? value : 0;
    }

}
