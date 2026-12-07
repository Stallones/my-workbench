package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpFinCostCodeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 成本科目 Service 实现类
 */
@Service
@Validated
public class ErpCostCodeServiceImpl implements ErpCostCodeService {

    @Resource
    private ErpFinCostCodeMapper costCodeMapper;
    @Resource
    private ErpProjectCostMapper projectCostMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public Long createCostCode(CostCodeSaveReqVO createReqVO) {
        // 1. 校验父科目、成本类型、状态
        Long parentId = createReqVO.getParentId() != null ? createReqVO.getParentId() : 0L;
        validateParent(null, parentId);
        validateCostType(createReqVO.getCostType());
        Integer status = createReqVO.getStatus() != null ? createReqVO.getStatus() : CommonStatusEnum.ENABLE.getStatus();
        validateStatus(status);
        // 2. 插入：编码由后端生成，忽略请求传入值
        ErpFinCostCodeDO costCode = BeanUtils.toBean(createReqVO, ErpFinCostCodeDO.class);
        costCode.setCode(noRedisDAO.generate(ErpNoRedisDAO.COST_CODE_NO_PREFIX));
        costCode.setParentId(parentId);
        costCode.setStatus(status);
        costCodeMapper.insert(costCode);
        return costCode.getId();
    }

    @Override
    public void updateCostCode(CostCodeSaveReqVO updateReqVO) {
        // 1. 校验存在
        validateCostCodeExists(updateReqVO.getId());
        // 2. 校验父科目、成本类型、状态
        Long parentId = updateReqVO.getParentId() != null ? updateReqVO.getParentId() : 0L;
        validateParent(updateReqVO.getId(), parentId);
        validateCostType(updateReqVO.getCostType());
        Integer status = updateReqVO.getStatus() != null ? updateReqVO.getStatus() : CommonStatusEnum.ENABLE.getStatus();
        validateStatus(status);
        // 3. 更新：编码不允许修改，置空后 updateById 会保留数据库原值
        ErpFinCostCodeDO updateObj = BeanUtils.toBean(updateReqVO, ErpFinCostCodeDO.class);
        updateObj.setCode(null);
        updateObj.setParentId(parentId);
        updateObj.setStatus(status);
        costCodeMapper.updateById(updateObj);
    }

    @Override
    public void deleteCostCode(Long id) {
        // 1. 校验存在
        validateCostCodeExists(id);
        // 2. 存在子科目时拒绝删除
        if (costCodeMapper.selectCountByParentId(id) > 0) {
            throw exception(COST_CODE_DELETE_FAIL_HAS_CHILDREN, id);
        }
        // 3. 已被项目成本引用时拒绝删除
        if (projectCostMapper.selectCountByCostCodeId(id) > 0) {
            throw exception(COST_CODE_DELETE_FAIL_HAS_COST, id);
        }
        // 4. 删除
        costCodeMapper.deleteById(id);
    }

    @Override
    public ErpFinCostCodeDO validateCostCodeExists(Long id) {
        ErpFinCostCodeDO costCode = costCodeMapper.selectById(id);
        if (costCode == null) {
            throw exception(COST_CODE_NOT_EXISTS);
        }
        return costCode;
    }

    @Override
    public List<ErpFinCostCodeDO> getCostCodeList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return costCodeMapper.selectByIds(ids);
    }

    @Override
    public List<ErpFinCostCodeDO> getCostCodeListByStatus(Integer status) {
        return costCodeMapper.selectListByStatus(status);
    }

    @Override
    public PageResult<CostCodeRespVO> getCostCodePage(CostCodePageReqVO pageReqVO) {
        PageResult<ErpFinCostCodeDO> pageResult = costCodeMapper.selectPage(pageReqVO);
        return BeanUtils.toBean(pageResult, CostCodeRespVO.class);
    }

    private void validateParent(Long id, Long parentId) {
        // 0 表示一级科目
        if (parentId == null || parentId == 0L) {
            return;
        }
        // 父科目不能是自身
        if (Objects.equals(parentId, id)) {
            throw exception(COST_CODE_PARENT_INVALID, parentId);
        }
        // 父科目必须存在且为一级科目；已有子科目的科目不能再挂到其它科目下
        ErpFinCostCodeDO parent = costCodeMapper.selectById(parentId);
        boolean hasChildren = id != null && costCodeMapper.selectCountByParentId(id) > 0;
        if (parent == null || !Objects.equals(parent.getParentId(), 0L) || hasChildren) {
            throw exception(COST_CODE_PARENT_INVALID, parentId);
        }
    }

    private void validateCostType(String costType) {
        if (!CostTypeEnum.isValid(costType)) {
            throw exception(COST_CODE_COST_TYPE_INVALID, costType);
        }
    }

    private void validateStatus(Integer status) {
        if (!CommonStatusEnum.isEnable(status) && !CommonStatusEnum.isDisable(status)) {
            throw exception(COST_CODE_STATUS_INVALID, status);
        }
    }

}
