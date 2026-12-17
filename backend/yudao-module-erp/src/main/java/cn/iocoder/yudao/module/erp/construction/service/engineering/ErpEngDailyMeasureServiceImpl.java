package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSelectableStockRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngDailyMeasureItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngDailyMeasureMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngDailyMeasureStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementWorkCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 每日计量 Service 实现类
 */
@Service
@Validated
public class ErpEngDailyMeasureServiceImpl implements ErpEngDailyMeasureService {

    private static final int AMOUNT_SCALE = 6;
    private static final int MONEY_SCALE = 2;
    private static final BigDecimal DEFAULT_DEMOLITION_FACTOR = new BigDecimal("0.500000");
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final String OWNER_TYPE_A = "A";
    private static final String DIRECTION_OUT = "OUT";
    private static final String SOURCE_MODE_PRICING = "PRICING";
    private static final String SOURCE_MODE_CUSTOM = "CUSTOM";

    @Resource
    private ErpEngDailyMeasureMapper dailyMeasureMapper;
    @Resource
    private ErpEngDailyMeasureItemMapper dailyMeasureItemMapper;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpWarehouseService warehouseService;
    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpConfirmUserSupport confirmUserSupport;

    @Override
    public List<EngDailyMeasureSelectableStockRespVO> getSelectableOwnerStockList(Long projectId, Long warehouseId) {
        if (projectId == null || warehouseId == null) {
            return Collections.emptyList();
        }
        List<ErpStockDO> stocks = stockMapper.selectListByProjectAndItemSource(
                projectId, warehouseId, OWNER_TYPE_A, ErpStockItemSourceEnum.PRICING.getSource());
        if (CollUtil.isEmpty(stocks)) {
            return Collections.emptyList();
        }
        Map<Long, BigDecimal> stockCountMap = new LinkedHashMap<>();
        for (ErpStockDO stock : stocks) {
            if (stock.getItemId() != null && stock.getCount() != null && stock.getCount().signum() > 0) {
                stockCountMap.merge(stock.getItemId(), stock.getCount(), BigDecimal::add);
            }
        }
        if (stockCountMap.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, ErpPricingItemDO> pricingMap = pricingItemService.getPricingItemMap(stockCountMap.keySet());
        List<EngDailyMeasureSelectableStockRespVO> result = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : stockCountMap.entrySet()) {
            ErpPricingItemDO pricing = pricingMap.get(entry.getKey());
            if (pricing == null || !CommonStatusEnum.isEnable(pricing.getStatus())) {
                continue;
            }
            EngDailyMeasureSelectableStockRespVO vo = new EngDailyMeasureSelectableStockRespVO();
            vo.setPricingItemId(pricing.getId());
            vo.setCode(pricing.getCode());
            vo.setCategory(pricing.getCategory());
            vo.setSpecMode(pricing.getSpecMode());
            vo.setName(pricing.getName());
            vo.setMaterial(pricing.getMaterial());
            vo.setMaterialGrade(pricing.getMaterialGrade());
            vo.setConnMethod(pricing.getConnMethod());
            vo.setDn(pricing.getDn());
            vo.setDescription(pricing.getDescription());
            vo.setUnit(pricing.getUnit());
            vo.setUnitPrice(pricing.getUnitPrice());
            vo.setAvailableStock(normalizeQuantity(entry.getValue()));
            result.add(vo);
        }
        result.sort(Comparator.comparing((EngDailyMeasureSelectableStockRespVO vo) ->
                        StrUtil.nullToEmpty(vo.getCode()))
                .thenComparing(EngDailyMeasureSelectableStockRespVO::getPricingItemId));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createDailyMeasure(EngDailyMeasureSaveReqVO createReqVO) {
        ErpEngDailyMeasureDO order = buildDailyMeasureDO(createReqVO);
        List<ErpEngDailyMeasureItemDO> items = buildItems(
                createReqVO.getProjectId(), createReqVO.getWarehouseId(), createReqVO.getItems());
        fillHeaderAmounts(order, items);
        order.setNo(noRedisDAO.generate(ErpNoRedisDAO.DAILY_MEASURE_NO_PREFIX));
        order.setStatus(EngDailyMeasureStatusEnum.DRAFT.getStatus());
        order.setConfirmedBy("");
        dailyMeasureMapper.insert(order);
        saveItems(order.getId(), items);
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndConfirmDailyMeasure(EngDailyMeasureSaveReqVO createReqVO) {
        Long id = createDailyMeasure(createReqVO);
        confirmDailyMeasure(id);
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDailyMeasure(EngDailyMeasureSaveReqVO updateReqVO) {
        ErpEngDailyMeasureDO oldOrder = dailyMeasureMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldOrder == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (!EngDailyMeasureStatusEnum.DRAFT.getStatus().equals(oldOrder.getStatus())) {
            throw exception(DAILY_MEASURE_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        ErpEngDailyMeasureDO updateObj = buildDailyMeasureDO(updateReqVO);
        List<ErpEngDailyMeasureItemDO> items = buildItems(
                updateReqVO.getProjectId(), updateReqVO.getWarehouseId(), updateReqVO.getItems());
        fillHeaderAmounts(updateObj, items);
        updateObj.setId(updateReqVO.getId());
        updateObj.setNo(null);
        dailyMeasureMapper.updateById(updateObj);
        dailyMeasureItemMapper.deleteByDailyMeasureId(updateReqVO.getId());
        saveItems(updateReqVO.getId(), items);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDailyMeasure(Long id) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (!EngDailyMeasureStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_DELETE_FAIL_STATUS, id);
        }
        dailyMeasureItemMapper.deleteByDailyMeasureId(id);
        dailyMeasureMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmDailyMeasure(Long id) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (!EngDailyMeasureStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_CONFIRM_FAIL_STATUS, id);
        }
        List<ErpEngDailyMeasureItemDO> items = dailyMeasureItemMapper.selectListByDailyMeasureId(id);
        if (CollUtil.isEmpty(items)) {
            throw exception(DAILY_MEASURE_ITEMS_EMPTY);
        }
        List<ErpEngDailyMeasureItemDO> newInstallItems = items.stream()
                .filter(item -> MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(item.getWorkCategory()))
                .toList();
        Integer nextPostingVersion = order.getStockPostingVersion();
        if (!newInstallItems.isEmpty()) {
            // 1A：装新确认时校验现时可用甲供库存并实时 FIFO 出库扣减
            nextPostingVersion = (order.getStockPostingVersion() == null ? 0 : order.getStockPostingVersion()) + 1;
            List<ErpStockPostItem> postItems = new ArrayList<>(newInstallItems.size());
            for (ErpEngDailyMeasureItemDO item : newInstallItems) {
                BigDecimal available = resolveAvailableOwnerStock(
                        order.getProjectId(), order.getWarehouseId(), item.getPricingItemId());
                if (available.compareTo(nullToZero(item.getQuantity())) < 0) {
                    throw exception(DAILY_MEASURE_STOCK_INSUFFICIENT,
                            StrUtil.blankToDefault(item.getItemName(), String.valueOf(item.getPricingItemId())),
                            item.getQuantity(), available);
                }
                postItems.add(ErpStockPostItem.builder()
                        .sourceItemId(item.getId())
                        .itemSource(ErpStockItemSourceEnum.PRICING.getSource())
                        .itemId(item.getPricingItemId())
                        .boqItemId(item.getBoqItemId())
                        .quantity(item.getQuantity())
                        .unit(item.getUnit())
                        .itemCode(item.getItemCode())
                        .itemName(item.getItemName())
                        .spec(item.getSpec())
                        .build());
            }
            stockLedgerService.post(ErpStockPostCmd.builder()
                    .direction(DIRECTION_OUT)
                    .sourceType(ErpStockSourceTypeEnum.DAILY_MEASURE.getType())
                    .sourceId(order.getId())
                    .sourceNo(order.getNo())
                    .bizType(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME.getType())
                    .bizTime(LocalDateTime.now())
                    .postingVersion(nextPostingVersion)
                    .projectId(order.getProjectId())
                    .contractId(null)
                    .warehouseId(order.getWarehouseId())
                    .ownerType(OWNER_TYPE_A)
                    .items(postItems)
                    .build());
        }
        ErpConfirmUserSupport.ConfirmStamp confirmStamp = confirmUserSupport.currentStamp();
        order.setStatus(EngDailyMeasureStatusEnum.CONFIRMED.getStatus());
        order.setStockPostingVersion(nextPostingVersion);
        order.setConfirmTime(confirmStamp.confirmTime());
        order.setConfirmUserId(confirmStamp.userId());
        order.setConfirmedBy(confirmStamp.nickname());
        dailyMeasureMapper.updateById(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmDailyMeasure(Long id) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (order.getMeasurementId() != null) {
            throw exception(DAILY_MEASURE_ALREADY_MEASURED, id);
        }
        if (!EngDailyMeasureStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_UNCONFIRM_FAIL_STATUS, id);
        }
        reverseStockIfPosted(order);
        int updated = dailyMeasureMapper.update(null,
                new LambdaUpdateWrapper<ErpEngDailyMeasureDO>()
                        .eq(ErpEngDailyMeasureDO::getId, id)
                        .eq(ErpEngDailyMeasureDO::getStatus,
                                EngDailyMeasureStatusEnum.CONFIRMED.getStatus())
                        .isNull(ErpEngDailyMeasureDO::getMeasurementId)
                        .set(ErpEngDailyMeasureDO::getStatus,
                                EngDailyMeasureStatusEnum.DRAFT.getStatus())
                        .set(ErpEngDailyMeasureDO::getConfirmTime, null)
                        .set(ErpEngDailyMeasureDO::getConfirmUserId, null)
                        .set(ErpEngDailyMeasureDO::getConfirmedBy, ""));
        if (updated == 0) {
            throw exception(DAILY_MEASURE_UNCONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidDailyMeasure(Long id) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (order.getMeasurementId() != null) {
            throw exception(DAILY_MEASURE_ALREADY_MEASURED, id);
        }
        if (!EngDailyMeasureStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_VOID_FAIL_STATUS, id);
        }
        reverseStockIfPosted(order);
        order.setStatus(EngDailyMeasureStatusEnum.VOID.getStatus());
        dailyMeasureMapper.updateById(order);
    }

    @Override
    public EngDailyMeasureRespVO getDailyMeasureDetail(Long id) {
        ErpEngDailyMeasureDO order = getDailyMeasure(id);
        return buildRespVOList(Collections.singletonList(order), true).get(0);
    }

    @Override
    public PageResult<EngDailyMeasureRespVO> getDailyMeasurePage(EngDailyMeasurePageReqVO pageReqVO) {
        PageResult<ErpEngDailyMeasureDO> pageResult = dailyMeasureMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRespVOList(pageResult.getList(), false), pageResult.getTotal());
    }

    @Override
    public List<EngDailyMeasureRespVO> getUnmeasuredDailyMeasureList(Long contractId, Long projectId) {
        return buildRespVOList(dailyMeasureMapper.selectUnmeasuredList(contractId, projectId), true);
    }

    @Override
    public ErpEngDailyMeasureDO getDailyMeasure(Long id) {
        ErpEngDailyMeasureDO order = id != null ? dailyMeasureMapper.selectById(id) : null;
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        return order;
    }

    @Override
    public List<ErpEngDailyMeasureItemDO> getDailyMeasureItems(Long dailyMeasureId) {
        return dailyMeasureItemMapper.selectListByDailyMeasureId(dailyMeasureId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngDailyMeasureDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                                    Long currentMeasurementId) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (!Objects.equals(order.getContractId(), contractId)
                || !Objects.equals(order.getProjectId(), projectId)) {
            throw exception(DAILY_MEASURE_CONTRACT_MISMATCH, id);
        }
        if (!EngDailyMeasureStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_STATUS_INVALID, id, order.getStatus());
        }
        boolean claimedBySelf = currentMeasurementId != null
                && Objects.equals(order.getMeasurementId(), currentMeasurementId);
        if (order.getMeasurementId() != null && !claimedBySelf) {
            throw exception(DAILY_MEASURE_ALREADY_MEASURED, id);
        }
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngDailyMeasureDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        ErpEngDailyMeasureDO order = dailyMeasureMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(DAILY_MEASURE_NOT_EXISTS);
        }
        if (!Objects.equals(order.getContractId(), contractId)
                || !Objects.equals(order.getProjectId(), projectId)) {
            throw exception(DAILY_MEASURE_CONTRACT_MISMATCH, id);
        }
        if (!EngDailyMeasureStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(DAILY_MEASURE_STATUS_INVALID, id, order.getStatus());
        }
        if (order.getMeasurementId() != null) {
            throw exception(DAILY_MEASURE_ALREADY_MEASURED, id);
        }
        int updated = dailyMeasureMapper.claimForMeasurement(id, measurementId, contractId, projectId);
        if (updated != 1) {
            throw exception(DAILY_MEASURE_MEASUREMENT_CLAIM_FAILED, id);
        }
        return dailyMeasureMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseForMeasurement(Long measurementId) {
        if (measurementId != null) {
            dailyMeasureMapper.releaseForMeasurement(measurementId);
        }
    }

    // ========== 内部构造与校验 ==========

    private void reverseStockIfPosted(ErpEngDailyMeasureDO order) {
        if (order.getStockPostingVersion() == null) {
            return;
        }
        List<ErpEngDailyMeasureItemDO> items = dailyMeasureItemMapper.selectListByDailyMeasureId(order.getId());
        boolean hasNewInstall = items.stream()
                .anyMatch(item -> MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(item.getWorkCategory()));
        if (!hasNewInstall) {
            return;
        }
        stockLedgerService.reverse(ErpStockReverseCmd.builder()
                .sourceType(ErpStockSourceTypeEnum.DAILY_MEASURE.getType())
                .sourceId(order.getId())
                .sourceNo(order.getNo())
                .originalBizType(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME.getType())
                .reverseBizType(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME_CANCEL.getType())
                .postingVersion(order.getStockPostingVersion())
                .bizTime(LocalDateTime.now())
                .build());
    }

    private ErpEngDailyMeasureDO buildDailyMeasureDO(EngDailyMeasureSaveReqVO reqVO) {
        projectService.validateProjectExists(reqVO.getProjectId());
        validateOwnerContract(reqVO.getProjectId(), reqVO.getContractId());
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(reqVO.getProjectId(), reqVO.getWarehouseId()) == null) {
            throw exception(DAILY_MEASURE_WAREHOUSE_INVALID, reqVO.getWarehouseId(), reqVO.getProjectId());
        }
        return ErpEngDailyMeasureDO.builder()
                .projectId(reqVO.getProjectId())
                .contractId(reqVO.getContractId())
                .warehouseId(reqVO.getWarehouseId())
                .measureDate(reqVO.getMeasureDate())
                .periodYm(reqVO.getMeasureDate().format(PERIOD_FORMATTER))
                .remark(StrUtil.blankToDefault(reqVO.getRemark(), ""))
                .build();
    }

    private List<ErpEngDailyMeasureItemDO> buildItems(Long projectId, Long warehouseId,
                                                      List<EngDailyMeasureItemSaveReqVO> reqItems) {
        if (CollUtil.isEmpty(reqItems)) {
            throw exception(DAILY_MEASURE_ITEMS_EMPTY);
        }
        List<ErpEngDailyMeasureItemDO> items = new ArrayList<>(reqItems.size());
        Set<Long> newInstallPricingIds = new HashSet<>();
        for (EngDailyMeasureItemSaveReqVO reqItem : reqItems) {
            String workCategory = reqItem.getWorkCategory();
            if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(workCategory)
                    && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(workCategory)) {
                throw exception(DAILY_MEASURE_ITEM_INVALID, workCategory);
            }
            BigDecimal quantity = normalizeQuantity(reqItem.getQuantity());
            if (quantity.signum() <= 0) {
                throw exception(DAILY_MEASURE_ITEM_INVALID, reqItem.getItemName());
            }
            if (MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(workCategory)) {
                if (reqItem.getPricingItemId() == null) {
                    throw exception(DAILY_MEASURE_ITEM_INVALID, reqItem.getItemName());
                }
                if (!newInstallPricingIds.add(reqItem.getPricingItemId())) {
                    throw exception(DAILY_MEASURE_ITEM_DUPLICATE, reqItem.getPricingItemId());
                }
                ErpPricingItemDO pricing = pricingItemService.validatePricingItemUsable(
                        reqItem.getPricingItemId(), projectId, null);
                BigDecimal available = resolveAvailableOwnerStock(projectId, warehouseId, pricing.getId());
                if (available.compareTo(quantity) < 0) {
                    throw exception(DAILY_MEASURE_STOCK_INSUFFICIENT, pricing.getName(), quantity, available);
                }
                BigDecimal unitPrice = normalizeAmount(pricing.getUnitPrice());
                items.add(ErpEngDailyMeasureItemDO.builder()
                        .projectId(projectId)
                        .workCategory(workCategory)
                        .sourceMode(SOURCE_MODE_PRICING)
                        .pricingItemId(pricing.getId())
                        .boqItemId(pricing.getBoqItemId())
                        .category(StrUtil.nullToEmpty(pricing.getCategory()))
                        .itemCode(StrUtil.nullToEmpty(pricing.getCode()))
                        .itemName(pricing.getName())
                        .material(StrUtil.nullToEmpty(pricing.getMaterial()))
                        .materialGrade(StrUtil.nullToEmpty(pricing.getMaterialGrade()))
                        .connMethod(StrUtil.nullToEmpty(pricing.getConnMethod()))
                        .dn(StrUtil.nullToEmpty(pricing.getDn()))
                        .spec(resolvePricingSpec(pricing))
                        .unit(StrUtil.nullToEmpty(pricing.getUnit()))
                        .availableStock(available)
                        .quantity(quantity)
                        .baseUnitPrice(unitPrice)
                        .priceFactor(BigDecimal.ONE.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                        .unitPrice(unitPrice)
                        .amount(roundMoney(quantity.multiply(unitPrice)))
                        .remark(StrUtil.blankToDefault(reqItem.getRemark(), ""))
                        .build());
            } else {
                String sourceMode = SOURCE_MODE_CUSTOM.equals(reqItem.getSourceMode())
                        || reqItem.getPricingItemId() == null
                        ? SOURCE_MODE_CUSTOM : SOURCE_MODE_PRICING;
                if (SOURCE_MODE_PRICING.equals(sourceMode)) {
                    ErpPricingItemDO pricing = pricingItemService.validatePricingItemUsable(
                            reqItem.getPricingItemId(), projectId, null);
                    BigDecimal basePrice = normalizeAmount(pricing.getUnitPrice());
                    BigDecimal factor = reqItem.getPriceFactor() != null
                            ? normalizeAmount(reqItem.getPriceFactor())
                            : DEFAULT_DEMOLITION_FACTOR;
                    if (factor.signum() < 0) {
                        throw exception(DAILY_MEASURE_ITEM_INVALID, pricing.getName());
                    }
                    BigDecimal unitPrice = reqItem.getUnitPrice() != null
                            ? normalizeAmount(reqItem.getUnitPrice())
                            : normalizeAmount(basePrice.multiply(factor));
                    if (unitPrice.signum() < 0) {
                        throw exception(DAILY_MEASURE_ITEM_INVALID, pricing.getName());
                    }
                    items.add(ErpEngDailyMeasureItemDO.builder()
                            .projectId(projectId)
                            .workCategory(workCategory)
                            .sourceMode(SOURCE_MODE_PRICING)
                            .pricingItemId(pricing.getId())
                            .boqItemId(null)
                            .category(StrUtil.nullToEmpty(pricing.getCategory()))
                            .itemCode(StrUtil.nullToEmpty(pricing.getCode()))
                            .itemName(pricing.getName())
                            .material(StrUtil.nullToEmpty(pricing.getMaterial()))
                            .materialGrade(StrUtil.nullToEmpty(pricing.getMaterialGrade()))
                            .connMethod(StrUtil.nullToEmpty(pricing.getConnMethod()))
                            .dn(StrUtil.nullToEmpty(pricing.getDn()))
                            .spec(resolvePricingSpec(pricing))
                            .unit(StrUtil.nullToEmpty(pricing.getUnit()))
                            .availableStock(null)
                            .quantity(quantity)
                            .baseUnitPrice(basePrice)
                            .priceFactor(factor)
                            .unitPrice(unitPrice)
                            .amount(roundMoney(quantity.multiply(unitPrice)))
                            .remark(StrUtil.blankToDefault(reqItem.getRemark(), ""))
                            .build());
                } else {
                    String itemName = StrUtil.trimToEmpty(reqItem.getItemName());
                    String unit = StrUtil.trimToEmpty(reqItem.getUnit());
                    if (itemName.isEmpty() || unit.isEmpty() || reqItem.getUnitPrice() == null) {
                        throw exception(DAILY_MEASURE_ITEM_INVALID, itemName);
                    }
                    BigDecimal unitPrice = normalizeAmount(reqItem.getUnitPrice());
                    if (unitPrice.signum() < 0) {
                        throw exception(DAILY_MEASURE_ITEM_INVALID, itemName);
                    }
                    items.add(ErpEngDailyMeasureItemDO.builder()
                            .projectId(projectId)
                            .workCategory(workCategory)
                            .sourceMode(SOURCE_MODE_CUSTOM)
                            .pricingItemId(null)
                            .boqItemId(null)
                            .category(StrUtil.blankToDefault(reqItem.getCategory(), "OTHER"))
                            .itemCode(StrUtil.trimToEmpty(reqItem.getItemCode()))
                            .itemName(itemName)
                            .material(StrUtil.trimToEmpty(reqItem.getMaterial()))
                            .materialGrade(StrUtil.trimToEmpty(reqItem.getMaterialGrade()))
                            .connMethod(StrUtil.trimToEmpty(reqItem.getConnMethod()))
                            .dn(StrUtil.trimToEmpty(reqItem.getDn()))
                            .spec(StrUtil.trimToEmpty(reqItem.getSpec()))
                            .unit(unit)
                            .availableStock(null)
                            .quantity(quantity)
                            .baseUnitPrice(unitPrice)
                            .priceFactor(BigDecimal.ONE.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                            .unitPrice(unitPrice)
                            .amount(roundMoney(quantity.multiply(unitPrice)))
                            .remark(StrUtil.blankToDefault(reqItem.getRemark(), ""))
                            .build());
                }
            }
        }
        return items;
    }

    private BigDecimal resolveAvailableOwnerStock(Long projectId, Long warehouseId, Long pricingItemId) {
        if (projectId == null || warehouseId == null || pricingItemId == null) {
            return BigDecimal.ZERO;
        }
        ErpStockDO stock = stockMapper.selectByItemKeyAndWarehouseIdAndOwnerType(
                ErpStockItemSourceEnum.PRICING.getSource(), pricingItemId, warehouseId, OWNER_TYPE_A);
        return stock != null && stock.getCount() != null
                ? normalizeQuantity(stock.getCount())
                : BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private void saveItems(Long dailyMeasureId, List<ErpEngDailyMeasureItemDO> items) {
        for (ErpEngDailyMeasureItemDO item : items) {
            item.setId(null);
            item.setDailyMeasureId(dailyMeasureId);
            dailyMeasureItemMapper.insert(item);
        }
    }

    private void fillHeaderAmounts(ErpEngDailyMeasureDO order, List<ErpEngDailyMeasureItemDO> items) {
        BigDecimal newInstall = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal demolition = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        for (ErpEngDailyMeasureItemDO item : items) {
            if (MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(item.getWorkCategory())) {
                demolition = demolition.add(nullToZero(item.getAmount()));
            } else {
                newInstall = newInstall.add(nullToZero(item.getAmount()));
            }
        }
        order.setNewInstallAmount(normalizeAmount(newInstall));
        order.setDemolitionAmount(normalizeAmount(demolition));
        order.setTotalAmount(normalizeAmount(newInstall.add(demolition)));
    }

    private void validateOwnerContract(Long projectId, Long contractId) {
        ErpContractDO contract = contractId != null ? contractMapper.selectById(contractId) : null;
        boolean valid = contract != null
                && Objects.equals(contract.getProjectId(), projectId)
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()));
        if (!valid) {
            throw exception(DAILY_MEASURE_CONTRACT_INVALID, contractId);
        }
    }

    private List<EngDailyMeasureRespVO> buildRespVOList(List<ErpEngDailyMeasureDO> list, boolean includeItems) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpEngDailyMeasureDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> contractIds = convertSet(list, ErpEngDailyMeasureDO::getContractId);
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? Collections.emptyMap()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        Set<Long> warehouseIds = convertSet(list, ErpEngDailyMeasureDO::getWarehouseId);
        Map<Long, ErpWarehouseDO> warehouseMap = warehouseIds.isEmpty() ? Collections.emptyMap()
                : warehouseService.getWarehouseMap(warehouseIds);
        Set<Long> measurementIds = new HashSet<>(convertSet(list, ErpEngDailyMeasureDO::getMeasurementId));
        measurementIds.remove(null);
        Map<Long, ErpFinMeasurementDO> measurementMap = measurementIds.isEmpty() ? Collections.emptyMap()
                : convertMap(measurementMapper.selectBatchIds(measurementIds), ErpFinMeasurementDO::getId);
        Set<Long> confirmUserIds = new HashSet<>(convertSet(list,
                ErpEngDailyMeasureDO::getConfirmUserId));
        confirmUserIds.remove(null);
        Map<Long, String> confirmUserNicknameMap = confirmUserSupport
                .resolveUserNicknameMap(confirmUserIds);

        Set<Long> orderIds = convertSet(list, ErpEngDailyMeasureDO::getId);
        Map<Long, List<ErpEngDailyMeasureItemDO>> itemMap = new HashMap<>();
        if (!orderIds.isEmpty()) {
            for (ErpEngDailyMeasureItemDO item : dailyMeasureItemMapper.selectListByDailyMeasureIds(orderIds)) {
                itemMap.computeIfAbsent(item.getDailyMeasureId(), k -> new ArrayList<>()).add(item);
            }
        }

        List<EngDailyMeasureRespVO> result = new ArrayList<>(list.size());
        for (ErpEngDailyMeasureDO order : list) {
            EngDailyMeasureRespVO vo = BeanUtils.toBean(order, EngDailyMeasureRespVO.class);
            vo.setConfirmUserId(order.getConfirmUserId());
            vo.setConfirmedBy(confirmUserSupport.resolveDisplayConfirmedBy(
                    order.getConfirmUserId(), order.getConfirmedBy(), confirmUserNicknameMap));
            vo.setStatusName(resolveStatusName(order.getStatus()));
            ErpProjectDO project = projectMap.get(order.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(order.getContractId());
            if (contract != null) {
                vo.setContractNo(contract.getNo());
                vo.setContractName(contract.getName());
            }
            ErpWarehouseDO warehouse = warehouseMap.get(order.getWarehouseId());
            if (warehouse != null) {
                vo.setWarehouseName(warehouse.getName());
            }
            ErpFinMeasurementDO measurement = measurementMap.get(order.getMeasurementId());
            if (measurement != null) {
                vo.setMeasurementNo(measurement.getNo());
            }
            List<ErpEngDailyMeasureItemDO> rawItems = itemMap.getOrDefault(order.getId(), Collections.emptyList());
            vo.setItemCount(rawItems.size());
            if (includeItems) {
                vo.setItems(buildItemRespVOList(order, rawItems));
            }
            result.add(vo);
        }
        return result;
    }

    private List<EngDailyMeasureItemRespVO> buildItemRespVOList(ErpEngDailyMeasureDO order,
                                                                List<ErpEngDailyMeasureItemDO> rawItems) {
        List<EngDailyMeasureItemRespVO> result = new ArrayList<>(rawItems.size());
        for (ErpEngDailyMeasureItemDO item : rawItems) {
            EngDailyMeasureItemRespVO vo = BeanUtils.toBean(item, EngDailyMeasureItemRespVO.class);
            vo.setWorkCategoryName(MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(item.getWorkCategory())
                    ? MeasurementWorkCategoryEnum.DEMOLITION.getName()
                    : MeasurementWorkCategoryEnum.NEW_INSTALL.getName());
            if (MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(item.getWorkCategory())
                    && item.getPricingItemId() != null) {
                vo.setCurrentStock(resolveAvailableOwnerStock(
                        order.getProjectId(), order.getWarehouseId(), item.getPricingItemId()));
            }
            result.add(vo);
        }
        return result;
    }

    private static String resolvePricingSpec(ErpPricingItemDO pricing) {
        String spec = ErpPricingItemService.buildSnapshotSpec(pricing);
        if (!spec.isEmpty()) {
            return spec;
        }
        return StrUtil.nullToEmpty(pricing.getDescription());
    }

    private static String resolveStatusName(Integer status) {
        for (EngDailyMeasureStatusEnum value : EngDailyMeasureStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return "";
    }

    private static BigDecimal roundMoney(BigDecimal value) {
        return normalizeAmount(nullToZero(value).setScale(MONEY_SCALE, RoundingMode.HALF_UP));
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeQuantity(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
