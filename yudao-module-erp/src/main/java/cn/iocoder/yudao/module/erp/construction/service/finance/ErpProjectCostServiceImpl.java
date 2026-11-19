package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_COST_TYPE_INVALID;

/**
 * erp 项目成本 Service 实现类
 */
@Service
@Validated
public class ErpProjectCostServiceImpl implements ErpProjectCostService {

    @Resource
    private ErpProjectCostMapper projectCostMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpCostCodeService costCodeService;

    @Override
    public Long addCost(ProjectCostSaveReqVO createReqVO) {
        // 1. 校验项目、成本类型、成本科目、金额
        projectService.validateProjectExists(createReqVO.getProjectId());
        if (!CostTypeEnum.isValid(createReqVO.getCostType())) {
            throw exception(PROJECT_COST_COST_TYPE_INVALID, createReqVO.getCostType());
        }
        Long costCodeId = createReqVO.getCostCodeId() != null ? createReqVO.getCostCodeId() : 0L;
        Long sourceItemId = createReqVO.getSourceItemId() != null ? createReqVO.getSourceItemId() : 0L;
        if (costCodeId != 0L) {
            costCodeService.validateCostCodeExists(costCodeId);
        }
        if (createReqVO.getAmount() == null
                || createReqVO.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_COST_AMOUNT_INVALID);
        }
        // 2. 幂等：相同来源 + 成本科目已入账时，直接返回已存在的成本编号
        ErpProjectCostDO exists = projectCostMapper.selectBySource(createReqVO.getSourceType(),
                createReqVO.getSourceId(), sourceItemId, costCodeId);
        if (exists != null) {
            return exists.getId();
        }
        // 3. 插入正向成本
        ErpProjectCostDO cost = BeanUtils.toBean(createReqVO, ErpProjectCostDO.class);
        cost.setCostCodeId(costCodeId);
        cost.setSourceItemId(sourceItemId);
        cost.setDirection(1);
        projectCostMapper.insert(cost);
        return cost.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseCost(String sourceType, Long sourceId) {
        // 1. 查询该来源尚未被反冲的正向成本
        List<ErpProjectCostDO> costList = projectCostMapper.selectListUnreversedBySource(sourceType, sourceId);
        insertReversalEntries(costList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseCostBySourceItem(String sourceType, Long sourceId, Long sourceItemId) {
        // 仅反冲指定来源明细，避免影响同一付款单的其他明细成本
        List<ErpProjectCostDO> costList = projectCostMapper.selectListUnreversedBySourceItem(
                sourceType, sourceId, sourceItemId);
        insertReversalEntries(costList);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reactivateCost(String sourceType, Long sourceId, Long sourceItemId) {
        // 逻辑删除反向分录，使原正向成本重新成为未反冲；首次过账时为 0 行，无副作用
        projectCostMapper.reactivateBySourceItem(sourceType, sourceId, sourceItemId);
    }

    private void insertReversalEntries(List<ErpProjectCostDO> costList) {
        if (CollUtil.isEmpty(costList)) {
            return;
        }
        // 逐条插入反向分录；直接调用 Mapper，绕过 addCost 的正数校验
        for (ErpProjectCostDO original : costList) {
            ErpProjectCostDO reversal = ErpProjectCostDO.builder()
                    .projectId(original.getProjectId())
                    .costType(original.getCostType())
                    .costCodeId(original.getCostCodeId())
                    .sourceType(original.getSourceType())
                    .sourceId(original.getSourceId())
                    .sourceItemId(original.getSourceItemId())
                    .amount(original.getAmount().negate().setScale(6, RoundingMode.HALF_UP))
                    .businessDate(original.getBusinessDate())
                    .direction(-1)
                    .reversalOf(original.getId())
                    .remark(original.getRemark())
                    .build();
            projectCostMapper.insert(reversal);
        }
    }

    @Override
    public PageResult<ProjectCostRespVO> getProjectCostPage(ProjectCostPageReqVO pageReqVO) {
        PageResult<ErpProjectCostDO> pageResult = projectCostMapper.selectPage(pageReqVO);
        List<ErpProjectCostDO> list = pageResult.getList();
        if (CollUtil.isEmpty(list)) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }
        // 拼接项目名称、成本科目名称
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpProjectCostDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpFinCostCodeDO> costCodeMap = convertMap(
                costCodeService.getCostCodeList(convertSet(list, ErpProjectCostDO::getCostCodeId)),
                ErpFinCostCodeDO::getId);
        List<ProjectCostRespVO> voList = BeanUtils.toBean(list, ProjectCostRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpFinCostCodeDO costCode = costCodeMap.get(vo.getCostCodeId());
            if (costCode != null) {
                vo.setCostCodeName(costCode.getName());
            }
        });
        return new PageResult<>(voList, pageResult.getTotal());
    }

}
