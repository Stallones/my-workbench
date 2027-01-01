package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogInboundCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialPullRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogMaterialDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMaterialMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogMaterialColumnEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogWeatherEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSceneEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CONSTRUCTION_LOG_MATERIAL_FIELD_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CONSTRUCTION_LOG_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CONSTRUCTION_LOG_WEATHER_INVALID;

/**
 * 施工日志 Service 实现类
 */
@Service
@Validated
public class ErpConstructionLogServiceImpl implements ErpConstructionLogService {

    public static final String DEFAULT_LOG_NO = "HFL-WX-2026-001";
    public static final String DEFAULT_CONSTRUCTION_UNIT = "湖北万兴建安有限公司";
    public static final String SOURCE_BILL_MANUAL = "MANUAL";
    public static final String SOURCE_BILL_OWNER_SUPPLIED_IN = "OWNER_SUPPLIED_IN";
    public static final String SOURCE_BILL_PURCHASE_IN = "PURCHASE_IN";
    private static final DateTimeFormatter MATERIAL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy.M.d");

    @Resource
    private ErpConstructionLogMapper constructionLogMapper;
    @Resource
    private ErpConstructionLogMaterialMapper constructionLogMaterialMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpStockInMapper stockInMapper;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;
    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;

    @Override
    public ConstructionLogDefaultsRespVO getDefaults(Long projectId, LocalDate logDate) {
        ErpProjectDO project = projectService.validateProjectExists(projectId);
        ErpConstructionLogDO latest = constructionLogMapper.selectLatestByProjectId(projectId);

        ConstructionLogDefaultsRespVO resp = new ConstructionLogDefaultsRespVO();
        resp.setLogNo(latest != null && StrUtil.isNotBlank(latest.getLogNo())
                ? latest.getLogNo().trim() : DEFAULT_LOG_NO);
        resp.setEngineeringName(latest != null && StrUtil.isNotBlank(latest.getEngineeringName())
                ? latest.getEngineeringName().trim() : StrUtil.nullToEmpty(project.getName()));
        resp.setConstructionUnit(latest != null && StrUtil.isNotBlank(latest.getConstructionUnit())
                ? latest.getConstructionUnit().trim() : DEFAULT_CONSTRUCTION_UNIT);

        // 新建日志默认沿用上一篇日志内容、材料汇总快照与可选列配置（将旧的"当日"标记重置为累计），不再强拉覆盖
        resp.setDailyArrivalText("/");
        if (latest != null && latest.getId() != null) {
            resp.setLatestLogDate(latest.getLogDate());
            resp.setWorkerCount(latest.getWorkerCount());
            resp.setManagerCount(latest.getManagerCount());
            resp.setMachineryDesc(StrUtil.nullToEmpty(latest.getMachineryDesc()));
            resp.setWeatherTypes(StrUtil.isNotBlank(latest.getWeatherTypes())
                    ? StrUtil.splitTrim(latest.getWeatherTypes(), ',')
                    : Collections.emptyList());
            resp.setTempMin(StrUtil.nullToEmpty(latest.getTempMin()));
            resp.setTempMax(StrUtil.nullToEmpty(latest.getTempMax()));
            resp.setOverallProgress(StrUtil.nullToEmpty(latest.getOverallProgress()));
            resp.setTodayWorkSummary(StrUtil.nullToEmpty(latest.getTodayWorkSummary()));
            resp.setTomorrowWorkPlan(StrUtil.nullToEmpty(latest.getTomorrowWorkPlan()));
            resp.setCoordinationIssues(StrUtil.nullToEmpty(latest.getCoordinationIssues()));
            resp.setRemark(StrUtil.nullToEmpty(latest.getRemark()));
            resp.setMaterialOptionalColumns(parseMaterialOptionalColumns(latest.getMaterialOptionalColumns()));
            List<ErpConstructionLogMaterialDO> prevMaterials = constructionLogMaterialMapper.selectListByLogId(latest.getId());
            List<ConstructionLogMaterialRespVO> inherited = new ArrayList<>(prevMaterials.size());
            for (int i = 0; i < prevMaterials.size(); i++) {
                ErpConstructionLogMaterialDO item = prevMaterials.get(i);
                ConstructionLogMaterialRespVO vo = toMaterialRespVO(item, i + 1);
                vo.setId(null);
                vo.setLogId(null);
                vo.setIsDailyArrival(false);
                inherited.add(vo);
            }
            resp.setMaterials(inherited);
        } else {
            resp.setMachineryDesc("");
            resp.setWeatherTypes(Collections.emptyList());
            resp.setTempMin("");
            resp.setTempMax("");
            resp.setOverallProgress("");
            resp.setTodayWorkSummary("");
            resp.setTomorrowWorkPlan("");
            resp.setCoordinationIssues("");
            resp.setRemark("");
            resp.setMaterialOptionalColumns(Collections.emptyList());
            resp.setMaterials(Collections.emptyList());
        }
        return resp;
    }

    @Override
    public ConstructionLogMaterialPullRespVO pullMaterials(Long projectId, LocalDate logDate) {
        projectService.validateProjectExists(projectId);
        LocalDate effectiveDate = logDate != null ? logDate : LocalDate.now();
        return buildPulledMaterials(projectId, effectiveDate);
    }

