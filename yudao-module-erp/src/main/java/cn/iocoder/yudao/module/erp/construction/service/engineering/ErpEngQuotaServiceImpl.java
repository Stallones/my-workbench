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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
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

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_CODE_SPEC_DUPLICATE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_DISABLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_IN_USE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_PRICE_INVALID;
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createQuota(EngQuotaSaveReqVO createReqVO) {
        // 1. 编码留空时自动生成 DE 流水
        String code = StrUtil.trimToNull(createReqVO.getCode());
        if (code == null) {
            code = noRedisDAO.generate(ErpNoRedisDAO.QUOTA_NO_PREFIX);
        }
        String spec = StrUtil.blankToDefault(createReqVO.getSpec(), "");
        // 2. 同一 (code, spec) 未删除数据唯一
        validateCodeSpecUnique(code, spec, null);
        // 3. 单价与状态
        BigDecimal unitPrice = normalizeAmount(createReqVO.getUnitPrice());
        if (unitPrice.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        Integer status = createReqVO.getStatus() != null
                ? createReqVO.getStatus() : CommonStatusEnum.ENABLE.getStatus();
        validateStatus(status);
        // 4. 插入
        ErpEngQuotaDO quota = ErpEngQuotaDO.builder()
                .code(code)
                .name(StrUtil.blankToDefault(createReqVO.getName(), ""))
                .category(StrUtil.blankToDefault(createReqVO.getCategory(), ""))
                .spec(spec)
                .material(StrUtil.blankToDefault(createReqVO.getMaterial(), ""))
                .unit(StrUtil.blankToDefault(createReqVO.getUnit(), ""))
                .unitPrice(unitPrice)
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
        // 2. 编码留空时保留原编码；同 (code, spec) 排除自身唯一
        String code = StrUtil.trimToNull(updateReqVO.getCode());
        if (code == null) {
            code = oldQuota.getCode();
        }
        String spec = StrUtil.blankToDefault(updateReqVO.getSpec(), "");
        validateCodeSpecUnique(code, spec, updateReqVO.getId());
        // 3. 单价与状态
        BigDecimal unitPrice = normalizeAmount(updateReqVO.getUnitPrice());
        if (unitPrice.signum() < 0) {
            throw exception(QUOTA_PRICE_INVALID);
        }
        Integer status = updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldQuota.getStatus();
        validateStatus(status);
        // 4. 更新
        ErpEngQuotaDO updateObj = ErpEngQuotaDO.builder()
                .id(updateReqVO.getId())
                .code(code)
                .name(StrUtil.blankToDefault(updateReqVO.getName(), ""))
                .category(StrUtil.blankToDefault(updateReqVO.getCategory(), ""))
                .spec(spec)
                .material(StrUtil.blankToDefault(updateReqVO.getMaterial(), ""))
                .unit(StrUtil.blankToDefault(updateReqVO.getUnit(), ""))
                .unitPrice(unitPrice)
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
        validateQuotaExists(id);
        // 2. 已被计量明细 / 变更签证明细 / 返工明细引用时禁止删除，提示改为停用
        boolean inUse = isPositive(measurementItemMapper.selectCount(
                ErpFinMeasurementItemDO::getQuotaId, id))
                || isPositive(changeOrderItemMapper.selectCountByQuotaId(id))
                || isPositive(reworkItemMapper.selectCountByQuotaId(id));
        if (inUse) {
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
        return buildQuotaRespVO(quota);
    }

    @Override
    public PageResult<EngQuotaRespVO> getQuotaPage(EngQuotaPageReqVO pageReqVO) {
        PageResult<ErpEngQuotaDO> pageResult = quotaMapper.selectPage(pageReqVO);
        List<EngQuotaRespVO> list = BeanUtils.toBean(pageResult.getList(), EngQuotaRespVO.class);
        list.forEach(this::fillStatusName);
        return new PageResult<>(list, pageResult.getTotal());
    }

    @Override
    public List<EngQuotaSimpleRespVO> getQuotaSimpleList() {
        return BeanUtils.toBean(quotaMapper.selectSimpleList(), EngQuotaSimpleRespVO.class);
    }

    private void validateCodeSpecUnique(String code, String spec, Long excludeId) {
        ErpEngQuotaDO existing = quotaMapper.selectByCodeAndSpec(code, spec);
        if (existing != null && !Objects.equals(existing.getId(), excludeId)) {
            throw exception(QUOTA_CODE_SPEC_DUPLICATE, code, spec);
        }
    }

    private static void validateStatus(Integer status) {
        if (!CommonStatusEnum.isEnable(status) && !CommonStatusEnum.isDisable(status)) {
            throw exception(QUOTA_STATUS_INVALID, status);
        }
    }

    private EngQuotaRespVO buildQuotaRespVO(ErpEngQuotaDO quota) {
        EngQuotaRespVO respVO = BeanUtils.toBean(quota, EngQuotaRespVO.class);
        fillStatusName(respVO);
        return respVO;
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
