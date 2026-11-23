package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BoqCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.BoqMaterialSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_LEDGER_BOQ_ITEM_INVALID;

/**
 * erp BOQ 清单项 Service 实现类
 *
 * 合同条件：status=10、contract_type in (OWNER, SUPPLEMENT)、项目一致；
 * 同一合同下 item_code 唯一；仅启用的叶子项可计量；已计量行禁改编码/单价和禁删。
 */
@Service
@Validated
public class ErpBoqItemServiceImpl implements ErpBoqItemService {

    private static final int AMOUNT_SCALE = 6;
    private static final long ROOT_PARENT_ID = 0L;
    private static final int MAX_PARENT_DEPTH = 64;
    private static final String OWNER_TYPE_A = "A";
    private static final String OWNER_TYPE_B = "B";

    @Resource
    private ErpBoqItemMapper boqItemMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Resource
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockBatchItemMapper stockBatchItemMapper;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;
    @Resource
    private ErpStockOutItemMapper stockOutItemMapper;
    @Resource
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Resource
    private ErpEngReworkItemMapper reworkItemMapper;
    @Resource
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createBoqItem(BoqItemSaveReqVO createReqVO) {
        // 1. 规范化类型/合同，并校验字段、项目、合同条件、父项、清单编码唯一
        String itemType = normalizeItemType(createReqVO.getItemType());
        Long contractId = normalizeContractId(createReqVO.getContractId());
        validateBoqItemFields(createReqVO, itemType, contractId);
        projectService.validateProjectExists(createReqVO.getProjectId());
        validateContractForBoq(contractId, createReqVO.getProjectId(), itemType);
        validateParent(contractId, createReqVO.getParentId(), null,
                createReqVO.getStatus() != null
                        ? createReqVO.getStatus() : BoqItemStatusEnum.ENABLED.getStatus(), itemType);
        validateItemCodeUnique(createReqVO.getProjectId(), contractId, createReqVO.getItemCode(), null);
        // 2. 插入：内部号后端生成，忽略请求值；金额 = 数量 × 单价
        ErpBoqItemDO item = BeanUtils.toBean(createReqVO, ErpBoqItemDO.class);
        item.setNo(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX));
        item.setItemType(itemType);
        item.setContractId(contractId);
        item.setMaterialSource(normalizeMaterialSource(itemType, createReqVO.getMaterialSource()));
        item.setCatalogId(createReqVO.getCatalogId());
        item.setCategory(normalizeCategory(createReqVO.getCategory()));
        item.setStockUnit(resolveStockUnit(itemType, createReqVO.getUnit(), createReqVO.getStockUnit()));
        item.setParentId(BoqItemTypeEnum.isMaterial(itemType) ? ROOT_PARENT_ID
                : normalizeParentId(createReqVO.getParentId()));
        item.setQuantity(normalize(createReqVO.getQuantity()));
        item.setUnitPrice(normalize(createReqVO.getUnitPrice()));
        item.setAmount(calculateAmount(item.getQuantity(), item.getUnitPrice()));
        item.setMeasuredQuantity(zero());
        item.setMeasuredAmount(zero());
        item.setStatus(createReqVO.getStatus() != null
                ? createReqVO.getStatus() : BoqItemStatusEnum.ENABLED.getStatus());
        item.setSort(createReqVO.getSort() != null ? createReqVO.getSort() : 0);
        boqItemMapper.insert(item);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, item.getId(), "CREATE",
                null, item.getStatus(), null, null, null);
        return item.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBoqItem(BoqItemSaveReqVO updateReqVO) {
        // 1. 加锁校验存在
        ErpBoqItemDO oldItem = boqItemMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldItem == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        // 2. 存在子项时不允许变更合同/项目，避免子项跨合同成为孤儿
        if ((!Objects.equals(oldItem.getContractId(), updateReqVO.getContractId())
                || !Objects.equals(oldItem.getProjectId(), updateReqVO.getProjectId()))
                && boqItemMapper.selectCountByParentId(updateReqVO.getId()) > 0) {
            throw exception(BOQ_ITEM_CONTRACT_CHANGE_HAS_CHILDREN, updateReqVO.getId());
        }
        // 3. 规范化类型/合同，并校验字段、项目、合同条件、父项、清单编码唯一
        String itemType = normalizeItemType(updateReqVO.getItemType());
        Long contractId = normalizeContractId(updateReqVO.getContractId());
        validateBoqItemFields(updateReqVO, itemType, contractId);
        projectService.validateProjectExists(updateReqVO.getProjectId());
        validateContractForBoq(contractId, updateReqVO.getProjectId(), itemType);
        validateParent(contractId, updateReqVO.getParentId(), updateReqVO.getId(),
                updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldItem.getStatus(), itemType);
        validateItemCodeUnique(updateReqVO.getProjectId(), contractId, updateReqVO.getItemCode(), updateReqVO.getId());
        // 4. 已计量行：不能改编码/单价/合同/项目/父项，数量不得低于已计量
        validateMeasuredUpdate(oldItem, updateReqVO);
        // 4.1 材料项已被业务引用时，锁定项目/合同/编码/单位/类型
        validateStockItemImmutable(oldItem, updateReqVO, itemType, contractId);
        // 5. 更新：编号不允许修改，置空后保留数据库原值
        ErpBoqItemDO updateObj = BeanUtils.toBean(updateReqVO, ErpBoqItemDO.class);
        updateObj.setNo(null);
        updateObj.setItemType(itemType);
        updateObj.setContractId(contractId);
        // 物料来源与采购清单追溯只允许由采购/甲供链路写入，普通更新保持原值
        updateObj.setMaterialSource(null);
        updateObj.setCatalogId(null);
        updateObj.setCategory(resolveCategory(updateReqVO.getCategory(), oldItem.getCategory()));
        updateObj.setStockUnit(resolveStockUnit(itemType, updateReqVO.getUnit(), updateReqVO.getStockUnit()));
        updateObj.setParentId(BoqItemTypeEnum.isMaterial(itemType) ? ROOT_PARENT_ID
                : normalizeParentId(updateReqVO.getParentId()));
        updateObj.setQuantity(normalize(updateReqVO.getQuantity()));
        updateObj.setUnitPrice(normalize(updateReqVO.getUnitPrice()));
        updateObj.setAmount(calculateAmount(updateObj.getQuantity(), updateObj.getUnitPrice()));
        boqItemMapper.updateById(updateObj);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, updateReqVO.getId(), "UPDATE",
                oldItem.getStatus(), updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldItem.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBoqItem(Long id) {
        // 1. 加锁校验存在
        ErpBoqItemDO item = boqItemMapper.selectByIdForUpdate(id);
        if (item == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        // 2. 已计量不允许删除
        if (nullToZero(item.getMeasuredQuantity()).signum() > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_MEASURED, id);
        }
        // 3. 被未作废计量单引用（含审定量为 0 的行）时拒绝，避免作废计量时 BOQ 行缺失导致整单卡死
        if (measurementItemMapper.selectCountActiveByBoqItemId(id) > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_REFERENCED, id);
        }
        // 4. 有子项时拒绝，避免孤儿行
        if (boqItemMapper.selectCountByParentId(id) > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_CHILDREN, id);
        }
        // 4.1 被采购/批次/库存/消耗引用时拒绝
        if (hasStockReferences(id)) {
            throw exception(BOQ_ITEM_STOCK_REFERENCED, id);
        }
        // 5. 逻辑删除
        boqItemMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, id, "DELETE",
                item.getStatus(), null, null, null, null);
    }

    @Override
    public BoqItemRespVO getBoqItem(Long id) {
        return buildBoqItemRespVOList(Collections.singletonList(validateBoqItemExists(id))).get(0);
    }

    @Override
    public PageResult<BoqItemRespVO> getBoqItemPage(BoqItemPageReqVO pageReqVO) {
        // 合同清单分页默认限定 WORK + CONTRACT，隔离合同外甲供（OWNER_EXTRA）与采购辅材（PURCHASE）
        BoqItemPageReqVO query = BeanUtils.toBean(pageReqVO, BoqItemPageReqVO.class);
        if (StrUtil.isBlank(query.getItemType())) {
            query.setItemType(BoqItemTypeEnum.WORK.getType());
        }
        if (StrUtil.isBlank(query.getMaterialSource())) {
            query.setMaterialSource(BoqMaterialSourceEnum.CONTRACT.getSource());
        }
        PageResult<ErpBoqItemDO> pageResult = boqItemMapper.selectPage(query);
        return new PageResult<>(buildBoqItemRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<BoqItemSimpleRespVO> getBoqItemListByContract(Long contractId, Boolean onlyLeaf, Integer status) {
        // 1. 查询合同下全部清单项（含父子）
        List<ErpBoqItemDO> allList = boqItemMapper.selectListByContractId(contractId);
        if (CollUtil.isEmpty(allList)) {
            return Collections.emptyList();
        }
        // 2. 叶子判定：没有被启用子项引用的行
        Set<Long> parentIds = convertSet(allList, item -> Objects.equals(item.getStatus(),
                BoqItemStatusEnum.ENABLED.getStatus()) ? item.getParentId() : null);
        // 3. 过滤叶子/状态并转换为精简 VO
        List<BoqItemSimpleRespVO> result = new ArrayList<>();
        for (ErpBoqItemDO item : allList) {
            if (Boolean.TRUE.equals(onlyLeaf) && parentIds.contains(item.getId())) {
                continue;
            }
            if (status != null && !Objects.equals(status, item.getStatus())) {
                continue;
            }
            BoqItemSimpleRespVO vo = BeanUtils.toBean(item, BoqItemSimpleRespVO.class);
            vo.setRemainingQuantity(calculateRemaining(item));
            result.add(vo);
        }
        return result;
    }

    @Override
    public ErpBoqItemDO validateBoqItemExists(Long id) {
        ErpBoqItemDO item = boqItemMapper.selectById(id);
        if (item == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        return item;
    }

    @Override
    public ErpBoqItemDO validateBoqItemMeasurable(Long id, Long contractId, Long projectId) {
        // 1. 存在性
        ErpBoqItemDO item = validateBoqItemExists(id);
        // 1.1 材料项不能计量
        if (BoqItemTypeEnum.isMaterial(item.getItemType())) {
            throw exception(BOQ_ITEM_MATERIAL_NOT_MEASURABLE, id);
        }
        // 2. 必须启用
        if (!Objects.equals(item.getStatus(), BoqItemStatusEnum.ENABLED.getStatus())) {
            throw exception(BOQ_ITEM_LEAF_REQUIRED, id);
        }
        // 3. 必须属于同一合同、同一项目
        if (!Objects.equals(item.getContractId(), contractId) || !Objects.equals(item.getProjectId(), projectId)) {
            throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
        }
        // 4. 必须是叶子（无启用子项）
        if (boqItemMapper.selectCountByParentIdAndStatus(id, BoqItemStatusEnum.ENABLED.getStatus()) > 0) {
            throw exception(BOQ_ITEM_LEAF_REQUIRED, id);
        }
        return item;
    }

    @Deprecated
    @Override
    public ErpBoqItemDO validateStockItem(Long id, Long projectId, Long contractId) {
        return validateStockItemForPurchaseB(id, projectId, contractId);
    }

    @Deprecated
    @Override
    public ErpBoqItemDO validateStockItemForProject(Long id, Long projectId) {
        return validateStockItemForPurchaseB(id, projectId, 0L);
    }

    @Override
    public String resolveEffectiveStockUnit(ErpBoqItemDO item) {
        if (item == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        return resolveEffectiveStockUnit(item.getItemType(), item.getUnit(), item.getStockUnit(), item.getId());
    }

    /**
     * 有效库存单位纯函数：MATERIAL 取 stockUnit；WORK 取 stockUnit（如空）回退 unit。
     * 禁止为历史 WORK 行回写 stock_unit，仅在读取侧派生。
     *
     * @param itemType 清单项类型
     * @param unit     清单单位
     * @param stockUnit 库存单位
     * @param itemId   清单项编号（用于错误信息）
     * @return 有效库存单位
     */
    public static String resolveEffectiveStockUnit(String itemType, String unit, String stockUnit, Object itemId) {
        if (BoqItemTypeEnum.isMaterial(itemType)) {
            if (StrUtil.isBlank(stockUnit)) {
                throw exception(BOQ_ITEM_STOCK_UNIT_REQUIRED, itemId);
            }
            return stockUnit.trim();
        }
        if (BoqItemTypeEnum.isWork(itemType)) {
            if (StrUtil.isBlank(unit)) {
                throw exception(BOQ_ITEM_STOCK_UNIT_REQUIRED, itemId);
            }
            return StrUtil.blankToDefault(stockUnit, unit).trim();
        }
        throw exception(BOQ_ITEM_TYPE_INVALID, itemType);
    }

    @Override
    public ErpBoqItemDO validateStockItemForOwnerA(Long id, Long projectId) {
        return validateStockItemBase(id, projectId);
    }

    @Override
    public ErpBoqItemDO validateStockItemForPurchaseB(Long id, Long projectId, Long contractId) {
        ErpBoqItemDO item = validateStockItemBase(id, projectId);
        // contractId 为空或 0 表示项目级放宽（如计量消耗/项目级采购），不限定合同；
        // 否则清单项须为项目级（contract_id=0）或与单据合同一致。
        if (contractId != null && contractId > 0
                && !Objects.equals(item.getContractId(), contractId)
                && !Objects.equals(item.getContractId(), 0L)) {
            throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
        }
        return item;
    }

    @Override
    public ErpBoqItemDO validateStockConsumptionItem(Long id, Long projectId, String ownerType) {
        if (OWNER_TYPE_A.equals(ownerType)) {
            return validateStockItemForOwnerA(id, projectId);
        }
        if (OWNER_TYPE_B.equals(ownerType)) {
            // 消耗场景无合同上下文，按项目级放宽
            return validateStockItemForPurchaseB(id, projectId, 0L);
        }
        throw exception(STOCK_LEDGER_BOQ_ITEM_INVALID, id);
    }

    /**
     * 库存业务公共校验：存在、类型为 WORK/MATERIAL、启用、同项目；
     * WORK 额外要求启用叶子且 unit 非空，MATERIAL 要求 stockUnit 非空。
     */
    private ErpBoqItemDO validateStockItemBase(Long id, Long projectId) {
        ErpBoqItemDO item = validateBoqItemExists(id);
        if (!BoqItemTypeEnum.isWork(item.getItemType()) && !BoqItemTypeEnum.isMaterial(item.getItemType())) {
            throw exception(STOCK_LEDGER_BOQ_ITEM_INVALID, id);
        }
        if (!Objects.equals(item.getStatus(), BoqItemStatusEnum.ENABLED.getStatus())) {
            throw exception(BOQ_ITEM_DISABLED, id);
        }
        if (!Objects.equals(item.getProjectId(), projectId)) {
            throw exception(BOQ_ITEM_PROJECT_INVALID, id, projectId);
        }
        if (BoqItemTypeEnum.isWork(item.getItemType())
                && boqItemMapper.selectCountByParentIdAndStatus(id, BoqItemStatusEnum.ENABLED.getStatus()) > 0) {
            throw exception(BOQ_ITEM_LEAF_REQUIRED, id);
        }
        // WORK 要求 unit 非空、MATERIAL 要求 stockUnit 非空
        resolveEffectiveStockUnit(item);
        return item;
    }

    @Override
    public List<BoqItemSimpleRespVO> getMaterialList(Long projectId, Long contractId, Integer status) {
        List<ErpBoqItemDO> list = boqItemMapper.selectListByProjectIdAndItemType(projectId,
                BoqItemTypeEnum.MATERIAL.getType(), status);
        return list.stream()
                .filter(item -> contractId == null || Objects.equals(item.getContractId(), contractId)
                        || Objects.equals(item.getContractId(), 0L))
                .map(item -> BeanUtils.toBean(item, BoqItemSimpleRespVO.class))
                .toList();
    }

    @Override
    public List<BoqItemSimpleRespVO> getStockSelectableList(Long projectId, Long contractId,
                                                            String ownerType, Boolean includeWork) {
        return getStockSelectableList(projectId, contractId, ownerType, includeWork, null);
    }

    @Override
    public List<BoqItemSimpleRespVO> getStockSelectableList(Long projectId, Long contractId,
                                                            String ownerType, Boolean includeWork, Long warehouseId) {
        boolean ownerA = OWNER_TYPE_A.equalsIgnoreCase(ownerType);
        boolean ownerB = OWNER_TYPE_B.equalsIgnoreCase(ownerType);
        if (!ownerA && !ownerB) {
            throw exception(STOCK_LEDGER_BOQ_ITEM_INVALID, ownerType);
        }
        // A 料默认含 WORK 叶子；B 料默认仅 MATERIAL，需显式勾选「含合同主材(WORK)」
        boolean withWork = includeWork != null ? includeWork : ownerA;
        // contractId = 0L 是项目级哨兵（材料清单/未关联具体合同），等同于不按合同过滤
        Long effectiveContractId = contractId != null && contractId > 0 ? contractId : null;
        List<ErpBoqItemDO> allList = boqItemMapper.selectListByProjectIdAndStatus(
                projectId, BoqItemStatusEnum.ENABLED.getStatus());
        if (CollUtil.isEmpty(allList)) {
            return Collections.emptyList();
        }
        // 启用子项的父项不是叶子：仅用于 WORK 叶子判定
        Set<Long> parentIds = convertSet(allList, ErpBoqItemDO::getParentId);
        List<BoqItemSimpleRespVO> result = new ArrayList<>();
        for (ErpBoqItemDO item : allList) {
            if (BoqItemTypeEnum.isWork(item.getItemType())) {
                if (!withWork || parentIds.contains(item.getId())) {
                    continue;
                }
                // WORK 没有计量/库存单位时无法入库/出库/消耗，直接排除
                if (StrUtil.isBlank(item.getUnit())) {
                    continue;
                }
                // WORK 必须同合同（传入具体合同时）
                if (effectiveContractId != null
                        && !Objects.equals(item.getContractId(), effectiveContractId)) {
                    continue;
                }
            } else if (BoqItemTypeEnum.isMaterial(item.getItemType())) {
                // MATERIAL 允许项目级 0 或同合同
                if (effectiveContractId != null
                        && !Objects.equals(item.getContractId(), effectiveContractId)
                        && !Objects.equals(item.getContractId(), 0L)) {
                    continue;
                }
            } else {
                continue;
            }
            BoqItemSimpleRespVO vo = BeanUtils.toBean(item, BoqItemSimpleRespVO.class);
            // WORK 历史行或未显式写入来源时按 CONTRACT 回填，便于前端统一展示来源标签
            if (BoqItemTypeEnum.isWork(item.getItemType()) && StrUtil.isBlank(vo.getMaterialSource())) {
                vo.setMaterialSource(BoqMaterialSourceEnum.CONTRACT.getSource());
            }
            // WORK 的库存单位落库为空，按清单单位补齐，前端可统一取 stockUnit
            if (StrUtil.isBlank(vo.getStockUnit())) {
                vo.setStockUnit(item.getUnit());
            }
            vo.setRemainingQuantity(calculateRemaining(item));
            result.add(vo);
        }
        // A 料场景回填本项目已审核甲供入库累计数量与当前可用库存（支持按仓过滤）
        if (ownerA && !result.isEmpty()) {
            fillOwnerAStockStats(projectId, warehouseId, result);
        }
        return result;
    }

    private void fillOwnerAStockStats(Long projectId, Long warehouseId, List<BoqItemSimpleRespVO> result) {
        Map<Long, BigDecimal> ownerInMap = new HashMap<>();
        List<ErpStockInItemMapper.BoqCountStat> ownerInStats =
                stockInItemMapper.selectApprovedOwnerSuppliedInTotals(projectId);
        if (ownerInStats != null) {
            for (ErpStockInItemMapper.BoqCountStat stat : ownerInStats) {
                if (stat != null && stat.getBoqItemId() != null && stat.getTotalCount() != null) {
                    ownerInMap.merge(stat.getBoqItemId(), stat.getTotalCount(), BigDecimal::add);
                }
            }
        }
        ErpProjectStockPageReqVO stockReq = new ErpProjectStockPageReqVO();
        stockReq.setProjectId(projectId);
        if (warehouseId != null && warehouseId > 0) {
            stockReq.setWarehouseId(warehouseId);
        }
        stockReq.setOwnerType(OWNER_TYPE_A);
        stockReq.setOnlyPositive(true);
        Map<Long, BigDecimal> availableMap = new HashMap<>();
        List<ErpStockDO> stockList = stockMapper.selectProjectList(stockReq);
        if (stockList != null) {
            for (ErpStockDO stock : stockList) {
                if (stock != null && stock.getBoqItemId() != null && stock.getCount() != null) {
                    availableMap.merge(stock.getBoqItemId(), stock.getCount(), BigDecimal::add);
                }
            }
        }
        for (BoqItemSimpleRespVO vo : result) {
            vo.setOwnerSuppliedInCount(ownerInMap.getOrDefault(vo.getId(), BigDecimal.ZERO));
            vo.setAvailableStockCount(availableMap.getOrDefault(vo.getId(), BigDecimal.ZERO));
        }
    }

    // ==================== 材料清单维护（仅 MATERIAL） ====================

    @Override
    public PageResult<BoqItemRespVO> getMaterialItemPage(MaterialItemPageReqVO pageReqVO) {
        BoqItemPageReqVO query = new BoqItemPageReqVO();
        query.setPageNo(pageReqVO.getPageNo());
        query.setPageSize(pageReqVO.getPageSize());
        query.setProjectId(pageReqVO.getProjectId());
        query.setContractId(pageReqVO.getContractId());
        query.setItemType(pageReqVO.getItemType());
        query.setMaterialSource(pageReqVO.getMaterialSource());
        query.setKeyword(pageReqVO.getKeyword());
        query.setCategory(pageReqVO.getCategory());
        query.setItemCode(pageReqVO.getItemCode());
        query.setItemName(pageReqVO.getItemName());
        query.setStatus(pageReqVO.getStatus());
        // 项目物料总目录：CONTRACT（合同清单 WORK）+ PURCHASE（采购辅材）+ OWNER_EXTRA（合同外甲供）
        PageResult<ErpBoqItemDO> pageResult = boqItemMapper.selectPage(query);
        return new PageResult<>(buildBoqItemRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public BoqItemRespVO getMaterialItem(Long id) {
        ErpBoqItemDO item = validateBoqItemExists(id);
        return buildBoqItemRespVOList(Collections.singletonList(item)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMaterialItem(MaterialItemSaveReqVO createReqVO) {
        validateMaterialItemFixedFields(createReqVO);
        String materialSource = normalizeMaterialSource(BoqItemTypeEnum.MATERIAL.getType(),
                createReqVO.getMaterialSource());
        if (BoqMaterialSourceEnum.CONTRACT.getSource().equals(materialSource)) {
            throw exception(BOQ_ITEM_CONTRACT_READONLY, createReqVO.getItemCode());
        }
        if (BoqMaterialSourceEnum.PURCHASE.getSource().equals(materialSource)) {
            throw exception(BOQ_ITEM_PURCHASE_STATUS_ONLY, createReqVO.getItemCode());
        }
        return doCreateMaterialItem(createReqVO, materialSource);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPurchaseMaterialItem(MaterialItemSaveReqVO createReqVO) {
        validateMaterialItemFixedFields(createReqVO);
        return doCreateMaterialItem(createReqVO, BoqMaterialSourceEnum.PURCHASE.getSource());
    }

    private Long doCreateMaterialItem(MaterialItemSaveReqVO createReqVO, String materialSource) {
        BoqItemSaveReqVO boqItemReqVO = buildMaterialItemSaveReqVO(createReqVO);
        boqItemReqVO.setMaterialSource(materialSource);
        boqItemReqVO.setCatalogId(createReqVO.getCatalogId());
        boqItemReqVO.setId(null);
        return createBoqItem(boqItemReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMaterialItem(MaterialItemSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        ErpBoqItemDO oldItem = boqItemMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldItem == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        if (!BoqItemTypeEnum.isMaterial(oldItem.getItemType())) {
            throw exception(BOQ_ITEM_MATERIAL_ITEM_ONLY, updateReqVO.getId(), oldItem.getItemType());
        }
        String materialSource = normalizeMaterialSource(BoqItemTypeEnum.MATERIAL.getType(),
                oldItem.getMaterialSource());
        if (BoqMaterialSourceEnum.CONTRACT.getSource().equals(materialSource)) {
            throw exception(BOQ_ITEM_CONTRACT_READONLY, updateReqVO.getId());
        }
        if (BoqMaterialSourceEnum.PURCHASE.getSource().equals(materialSource)) {
            // 采购辅材只允许启停，业务字段由采购订单维护
            boolean changed = !Objects.equals(oldItem.getProjectId(), updateReqVO.getProjectId())
                    || !Objects.equals(oldItem.getItemCode(), updateReqVO.getItemCode())
                    || !Objects.equals(oldItem.getItemName(), updateReqVO.getItemName())
                    || !Objects.equals(nullToEmpty(oldItem.getSpec()), nullToEmpty(updateReqVO.getSpec()))
                    || (updateReqVO.getMaterial() != null
                    && !Objects.equals(nullToEmpty(oldItem.getMaterial()), updateReqVO.getMaterial()))
                    || (updateReqVO.getGroupName() != null
                    && !Objects.equals(nullToEmpty(oldItem.getGroupName()), updateReqVO.getGroupName()))
                    || !Objects.equals(oldItem.getUnit(), updateReqVO.getUnit())
                    || !Objects.equals(oldItem.getCategory(), updateReqVO.getCategory())
                    || !Objects.equals(oldItem.getContractId(),
                    updateReqVO.getContractId() != null ? updateReqVO.getContractId() : 0L)
                    || (updateReqVO.getRemark() != null
                    && !Objects.equals(nullToEmpty(oldItem.getRemark()), updateReqVO.getRemark()))
                    || (updateReqVO.getSort() != null
                    && !Objects.equals(oldItem.getSort(), updateReqVO.getSort()));
            if (changed) {
                throw exception(BOQ_ITEM_PURCHASE_STATUS_ONLY, updateReqVO.getId());
            }
        }
        validateMaterialItemFixedFields(updateReqVO);
        BoqItemSaveReqVO boqItemReqVO = buildMaterialItemSaveReqVO(updateReqVO);
        boqItemReqVO.setId(updateReqVO.getId());
        updateBoqItem(boqItemReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMaterialItemStatus(Long id, Integer status) {
        ErpBoqItemDO item = validateMaterialItem(id);
        if (!BoqItemStatusEnum.isValid(status)) {
            throw exception(BOQ_ITEM_STATUS_INVALID, status);
        }
        if (BoqMaterialSourceEnum.CONTRACT.getSource().equals(item.getMaterialSource())) {
            throw exception(BOQ_ITEM_CONTRACT_READONLY, id);
        }
        boqItemMapper.updateById(new ErpBoqItemDO().setId(id).setStatus(status));
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, id, "UPDATE",
                item.getStatus(), status, null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterialItem(Long id) {
        ErpBoqItemDO item = validateMaterialItem(id);
        if (BoqMaterialSourceEnum.CONTRACT.getSource().equals(item.getMaterialSource())) {
            throw exception(BOQ_ITEM_CONTRACT_READONLY, id);
        }
        if (BoqMaterialSourceEnum.PURCHASE.getSource().equals(item.getMaterialSource())) {
            // 采购辅材由采购链路沉淀，只允许启停，不允许删除
            throw exception(BOQ_ITEM_PURCHASE_STATUS_ONLY, id);
        }
        deleteBoqItem(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpBoqItemDO findOrCreateOwnerExtraMaterial(Long projectId, String materialName,
                                                       String spec, String unit, String category) {
        String name = StrUtil.trimToEmpty(materialName);
        String normalizedSpec = StrUtil.trimToEmpty(spec);
        String normalizedUnit = StrUtil.trimToEmpty(unit);
        if (name.isEmpty() || normalizedUnit.isEmpty()) {
            throw exception(BOQ_ITEM_MATERIAL_ITEM_CREATE_LOCKED);
        }
        ErpBoqItemDO existing = boqItemMapper.selectProjectMaterialItem(
                projectId, name, normalizedSpec, normalizedUnit);
        if (existing != null) {
            return existing;
        }
        BoqItemSaveReqVO createReqVO = new BoqItemSaveReqVO();
        createReqVO.setProjectId(projectId);
        createReqVO.setContractId(0L);
        createReqVO.setItemType(BoqItemTypeEnum.MATERIAL.getType());
        createReqVO.setItemCode(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX));
        createReqVO.setItemName(name);
        createReqVO.setSpec(normalizedSpec);
        createReqVO.setUnit(normalizedUnit);
        createReqVO.setStockUnit(normalizedUnit);
        createReqVO.setCategory(category);
        createReqVO.setMaterialSource(BoqMaterialSourceEnum.OWNER_EXTRA.getSource());
        createReqVO.setParentId(ROOT_PARENT_ID);
        createReqVO.setQuantity(zero());
        createReqVO.setUnitPrice(zero());
        createReqVO.setStatus(BoqItemStatusEnum.ENABLED.getStatus());
        createReqVO.setSort(0);
        createReqVO.setRemark("甲供入库自动创建");
        Long id = createBoqItem(createReqVO);
        return boqItemMapper.selectById(id);
    }

    private ErpBoqItemDO validateMaterialItem(Long id) {
        ErpBoqItemDO item = validateBoqItemExists(id);
        if (!BoqItemTypeEnum.isMaterial(item.getItemType())) {
            throw exception(BOQ_ITEM_MATERIAL_ITEM_ONLY, id, item.getItemType());
        }
        return item;
    }

    /**
     * 材料清单固定字段：parent_id=0、quantity=0、unit_price=0、stock_unit=unit；
     * 显式传入非固定值时拒绝，防止借材料清单入口篡改 WORK 字段。
     */
    private static void validateMaterialItemFixedFields(MaterialItemSaveReqVO reqVO) {
        boolean fixedParent = reqVO.getParentId() == null || reqVO.getParentId() == ROOT_PARENT_ID;
        boolean fixedQuantity = reqVO.getQuantity() == null || reqVO.getQuantity().signum() == 0;
        boolean fixedUnitPrice = reqVO.getUnitPrice() == null || reqVO.getUnitPrice().signum() == 0;
        String unit = reqVO.getUnit() != null ? reqVO.getUnit().trim() : null;
        boolean fixedStockUnit = StrUtil.isBlank(reqVO.getStockUnit())
                || Objects.equals(reqVO.getStockUnit().trim(), unit);
        if (!fixedParent || !fixedQuantity || !fixedUnitPrice || !fixedStockUnit) {
            throw exception(BOQ_ITEM_MATERIAL_ITEM_CREATE_LOCKED);
        }
    }

    private static BoqItemSaveReqVO buildMaterialItemSaveReqVO(MaterialItemSaveReqVO reqVO) {
        BoqItemSaveReqVO target = BeanUtils.toBean(reqVO, BoqItemSaveReqVO.class);
        target.setItemType(BoqItemTypeEnum.MATERIAL.getType());
        target.setContractId(normalizeContractId(reqVO.getContractId()));
        target.setParentId(ROOT_PARENT_ID);
        target.setStockUnit(reqVO.getUnit());
        target.setQuantity(zero());
        target.setUnitPrice(zero());
        return target;
    }

    @Override
    public List<ErpBoqItemDO> getBoqItemList(Collection<Long> ids) {
        return ids == null || ids.isEmpty() ? List.of() : boqItemMapper.selectByIds(ids);
    }

    @Override
    public List<ErpBoqItemDO> getBoqItemListForUpdate(Collection<Long> ids) {
        return boqItemMapper.selectListByIdsForUpdate(ids);
    }

    private void validateBoqItemFields(BoqItemSaveReqVO reqVO, String itemType, Long contractId) {
        // 1. 类型
        if (!BoqItemTypeEnum.isValid(itemType)) {
            throw exception(BOQ_ITEM_TYPE_INVALID, itemType);
        }
        // 2. 状态
        if (reqVO.getStatus() != null && !BoqItemStatusEnum.isValid(reqVO.getStatus())) {
            throw exception(BOQ_ITEM_STATUS_INVALID, reqVO.getStatus());
        }
        // 2.1 分类：允许不传（老调用默认 OTHER），传了就必须合法
        if (reqVO.getCategory() != null && !reqVO.getCategory().isBlank()
                && !BoqCategoryEnum.isValid(reqVO.getCategory().trim())) {
            throw exception(BOQ_ITEM_CATEGORY_INVALID, reqVO.getCategory());
        }
        // 3. 数量、单价非负
        if (reqVO.getQuantity() == null || reqVO.getQuantity().signum() < 0
                || reqVO.getUnitPrice() == null || reqVO.getUnitPrice().signum() < 0) {
            throw exception(BOQ_ITEM_AMOUNT_INVALID);
        }
        // 4. 类型专属校验
        if (BoqItemTypeEnum.isWork(itemType)) {
            if (contractId == null || contractId <= 0) {
                throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
            }
        } else {
            if (reqVO.getUnit() == null || reqVO.getUnit().isBlank()) {
                throw exception(BOQ_ITEM_STOCK_UNIT_REQUIRED, reqVO.getItemCode());
            }
            if (reqVO.getStockUnit() != null && !reqVO.getStockUnit().isBlank()
                    && !Objects.equals(reqVO.getStockUnit().trim(), reqVO.getUnit().trim())) {
                throw exception(BOQ_ITEM_STOCK_UNIT_MISMATCH, reqVO.getItemCode(),
                        reqVO.getStockUnit(), reqVO.getUnit());
            }
            if (normalizeParentId(reqVO.getParentId()) != ROOT_PARENT_ID) {
                throw exception(BOQ_ITEM_PARENT_INVALID, reqVO.getParentId());
            }
        }
    }

    private void validateContractForBoq(Long contractId, Long projectId, String itemType) {
        // 项目级材料项允许 contract_id=0
        if (BoqItemTypeEnum.isMaterial(itemType) && Objects.equals(contractId, 0L)) {
            return;
        }
        ErpContractDO contract = contractMapper.selectById(contractId);
        boolean valid = contract != null
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()))
                && Objects.equals(contract.getProjectId(), projectId);
        if (!valid) {
            throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
        }
    }

    private void validateParent(Long contractId, Long parentIdRaw, Long selfId, Integer effectiveStatus,
                                String itemType) {
        if (BoqItemTypeEnum.isMaterial(itemType)) {
            if (normalizeParentId(parentIdRaw) != ROOT_PARENT_ID) {
                throw exception(BOQ_ITEM_PARENT_INVALID, parentIdRaw);
            }
            return;
        }
        long parentId = normalizeParentId(parentIdRaw);
        if (parentId == ROOT_PARENT_ID) {
            return;
        }
        // 不能以自身作为父项
        if (selfId != null && parentId == selfId) {
            throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
        }
        // 父项必须存在且属于同一合同
        ErpBoqItemDO parent = boqItemMapper.selectById(parentId);
        if (parent == null || !Objects.equals(parent.getContractId(), contractId)) {
            throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
        }
        // 父项已有审定量时不允许挂启用子项，避免已计量叶子变为非叶子
        if (Objects.equals(effectiveStatus, BoqItemStatusEnum.ENABLED.getStatus())
                && nullToZero(parent.getMeasuredQuantity()).signum() > 0) {
            throw exception(BOQ_ITEM_PARENT_MEASURED, parentId);
        }
        // 已发生库存引用的 WORK 父项禁止再挂启用子项，防止叶子退化导致库存/消耗引用失效
        if (Objects.equals(effectiveStatus, BoqItemStatusEnum.ENABLED.getStatus())
                && BoqItemTypeEnum.isWork(parent.getItemType())
                && hasStockReferences(parentId)) {
            throw exception(BOQ_ITEM_STOCK_REFERENCED, parentId);
        }
        // 防止环：沿父链向上，遇到自身即拒绝
        ErpBoqItemDO cursor = parent;
        for (int depth = 0; depth < MAX_PARENT_DEPTH; depth++) {
            Long cursorParentId = cursor.getParentId();
            if (cursorParentId == null || cursorParentId == ROOT_PARENT_ID) {
                break;
            }
            if (selfId != null && cursorParentId.equals(selfId)) {
                throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
            }
            cursor = boqItemMapper.selectById(cursorParentId);
            if (cursor == null) {
                break;
            }
        }
    }

    private void validateItemCodeUnique(Long projectId, Long contractId, String itemCode, Long excludeId) {
        if (boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(projectId, contractId,
                itemCode, excludeId) > 0) {
            throw exception(BOQ_ITEM_ITEM_CODE_EXISTS, contractId, itemCode);
        }
    }

    private void validateMeasuredUpdate(ErpBoqItemDO oldItem, BoqItemSaveReqVO reqVO) {
        BigDecimal measuredQuantity = nullToZero(oldItem.getMeasuredQuantity());
        if (measuredQuantity.signum() <= 0) {
            return;
        }
        boolean changed = !Objects.equals(oldItem.getItemCode(), reqVO.getItemCode())
                || nullToZero(oldItem.getUnitPrice()).compareTo(nullToZero(reqVO.getUnitPrice())) != 0
                || nullToZero(reqVO.getQuantity()).compareTo(measuredQuantity) < 0
                || !Objects.equals(oldItem.getContractId(), normalizeContractId(reqVO.getContractId()))
                || !Objects.equals(oldItem.getProjectId(), reqVO.getProjectId())
                || !Objects.equals(oldItem.getUnit(), reqVO.getUnit())
                || !Objects.equals(normalizeParentId(oldItem.getParentId()), normalizeParentId(reqVO.getParentId()));
        if (changed) {
            throw exception(BOQ_ITEM_UPDATE_FAIL_MEASURED, reqVO.getId());
        }
    }

    /**
     * 已发生库存引用的清单项（MATERIAL/WORK）锁定项目/合同/编码/单位/类型/库存单位，避免批次孤儿。
     */
    private void validateStockItemImmutable(ErpBoqItemDO oldItem, BoqItemSaveReqVO reqVO,
                                            String newItemType, Long newContractId) {
        if (!hasStockReferences(oldItem.getId())) {
            return;
        }
        String oldStockUnit = resolveEffectiveStockUnit(oldItem);
        String newStockUnit = resolveEffectiveStockUnit(newItemType, reqVO.getUnit(),
                reqVO.getStockUnit(), reqVO.getId());
        boolean changed = !Objects.equals(oldItem.getItemType(), newItemType)
                || !Objects.equals(oldItem.getProjectId(), reqVO.getProjectId())
                || !Objects.equals(oldItem.getContractId(), newContractId)
                || !Objects.equals(oldItem.getItemCode(), reqVO.getItemCode())
                || !Objects.equals(oldItem.getUnit(), reqVO.getUnit())
                || !Objects.equals(oldStockUnit, newStockUnit);
        if (changed) {
            throw exception(BOQ_ITEM_STOCK_REFERENCED, reqVO.getId());
        }
    }

    private boolean hasStockReferences(Long boqItemId) {
        return purchaseOrderItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || purchaseInItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || purchaseReturnItemMapper.selectCountByBoqItemId(boqItemId) > 0
                // 甲供入库/退回明细：草稿尚未生成批次/流水，也必须锁定清单项
                || stockInItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || stockOutItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || stockMapper.selectCountByBoqItemId(boqItemId) > 0
                || stockBatchItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || consumptionMapper.selectCountActiveByBoqItemId(boqItemId) > 0
                // 变更签证/返工明细引用：删除清单项会导致来源单无法回显
                || changeOrderItemMapper.selectCountByBoqItemId(boqItemId) > 0
                || reworkItemMapper.selectCountByBoqItemId(boqItemId) > 0;
    }

    private static String normalizeItemType(String itemType) {
        return itemType == null || itemType.isBlank() ? BoqItemTypeEnum.WORK.getType() : itemType.trim();
    }

    /**
     * WORK 固定 CONTRACT；MATERIAL 缺省 OWNER_EXTRA，采购链路显式传 PURCHASE。
     */
    private static String normalizeMaterialSource(String itemType, String materialSource) {
        if (BoqItemTypeEnum.isWork(itemType)) {
            return BoqMaterialSourceEnum.CONTRACT.getSource();
        }
        String source = materialSource == null || materialSource.isBlank()
                ? BoqMaterialSourceEnum.OWNER_EXTRA.getSource() : materialSource.trim();
        if (!BoqMaterialSourceEnum.isValid(source)) {
            throw exception(BOQ_ITEM_MATERIAL_SOURCE_INVALID, materialSource);
        }
        return source;
    }

    private static String nullToEmpty(String value) {
        return value != null ? value : "";
    }

    private static Long normalizeContractId(Long contractId) {
        return contractId != null ? contractId : 0L;
    }

    /**
     * 新增缺省分类 OTHER；更新不传分类时保留原值
     */
    private static String normalizeCategory(String category) {
        return category == null || category.isBlank()
                ? BoqCategoryEnum.OTHER.getCategory() : category.trim();
    }

    private static String resolveCategory(String category, String oldCategory) {
        return category == null || category.isBlank()
                ? normalizeCategory(oldCategory) : category.trim();
    }

    private static String resolveStockUnit(String itemType, String unit, String stockUnit) {
        if (!BoqItemTypeEnum.isMaterial(itemType)) {
            return null;
        }
        String normalizedUnit = unit != null ? unit.trim() : null;
        String normalizedStockUnit = stockUnit != null && !stockUnit.isBlank()
                ? stockUnit.trim() : normalizedUnit;
        if (normalizedUnit == null || normalizedUnit.isBlank() || normalizedStockUnit == null
                || normalizedStockUnit.isBlank()) {
            throw exception(BOQ_ITEM_STOCK_UNIT_REQUIRED, unit);
        }
        if (!Objects.equals(normalizedUnit, normalizedStockUnit)) {
            throw exception(BOQ_ITEM_STOCK_UNIT_MISMATCH, unit, normalizedStockUnit, normalizedUnit);
        }
        return normalizedStockUnit;
    }

    /**
     * 将清单项 DO 列表转换为 VO，并批量填充项目名称、合同名称、剩余数量
     */
    private List<BoqItemRespVO> buildBoqItemRespVOList(List<ErpBoqItemDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpBoqItemDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpBoqItemDO::getContractId)),
                ErpContractDO::getId);
        Map<Long, ErpBoqItemDO> itemMap = convertMap(list, ErpBoqItemDO::getId);
        return BeanUtils.toBean(list, BoqItemRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            vo.setRemainingQuantity(calculateRemaining(itemMap.get(vo.getId())));
        });
    }

    private static BigDecimal calculateRemaining(ErpBoqItemDO item) {
        if (item == null) {
            return zero();
        }
        return normalize(nullToZero(item.getQuantity()).subtract(nullToZero(item.getMeasuredQuantity())));
    }

    private static BigDecimal calculateAmount(BigDecimal quantity, BigDecimal unitPrice) {
        return normalize(nullToZero(quantity).multiply(nullToZero(unitPrice)));
    }

    private static BigDecimal normalize(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static Long normalizeParentId(Long parentId) {
        return parentId != null ? parentId : ROOT_PARENT_ID;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
