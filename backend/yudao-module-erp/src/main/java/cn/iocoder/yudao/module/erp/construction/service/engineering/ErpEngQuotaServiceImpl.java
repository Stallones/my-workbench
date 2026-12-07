package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpContractService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_CODE_SPEC_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_CONTRACT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_DISABLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_IN_USE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PRICE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PROJECT_CONTRACT_LOCKED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PROJECT_CONTRACT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_STATUS_INVALID;

/**
 * erp 企业/清单外定额库 Service 实现类
 */
@Service
@Validated
public class ErpEngQuotaServiceImpl implements ErpEngQuotaService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpEngQuotaMapper quotaMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Resource
    private ErpEngReworkItemMapper reworkItemMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpContractService contractService;
    @Resource
    private ErpProjectService projectService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createQuota(EngQuotaSaveReqVO createReqVO) {
        // 1. 编码留空时自动生成 DE 流水
        String code = StrUtil.trimToNull(createReqVO.getCode());
        if (code == null) {
            code = noRedisDAO.generate(ErpNoRedisDAO.QUOTA_NO_PREFIX);
        }
        String spec = StrUtil.blankToDefault(createReqVO.getSpec(), "");
        // 2. 项目 + 业主合同必填且有效
        Long projectId = createReqVO.getProjectId();
        Long contractId = createReqVO.getContractId();
        validateProjectContract(projectId, contractId, false);
        // 3. 同一合同内 (code, spec) 未删除数据唯一
        validateCodeSpecUnique(contractId, code, spec, null);
        // 4. 单价、工程量、金额与状态
        BigDecimal unitPrice = normalizeAmount(createReqVO.getUnitPrice());
        if (unitPrice.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        BigDecimal quantity = normalizeAmount(createReqVO.getQuantity());
        if (quantity.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        Integer status = createReqVO.getStatus() != null
                ? createReqVO.getStatus() : CommonStatusEnum.ENABLE.getStatus();
        validateStatus(status);
        // 5. 插入
        ErpEngQuotaDO quota = ErpEngQuotaDO.builder()
                .projectId(projectId)
                .contractId(contractId)
                .groupName(StrUtil.blankToDefault(createReqVO.getGroupName(), ""))
                .code(code)
                .name(StrUtil.blankToDefault(createReqVO.getName(), ""))
                .category(StrUtil.blankToDefault(createReqVO.getCategory(), "OTHER"))
                .spec(spec)
                .material(StrUtil.blankToDefault(createReqVO.getMaterial(), ""))
                .unit(StrUtil.blankToDefault(createReqVO.getUnit(), ""))
                .unitPrice(unitPrice)
                .quantity(quantity)
                .amount(normalizeAmount(quantity.multiply(unitPrice)))
                .measuredQuantity(BigDecimal.ZERO)
                .measuredAmount(BigDecimal.ZERO)
                .sort(createReqVO.getSort() != null ? createReqVO.getSort() : 0)
                .sourceDesc(StrUtil.blankToDefault(createReqVO.getSourceDesc(), ""))
                .status(status)
                .remark(StrUtil.blankToDefault(createReqVO.getRemark(), ""))
                .build();
        quotaMapper.insert(quota);
        return quota.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateQuota(EngQuotaSaveReqVO updateReqVO) {
        // 1. 校验存在
        ErpEngQuotaDO oldQuota = validateQuotaExists(updateReqVO.getId());
        // 2. 项目/合同：历史 (project_id = 0, contract_id = 0) 的记录允许继续保持 (0, 0)，其余必须有效
        Long oldProjectId = oldQuota.getProjectId() != null ? oldQuota.getProjectId() : 0L;
        Long oldContractId = oldQuota.getContractId() != null ? oldQuota.getContractId() : 0L;
        Long projectId = updateReqVO.getProjectId() != null ? updateReqVO.getProjectId() : oldProjectId;
        Long contractId = updateReqVO.getContractId() != null ? updateReqVO.getContractId() : oldContractId;
        boolean legacy = oldContractId == 0;
        if (legacy && projectId == 0 && contractId == 0) {
            projectId = 0L;
            contractId = 0L;
        } else {
            validateProjectContract(projectId, contractId, false);
        }
        if (isLocked(oldQuota)
                && (!Objects.equals(projectId, oldProjectId)
                || !Objects.equals(contractId, oldContractId))) {
            throw exception(QUOTA_PROJECT_CONTRACT_LOCKED, oldQuota.getId());
        }
        // 3. 编码留空时保留原编码；同合同 (code, spec) 排除自身唯一
        String code = StrUtil.trimToNull(updateReqVO.getCode());
        if (code == null) {
            code = oldQuota.getCode();
        }
        String spec = StrUtil.blankToDefault(updateReqVO.getSpec(), "");
        validateCodeSpecUnique(contractId, code, spec, updateReqVO.getId());
        // 4. 单价、工程量、金额与状态
        BigDecimal unitPrice = updateReqVO.getUnitPrice() != null
                ? normalizeAmount(updateReqVO.getUnitPrice()) : nullToZero(oldQuota.getUnitPrice());
        if (unitPrice.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        BigDecimal quantity = updateReqVO.getQuantity() != null
                ? normalizeAmount(updateReqVO.getQuantity()) : nullToZero(oldQuota.getQuantity());
        if (quantity.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        Integer status = updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldQuota.getStatus();
        validateStatus(status);
        // 5. 更新
        ErpEngQuotaDO updateObj = ErpEngQuotaDO.builder()
                .id(updateReqVO.getId())
                .projectId(projectId)
                .contractId(contractId)
                .groupName(StrUtil.blankToDefault(updateReqVO.getGroupName(), ""))
                .code(code)
                .name(StrUtil.blankToDefault(updateReqVO.getName(), ""))
                .category(StrUtil.blankToDefault(updateReqVO.getCategory(), "OTHER"))
                .spec(spec)
                .material(StrUtil.blankToDefault(updateReqVO.getMaterial(), ""))
                .unit(StrUtil.blankToDefault(updateReqVO.getUnit(), ""))
                .unitPrice(unitPrice)
                .quantity(quantity)
                .amount(normalizeAmount(quantity.multiply(unitPrice)))
                .sort(updateReqVO.getSort() != null ? updateReqVO.getSort() : oldQuota.getSort())
                .sourceDesc(StrUtil.blankToDefault(updateReqVO.getSourceDesc(), ""))
                .status(status)
                .remark(StrUtil.blankToDefault(updateReqVO.getRemark(), ""))
                .build();
        quotaMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateQuotaStatus(Long id, Integer status) {
        validateStatus(status);
        validateQuotaExists(id);
        quotaMapper.updateById(ErpEngQuotaDO.builder().id(id).status(status).build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteQuota(Long id) {
        // 1. 校验存在
        ErpEngQuotaDO quota = validateQuotaExists(id);
        // 2. 已被引用或已有累计计量时禁止删除，提示改为停用
        if (isLocked(quota)) {
            throw exception(QUOTA_IN_USE, id);
        }
        // 3. 逻辑删除
        quotaMapper.deleteById(id);
    }

    @Override
    public ErpEngQuotaDO validateQuotaExists(Long id) {
        ErpEngQuotaDO quota = id != null ? quotaMapper.selectById(id) : null;
        if (quota == null) {
            throw exception(QUOTA_NOT_EXISTS);
        }
        return quota;
    }

    @Override
    public ErpEngQuotaDO validateQuotaEnabled(Long id) {
        ErpEngQuotaDO quota = validateQuotaExists(id);
        if (!CommonStatusEnum.isEnable(quota.getStatus())) {
            throw exception(QUOTA_DISABLED, id);
        }
        return quota;
    }

    @Override
    public ErpEngQuotaDO getQuotaDO(Long id) {
        return validateQuotaExists(id);
    }

    @Override
    public List<ErpEngQuotaDO> getQuotaList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return quotaMapper.selectListByIds(ids);
    }

    @Override
    public Map<Long, ErpEngQuotaDO> getQuotaMap(Collection<Long> ids) {
        return convertMap(getQuotaList(ids), ErpEngQuotaDO::getId);
    }

    @Override
    public EngQuotaRespVO getQuota(Long id) {
        ErpEngQuotaDO quota = validateQuotaExists(id);
        return buildQuotaRespVOList(Collections.singletonList(quota)).get(0);
    }

    @Override
    public PageResult<EngQuotaRespVO> getQuotaPage(EngQuotaPageReqVO pageReqVO) {
        PageResult<ErpEngQuotaDO> pageResult = quotaMapper.selectPage(pageReqVO);
        return new PageResult<>(buildQuotaRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<EngQuotaSimpleRespVO> getQuotaSimpleList() {
        return getQuotaSimpleList(null, null, null);
    }

    @Override
    public List<EngQuotaSimpleRespVO> getQuotaSimpleList(Long projectId, Long contractId, String keyword) {
        return BeanUtils.toBean(quotaMapper.selectSimpleList(projectId, contractId, keyword),
                EngQuotaSimpleRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void accumulateMeasured(Long quotaId, BigDecimal quantityDelta, BigDecimal amountDelta) {
        ErpEngQuotaDO quota = quotaMapper.selectByIdForUpdate(quotaId);
        if (quota == null) {
            throw exception(QUOTA_NOT_EXISTS);
        }
        BigDecimal newQuantity = nullToZero(quota.getMeasuredQuantity()).add(nullToZero(quantityDelta));
        BigDecimal newAmount = nullToZero(quota.getMeasuredAmount()).add(nullToZero(amountDelta));
        if (newQuantity.signum() < 0) {
            newQuantity = BigDecimal.ZERO;
        }
        if (newAmount.signum() < 0) {
            newAmount = BigDecimal.ZERO;
        }
        quotaMapper.updateById(ErpEngQuotaDO.builder()
                .id(quotaId)
                .measuredQuantity(normalizeAmount(newQuantity))
                .measuredAmount(normalizeAmount(newAmount))
                .build());
    }

    private void validateCodeSpecUnique(Long contractId, String code, String spec, Long excludeId) {
        ErpEngQuotaDO existing = quotaMapper.selectByContractCodeSpec(contractId, code, spec);
        if (existing != null && !Objects.equals(existing.getId(), excludeId)) {
            throw exception(QUOTA_CODE_SPEC_DUPLICATE, code, spec);
        }
    }

    /**
     * 新录入要求项目 + 有效业主/补充合同；历史通用定额（contractId = 0）编辑时兼容。
     */
    private void validateProjectContract(Long projectId, Long contractId, boolean allowLegacy) {
        if (allowLegacy && (contractId == null || contractId == 0)) {
            return;
        }
        if (projectId == null || projectId <= 0 || contractId == null || contractId <= 0) {
            throw exception(QUOTA_PROJECT_CONTRACT_REQUIRED);
        }
        projectService.validateProjectExists(projectId);
        ErpContractDO contract = contractService.validateContractExists(contractId);
        if (!Objects.equals(contract.getProjectId(), projectId)
                || (!ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                && !ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()))
                || !ContractStatusEnum.EFFECTIVE.getStatus().equals(contract.getStatus())) {
            throw exception(QUOTA_CONTRACT_INVALID, contractId);
        }
    }

    /**
     * 已被任意未作废计量/变更/返工明细引用，或已有累计审定量的定额不可删除、不可变更项目/合同。
     */
    private boolean isLocked(ErpEngQuotaDO quota) {
        return nullToZero(quota.getMeasuredQuantity()).signum() > 0
                || isPositive(measurementItemMapper.selectCountActiveByQuotaId(quota.getId()))
                || isPositive(changeOrderItemMapper.selectCountActiveByQuotaId(quota.getId()))
                || isPositive(reworkItemMapper.selectCountActiveByQuotaId(quota.getId()));
    }

    private static void validateStatus(Integer status) {
        if (!CommonStatusEnum.isEnable(status) && !CommonStatusEnum.isDisable(status)) {
            throw exception(QUOTA_STATUS_INVALID, status);
        }
    }

    private List<EngQuotaRespVO> buildQuotaRespVOList(List<ErpEngQuotaDO> quotas) {
        List<EngQuotaRespVO> list = BeanUtils.toBean(quotas, EngQuotaRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Set<Long> projectIds = list.stream().map(EngQuotaRespVO::getProjectId)
                .filter(id -> id != null && id > 0).collect(Collectors.toSet());
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Set<Long> contractIds = list.stream().map(EngQuotaRespVO::getContractId)
                .filter(id -> id != null && id > 0).collect(Collectors.toSet());
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? Collections.emptyMap()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        list.forEach(vo -> {
            fillStatusName(vo);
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

    private void fillStatusName(EngQuotaRespVO respVO) {
        respVO.setStatusName(CommonStatusEnum.isEnable(respVO.getStatus())
                ? CommonStatusEnum.ENABLE.getName() : CommonStatusEnum.DISABLE.getName());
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
