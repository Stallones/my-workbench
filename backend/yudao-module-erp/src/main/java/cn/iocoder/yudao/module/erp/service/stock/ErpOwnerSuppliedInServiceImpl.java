package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMaterialMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInMapper;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * 甲供入库 Service 实现类
 */
@Service
@Validated
public class ErpOwnerSuppliedInServiceImpl implements ErpOwnerSuppliedInService {

    private static final String OWNER_TYPE_A = "A";

    @Resource
    private ErpStockInMapper stockInMapper;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;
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
    @Resource
    private ErpConstructionLogMaterialMapper constructionLogMaterialMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOwnerSuppliedIn(ErpOwnerSuppliedInSaveReqVO createReqVO) {
        Long contractId = normalizeContractId(createReqVO.getContractId());
        validateHeader(createReqVO.getProjectId(), contractId, createReqVO.getWarehouseId(),
                createReqVO.getCustomerId());
        List<ErpStockInItemDO> items = validateItems(createReqVO.getItems(),
                createReqVO.getProjectId(), contractId, createReqVO.getWarehouseId());
        String no = noRedisDAO.generate(ErpNoRedisDAO.OWNER_SUPPLIED_NO_PREFIX);
        if (stockInMapper.selectByNo(no) != null) {
            throw exception(STOCK_IN_NO_EXISTS);
        }
        ErpStockInDO stockIn = BeanUtils.toBean(createReqVO, ErpStockInDO.class, in -> in
                .setNo(no)
                .setContractId(contractId)
                .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                .setSourceType(ErpStockSourceTypeEnum.OWNER_SUPPLIED.getType())
                .setPostingVersion(0)
                .setStatus(ErpAuditStatus.PROCESS.getStatus())
                .setTotalCount(sumCount(items))
                .setTotalPrice(BigDecimal.ZERO));
        stockInMapper.insert(stockIn);
        stockIn.setSourceId(stockIn.getId());
        stockIn.setSourceNo(no);
        stockInMapper.updateById(stockIn);
        items.forEach(item -> item.setInId(stockIn.getId()));
        stockInItemMapper.insertBatch(items);
        return stockIn.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerSuppliedIn(ErpOwnerSuppliedInSaveReqVO updateReqVO) {
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        ErpStockInDO stockIn = validateExists(updateReqVO.getId());
        if (ErpAuditStatus.APPROVE.getStatus().equals(stockIn.getStatus())) {
            throw exception(STOCK_IN_UPDATE_FAIL_APPROVE, stockIn.getNo());
        }
        validateHeader(updateReqVO.getProjectId(), contractId, updateReqVO.getWarehouseId(),
                updateReqVO.getCustomerId());
        List<ErpStockInItemDO> items = validateItems(updateReqVO.getItems(),
                updateReqVO.getProjectId(), contractId, updateReqVO.getWarehouseId());
        ErpStockInDO updateObj = BeanUtils.toBean(updateReqVO, ErpStockInDO.class, in -> in
                .setContractId(contractId)
                .setTotalCount(sumCount(items))
                .setTotalPrice(BigDecimal.ZERO));
        stockInMapper.updateById(updateObj);
        // 整体替换明细
        stockInItemMapper.deleteByInId(updateReqVO.getId());
        items.forEach(item -> item.setInId(updateReqVO.getId()));
        stockInItemMapper.insertBatch(items);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOwnerSuppliedInStatus(Long id, Integer status) {
        boolean approve = ErpAuditStatus.APPROVE.getStatus().equals(status);
        ErpStockInDO stockIn = validateExists(id);
        if (Objects.equals(stockIn.getStatus(), status)) {
            throw exception(approve ? STOCK_IN_APPROVE_FAIL : STOCK_IN_PROCESS_FAIL);
        }
        List<ErpStockInItemDO> items = stockInItemMapper.selectListByInId(id);
        int nextVersion = nullToZeroInt(stockIn.getPostingVersion()) + 1;
        ErpStockInDO updateObj = new ErpStockInDO().setStatus(status);
        if (approve) {
            updateObj.setPostingVersion(nextVersion);
        }
        int updated = stockInMapper.updateByIdAndStatus(id, stockIn.getStatus(), updateObj);
        if (updated == 0) {
            throw exception(approve ? STOCK_IN_APPROVE_FAIL : STOCK_IN_PROCESS_FAIL);
        }
        if (approve) {
            postOwnerSuppliedIn(stockIn, items, nextVersion);
        } else {
            stockLedgerService.reverse(ErpStockReverseCmd.builder()
                    .sourceType(ErpStockSourceTypeEnum.OWNER_SUPPLIED.getType())
                    .sourceId(stockIn.getId())
                    .sourceNo(stockIn.getNo())
                    .originalBizType(ErpStockRecordBizTypeEnum.OWNER_SUPPLIED_IN.getType())
                    .reverseBizType(ErpStockRecordBizTypeEnum.OWNER_SUPPLIED_IN_CANCEL.getType())
                    .postingVersion(nullToZeroInt(stockIn.getPostingVersion()))
                    .bizTime(LocalDateTime.now())
                    .build());
        }
    }

    private void postOwnerSuppliedIn(ErpStockInDO stockIn, List<ErpStockInItemDO> items, int postingVersion) {
        List<ErpStockPostItem> postItems = new ArrayList<>(items.size());
        for (ErpStockInItemDO item : items) {
            // A 甲供只记数量，成本恒 0
            postItems.add(ErpStockPostItem.builder()
                    .itemSource(ErpStockItemSourceEnum.PRICING.getSource())
                    .itemId(item.getPricingItemId() != null ? item.getPricingItemId() : item.getBoqItemId())
                    .boqItemId(item.getBoqItemId())
                    .sourceItemId(item.getId())
                    .quantity(item.getCount())
                    .unit(item.getUnit())
                    .unitCostTaxIncl(BigDecimal.ZERO)
                    .amountTaxIncl(BigDecimal.ZERO)
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .build());
        }
        stockLedgerService.post(ErpStockPostCmd.builder()
                .direction("IN")
                .sourceType(ErpStockSourceTypeEnum.OWNER_SUPPLIED.getType())
                .sourceId(stockIn.getId())
                .sourceNo(stockIn.getNo())
                .postingVersion(postingVersion)
                .bizType(ErpStockRecordBizTypeEnum.OWNER_SUPPLIED_IN.getType())
                .bizTime(stockIn.getArrivalDate() != null
                        ? stockIn.getArrivalDate().atStartOfDay() : stockIn.getInTime())
                .projectId(stockIn.getProjectId())
                .contractId(normalizeContractId(stockIn.getContractId()))
                .warehouseId(stockIn.getWarehouseId())
                .ownerType(OWNER_TYPE_A)
                .arrivalDate(stockIn.getArrivalDate())
                .truckNo(stockIn.getTruckNo())
                .costBasis("OWNER_SUPPLIED")
                .batchRemark(stockIn.getRemark())
                .items(postItems)
                .build());
    }

    private void validateHeader(Long projectId, Long contractId, Long warehouseId, Long customerId) {
        projectService.validateConstructionProject(projectId);
        // V30 口径：甲方 = 项目主体，客户为可选历史字段，仅在显式传入时校验
        if (customerId != null && customerId > 0) {
            customerService.validateCustomer(customerId);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
    }

    private List<ErpStockInItemDO> validateItems(List<ErpOwnerSuppliedInSaveReqVO.Item> list,
                                                 Long projectId, Long contractId, Long warehouseId) {
        if (CollUtil.isEmpty(list)) {
            throw exception(OWNER_STOCK_ITEM_EMPTY);
        }
        Long validContractId = contractId != null && contractId > 0 ? contractId : null;
        Set<Long> pricingItemIds = new HashSet<>();
        List<ErpStockInItemDO> result = new ArrayList<>(list.size());
        for (ErpOwnerSuppliedInSaveReqVO.Item reqItem : list) {
            ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                    reqItem.getPricingItemId(), projectId, validContractId);
            if (!pricingItemIds.add(pricingItem.getId())) {
                throw exception(OWNER_STOCK_ITEM_DUPLICATE, pricingItem.getId());
            }
            ErpStockInItemDO item = BeanUtils.toBean(reqItem, ErpStockInItemDO.class);
            item.setPricingItemId(pricingItem.getId());
            item.setBoqItemId(pricingItem.getBoqItemId());
            item.setWarehouseId(warehouseId);
            item.setProductId(null);
            item.setProductUnitId(null);
            item.setProductPrice(BigDecimal.ZERO);
            item.setTotalPrice(BigDecimal.ZERO);
            item.setUnit(StrUtil.nullToEmpty(pricingItem.getUnit()));
            item.setItemCode(StrUtil.nullToEmpty(pricingItem.getCode()));
            item.setItemName(StrUtil.nullToEmpty(pricingItem.getName()));
            item.setSpec(ErpPricingItemService.buildSnapshotSpec(pricingItem));
            item.setMaterial(StrUtil.nullToEmpty(pricingItem.getMaterial()));
            item.setCategory(StrUtil.nullToEmpty(pricingItem.getCategory()));
            item.setPositionNo(StrUtil.trimToEmpty(reqItem.getPositionNo()));
            item.setQualityCertStatus(StrUtil.trimToEmpty(reqItem.getQualityCertStatus()));
            item.setStrikethrough(Boolean.TRUE.equals(reqItem.getStrikethrough()));
            item.setChangeNote(StrUtil.trimToEmpty(reqItem.getChangeNote()));
            item.setRemark(StrUtil.nullToEmpty(reqItem.getRemark()));
            result.add(item);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnerSuppliedIn(List<Long> ids) {
        List<ErpStockInDO> docs = stockInMapper.selectByIds(ids);
        if (CollUtil.isEmpty(docs)) {
            return;
        }
        docs.forEach(doc -> {
            if (!Objects.equals(doc.getScene(), ErpStockSceneEnum.OWNER_SUPPLIED.getScene())) {
                throw exception(STOCK_IN_NOT_EXISTS);
            }
            if (ErpAuditStatus.APPROVE.getStatus().equals(doc.getStatus())) {
                throw exception(STOCK_IN_DELETE_FAIL_APPROVE, doc.getNo());
            }
            if (constructionLogMaterialMapper != null) {
                if (constructionLogMaterialMapper.selectCountBySourceStockInId(doc.getId()) > 0) {
                    throw exception(STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG, doc.getNo());
                }
                List<ErpStockInItemDO> items = stockInItemMapper.selectListByInId(doc.getId());
                if (CollUtil.isNotEmpty(items)) {
                    List<Long> itemIds = convertList(items, ErpStockInItemDO::getId);
                    if (constructionLogMaterialMapper.selectCountBySourceStockInItemIds(itemIds) > 0) {
                        throw exception(STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG, doc.getNo());
                    }
                }
            }
        });
        docs.forEach(doc -> {
            // 先删除明细再软删单头，满足 V74 复合外键 fk_sini_hdr_live
            stockInItemMapper.deleteByInId(doc.getId());
            stockInMapper.deleteById(doc.getId());
        });
    }

    private ErpStockInDO validateExists(Long id) {
        ErpStockInDO stockIn = stockInMapper.selectById(id);
        if (stockIn == null
                || !Objects.equals(stockIn.getScene(), ErpStockSceneEnum.OWNER_SUPPLIED.getScene())) {
            throw exception(STOCK_IN_NOT_EXISTS);
        }
        return stockIn;
    }

    @Override
    public ErpStockInDO getOwnerSuppliedIn(Long id) {
        return validateExists(id);
    }

    @Override
    public PageResult<ErpStockInDO> getOwnerSuppliedInPage(ErpOwnerSuppliedInPageReqVO pageReqVO) {
        return stockInMapper.selectOwnerSuppliedPage(pageReqVO);
    }

    @Override
    public List<ErpStockInItemDO> getOwnerSuppliedInItemListByInId(Long inId) {
        return stockInItemMapper.selectListByInId(inId);
    }

    private static BigDecimal sumCount(List<ErpStockInItemDO> items) {
        return items.stream().map(ErpStockInItemDO::getCount)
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
