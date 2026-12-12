package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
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
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogWeatherEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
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
    private static final DateTimeFormatter MATERIAL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy.M.d");

    @Resource
    private ErpConstructionLogMapper constructionLogMapper;
    @Resource
    private ErpConstructionLogMaterialMapper constructionLogMaterialMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;

    @Override
    public ConstructionLogDefaultsRespVO getDefaults(Long projectId, LocalDate logDate) {
        ErpProjectDO project = projectService.validateProjectExists(projectId);
        LocalDate effectiveDate = logDate != null ? logDate : LocalDate.now();
        ErpConstructionLogDO latest = constructionLogMapper.selectLatestByProjectId(projectId);

        ConstructionLogDefaultsRespVO resp = new ConstructionLogDefaultsRespVO();
        resp.setLogNo(latest != null && StrUtil.isNotBlank(latest.getLogNo())
                ? latest.getLogNo().trim() : DEFAULT_LOG_NO);
        resp.setEngineeringName(latest != null && StrUtil.isNotBlank(latest.getEngineeringName())
                ? latest.getEngineeringName().trim() : StrUtil.nullToEmpty(project.getName()));
        resp.setConstructionUnit(latest != null && StrUtil.isNotBlank(latest.getConstructionUnit())
                ? latest.getConstructionUnit().trim() : DEFAULT_CONSTRUCTION_UNIT);

        ConstructionLogMaterialPullRespVO pulled = buildPulledMaterials(projectId, effectiveDate);
        resp.setDailyArrivalText(pulled.getDailyArrivalText());
        resp.setMaterials(pulled.getMaterials());
        return resp;
    }

    @Override
    public ConstructionLogMaterialPullRespVO pullMaterials(Long projectId, LocalDate logDate) {
        projectService.validateProjectExists(projectId);
        LocalDate effectiveDate = logDate != null ? logDate : LocalDate.now();
        return buildPulledMaterials(projectId, effectiveDate);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createConstructionLog(ConstructionLogSaveReqVO createReqVO) {
        ErpProjectDO project = projectService.validateProjectExists(createReqVO.getProjectId());
        String weatherJoined = normalizeAndValidateWeather(createReqVO.getWeatherTypes());
        LocalDate logDate = createReqVO.getLogDate() != null ? createReqVO.getLogDate() : LocalDate.now();

        ErpConstructionLogDO latest = null;
        if (StrUtil.isBlank(createReqVO.getLogNo())
                || StrUtil.isBlank(createReqVO.getEngineeringName())
                || StrUtil.isBlank(createReqVO.getConstructionUnit())) {
            latest = constructionLogMapper.selectLatestByProjectId(createReqVO.getProjectId());
        }

        String logNo = resolveWithFallback(createReqVO.getLogNo(),
                latest != null ? latest.getLogNo() : null, DEFAULT_LOG_NO);
        String engineeringName = resolveWithFallback(createReqVO.getEngineeringName(),
                latest != null ? latest.getEngineeringName() : null, StrUtil.nullToEmpty(project.getName()));
        String constructionUnit = resolveWithFallback(createReqVO.getConstructionUnit(),
                latest != null ? latest.getConstructionUnit() : null, DEFAULT_CONSTRUCTION_UNIT);

        ConstructionLogMaterialPullRespVO pulled = null;
        if (createReqVO.getMaterials() == null || createReqVO.getDailyArrivalText() == null) {
            pulled = buildPulledMaterials(createReqVO.getProjectId(), logDate);
        }

        String dailyArrivalText;
        if (createReqVO.getDailyArrivalText() != null) {
            dailyArrivalText = StrUtil.isBlank(createReqVO.getDailyArrivalText())
                    ? "/" : createReqVO.getDailyArrivalText().trim();
        } else {
            dailyArrivalText = pulled != null ? pulled.getDailyArrivalText() : "/";
        }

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
                .remark(StrUtil.nullToEmpty(createReqVO.getRemark()))
                .build();
        constructionLogMapper.insert(logDO);

        List<ErpConstructionLogMaterialDO> materialDOs = createReqVO.getMaterials() != null
                ? buildMaterialDOsFromReq(logDO.getId(), createReqVO.getMaterials())
                : buildMaterialDOsFromPulled(logDO.getId(), pulled != null ? pulled.getMaterials() : Collections.emptyList());
        if (CollUtil.isNotEmpty(materialDOs)) {
            constructionLogMaterialMapper.insertBatch(materialDOs);
        }
        return logDO.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConstructionLog(ConstructionLogSaveReqVO updateReqVO) {
        ErpConstructionLogDO existing = validateLogExists(updateReqVO.getId());
        ErpProjectDO project = projectService.validateProjectExists(updateReqVO.getProjectId());
        String weatherJoined = normalizeAndValidateWeather(updateReqVO.getWeatherTypes());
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
        constructionLogMapper.deleteById(id);
        constructionLogMaterialMapper.deleteByLogId(id);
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
        respVO.setMaterials(BeanUtils.toBean(materials, ConstructionLogMaterialRespVO.class));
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
        List<ErpConstructionLogMaterialDO> list = new ArrayList<>(reqs.size());
        for (int i = 0; i < reqs.size(); i++) {
            ConstructionLogMaterialSaveReqVO req = reqs.get(i);
            list.add(ErpConstructionLogMaterialDO.builder()
                    .logId(logId)
                    .sortOrder(req.getSortOrder() != null ? req.getSortOrder() : i + 1)
                    .sourceStockInId(req.getSourceStockInId())
                    .sourceStockInItemId(req.getSourceStockInItemId())
                    .materialName(StrUtil.nullToEmpty(req.getMaterialName()))
                    .positionNo(StrUtil.nullToEmpty(req.getPositionNo()))
                    .unit(StrUtil.nullToEmpty(req.getUnit()))
                    .quantity(req.getQuantity())
                    .qualityCertStatus(StrUtil.nullToEmpty(req.getQualityCertStatus()))
                    .arrivalDateText(StrUtil.nullToEmpty(req.getArrivalDateText()))
                    .isDailyArrival(Boolean.TRUE.equals(req.getIsDailyArrival()))
                    .strikethrough(Boolean.TRUE.equals(req.getStrikethrough()))
                    .remark(StrUtil.nullToEmpty(req.getRemark()))
                    .build());
        }
        return list;
    }

    private List<ErpConstructionLogMaterialDO> buildMaterialDOsFromPulled(Long logId,
                                                                           List<ConstructionLogMaterialRespVO> pulled) {
        if (CollUtil.isEmpty(pulled)) {
            return Collections.emptyList();
        }
        List<ErpConstructionLogMaterialDO> list = new ArrayList<>(pulled.size());
        for (int i = 0; i < pulled.size(); i++) {
            ConstructionLogMaterialRespVO item = pulled.get(i);
            list.add(ErpConstructionLogMaterialDO.builder()
                    .logId(logId)
                    .sortOrder(item.getSortOrder() != null ? item.getSortOrder() : i + 1)
                    .sourceStockInId(item.getSourceStockInId())
                    .sourceStockInItemId(item.getSourceStockInItemId())
                    .materialName(StrUtil.nullToEmpty(item.getMaterialName()))
                    .positionNo(StrUtil.nullToEmpty(item.getPositionNo()))
                    .unit(StrUtil.nullToEmpty(item.getUnit()))
                    .quantity(item.getQuantity())
                    .qualityCertStatus(StrUtil.nullToEmpty(item.getQualityCertStatus()))
                    .arrivalDateText(StrUtil.nullToEmpty(item.getArrivalDateText()))
                    .isDailyArrival(Boolean.TRUE.equals(item.getIsDailyArrival()))
                    .strikethrough(Boolean.TRUE.equals(item.getStrikethrough()))
                    .remark(StrUtil.nullToEmpty(item.getRemark()))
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
        ConstructionLogRespVO vo = BeanUtils.toBean(logDO, ConstructionLogRespVO.class);
        if (StrUtil.isNotBlank(logDO.getWeatherTypes())) {
            vo.setWeatherTypes(StrUtil.splitTrim(logDO.getWeatherTypes(), ','));
        } else {
            vo.setWeatherTypes(Collections.emptyList());
        }
        return vo;
    }

}
