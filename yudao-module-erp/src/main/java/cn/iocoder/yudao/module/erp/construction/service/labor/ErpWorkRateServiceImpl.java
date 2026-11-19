package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateListReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkRateDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkRateMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.construction.enums.WorkRateScopeTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 工价 Service 实现类
 */
@Service
@Validated
public class ErpWorkRateServiceImpl implements ErpWorkRateService {

    private static final Long ANY_WORK_TYPE_ID = 0L;

    @Resource
    private ErpWorkRateMapper workRateMapper;
    @Resource
    private ErpWorkerMapper workerMapper;
    @Resource
    private ErpTeamMapper teamMapper;
    @Resource
    private ErpWorkTypeMapper workTypeMapper;
    @Resource
    private ErpProjectMapper projectMapper;

    @Override
    public Long createWorkRate(WorkRateSaveReqVO createReqVO) {
        // 1. 校验字段、范围、工种、唯一
        Long workTypeId = createReqVO.getWorkTypeId() != null ? createReqVO.getWorkTypeId() : ANY_WORK_TYPE_ID;
        BigDecimal overtimeMultiplier = createReqVO.getOvertimeMultiplier() != null
                ? createReqVO.getOvertimeMultiplier() : BigDecimal.ONE;
        validateWorkRateFields(createReqVO.getScopeType(), createReqVO.getScopeId(), workTypeId,
                createReqVO.getUnitPrice(), overtimeMultiplier,
                createReqVO.getEffectiveFrom(), createReqVO.getEffectiveTo());
        validateScopeExists(createReqVO.getScopeType(), createReqVO.getScopeId());
        validateUnique(null, createReqVO.getScopeType(), createReqVO.getScopeId(), workTypeId,
                createReqVO.getEffectiveFrom());
        // 2. 插入
        ErpWorkRateDO workRate = BeanUtils.toBean(createReqVO, ErpWorkRateDO.class);
        workRate.setWorkTypeId(workTypeId);
        if (workRate.getOvertimeMultiplier() == null) {
            workRate.setOvertimeMultiplier(BigDecimal.ONE);
        }
        if (workRate.getVersion() == null) {
            workRate.setVersion(1);
        }
        if (workRate.getStatus() == null) {
            workRate.setStatus(0);
        }
        workRateMapper.insert(workRate);
        return workRate.getId();
    }

    @Override
    public void updateWorkRate(WorkRateSaveReqVO updateReqVO) {
        // 1. 校验存在；未传字段沿用旧值参与校验
        ErpWorkRateDO oldRate = validateWorkRateExists(updateReqVO.getId());
        String scopeType = StrUtil.blankToDefault(updateReqVO.getScopeType(), oldRate.getScopeType());
        Long scopeId = updateReqVO.getScopeId() != null ? updateReqVO.getScopeId() : oldRate.getScopeId();
        Long workTypeId = updateReqVO.getWorkTypeId() != null ? updateReqVO.getWorkTypeId() : oldRate.getWorkTypeId();
        BigDecimal unitPrice = updateReqVO.getUnitPrice() != null ? updateReqVO.getUnitPrice() : oldRate.getUnitPrice();
        BigDecimal overtimeMultiplier = updateReqVO.getOvertimeMultiplier() != null
                ? updateReqVO.getOvertimeMultiplier() : oldRate.getOvertimeMultiplier();
        LocalDate effectiveFrom = updateReqVO.getEffectiveFrom() != null
                ? updateReqVO.getEffectiveFrom() : oldRate.getEffectiveFrom();
        LocalDate effectiveTo = updateReqVO.getEffectiveTo() != null
                ? updateReqVO.getEffectiveTo() : oldRate.getEffectiveTo();
        validateWorkRateFields(scopeType, scopeId, workTypeId, unitPrice, overtimeMultiplier,
                effectiveFrom, effectiveTo);
        validateScopeExists(scopeType, scopeId);
        validateUnique(updateReqVO.getId(), scopeType, scopeId, workTypeId, effectiveFrom);
        // 2. 更新
        workRateMapper.updateById(BeanUtils.toBean(updateReqVO, ErpWorkRateDO.class));
    }

    @Override
    public void deleteWorkRate(Long id) {
        // 1. 校验存在
        validateWorkRateExists(id);
        // 2. 删除
        workRateMapper.deleteById(id);
    }

    @Override
    public ErpWorkRateDO validateWorkRateExists(Long id) {
        ErpWorkRateDO workRate = workRateMapper.selectById(id);
        if (workRate == null) {
            throw exception(WORK_RATE_NOT_EXISTS);
        }
        return workRate;
    }

    @Override
    public WorkRateRespVO getWorkRateVO(Long id) {
        return buildWorkRateRespVOList(Collections.singletonList(validateWorkRateExists(id))).get(0);
    }