    @Override
    public List<ConstructionLogInboundCandidateRespVO> getInboundMaterialCandidates(
            Long projectId, LocalDate logDate, String sourceBillType, Boolean dailyOnly, String keyword) {
        projectService.validateProjectExists(projectId);
        LocalDate effectiveDate = logDate != null ? logDate : LocalDate.now();
        String typeFilter = StrUtil.trimToEmpty(sourceBillType).toUpperCase(Locale.ROOT);
        boolean includeOwnerSupplied = StrUtil.isBlank(typeFilter) || SOURCE_BILL_OWNER_SUPPLIED_IN.equals(typeFilter);
        boolean includePurchaseIn = StrUtil.isBlank(typeFilter) || SOURCE_BILL_PURCHASE_IN.equals(typeFilter);

        List<ConstructionLogInboundCandidateRespVO> candidates = new ArrayList<>();
        if (includeOwnerSupplied) {
            List<ErpStockInItemMapper.OwnerSuppliedArrivalItem> ownerItems =
                    stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(projectId, effectiveDate);
            if (CollUtil.isNotEmpty(ownerItems)) {
                for (ErpStockInItemMapper.OwnerSuppliedArrivalItem raw : ownerItems) {
                    LocalDate itemDate = raw.getArrivalDate() != null
                            ? raw.getArrivalDate()
                            : (raw.getInTime() != null ? raw.getInTime().toLocalDate() : null);
                    boolean isDaily = itemDate != null && itemDate.equals(effectiveDate);
                    String dateStr = itemDate != null ? itemDate.format(MATERIAL_DATE_FORMATTER) : "";
                    String changeNote = StrUtil.trimToEmpty(raw.getChangeNote());
                    String arrivalDateText = StrUtil.isNotBlank(changeNote)
                            ? (StrUtil.isNotBlank(dateStr) ? dateStr + " " + changeNote : changeNote)
                            : dateStr;

                    ConstructionLogInboundCandidateRespVO vo = new ConstructionLogInboundCandidateRespVO();
                    vo.setSourceBillType(SOURCE_BILL_OWNER_SUPPLIED_IN);
                    vo.setSourceBillId(raw.getStockInId());
                    vo.setSourceBillItemId(raw.getStockInItemId());
                    vo.setBillNo(StrUtil.nullToEmpty(raw.getStockInNo()));
                    vo.setArrivalDate(itemDate);
                    vo.setArrivalDateText(arrivalDateText);
                    vo.setIsDailyArrival(isDaily);
                    vo.setMaterialName(StrUtil.nullToEmpty(raw.getItemName()));
                    vo.setOwnerCode(StrUtil.nullToEmpty(raw.getItemCode()));
                    vo.setSpec(StrUtil.nullToEmpty(raw.getSpec()));
                    vo.setPositionNo(StrUtil.nullToEmpty(raw.getPositionNo()));
                    vo.setUnit(StrUtil.nullToEmpty(raw.getUnit()));
                    vo.setQuantity(raw.getCount());
                    vo.setQualityCertStatus(StrUtil.nullToEmpty(raw.getQualityCertStatus()));
                    vo.setStrikethrough(Boolean.TRUE.equals(raw.getStrikethrough()));
                    vo.setRemark(StrUtil.nullToEmpty(raw.getRemark()));
                    candidates.add(vo);
                }
            }
        }

        if (includePurchaseIn) {
            List<ErpPurchaseInItemMapper.PurchaseArrivalItem> purchaseItems =
                    purchaseInItemMapper.selectPurchaseArrivalItemsUpToDate(projectId, effectiveDate);
            if (CollUtil.isNotEmpty(purchaseItems)) {
                for (ErpPurchaseInItemMapper.PurchaseArrivalItem raw : purchaseItems) {
                    LocalDate itemDate = raw.getArrivalDate() != null
                            ? raw.getArrivalDate()
                            : (raw.getInTime() != null ? raw.getInTime().toLocalDate() : null);
                    boolean isDaily = itemDate != null && itemDate.equals(effectiveDate);
                    String dateStr = itemDate != null ? itemDate.format(MATERIAL_DATE_FORMATTER) : "";

                    ConstructionLogInboundCandidateRespVO vo = new ConstructionLogInboundCandidateRespVO();
                    vo.setSourceBillType(SOURCE_BILL_PURCHASE_IN);
                    vo.setSourceBillId(raw.getPurchaseInId());
                    vo.setSourceBillItemId(raw.getPurchaseInItemId());
                    vo.setBillNo(StrUtil.nullToEmpty(raw.getPurchaseInNo()));
                    vo.setArrivalDate(itemDate);
                    vo.setArrivalDateText(dateStr);
                    vo.setIsDailyArrival(isDaily);
                    vo.setMaterialName(StrUtil.nullToEmpty(raw.getItemName()));
                    vo.setOwnerCode(StrUtil.nullToEmpty(raw.getItemCode()));
                    vo.setSpec(StrUtil.nullToEmpty(raw.getSpec()));
                    vo.setPositionNo("");
                    vo.setUnit(StrUtil.nullToEmpty(raw.getUnit()));
                    vo.setQuantity(raw.getCount());
                    vo.setQualityCertStatus("");
                    vo.setStrikethrough(false);
                    vo.setRemark(StrUtil.nullToEmpty(raw.getRemark()));
                    candidates.add(vo);
                }
            }
        }

        String kw = StrUtil.trimToNull(keyword);
        String kwLower = kw != null ? kw.toLowerCase(Locale.ROOT) : null;
        return candidates.stream()
                .filter(item -> !Boolean.TRUE.equals(dailyOnly) || Boolean.TRUE.equals(item.getIsDailyArrival()))
                .filter(item -> kwLower == null || matchesCandidateKeyword(item, kwLower))
                .sorted(Comparator
                        .comparing((ConstructionLogInboundCandidateRespVO c) -> Boolean.TRUE.equals(c.getIsDailyArrival())).reversed()
                        .thenComparing(ConstructionLogInboundCandidateRespVO::getArrivalDate,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ConstructionLogInboundCandidateRespVO::getSourceBillType,
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(ConstructionLogInboundCandidateRespVO::getSourceBillId,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ConstructionLogInboundCandidateRespVO::getSourceBillItemId,
                                Comparator.nullsLast(Long::compareTo)))
                .toList();
    }

    @Override
    public ConstructionLogRespVO buildPreviewVO(ConstructionLogSaveReqVO reqVO) {
        ConstructionLogRespVO resp = new ConstructionLogRespVO();
        if (reqVO == null) {
            resp.setLogNo(DEFAULT_LOG_NO);
            resp.setLogDate(LocalDate.now());
            resp.setConstructionUnit(DEFAULT_CONSTRUCTION_UNIT);
            resp.setDailyArrivalText("/");
            resp.setWeatherTypes(Collections.emptyList());
            resp.setMaterials(Collections.emptyList());
            return resp;
        }
        resp.setId(reqVO.getId());
        resp.setProjectId(reqVO.getProjectId());
        resp.setLogNo(StrUtil.blankToDefault(StrUtil.trim(reqVO.getLogNo()), DEFAULT_LOG_NO));
        resp.setLogDate(reqVO.getLogDate() != null ? reqVO.getLogDate() : LocalDate.now());
        resp.setEngineeringName(StrUtil.nullToEmpty(reqVO.getEngineeringName()));
        resp.setConstructionUnit(StrUtil.blankToDefault(StrUtil.trim(reqVO.getConstructionUnit()), DEFAULT_CONSTRUCTION_UNIT));
        resp.setWorkerCount(reqVO.getWorkerCount());
        resp.setManagerCount(reqVO.getManagerCount());
        resp.setMachineryDesc(StrUtil.nullToEmpty(reqVO.getMachineryDesc()));
        resp.setTempMin(StrUtil.trimToEmpty(reqVO.getTempMin()));
        resp.setTempMax(StrUtil.trimToEmpty(reqVO.getTempMax()));
        resp.setDailyArrivalText(StrUtil.blankToDefault(StrUtil.trim(reqVO.getDailyArrivalText()), "/"));
        resp.setOverallProgress(StrUtil.nullToEmpty(reqVO.getOverallProgress()));
        resp.setTodayWorkSummary(StrUtil.nullToEmpty(reqVO.getTodayWorkSummary()));
        resp.setTomorrowWorkPlan(StrUtil.nullToEmpty(reqVO.getTomorrowWorkPlan()));
        resp.setCoordinationIssues(StrUtil.nullToEmpty(reqVO.getCoordinationIssues()));
        resp.setRemark(StrUtil.nullToEmpty(reqVO.getRemark()));
        resp.setMaterialOptionalColumns(reqVO.getMaterialOptionalColumns());

        Set<String> weatherCodes = new LinkedHashSet<>();
        if (CollUtil.isNotEmpty(reqVO.getWeatherTypes())) {
            for (String raw : reqVO.getWeatherTypes()) {
                ConstructionLogWeatherEnum weatherEnum = ConstructionLogWeatherEnum.of(raw);
                if (weatherEnum != null) {
                    weatherCodes.add(weatherEnum.getCode());
                }
            }
        }
        resp.setWeatherTypes(new ArrayList<>(weatherCodes));

        List<ConstructionLogMaterialSaveReqVO> reqMaterials = reqVO.getMaterials();
        if (CollUtil.isEmpty(reqMaterials)) {
            resp.setMaterials(Collections.emptyList());
        } else {
            List<ConstructionLogMaterialRespVO> matVOs = new ArrayList<>(reqMaterials.size());
            for (int i = 0; i < reqMaterials.size(); i++) {
                ConstructionLogMaterialSaveReqVO m = reqMaterials.get(i);
                ConstructionLogMaterialRespVO matVO = new ConstructionLogMaterialRespVO();
                matVO.setSortOrder(i + 1);
                matVO.setSourceBillType(normalizeSourceBillType(
                        m.getSourceBillType(), m.getSourceStockInId(), m.getSourceStockInItemId()));
                matVO.setSourceStockInId(m.getSourceStockInId());
                matVO.setSourceStockInItemId(m.getSourceStockInItemId());
                matVO.setMaterialName(StrUtil.nullToEmpty(m.getMaterialName()));
                matVO.setPositionNo(StrUtil.nullToEmpty(m.getPositionNo()));
                matVO.setUnit(StrUtil.nullToEmpty(m.getUnit()));
                matVO.setQuantity(m.getQuantity());
                matVO.setQualityCertStatus(StrUtil.nullToEmpty(m.getQualityCertStatus()));
                matVO.setArrivalDateText(StrUtil.nullToEmpty(m.getArrivalDateText()));
                matVO.setIsDailyArrival(Boolean.TRUE.equals(m.getIsDailyArrival()));
                matVO.setStrikethrough(Boolean.TRUE.equals(m.getStrikethrough()));
                matVO.setRemark(StrUtil.nullToEmpty(m.getRemark()));
                matVO.setExtraFields(copyExtraFields(m.getExtraFields()));
                matVOs.add(matVO);
            }
            resp.setMaterials(matVOs);
        }
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createConstructionLog(ConstructionLogSaveReqVO createReqVO) {
        ErpProjectDO project = projectService.validateConstructionProject(createReqVO.getProjectId());
        String weatherJoined = normalizeAndValidateWeather(createReqVO.getWeatherTypes());
        if (createReqVO.getMaterials() != null) {
            validateMaterialsForSave(createReqVO.getMaterials());
        }
        LocalDate logDate = createReqVO.getLogDate() != null ? createReqVO.getLogDate() : LocalDate.now();

        ErpConstructionLogDO latest = null;
        if (StrUtil.isBlank(createReqVO.getLogNo())
                || StrUtil.isBlank(createReqVO.getEngineeringName())
                || StrUtil.isBlank(createReqVO.getConstructionUnit())
                || createReqVO.getMaterialOptionalColumns() == null) {
            latest = constructionLogMapper.selectLatestByProjectId(createReqVO.getProjectId());
        }

        String logNo = resolveWithFallback(createReqVO.getLogNo(),
                latest != null ? latest.getLogNo() : null, DEFAULT_LOG_NO);
        String engineeringName = resolveWithFallback(createReqVO.getEngineeringName(),
                latest != null ? latest.getEngineeringName() : null, StrUtil.nullToEmpty(project.getName()));
        String constructionUnit = resolveWithFallback(createReqVO.getConstructionUnit(),
                latest != null ? latest.getConstructionUnit() : null, DEFAULT_CONSTRUCTION_UNIT);
        String materialOptionalColumns = createReqVO.getMaterialOptionalColumns() != null
                ? serializeMaterialOptionalColumns(createReqVO.getMaterialOptionalColumns())
                : (latest != null ? latest.getMaterialOptionalColumns() : null);

        String dailyArrivalText = StrUtil.isBlank(createReqVO.getDailyArrivalText())
                ? "/" : createReqVO.getDailyArrivalText().trim();

        String sourceType = ConstructionLogSourceTypeEnum.AI.getType().equalsIgnoreCase(
                StrUtil.trimToEmpty(createReqVO.getSourceType()))
                ? ConstructionLogSourceTypeEnum.AI.getType()
                : ConstructionLogSourceTypeEnum.MANUAL.getType();

        ErpConstructionLogDO logDO = ErpConstructionLogDO.builder()
                .projectId(createReqVO.getProjectId())
                .logNo(logNo)
                .logDate(logDate)
                .engineeringName(engineeringName)
                .constructionUnit(constructionUnit)
                .workerCount(createReqVO.getWorkerCount())
                .managerCount(createReqVO.getManagerCount())
                .machineryDesc(StrUtil.nullToEmpty(createReqVO.getMachineryDesc()))
                .weatherTypes(weatherJoined)
                .tempMin(StrUtil.trimToEmpty(createReqVO.getTempMin()))
                .tempMax(StrUtil.trimToEmpty(createReqVO.getTempMax()))
                .dailyArrivalText(dailyArrivalText)
                .overallProgress(StrUtil.nullToEmpty(createReqVO.getOverallProgress()))
                .todayWorkSummary(StrUtil.nullToEmpty(createReqVO.getTodayWorkSummary()))
                .tomorrowWorkPlan(StrUtil.nullToEmpty(createReqVO.getTomorrowWorkPlan()))
                .coordinationIssues(StrUtil.nullToEmpty(createReqVO.getCoordinationIssues()))
                .sourceType(sourceType)
                .materialOptionalColumns(materialOptionalColumns)
                .remark(StrUtil.nullToEmpty(createReqVO.getRemark()))
                .build();
        constructionLogMapper.insert(logDO);

        List<ErpConstructionLogMaterialDO> materialDOs = createReqVO.getMaterials() != null
                ? buildMaterialDOsFromReq(logDO.getId(), createReqVO.getMaterials())
                : Collections.emptyList();
        if (CollUtil.isNotEmpty(materialDOs)) {
            constructionLogMaterialMapper.insertBatch(materialDOs);
        }
        return logDO.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConstructionLog(ConstructionLogSaveReqVO updateReqVO) {
        ErpConstructionLogDO existing = validateLogExists(updateReqVO.getId());
        ErpProjectDO project = projectService.validateConstructionProject(updateReqVO.getProjectId());
        String weatherJoined = normalizeAndValidateWeather(updateReqVO.getWeatherTypes());
        if (updateReqVO.getMaterials() != null) {
            validateMaterialsForSave(updateReqVO.getMaterials());
        }
        LocalDate logDate = updateReqVO.getLogDate() != null ? updateReqVO.getLogDate() : existing.getLogDate();

        String logNo = StrUtil.isNotBlank(updateReqVO.getLogNo())
                ? updateReqVO.getLogNo().trim()
                : StrUtil.blankToDefault(existing.getLogNo(), DEFAULT_LOG_NO);
        String engineeringName = StrUtil.isNotBlank(updateReqVO.getEngineeringName())
                ? updateReqVO.getEngineeringName().trim()
                : StrUtil.blankToDefault(existing.getEngineeringName(), StrUtil.nullToEmpty(project.getName()));
        String constructionUnit = StrUtil.isNotBlank(updateReqVO.getConstructionUnit())
                ? updateReqVO.getConstructionUnit().trim()
                : StrUtil.blankToDefault(existing.getConstructionUnit(), DEFAULT_CONSTRUCTION_UNIT);

        String dailyArrivalText = updateReqVO.getDailyArrivalText() != null
                ? (StrUtil.isBlank(updateReqVO.getDailyArrivalText()) ? "/" : updateReqVO.getDailyArrivalText().trim())
                : StrUtil.blankToDefault(existing.getDailyArrivalText(), "/");

        String sourceType = StrUtil.isNotBlank(updateReqVO.getSourceType())
                ? (ConstructionLogSourceTypeEnum.AI.getType().equalsIgnoreCase(updateReqVO.getSourceType().trim())
                ? ConstructionLogSourceTypeEnum.AI.getType()
                : ConstructionLogSourceTypeEnum.MANUAL.getType())
                : existing.getSourceType();

        ErpConstructionLogDO updateObj = ErpConstructionLogDO.builder()
                .id(existing.getId())
                .projectId(updateReqVO.getProjectId())
                .logNo(logNo)
                .logDate(logDate)
                .engineeringName(engineeringName)
                .constructionUnit(constructionUnit)
                .workerCount(updateReqVO.getWorkerCount())
                .managerCount(updateReqVO.getManagerCount())
                .machineryDesc(updateReqVO.getMachineryDesc() != null
                        ? updateReqVO.getMachineryDesc() : existing.getMachineryDesc())
                .weatherTypes(updateReqVO.getWeatherTypes() != null
                        ? weatherJoined : existing.getWeatherTypes())
                .tempMin(updateReqVO.getTempMin() != null
                        ? updateReqVO.getTempMin().trim() : existing.getTempMin())
                .tempMax(updateReqVO.getTempMax() != null
                        ? updateReqVO.getTempMax().trim() : existing.getTempMax())
                .dailyArrivalText(dailyArrivalText)
                .overallProgress(updateReqVO.getOverallProgress() != null
                        ? updateReqVO.getOverallProgress() : existing.getOverallProgress())
                .todayWorkSummary(updateReqVO.getTodayWorkSummary() != null
                        ? updateReqVO.getTodayWorkSummary() : existing.getTodayWorkSummary())
                .tomorrowWorkPlan(updateReqVO.getTomorrowWorkPlan() != null
                        ? updateReqVO.getTomorrowWorkPlan() : existing.getTomorrowWorkPlan())
                .coordinationIssues(updateReqVO.getCoordinationIssues() != null
                        ? updateReqVO.getCoordinationIssues() : existing.getCoordinationIssues())
                .sourceType(sourceType)
                .materialOptionalColumns(updateReqVO.getMaterialOptionalColumns() != null
                        ? serializeMaterialOptionalColumns(updateReqVO.getMaterialOptionalColumns())
                        : existing.getMaterialOptionalColumns())
                .remark(updateReqVO.getRemark() != null ? updateReqVO.getRemark() : existing.getRemark())
                .build();
        constructionLogMapper.updateById(updateObj);

        if (updateReqVO.getMaterials() != null) {
            constructionLogMaterialMapper.deleteByLogId(existing.getId());
            List<ErpConstructionLogMaterialDO> materialDOs = buildMaterialDOsFromReq(existing.getId(), updateReqVO.getMaterials());
            if (CollUtil.isNotEmpty(materialDOs)) {
                constructionLogMaterialMapper.insertBatch(materialDOs);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteConstructionLog(Long id) {
        validateLogExists(id);
        // 先删除明细再软删单头，满足 V74 复合外键 fk_clog_mat_hdr_live
        constructionLogMaterialMapper.deleteByLogId(id);
        constructionLogMapper.deleteById(id);
    }

    @Override
    public ConstructionLogRespVO getConstructionLog(Long id) {
        ErpConstructionLogDO logDO = validateLogExists(id);
        ConstructionLogRespVO respVO = toRespVO(logDO);
        List<ErpProjectDO> projects = projectService.getProjectList(Collections.singleton(logDO.getProjectId()));
        if (CollUtil.isNotEmpty(projects)) {
            respVO.setProjectName(projects.get(0).getName());
        }
        List<ErpConstructionLogMaterialDO> materials = constructionLogMaterialMapper.selectListByLogId(id);
        respVO.setMaterialCount(materials.size());
        List<ConstructionLogMaterialRespVO> materialVOs = new ArrayList<>(materials.size());
        for (int i = 0; i < materials.size(); i++) {
            materialVOs.add(toMaterialRespVO(materials.get(i), i + 1));
        }
        respVO.setMaterials(materialVOs);
        return respVO;
    }

    @Override
    public PageResult<ConstructionLogRespVO> getConstructionLogPage(ConstructionLogPageReqVO pageReqVO) {
        PageResult<ErpConstructionLogDO> pageResult = constructionLogMapper.selectPage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(pageResult.getList(), ErpConstructionLogDO::getProjectId)),
                ErpProjectDO::getId);
        List<ErpConstructionLogMaterialDO> allMaterials = constructionLogMaterialMapper.selectListByLogIds(
                convertSet(pageResult.getList(), ErpConstructionLogDO::getId));
        Map<Long, Long> materialCountMap = allMaterials.stream()
                .collect(Collectors.groupingBy(ErpConstructionLogMaterialDO::getLogId, Collectors.counting()));

        List<ConstructionLogRespVO> voList = pageResult.getList().stream().map(item -> {
            ConstructionLogRespVO vo = toRespVO(item);
            ErpProjectDO project = projectMap.get(item.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            vo.setMaterialCount(materialCountMap.getOrDefault(item.getId(), 0L).intValue());
            return vo;
        }).toList();
        return new PageResult<>(voList, pageResult.getTotal());
    }

    private ConstructionLogMaterialPullRespVO buildPulledMaterials(Long projectId, LocalDate logDate) {
        List<ErpStockInItemMapper.OwnerSuppliedArrivalItem> rawItems =
                stockInItemMapper.selectOwnerSuppliedArrivalItemsUpToDate(projectId, logDate);
        List<ConstructionLogMaterialRespVO> materials = new ArrayList<>();
        List<String> dailyLines = new ArrayList<>();

        if (CollUtil.isNotEmpty(rawItems)) {
            int seq = 1;
            int dailySeq = 1;
            for (ErpStockInItemMapper.OwnerSuppliedArrivalItem raw : rawItems) {
                LocalDate effectiveDate = raw.getArrivalDate() != null
                        ? raw.getArrivalDate()
                        : (raw.getInTime() != null ? raw.getInTime().toLocalDate() : null);
                boolean isDailyArrival = effectiveDate != null && effectiveDate.equals(logDate);
                String dateStr = effectiveDate != null ? effectiveDate.format(MATERIAL_DATE_FORMATTER) : "";
                String changeNote = StrUtil.trimToEmpty(raw.getChangeNote());
                String arrivalDateText = StrUtil.isNotBlank(changeNote)
                        ? (StrUtil.isNotBlank(dateStr) ? dateStr + " " + changeNote : changeNote)
                        : dateStr;

                ConstructionLogMaterialRespVO vo = new ConstructionLogMaterialRespVO();
                vo.setSortOrder(seq++);
                vo.setSourceBillType(SOURCE_BILL_OWNER_SUPPLIED_IN);
                vo.setSourceStockInId(raw.getStockInId());
                vo.setSourceStockInItemId(raw.getStockInItemId());
                vo.setMaterialName(StrUtil.nullToEmpty(raw.getItemName()));
                vo.setPositionNo(StrUtil.nullToEmpty(raw.getPositionNo()));
                vo.setUnit(StrUtil.nullToEmpty(raw.getUnit()));
                vo.setQuantity(raw.getCount());
                vo.setQualityCertStatus(StrUtil.nullToEmpty(raw.getQualityCertStatus()));
                vo.setArrivalDateText(arrivalDateText);
                vo.setIsDailyArrival(isDailyArrival);
                vo.setStrikethrough(Boolean.TRUE.equals(raw.getStrikethrough()));
                vo.setRemark(StrUtil.nullToEmpty(raw.getRemark()));
                materials.add(vo);

                if (isDailyArrival) {
                    dailyLines.add(formatDailyArrivalLine(dailySeq++, raw));
                }
            }
        }

        ConstructionLogMaterialPullRespVO resp = new ConstructionLogMaterialPullRespVO();
        resp.setDailyArrivalText(dailyLines.isEmpty() ? "/" : String.join("\n", dailyLines));
        resp.setMaterials(materials);
        return resp;
    }

    private static String formatDailyArrivalLine(int seq, ErpStockInItemMapper.OwnerSuppliedArrivalItem item) {
        StringBuilder sb = new StringBuilder();
        sb.append(seq).append(". ").append(StrUtil.blankToDefault(item.getItemName(), "-"));
        if (StrUtil.isNotBlank(item.getPositionNo())) {
            sb.append("（位号：").append(item.getPositionNo().trim()).append("）");
        } else if (StrUtil.isNotBlank(item.getSpec())) {
            sb.append("（").append(item.getSpec().trim()).append("）");
        }
        if (item.getCount() != null) {
            sb.append(" ").append(formatDecimal(item.getCount()));
        }
        if (StrUtil.isNotBlank(item.getUnit())) {
            sb.append(" ").append(item.getUnit().trim());
        }
        return sb.toString();
    }

    private static String formatDecimal(BigDecimal value) {
        if (value == null) {
            return "";
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0).toPlainString() : stripped.toPlainString();
    }

    private List<ErpConstructionLogMaterialDO> buildMaterialDOsFromReq(Long logId,
                                                                        List<ConstructionLogMaterialSaveReqVO> reqs) {
        if (CollUtil.isEmpty(reqs)) {
            return Collections.emptyList();
        }
        // 仅允许绑定已审批（status = 20）的入库单，且甲供入库与采购入库分列存储，避免跨表污染 V74 外键
        Set<Long> ownerInIds = new LinkedHashSet<>();
        Set<Long> ownerInItemIds = new LinkedHashSet<>();
        Set<Long> purchaseInIds = new LinkedHashSet<>();
        for (ConstructionLogMaterialSaveReqVO req : reqs) {
            String billType = normalizeSourceBillType(
                    req.getSourceBillType(), req.getSourceStockInId(), req.getSourceStockInItemId());
            if (SOURCE_BILL_OWNER_SUPPLIED_IN.equals(billType)) {
                if (req.getSourceStockInId() != null) {
                    ownerInIds.add(req.getSourceStockInId());
                } else if (req.getSourceStockInItemId() != null) {
                    ownerInItemIds.add(req.getSourceStockInItemId());
                }
            } else if (SOURCE_BILL_PURCHASE_IN.equals(billType) && req.getSourceStockInId() != null) {
                purchaseInIds.add(req.getSourceStockInId());
            }
        }
        Map<Long, Long> itemToOwnerInId = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(ownerInItemIds) && stockInItemMapper != null) {
            List<ErpStockInItemDO> stockInItems = stockInItemMapper.selectByIds(ownerInItemIds);
            if (CollUtil.isNotEmpty(stockInItems)) {
                for (ErpStockInItemDO itemDO : stockInItems) {
                    if (itemDO.getId() != null && itemDO.getInId() != null) {
                        itemToOwnerInId.put(itemDO.getId(), itemDO.getInId());
                        ownerInIds.add(itemDO.getInId());
                    }
                }
            }
        }
        Set<Long> approvedOwnerInIds = new LinkedHashSet<>();
        if (CollUtil.isNotEmpty(ownerInIds) && stockInMapper != null) {
            List<ErpStockInDO> stockIns = stockInMapper.selectByIds(ownerInIds);
            if (CollUtil.isNotEmpty(stockIns)) {
                for (ErpStockInDO doc : stockIns) {
                    if (doc != null
                            && ErpStockSceneEnum.OWNER_SUPPLIED.getScene().equals(doc.getScene())
                            && ErpAuditStatus.APPROVE.getStatus().equals(doc.getStatus())) {
                        approvedOwnerInIds.add(doc.getId());
                    }
                }
            }
        }
        Set<Long> approvedPurchaseInIds = new LinkedHashSet<>();
        if (CollUtil.isNotEmpty(purchaseInIds) && purchaseInMapper != null) {
            List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectByIds(purchaseInIds);
            if (CollUtil.isNotEmpty(purchaseIns)) {
                for (ErpPurchaseInDO doc : purchaseIns) {
                    if (doc != null && ErpAuditStatus.APPROVE.getStatus().equals(doc.getStatus())) {
                        approvedPurchaseInIds.add(doc.getId());
                    }
                }
            }
        }

        List<ErpConstructionLogMaterialDO> list = new ArrayList<>(reqs.size());
        for (int i = 0; i < reqs.size(); i++) {
            ConstructionLogMaterialSaveReqVO req = reqs.get(i);
            String billType = normalizeSourceBillType(
                    req.getSourceBillType(), req.getSourceStockInId(), req.getSourceStockInItemId());
            Long boundOwnerInId = null;
            Long boundOwnerInItemId = null;
            Long boundPurchaseInId = null;
            Long boundPurchaseInItemId = null;

            if (SOURCE_BILL_OWNER_SUPPLIED_IN.equals(billType)) {
                Long candidateInId = req.getSourceStockInId() != null
                        ? req.getSourceStockInId()
                        : itemToOwnerInId.get(req.getSourceStockInItemId());
                if (candidateInId != null && approvedOwnerInIds.contains(candidateInId)) {
                    boundOwnerInId = candidateInId;
                    boundOwnerInItemId = req.getSourceStockInItemId();
                }
            } else if (SOURCE_BILL_PURCHASE_IN.equals(billType)) {
                if (req.getSourceStockInId() != null && approvedPurchaseInIds.contains(req.getSourceStockInId())) {
                    boundPurchaseInId = req.getSourceStockInId();
                    boundPurchaseInItemId = req.getSourceStockInItemId();
                }
            }

            list.add(ErpConstructionLogMaterialDO.builder()
                    .logId(logId)
                    .sortOrder(i + 1)
                    .sourceBillType(billType)
                    .sourceStockInId(boundOwnerInId)
                    .sourceStockInItemId(boundOwnerInItemId)
                    .sourcePurchaseInId(boundPurchaseInId)
                    .sourcePurchaseInItemId(boundPurchaseInItemId)
                    .materialName(StrUtil.trimToEmpty(req.getMaterialName()))
                    .positionNo(StrUtil.trimToEmpty(req.getPositionNo()))
                    .unit(StrUtil.trimToEmpty(req.getUnit()))
                    .quantity(req.getQuantity())
                    .qualityCertStatus(StrUtil.trimToEmpty(req.getQualityCertStatus()))
                    .arrivalDateText(StrUtil.trimToEmpty(req.getArrivalDateText()))
                    .isDailyArrival(Boolean.TRUE.equals(req.getIsDailyArrival()))
                    .strikethrough(Boolean.TRUE.equals(req.getStrikethrough()))
                    .remark(StrUtil.trimToEmpty(req.getRemark()))
                    .extraFields(serializeExtraFields(req.getExtraFields()))
                    .build());
        }
        return list;
    }

    private ErpConstructionLogDO validateLogExists(Long id) {
        if (id == null) {
            throw exception(CONSTRUCTION_LOG_NOT_EXISTS);
        }
        ErpConstructionLogDO logDO = constructionLogMapper.selectById(id);
        if (logDO == null) {
            throw exception(CONSTRUCTION_LOG_NOT_EXISTS);
        }
        return logDO;
    }

    private String normalizeAndValidateWeather(List<String> weatherTypes) {
        if (CollUtil.isEmpty(weatherTypes)) {
            return "";
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String raw : weatherTypes) {
            if (StrUtil.isBlank(raw)) {
                continue;
            }
            ConstructionLogWeatherEnum weatherEnum = ConstructionLogWeatherEnum.of(raw);
            if (weatherEnum == null) {
                throw exception(CONSTRUCTION_LOG_WEATHER_INVALID, raw);
            }
            codes.add(weatherEnum.getCode());
        }
        return String.join(",", codes);
    }

    private static String normalizeSourceBillType(String sourceBillType,
                                                  Long sourceStockInId,
                                                  Long sourceStockInItemId) {
        String upper = StrUtil.trimToEmpty(sourceBillType).toUpperCase(Locale.ROOT);
        if (SOURCE_BILL_OWNER_SUPPLIED_IN.equals(upper)
                || SOURCE_BILL_PURCHASE_IN.equals(upper)
                || SOURCE_BILL_MANUAL.equals(upper)) {
            return upper;
        }
        if (sourceStockInId != null || sourceStockInItemId != null) {
            return SOURCE_BILL_OWNER_SUPPLIED_IN;
        }
        return SOURCE_BILL_MANUAL;
    }

    private static boolean matchesCandidateKeyword(ConstructionLogInboundCandidateRespVO item, String kwLower) {
        return containsIgnoreCase(item.getBillNo(), kwLower)
                || containsIgnoreCase(item.getMaterialName(), kwLower)
                || containsIgnoreCase(item.getOwnerCode(), kwLower)
                || containsIgnoreCase(item.getSpec(), kwLower)
                || containsIgnoreCase(item.getPositionNo(), kwLower)
                || containsIgnoreCase(item.getRemark(), kwLower);
    }

    private void validateMaterialsForSave(List<ConstructionLogMaterialSaveReqVO> materials) {
        if (CollUtil.isEmpty(materials)) {
            return;
        }
        for (int i = 0; i < materials.size(); i++) {
            ConstructionLogMaterialSaveReqVO row = materials.get(i);
            List<String> missing = new ArrayList<>();
            if (row == null || StrUtil.isBlank(row.getMaterialName())) {
                missing.add("名称");
            }
            if (row == null || StrUtil.isBlank(row.getUnit())) {
                missing.add("单位");
            }
            if (row == null || row.getQuantity() == null || row.getQuantity().compareTo(BigDecimal.ZERO) < 0) {
                missing.add("数量");
            }
            if (row == null || StrUtil.isBlank(row.getArrivalDateText())) {
                missing.add("进场日期");
            }
            if (!missing.isEmpty()) {
                throw exception(CONSTRUCTION_LOG_MATERIAL_FIELD_REQUIRED, i + 1, String.join("、", missing));
            }
        }
    }

    private ConstructionLogMaterialRespVO toMaterialRespVO(ErpConstructionLogMaterialDO item, int seqOrder) {
        ConstructionLogMaterialRespVO vo = new ConstructionLogMaterialRespVO();
        vo.setId(item.getId());
        vo.setLogId(item.getLogId());
        vo.setSortOrder(seqOrder);
        String billType = normalizeSourceBillType(
                item.getSourceBillType(), item.getSourceStockInId(), item.getSourceStockInItemId());
        if (SOURCE_BILL_MANUAL.equals(billType)
                && (item.getSourcePurchaseInId() != null || item.getSourcePurchaseInItemId() != null)) {
            billType = SOURCE_BILL_PURCHASE_IN;
        }
        vo.setSourceBillType(billType);
        if (SOURCE_BILL_PURCHASE_IN.equals(billType)) {
            vo.setSourceStockInId(item.getSourcePurchaseInId() != null
                    ? item.getSourcePurchaseInId() : item.getSourceStockInId());
            vo.setSourceStockInItemId(item.getSourcePurchaseInItemId() != null
                    ? item.getSourcePurchaseInItemId() : item.getSourceStockInItemId());
        } else {
            vo.setSourceStockInId(item.getSourceStockInId());
            vo.setSourceStockInItemId(item.getSourceStockInItemId());
        }
        vo.setMaterialName(item.getMaterialName());
        vo.setPositionNo(item.getPositionNo());
        vo.setUnit(item.getUnit());
        vo.setQuantity(item.getQuantity());
        vo.setQualityCertStatus(item.getQualityCertStatus());
        vo.setArrivalDateText(item.getArrivalDateText());
        vo.setIsDailyArrival(item.getIsDailyArrival());
        vo.setStrikethrough(item.getStrikethrough());
        vo.setRemark(item.getRemark());
        vo.setExtraFields(parseExtraFields(item.getExtraFields()));
        return vo;
    }

    private static List<String> parseMaterialOptionalColumns(String raw) {
        if (raw == null) {
            return ConstructionLogMaterialColumnEnum.DEFAULT_LEGACY_CODES;
        }
        if (StrUtil.isBlank(raw)) {
            return Collections.emptyList();
        }
        List<ConstructionLogMaterialColumnEnum> resolved = ConstructionLogMaterialColumnEnum
                .resolveEnabledColumns(StrUtil.splitTrim(raw, ','));
        return resolved.stream().map(ConstructionLogMaterialColumnEnum::getCode).toList();
    }

    private static String serializeMaterialOptionalColumns(List<String> columns) {
        if (columns == null) {
            return null;
        }
        List<ConstructionLogMaterialColumnEnum> resolved = ConstructionLogMaterialColumnEnum.resolveEnabledColumns(columns);
        if (resolved.isEmpty()) {
            return "";
        }
        return resolved.stream()
                .map(ConstructionLogMaterialColumnEnum::getCode)
                .collect(Collectors.joining(","));
    }

    private static Map<String, String> parseExtraFields(String json) {
        if (StrUtil.isBlank(json)) {
            return Collections.emptyMap();
        }
        try {
            JSONObject obj = JSONUtil.parseObj(json);
            Map<String, String> map = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : obj.entrySet()) {
                if (StrUtil.isNotBlank(entry.getKey()) && entry.getValue() != null) {
                    map.put(entry.getKey().trim(), String.valueOf(entry.getValue()));
                }
            }
            return map;
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    private static Map<String, String> copyExtraFields(Map<String, String> source) {
        if (CollUtil.isEmpty(source)) {
            return Collections.emptyMap();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            if (StrUtil.isNotBlank(entry.getKey()) && entry.getValue() != null) {
                copy.put(entry.getKey().trim(), entry.getValue().trim());
            }
        }
        return copy;
    }

    private static String serializeExtraFields(Map<String, String> map) {
        Map<String, String> cleaned = copyExtraFields(map);
        return cleaned.isEmpty() ? "{}" : JSONUtil.toJsonStr(cleaned);
    }

    private static boolean containsIgnoreCase(String value, String kwLower) {
        return StrUtil.isNotBlank(value) && value.toLowerCase(Locale.ROOT).contains(kwLower);
    }

    private static String resolveWithFallback(String explicitVal, String latestVal, String fallbackVal) {
        if (StrUtil.isNotBlank(explicitVal)) {
            return explicitVal.trim();
        }
        if (StrUtil.isNotBlank(latestVal)) {
            return latestVal.trim();
        }
        return StrUtil.nullToEmpty(fallbackVal);
    }

    private static ConstructionLogRespVO toRespVO(ErpConstructionLogDO logDO) {
        ConstructionLogRespVO vo = new ConstructionLogRespVO();
        vo.setId(logDO.getId());
        vo.setProjectId(logDO.getProjectId());
        vo.setLogNo(logDO.getLogNo());
        vo.setLogDate(logDO.getLogDate());
        vo.setEngineeringName(logDO.getEngineeringName());
        vo.setConstructionUnit(logDO.getConstructionUnit());
        vo.setWorkerCount(logDO.getWorkerCount());
        vo.setManagerCount(logDO.getManagerCount());
        vo.setMachineryDesc(logDO.getMachineryDesc());
        if (StrUtil.isNotBlank(logDO.getWeatherTypes())) {
            vo.setWeatherTypes(StrUtil.splitTrim(logDO.getWeatherTypes(), ','));
        } else {
            vo.setWeatherTypes(Collections.emptyList());
        }
        vo.setTempMin(logDO.getTempMin());
        vo.setTempMax(logDO.getTempMax());
        vo.setDailyArrivalText(logDO.getDailyArrivalText());
        vo.setOverallProgress(logDO.getOverallProgress());
        vo.setTodayWorkSummary(logDO.getTodayWorkSummary());
        vo.setTomorrowWorkPlan(logDO.getTomorrowWorkPlan());
        vo.setCoordinationIssues(logDO.getCoordinationIssues());
        vo.setSourceType(logDO.getSourceType());
        vo.setRemark(logDO.getRemark());
        vo.setCreateTime(logDO.getCreateTime());
        vo.setMaterialOptionalColumns(parseMaterialOptionalColumns(logDO.getMaterialOptionalColumns()));
        return vo;
    }

}
