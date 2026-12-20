package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingCategoryCountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFacetRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFilterOptionsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngDailyMeasureItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpPricingItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementWorkCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PricingCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PricingScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PricingSpecModeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpContractService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.BOQ_ITEM_OVER_MEASURE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CATEGORY_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CONTRACT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CUSTOM_FIELDS_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_DISABLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_IN_USE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_NOT_BELONG_CONTRACT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_PRICE_OR_QTY_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_SCOPE_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_SPEC_MODE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_STANDARD_FIELDS_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_STANDARD_SPEC_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_STATUS_INVALID;

/**
 * erp 统一口径计价清单 Service 实现类（PricingCatalog 单源端口）
 */
@Service
@Validated
public class ErpPricingItemServiceImpl implements ErpPricingItemService {

    private static final int AMOUNT_SCALE = 6;
    private static final Pattern NUMBER_PREFIX_PATTERN = Pattern.compile("^(\\d+)");
    private static final Pattern PURE_DIGITS_PATTERN = Pattern.compile("^\\d+$");
    private static final Pattern DN_SUFFIX_PATTERN = Pattern.compile("^(.+?)mm$", Pattern.CASE_INSENSITIVE);

    @Resource
    private ErpPricingItemMapper pricingItemMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpEngDailyMeasureItemMapper dailyMeasureItemMapper;
    @Resource
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Resource
    private ErpEngReworkItemMapper reworkItemMapper;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;
    @Resource
    private ErpStockOutItemMapper stockOutItemMapper;
    @Resource
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpContractService contractService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPricingItem(PricingItemSaveReqVO createReqVO) {
        PricingCategoryEnum categoryEnum = validateCategory(createReqVO.getCategory());
        String specMode = resolveSpecMode(createReqVO.getSpecMode(), categoryEnum);
        String scopeType = resolveScopeType(createReqVO.getScopeType(), PricingScopeTypeEnum.CONTRACT_OUT.getScopeType());
        Long projectId = createReqVO.getProjectId();
        Long contractId = createReqVO.getContractId();
        validateProjectContract(projectId, contractId, false);

        if (createReqVO.getUnitPrice() == null) {
            throw exception(PRICING_ITEM_PRICE_OR_QTY_INVALID);
        }
        BigDecimal unitPrice = normalizeAmount(createReqVO.getUnitPrice());
        BigDecimal quantity = normalizeAmount(createReqVO.getQuantity());
        if (unitPrice.signum() < 0 || quantity.signum() < 0) {
            throw exception(PRICING_ITEM_PRICE_OR_QTY_INVALID);
        }
        Integer status = createReqVO.getStatus() != null
                ? createReqVO.getStatus() : CommonStatusEnum.ENABLE.getStatus();
        validateStatus(status);

        String name = StrUtil.trimToEmpty(createReqVO.getName());
        String material = StrUtil.trimToEmpty(createReqVO.getMaterial());
        String materialGrade = normalizeMaterialGrade(createReqVO.getMaterialGrade());
        String connMethod = StrUtil.trimToEmpty(createReqVO.getConnMethod());
        String dn = normalizeDn(createReqVO.getDn());
        String unit = StrUtil.trimToEmpty(createReqVO.getUnit());

        String description;
        if (PricingSpecModeEnum.STANDARD.getSpecMode().equals(specMode)) {
            validateStandardRequiredFields(name, material, materialGrade, connMethod, dn, unit);
            validateStandardSpecUnique(contractId, categoryEnum.getCategory(),
                    name, material, materialGrade, connMethod, dn, null);
            String rawDesc = StrUtil.trimToNull(createReqVO.getDescription());
            description = rawDesc != null ? rawDesc
                    : buildStandardDescription(categoryEnum.getCategory(), name, material, materialGrade, connMethod, dn);
        } else {
            String rawDesc = StrUtil.trimToEmpty(createReqVO.getDescription());
            validateCustomRequiredFields(name, rawDesc, unit);
            description = rawDesc;
        }

        String code = StrUtil.trimToNull(createReqVO.getCode());
        if (code == null) {
            code = noRedisDAO.generate(ErpNoRedisDAO.PRICING_ITEM_NO_PREFIX);
        }
        validateScopeCodeUnique(contractId, scopeType, code, description, null);

        ErpPricingItemDO entity = ErpPricingItemDO.builder()
                .projectId(projectId)
                .contractId(contractId)
                .scopeType(scopeType)
                .specMode(specMode)
                .boqItemId(null)
                .legacyQuotaId(null)
                .code(code)
                .category(categoryEnum.getCategory())
                .name(name)
                .material(material)
                .materialGrade(materialGrade)
                .connMethod(connMethod)
                .dn(dn)
                .description(description)
                .unit(unit)
                .quantity(quantity)
                .unitPrice(unitPrice)
                .amount(normalizeAmount(quantity.multiply(unitPrice)))
                .ext1("")
                .ext2("")
                .sort(createReqVO.getSort() != null ? createReqVO.getSort() : 0)
                .status(status)
                .remark(StrUtil.trimToEmpty(createReqVO.getRemark()))
                .build();
        pricingItemMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePricingItem(PricingItemSaveReqVO updateReqVO) {
        ErpPricingItemDO existing = validatePricingItemExists(updateReqVO.getId());
        PricingCategoryEnum categoryEnum = validateCategory(updateReqVO.getCategory());
        String specMode = resolveSpecMode(updateReqVO.getSpecMode(), categoryEnum);
        String scopeType = resolveScopeType(updateReqVO.getScopeType(), existing.getScopeType());
        Integer status = updateReqVO.getStatus() != null ? updateReqVO.getStatus() : existing.getStatus();
        validateStatus(status);

        String name = StrUtil.trimToEmpty(updateReqVO.getName());
        String material = StrUtil.trimToEmpty(updateReqVO.getMaterial());
        String materialGrade = normalizeMaterialGrade(updateReqVO.getMaterialGrade());
        String connMethod = StrUtil.trimToEmpty(updateReqVO.getConnMethod());
        String dn = normalizeDn(updateReqVO.getDn());

        // 统一按是否已被业务引用判定可修改范围（不再对 CONTRACT_IN 做特殊永久锁死）
        if (isLocked(existing)) {
            validateLockedCommercialFieldsUnchanged(existing, scopeType, updateReqVO);
            if (PricingSpecModeEnum.STANDARD.getSpecMode().equals(specMode)
                    && StrUtil.isNotBlank(name)
                    && StrUtil.isNotBlank(material)
                    && StrUtil.isNotBlank(materialGrade)
                    && StrUtil.isNotBlank(connMethod)
                    && StrUtil.isNotBlank(dn)) {
                validateStandardSpecUnique(existing.getContractId(), categoryEnum.getCategory(),
                        name, material, materialGrade, connMethod, dn, existing.getId());
            }
            String description = resolveDescription(updateReqVO.getDescription(), name);
            validateScopeCodeUnique(existing.getContractId(), existing.getScopeType(),
                    existing.getCode(), description, existing.getId());
            ErpPricingItemDO updateObj = ErpPricingItemDO.builder()
                    .id(existing.getId())
                    .category(categoryEnum.getCategory())
                    .specMode(specMode)
                    .name(name)
                    .material(material)
                    .materialGrade(materialGrade)
                    .connMethod(connMethod)
                    .dn(dn)
                    .description(description)
                    .sort(updateReqVO.getSort() != null ? updateReqVO.getSort() : existing.getSort())
                    .status(status)
                    .remark(updateReqVO.getRemark() != null
                            ? StrUtil.trimToEmpty(updateReqVO.getRemark()) : existing.getRemark())
                    .build();
            pricingItemMapper.updateById(updateObj);
            return;
        }

        // 未被引用项：CONTRACT_IN / CONTRACT_OUT 均允许全字段修改
        Long oldProjectId = existing.getProjectId() != null ? existing.getProjectId() : 0L;
        Long oldContractId = existing.getContractId() != null ? existing.getContractId() : 0L;
        Long projectId = updateReqVO.getProjectId() != null ? updateReqVO.getProjectId() : oldProjectId;
        Long contractId = updateReqVO.getContractId() != null ? updateReqVO.getContractId() : oldContractId;
        boolean allowLegacyZero = oldContractId == 0 && projectId == 0 && contractId == 0;
        if (!allowLegacyZero) {
            validateProjectContract(projectId, contractId, false);
        }

        String unit = updateReqVO.getUnit() != null
                ? StrUtil.trimToEmpty(updateReqVO.getUnit()) : StrUtil.trimToEmpty(existing.getUnit());
        String description;
        if (PricingSpecModeEnum.STANDARD.getSpecMode().equals(specMode)) {
            validateStandardRequiredFields(name, material, materialGrade, connMethod, dn, unit);
            validateStandardSpecUnique(contractId, categoryEnum.getCategory(),
                    name, material, materialGrade, connMethod, dn, existing.getId());
            String rawDesc = StrUtil.trimToNull(updateReqVO.getDescription());
            description = rawDesc != null ? rawDesc
                    : buildStandardDescription(categoryEnum.getCategory(), name, material, materialGrade, connMethod, dn);
        } else {
            String rawDesc = StrUtil.trimToEmpty(updateReqVO.getDescription());
            validateCustomRequiredFields(name, rawDesc, unit);
            description = rawDesc;
        }

        String code = StrUtil.trimToNull(updateReqVO.getCode());
        if (code == null) {
            code = existing.getCode();
        }
        validateScopeCodeUnique(contractId, scopeType, code, description, existing.getId());

        BigDecimal unitPrice = updateReqVO.getUnitPrice() != null
                ? normalizeAmount(updateReqVO.getUnitPrice()) : nullToZero(existing.getUnitPrice());
        BigDecimal quantity = updateReqVO.getQuantity() != null
                ? normalizeAmount(updateReqVO.getQuantity()) : nullToZero(existing.getQuantity());
        if (unitPrice.signum() < 0 || quantity.signum() < 0) {
            throw exception(PRICING_ITEM_PRICE_OR_QTY_INVALID);
        }

        ErpPricingItemDO updateObj = ErpPricingItemDO.builder()
                .id(existing.getId())
                .projectId(projectId)
                .contractId(contractId)
                .scopeType(scopeType)
                .category(categoryEnum.getCategory())
                .specMode(specMode)
                .code(code)
                .name(name)
                .material(material)
                .materialGrade(materialGrade)
                .connMethod(connMethod)
                .dn(dn)
                .description(description)
                .unit(unit)
                .quantity(quantity)
                .unitPrice(unitPrice)
                .amount(normalizeAmount(quantity.multiply(unitPrice)))
                .sort(updateReqVO.getSort() != null ? updateReqVO.getSort() : existing.getSort())
                .status(status)
                .remark(updateReqVO.getRemark() != null
                        ? StrUtil.trimToEmpty(updateReqVO.getRemark()) : existing.getRemark())
                .build();
        pricingItemMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePricingItem(Long id) {
        ErpPricingItemDO existing = validatePricingItemExists(id);
        if (isLocked(existing)) {
            throw exception(PRICING_ITEM_IN_USE, id);
        }
        pricingItemMapper.deleteById(id);
    }

    @Override
    public PricingItemRespVO getPricingItem(Long id) {
        ErpPricingItemDO entity = validatePricingItemExists(id);
        return buildRespVOList(Collections.singletonList(entity)).get(0);
    }

    @Override
    public PageResult<PricingItemRespVO> getPricingItemPage(PricingItemPageReqVO pageReqVO) {
        PageResult<ErpPricingItemDO> pageResult = pricingItemMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<PricingItemSimpleRespVO> getPricingItemSimpleList(Long projectId, Long contractId,
                                                                  String scopeType, String category, String keyword) {
        List<ErpPricingItemDO> list = pricingItemMapper.selectSimpleList(
                projectId, contractId, scopeType, category, keyword);
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, String> scopeTypeMap = convertMap(list, ErpPricingItemDO::getId, ErpPricingItemDO::getScopeType);
        Map<Long, PricingMeasuredSummary> summaryMap = getMeasuredSummaryMap(scopeTypeMap.keySet(), scopeTypeMap);
        return BeanUtils.toBean(list, PricingItemSimpleRespVO.class, vo -> {
            PricingMeasuredSummary summary = summaryMap.getOrDefault(vo.getId(), PricingMeasuredSummary.ZERO);
            BigDecimal measuredQty = normalizeAmount(summary.measuredQuantity());
            vo.setMeasuredQuantity(measuredQty);
            if (PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(vo.getScopeType())) {
                BigDecimal remaining = nullToZero(vo.getQuantity()).subtract(measuredQty);
                vo.setRemainingQuantity(remaining.signum() > 0 ? remaining : BigDecimal.ZERO);
            }
        });
    }

    @Override
    public PricingFilterOptionsRespVO getFilterOptions(PricingItemPageReqVO reqVO) {
        List<ErpPricingItemDO> list = pricingItemMapper.selectListForFilterOptions(
                reqVO.getProjectId(), reqVO.getContractId(),
                reqVO.getScopeType(), reqVO.getSpecMode(), reqVO.getCategory());
        Set<String> names = new LinkedHashSet<>();
        Set<String> materials = new LinkedHashSet<>();
        Set<String> grades = new LinkedHashSet<>();
        Set<String> conns = new LinkedHashSet<>();
        Set<String> dns = new LinkedHashSet<>();
        for (ErpPricingItemDO item : list) {
            addNonBlank(names, item.getName());
            addNonBlank(materials, item.getMaterial());
            addNonBlank(grades, item.getMaterialGrade());
            addNonBlank(conns, item.getConnMethod());
            addNonBlank(dns, item.getDn());
        }
        return PricingFilterOptionsRespVO.builder()
                .names(names.stream().sorted().collect(Collectors.toList()))
                .materials(materials.stream().sorted().collect(Collectors.toList()))
                .materialGrades(grades.stream().sorted().collect(Collectors.toList()))
                .connMethods(conns.stream().sorted().collect(Collectors.toList()))
                .dns(dns.stream().sorted(dnComparator()).collect(Collectors.toList()))
                .build();
    }

    private record CategoryCountKey(Long projectId, Long contractId, String category) {
    }

    private record FacetKey(
            String scopeType,
            String specMode,
            String category,
            String name,
            String material,
            String materialGrade,
            String connMethod,
            String dn
    ) {
    }

    @Override
    public List<PricingCategoryCountRespVO> getCategoryCounts() {
        List<ErpPricingItemDO> rows = pricingItemMapper.selectListForCategoryCounts();
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyList();
        }
        Map<CategoryCountKey, Long> counts = new LinkedHashMap<>();
        for (ErpPricingItemDO row : rows) {
            CategoryCountKey key = new CategoryCountKey(
                    row.getProjectId() != null ? row.getProjectId() : 0L,
                    row.getContractId() != null ? row.getContractId() : 0L,
                    StrUtil.blankToDefault(row.getCategory(), PricingCategoryEnum.OTHER.getCategory()));
            counts.merge(key, 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> PricingCategoryCountRespVO.builder()
                        .projectId(entry.getKey().projectId())
                        .contractId(entry.getKey().contractId())
                        .category(entry.getKey().category())
                        .count(entry.getValue())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    public List<PricingFacetRespVO> getFacets(Long projectId, Long contractId) {
        List<ErpPricingItemDO> rows = pricingItemMapper.selectListForFacets(projectId, contractId);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyList();
        }
        Map<FacetKey, Long> counts = new LinkedHashMap<>();
        Map<FacetKey, String> sampleCodes = new LinkedHashMap<>();
        for (ErpPricingItemDO row : rows) {
            FacetKey key = new FacetKey(
                    StrUtil.trimToEmpty(row.getScopeType()),
                    StrUtil.trimToEmpty(row.getSpecMode()),
                    StrUtil.trimToEmpty(row.getCategory()),
                    StrUtil.trimToEmpty(row.getName()),
                    StrUtil.trimToEmpty(row.getMaterial()),
                    StrUtil.trimToEmpty(row.getMaterialGrade()),
                    StrUtil.trimToEmpty(row.getConnMethod()),
                    StrUtil.trimToEmpty(row.getDn()));
            counts.merge(key, 1L, Long::sum);
            if (StrUtil.isNotBlank(row.getCode())) {
                sampleCodes.putIfAbsent(key, StrUtil.trimToEmpty(row.getCode()));
            }
        }
        return counts.entrySet().stream()
                .map(entry -> PricingFacetRespVO.builder()
                        .scopeType(entry.getKey().scopeType())
                        .specMode(entry.getKey().specMode())
                        .category(entry.getKey().category())
                        .name(entry.getKey().name())
                        .material(entry.getKey().material())
                        .materialGrade(entry.getKey().materialGrade())
                        .connMethod(entry.getKey().connMethod())
                        .dn(entry.getKey().dn())
                        .sampleCode(sampleCodes.getOrDefault(entry.getKey(), ""))
                        .count(entry.getValue())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    public ErpPricingItemDO validatePricingItemUsable(Long id, Long projectId, Long contractId) {
        ErpPricingItemDO item = validatePricingItemExists(id);
        if (!CommonStatusEnum.isEnable(item.getStatus())) {
            throw exception(PRICING_ITEM_DISABLED, id);
        }
        validateBelongsToProjectContract(item, projectId, contractId);
        return item;
    }

    @Override
    public ResolvedPricingItem resolveForDocument(Long pricingItemId, Long projectId, Long contractId) {
        ErpPricingItemDO item = validatePricingItemUsable(pricingItemId, projectId, contractId);
        boolean contractIn = PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(item.getScopeType());
        String legacyPricingSource = contractIn
                ? MeasurementPricingSourceEnum.BOQ.getSource()
                : MeasurementPricingSourceEnum.QUOTA.getSource();
        return new ResolvedPricingItem(item, contractIn, legacyPricingSource,
                ErpPricingItemService.buildSnapshotSpec(item));
    }

    @Override
    public Map<Long, ErpPricingItemDO> getPricingItemMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(pricingItemMapper.selectBatchIds(ids), ErpPricingItemDO::getId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<Long, ErpPricingItemDO> lockAndValidateForMeasurementApproval(
            Long projectId, Long contractId, Map<Long, BigDecimal> newInstallQuantitiesByPricingItemId) {
        if (newInstallQuantitiesByPricingItemId == null || newInstallQuantitiesByPricingItemId.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> sortedIds = new TreeSet<>();
        for (Long id : newInstallQuantitiesByPricingItemId.keySet()) {
            if (id != null) {
                sortedIds.add(id);
            }
        }
        if (sortedIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // DB-1：按 pricing_item_id 升序加 FOR UPDATE 行锁，串行化并发审批与反审
        Map<Long, ErpPricingItemDO> lockedMap = convertMap(
                pricingItemMapper.selectListByIdsForUpdate(sortedIds), ErpPricingItemDO::getId);
        Set<Long> contractInIds = new LinkedHashSet<>();
        for (Long id : sortedIds) {
            ErpPricingItemDO item = lockedMap.get(id);
            if (item == null) {
                throw exception(PRICING_ITEM_NOT_EXISTS);
            }
            validateBelongsToProjectContract(item, projectId, contractId);
            if (PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(item.getScopeType())) {
                contractInIds.add(id);
            }
        }
        if (!contractInIds.isEmpty()) {
            Map<Long, BigDecimal> existingApprovedMap = new HashMap<>();
            List<ErpFinMeasurementItemMapper.PricingMeasuredStatRow> rows =
                    measurementItemMapper.selectApprovedNewInstallQtyByPricingItemIds(contractInIds);
            if (CollUtil.isNotEmpty(rows)) {
                for (ErpFinMeasurementItemMapper.PricingMeasuredStatRow row : rows) {
                    if (row.getPricingItemId() != null) {
                        existingApprovedMap.merge(row.getPricingItemId(),
                                nullToZero(row.getMeasuredQuantity()), BigDecimal::add);
                    }
                }
            }
            for (Long id : contractInIds) {
                ErpPricingItemDO item = lockedMap.get(id);
                BigDecimal currentDelta = normalizeAmount(newInstallQuantitiesByPricingItemId.get(id));
                BigDecimal existingQty = normalizeAmount(existingApprovedMap.get(id));
                BigDecimal cumulative = normalizeAmount(existingQty.add(currentDelta));
                if (cumulative.compareTo(normalizeAmount(item.getQuantity())) > 0) {
                    throw exception(BOQ_ITEM_OVER_MEASURE, id);
                }
            }
        }
        return lockedMap;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockPricingItemsInOrder(Collection<Long> pricingItemIds) {
        if (CollUtil.isEmpty(pricingItemIds)) {
            return;
        }
        Set<Long> sortedIds = new TreeSet<>();
        for (Long id : pricingItemIds) {
            if (id != null) {
                sortedIds.add(id);
            }
        }
        if (!sortedIds.isEmpty()) {
            pricingItemMapper.selectListByIdsForUpdate(sortedIds);
        }
    }

    @Override
    public Map<Long, PricingMeasuredSummary> getMeasuredSummaryMap(
            Collection<Long> pricingItemIds, Map<Long, String> scopeTypeMap) {
        if (CollUtil.isEmpty(pricingItemIds)) {
            return Collections.emptyMap();
        }
        Set<Long> uniqueIds = pricingItemIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ErpFinMeasurementItemMapper.PricingMeasuredStatRow> rows =
                measurementItemMapper.selectApprovedMeasuredStatsByPricingItemIds(uniqueIds);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyMap();
        }
        Map<Long, BigDecimal[]> totals = new HashMap<>();
        for (ErpFinMeasurementItemMapper.PricingMeasuredStatRow row : rows) {
            Long id = row.getPricingItemId();
            if (id == null) {
                continue;
            }
            String scopeType = scopeTypeMap != null ? scopeTypeMap.get(id) : null;
            boolean contractIn = PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(scopeType);
            String category = row.getWorkCategory();
            // 口径：CONTRACT_IN 仅累计 NEW_INSTALL；CONTRACT_OUT 累计 NEW_INSTALL + DEMOLITION
            if (contractIn) {
                if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)) {
                    continue;
                }
            } else {
                if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)
                        && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(category)) {
                    continue;
                }
            }
            BigDecimal[] acc = totals.computeIfAbsent(id, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            acc[0] = acc[0].add(nullToZero(row.getMeasuredQuantity()));
            acc[1] = acc[1].add(nullToZero(row.getMeasuredAmount()));
        }
        Map<Long, PricingMeasuredSummary> result = new HashMap<>(totals.size());
        totals.forEach((id, acc) -> result.put(id, new PricingMeasuredSummary(
                normalizeAmount(acc[0]), normalizeAmount(acc[1]))));
        return result;
    }

    // ========== 内部校验与构建 ==========

    private ErpPricingItemDO validatePricingItemExists(Long id) {
        if (id == null) {
            throw exception(PRICING_ITEM_NOT_EXISTS);
        }
        ErpPricingItemDO item = pricingItemMapper.selectById(id);
        if (item == null) {
            throw exception(PRICING_ITEM_NOT_EXISTS);
        }
        return item;
    }

    private void validateBelongsToProjectContract(ErpPricingItemDO item, Long projectId, Long contractId) {
        Long id = item.getId();
        if (projectId != null && item.getProjectId() != null
                && !Objects.equals(item.getProjectId(), 0L)
                && !Objects.equals(item.getProjectId(), projectId)) {
            throw exception(PRICING_ITEM_NOT_BELONG_CONTRACT, id);
        }
        if (item.getContractId() != null && item.getContractId() != 0) {
            if (contractId == null) {
                if (!Objects.equals(item.getProjectId(), 0L)
                        && !Objects.equals(item.getProjectId(), projectId)) {
                    throw exception(PRICING_ITEM_NOT_BELONG_CONTRACT, id);
                }
            } else if (!Objects.equals(item.getProjectId(), projectId)
                    || !Objects.equals(item.getContractId(), contractId)) {
                throw exception(PRICING_ITEM_NOT_BELONG_CONTRACT, id);
            }
        }
    }

    private static PricingCategoryEnum validateCategory(String category) {
        PricingCategoryEnum categoryEnum = PricingCategoryEnum.of(category);
        if (categoryEnum == null) {
            throw exception(PRICING_ITEM_CATEGORY_INVALID, category);
        }
        return categoryEnum;
    }

    private static String resolveSpecMode(String specMode, PricingCategoryEnum categoryEnum) {
        String trimmed = StrUtil.trimToNull(specMode);
        if (trimmed == null) {
            return categoryEnum.getDefaultSpecMode().getSpecMode();
        }
        if (!PricingSpecModeEnum.isValid(trimmed)) {
            throw exception(PRICING_ITEM_SPEC_MODE_INVALID, specMode);
        }
        return trimmed;
    }

    private static String resolveScopeType(String scopeType, String defaultScopeType) {
        String trimmed = StrUtil.trimToNull(scopeType);
        if (trimmed == null) {
            return defaultScopeType;
        }
        if (!PricingScopeTypeEnum.isValid(trimmed)) {
            throw exception(PRICING_ITEM_SCOPE_TYPE_INVALID, scopeType);
        }
        return trimmed;
    }

    private static void validateStatus(Integer status) {
        if (!CommonStatusEnum.isEnable(status) && !CommonStatusEnum.isDisable(status)) {
            throw exception(PRICING_ITEM_STATUS_INVALID, status);
        }
    }

    private static void validateLockedCommercialFieldsUnchanged(ErpPricingItemDO existing,
                                                                String requestedScopeType,
                                                                PricingItemSaveReqVO req) {
        if (req.getProjectId() != null && !Objects.equals(req.getProjectId(), existing.getProjectId())) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        if (req.getContractId() != null && !Objects.equals(req.getContractId(), existing.getContractId())) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        if (!Objects.equals(requestedScopeType, existing.getScopeType())) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        String reqCode = StrUtil.trimToNull(req.getCode());
        if (reqCode != null && !Objects.equals(reqCode, existing.getCode())) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        if (req.getUnit() != null && !Objects.equals(StrUtil.trimToEmpty(req.getUnit()),
                StrUtil.trimToEmpty(existing.getUnit()))) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        if (req.getQuantity() != null
                && normalizeAmount(req.getQuantity()).compareTo(normalizeAmount(existing.getQuantity())) != 0) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
        if (req.getUnitPrice() != null
                && normalizeAmount(req.getUnitPrice()).compareTo(normalizeAmount(existing.getUnitPrice())) != 0) {
            throw exception(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS, existing.getId());
        }
    }

    private void validateScopeCodeUnique(Long contractId, String scopeType, String code,
                                         String description, Long excludeId) {
        ErpPricingItemDO existing = pricingItemMapper.selectByScopeCodeDesc(
                contractId, scopeType, code, description);
        if (existing != null && !Objects.equals(existing.getId(), excludeId)) {
            throw exception(PRICING_ITEM_CODE_DUPLICATE, code, description);
        }
    }

    private void validateStandardRequiredFields(String name, String material, String materialGrade,
                                                String connMethod, String dn, String unit) {
        if (StrUtil.isBlank(name) || StrUtil.isBlank(material) || StrUtil.isBlank(materialGrade)
                || StrUtil.isBlank(connMethod) || StrUtil.isBlank(dn) || StrUtil.isBlank(unit)) {
            throw exception(PRICING_ITEM_STANDARD_FIELDS_REQUIRED);
        }
    }

    private void validateCustomRequiredFields(String name, String description, String unit) {
        if (StrUtil.isBlank(name) || StrUtil.isBlank(description) || StrUtil.isBlank(unit)) {
            throw exception(PRICING_ITEM_CUSTOM_FIELDS_REQUIRED);
        }
    }

    private void validateStandardSpecUnique(Long contractId, String category, String name, String material,
                                            String materialGrade, String connMethod, String dn, Long excludeId) {
        List<ErpPricingItemDO> matches = pricingItemMapper.selectListByContractStandardSpec(
                contractId, category, name, material, materialGrade, connMethod, dn);
        if (CollUtil.isEmpty(matches)) {
            return;
        }
        for (ErpPricingItemDO match : matches) {
            if (!Objects.equals(match.getId(), excludeId)) {
                throw exception(PRICING_ITEM_STANDARD_SPEC_DUPLICATE,
                        StrUtil.blankToDefault(match.getCode(), String.valueOf(match.getId())),
                        PricingScopeTypeEnum.resolveName(match.getScopeType()));
            }
        }
    }

    private static String normalizeMaterialGrade(String raw) {
        return StrUtil.trimToEmpty(raw).toUpperCase(Locale.ROOT);
    }

    private static String normalizeDn(String raw) {
        String compact = StrUtil.trimToEmpty(raw).replaceAll("\\s+", "");
        if (compact.isEmpty()) {
            return "";
        }
        if (PURE_DIGITS_PATTERN.matcher(compact).matches()) {
            return compact + "mm";
        }
        Matcher matcher = DN_SUFFIX_PATTERN.matcher(compact);
        if (matcher.matches()) {
            return matcher.group(1) + "mm";
        }
        return compact;
    }

    private static String buildStandardDescription(String category, String name, String material,
                                                   String materialGrade, String connMethod, String dn) {
        String categoryName = PricingCategoryEnum.resolveName(category);
        String materialPart = StrUtil.isBlank(materialGrade) || Objects.equals(materialGrade, material)
                ? material
                : material + "(" + materialGrade + ")";
        return java.util.stream.Stream.of(name, categoryName, materialPart, connMethod, dn)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.joining("-"));
    }

    private void validateProjectContract(Long projectId, Long contractId, boolean allowLegacyZero) {
        if (allowLegacyZero && (contractId == null || contractId == 0)) {
            return;
        }
        if (projectId == null || projectId <= 0 || contractId == null || contractId <= 0) {
            throw exception(PRICING_ITEM_CONTRACT_REQUIRED);
        }
        projectService.validateProjectExists(projectId);
        ErpContractDO contract = contractService.validateContractExists(contractId);
        if (!Objects.equals(contract.getProjectId(), projectId)
                || (!ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                && !ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()))
                || !ContractStatusEnum.EFFECTIVE.getStatus().equals(contract.getStatus())) {
            throw exception(PRICING_ITEM_CONTRACT_REQUIRED);
        }
    }

    private boolean isLocked(ErpPricingItemDO item) {
        Long id = item.getId();
        if (isPositive(measurementItemMapper.selectCountActiveByPricingItemId(id))
                || (dailyMeasureItemMapper != null
                && isPositive(dailyMeasureItemMapper.selectCountActiveByPricingItemId(id)))
                || isPositive(changeOrderItemMapper.selectCountActiveByPricingItemId(id))
                || isPositive(reworkItemMapper.selectCountActiveByPricingItemId(id))) {
            return true;
        }
        return (stockInItemMapper != null && isPositive(stockInItemMapper.selectCountByPricingItemId(id)))
                || (stockOutItemMapper != null && isPositive(stockOutItemMapper.selectCountByPricingItemId(id)))
                || (stockMapper != null && isPositive(stockMapper.selectCountByItemKey(
                        ErpStockItemSourceEnum.PRICING.getSource(), id)))
                || (consumptionMapper != null && isPositive(consumptionMapper.selectCountActiveByItemKey(
                        ErpStockItemSourceEnum.PRICING.getSource(), id)));
    }

    private List<PricingItemRespVO> buildRespVOList(List<ErpPricingItemDO> entities) {
        List<PricingItemRespVO> list = BeanUtils.toBean(entities, PricingItemRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Map<Long, String> scopeTypeMap = convertMap(entities, ErpPricingItemDO::getId, ErpPricingItemDO::getScopeType);
        Map<Long, PricingMeasuredSummary> summaryMap = getMeasuredSummaryMap(scopeTypeMap.keySet(), scopeTypeMap);
        Set<Long> projectIds = list.stream().map(PricingItemRespVO::getProjectId)
                .filter(id -> id != null && id > 0).collect(Collectors.toSet());
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Set<Long> contractIds = list.stream().map(PricingItemRespVO::getContractId)
                .filter(id -> id != null && id > 0).collect(Collectors.toSet());
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? Collections.emptyMap()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);

        list.forEach(vo -> {
            vo.setScopeTypeName(PricingScopeTypeEnum.resolveName(vo.getScopeType()));
            vo.setSpecModeName(PricingSpecModeEnum.resolveName(vo.getSpecMode()));
            vo.setCategoryName(PricingCategoryEnum.resolveName(vo.getCategory()));
            vo.setStatusName(CommonStatusEnum.isEnable(vo.getStatus())
                    ? CommonStatusEnum.ENABLE.getName() : CommonStatusEnum.DISABLE.getName());
            PricingMeasuredSummary summary = summaryMap.getOrDefault(vo.getId(), PricingMeasuredSummary.ZERO);
            BigDecimal measuredQty = normalizeAmount(summary.measuredQuantity());
            BigDecimal measuredAmt = normalizeAmount(summary.measuredAmount());
            vo.setMeasuredQuantity(measuredQty);
            vo.setMeasuredAmount(measuredAmt);
            if (PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(vo.getScopeType())) {
                BigDecimal remaining = nullToZero(vo.getQuantity()).subtract(measuredQty);
                vo.setRemainingQuantity(remaining.signum() > 0 ? remaining : BigDecimal.ZERO);
            }
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
        });
        return list;
    }

    private static void addNonBlank(Set<String> target, String value) {
        String trimmed = StrUtil.trimToNull(value);
        if (trimmed != null) {
            target.add(trimmed);
        }
    }

    private static Comparator<String> dnComparator() {
        return Comparator.comparingInt((String dn) -> {
            Matcher matcher = NUMBER_PREFIX_PATTERN.matcher(dn);
            return matcher.find() ? Integer.parseInt(matcher.group(1)) : Integer.MAX_VALUE;
        }).thenComparing(Comparator.naturalOrder());
    }

    private static String resolveDescription(String description, String name) {
        String trimmedDesc = StrUtil.trimToNull(description);
        return trimmedDesc != null ? trimmedDesc : StrUtil.trimToEmpty(name);
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static boolean isPositive(Long count) {
        return count != null && count > 0;
    }

}