    @Override
    public PageResult<WorkRateRespVO> getWorkRatePage(WorkRatePageReqVO pageReqVO) {
        PageResult<ErpWorkRateDO> pageResult = workRateMapper.selectPage(pageReqVO);
        List<WorkRateRespVO> voList = buildWorkRateRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    public List<WorkRateRespVO> getWorkRateList(WorkRateListReqVO reqVO) {
        return buildWorkRateRespVOList(workRateMapper.selectListByReqVO(reqVO));
    }

    @Override
    public ErpWorkRateDO resolveRate(Long workerId, Long teamId, Long workTypeId, Long projectId,
                                           LocalDate workDate) {
        // 1. 工作日期必填
        if (workDate == null) {
            throw exception(WORK_RATE_EFFECTIVE_INVALID);
        }
        // 2. 查询候选 + Java 过滤排序，找到优先级最高的一条
        List<ErpWorkRateDO> candidates = workRateMapper.selectListByScope(
                workerId, teamId, workTypeId, projectId, workDate);
        Comparator<ErpWorkRateDO> comparator = Comparator
                .comparingInt((ErpWorkRateDO rate) -> WorkRateScopeTypeEnum.getPriority(rate.getScopeType()))
                .thenComparing(ErpWorkRateDO::getEffectiveFrom, Comparator.<LocalDate>reverseOrder())
                .thenComparing(rate -> rate.getVersion() != null ? rate.getVersion() : 0,
                        Comparator.<Integer>reverseOrder())
                .thenComparing(ErpWorkRateDO::getId,
                        Comparator.nullsLast(Comparator.<Long>reverseOrder()));
        return candidates.stream()
                .filter(rate -> isApplicable(rate, workerId, teamId, workTypeId, projectId, workDate))
                .min(comparator)
                .orElseThrow(() -> exception(WORK_RATE_NOT_FOUND,
                        workerId, teamId, workTypeId, projectId, workDate));
    }

    /**
     * 判断工价版本是否适用于指定工人/班组/工种/项目/日期
     *
     * Mapper 已经做了一次过滤，这里再做一次防御性校验，保证解析逻辑独立可测。
     */
    private boolean isApplicable(ErpWorkRateDO rate, Long workerId, Long teamId, Long workTypeId,
                                 Long projectId, LocalDate workDate) {
        // 1. 状态、生效日期
        if (!Objects.equals(rate.getStatus(), 0)) {
            return false;
        }
        if (rate.getEffectiveFrom() == null || rate.getEffectiveFrom().isAfter(workDate)) {
            return false;
        }
        if (rate.getEffectiveTo() != null && rate.getEffectiveTo().isBefore(workDate)) {
            return false;
        }
        // 2. 工种匹配：0 表示不限工种
        Long rateWorkTypeId = rate.getWorkTypeId() != null ? rate.getWorkTypeId() : ANY_WORK_TYPE_ID;
        if (!ANY_WORK_TYPE_ID.equals(rateWorkTypeId) && !rateWorkTypeId.equals(workTypeId)) {
            return false;
        }
        // 3. 范围匹配
        if (WorkRateScopeTypeEnum.WORKER.getType().equals(rate.getScopeType())) {
            return workerId != null && workerId.equals(rate.getScopeId());
        }
        if (WorkRateScopeTypeEnum.TEAM.getType().equals(rate.getScopeType())) {
            return teamId != null && teamId.equals(rate.getScopeId());
        }
        if (WorkRateScopeTypeEnum.WORK_TYPE.getType().equals(rate.getScopeType())) {
            return workTypeId != null && workTypeId.equals(rate.getScopeId());
        }
        if (WorkRateScopeTypeEnum.PROJECT.getType().equals(rate.getScopeType())) {
            return projectId != null && projectId.equals(rate.getScopeId());
        }
        return false;
    }

    private void validateWorkRateFields(String scopeType, Long scopeId, Long workTypeId,
                                        BigDecimal unitPrice, BigDecimal overtimeMultiplier,
                                        LocalDate effectiveFrom, LocalDate effectiveTo) {
        // 1. 范围类型、范围编号
        if (!WorkRateScopeTypeEnum.isValid(scopeType) || scopeId == null) {
            throw exception(WORK_RATE_SCOPE_INVALID, scopeType, scopeId);
        }
        // 2. 金额
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) <= 0
                || overtimeMultiplier == null || overtimeMultiplier.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(WORK_RATE_AMOUNT_INVALID);
        }
        // 3. 生效区间
        if (effectiveFrom == null || (effectiveTo != null && effectiveTo.isBefore(effectiveFrom))) {
            throw exception(WORK_RATE_EFFECTIVE_INVALID);
        }
        // 4. 工种存在
        if (!ANY_WORK_TYPE_ID.equals(workTypeId) && workTypeMapper.selectById(workTypeId) == null) {
            throw exception(WORK_TYPE_NOT_EXISTS);
        }
    }

    private void validateScopeExists(String scopeType, Long scopeId) {
        if (WorkRateScopeTypeEnum.WORKER.getType().equals(scopeType)) {
            if (workerMapper.selectById(scopeId) == null) {
                throw exception(WORK_RATE_SCOPE_INVALID, scopeType, scopeId);
            }
        } else if (WorkRateScopeTypeEnum.TEAM.getType().equals(scopeType)) {
            if (teamMapper.selectById(scopeId) == null) {
                throw exception(WORK_RATE_SCOPE_INVALID, scopeType, scopeId);
            }
        } else if (WorkRateScopeTypeEnum.WORK_TYPE.getType().equals(scopeType)) {
            if (workTypeMapper.selectById(scopeId) == null) {
                throw exception(WORK_RATE_SCOPE_INVALID, scopeType, scopeId);
            }
        } else if (WorkRateScopeTypeEnum.PROJECT.getType().equals(scopeType)) {
            if (projectMapper.selectById(scopeId) == null) {
                throw exception(WORK_RATE_SCOPE_INVALID, scopeType, scopeId);
            }
        }
    }

    private void validateUnique(Long id, String scopeType, Long scopeId, Long workTypeId,
                                LocalDate effectiveFrom) {
        ErpWorkRateDO workRate = workRateMapper.selectByUnique(scopeType, scopeId, workTypeId, effectiveFrom);
        if (workRate != null && !workRate.getId().equals(id)) {
            throw exception(WORK_RATE_DUPLICATE, scopeType, scopeId, workTypeId, effectiveFrom);
        }
    }

    /**
     * 将工价 DO 列表转换为 VO，并批量填充范围名称、工种名称
     *
     * @param list 工价列表
     * @return 工价 VO 列表
     */
    private List<WorkRateRespVO> buildWorkRateRespVOList(List<ErpWorkRateDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 按范围类型批量加载名称
        Map<Long, ErpWorkerDO> workerMap = loadMap(
                convertSet(list, rate -> WorkRateScopeTypeEnum.WORKER.getType().equals(rate.getScopeType())
                        ? rate.getScopeId() : null),
                workerMapper::selectByIds, ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = loadMap(
                convertSet(list, rate -> WorkRateScopeTypeEnum.TEAM.getType().equals(rate.getScopeType())
                        ? rate.getScopeId() : null),
                teamMapper::selectByIds, ErpTeamDO::getId);
        Map<Long, ErpWorkTypeDO> scopeWorkTypeMap = loadMap(
                convertSet(list, rate -> WorkRateScopeTypeEnum.WORK_TYPE.getType().equals(rate.getScopeType())
                        ? rate.getScopeId() : null),
                workTypeMapper::selectByIds, ErpWorkTypeDO::getId);
        Map<Long, ErpProjectDO> projectMap = loadMap(
                convertSet(list, rate -> WorkRateScopeTypeEnum.PROJECT.getType().equals(rate.getScopeType())
                        ? rate.getScopeId() : null),
                projectMapper::selectByIds, ErpProjectDO::getId);
        // 2. 批量加载工价上的工种名称
        Map<Long, ErpWorkTypeDO> workTypeMap = loadMap(
                convertSet(list, rate -> ANY_WORK_TYPE_ID.equals(rate.getWorkTypeId()) ? null : rate.getWorkTypeId()),
                workTypeMapper::selectByIds, ErpWorkTypeDO::getId);
        // 3. 转换并填充
        return BeanUtils.toBean(list, WorkRateRespVO.class, vo -> {
            if (WorkRateScopeTypeEnum.WORKER.getType().equals(vo.getScopeType())) {
                ErpWorkerDO worker = workerMap.get(vo.getScopeId());
                if (worker != null) {
                    vo.setScopeName(worker.getName());
                }
            } else if (WorkRateScopeTypeEnum.TEAM.getType().equals(vo.getScopeType())) {
                ErpTeamDO team = teamMap.get(vo.getScopeId());
                if (team != null) {
                    vo.setScopeName(team.getName());
                }
            } else if (WorkRateScopeTypeEnum.WORK_TYPE.getType().equals(vo.getScopeType())) {
                ErpWorkTypeDO workType = scopeWorkTypeMap.get(vo.getScopeId());
                if (workType != null) {
                    vo.setScopeName(workType.getName());
                }
            } else if (WorkRateScopeTypeEnum.PROJECT.getType().equals(vo.getScopeType())) {
                ErpProjectDO project = projectMap.get(vo.getScopeId());
                if (project != null) {
                    vo.setScopeName(project.getName());
                }
            }
            if (ANY_WORK_TYPE_ID.equals(vo.getWorkTypeId())) {
                vo.setWorkTypeName("不限工种");
            } else {
                ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
                if (workType != null) {
                    vo.setWorkTypeName(workType.getName());
                }
            }
        });
    }

    private <T> Map<Long, T> loadMap(Set<Long> ids, java.util.function.Function<Collection<Long>, List<T>> loader,
                                     java.util.function.Function<T, Long> idGetter) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(loader.apply(ids), idGetter);
    }

}
