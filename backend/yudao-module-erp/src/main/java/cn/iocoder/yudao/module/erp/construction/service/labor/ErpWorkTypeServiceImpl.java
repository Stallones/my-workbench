package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkTypeStatusEnum;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 工种 Service 实现类
 */
@Service
@Validated
public class ErpWorkTypeServiceImpl implements ErpWorkTypeService {

    @Resource
    private ErpWorkTypeMapper workTypeMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;

    @Override
    public Long createWorkType(WorkTypeSaveReqVO createReqVO) {
        // 1. 校验状态、默认日工价
        validateWorkTypeStatus(createReqVO.getStatus());
        validateDailyWage(createReqVO.getDefaultDailyWage());
        // 2. 插入：编码由后端生成，忽略请求传入值
        ErpWorkTypeDO workType = BeanUtils.toBean(createReqVO, ErpWorkTypeDO.class);
        workType.setCode(noRedisDAO.generate(ErpNoRedisDAO.WORK_TYPE_NO_PREFIX));
        if (workType.getStatus() == null) {
            workType.setStatus(WorkTypeStatusEnum.NORMAL.getStatus());
        }
        if (workType.getSort() == null) {
            workType.setSort(0);
        }
        if (workType.getDefaultDailyWage() == null) {
            workType.setDefaultDailyWage(BigDecimal.ZERO);
        }
        workTypeMapper.insert(workType);
        return workType.getId();
    }

    @Override
    public void updateWorkType(WorkTypeSaveReqVO updateReqVO) {
        // 1. 校验存在、状态合法、默认日工价
        validateWorkTypeExists(updateReqVO.getId());
        validateWorkTypeStatus(updateReqVO.getStatus());
        validateDailyWage(updateReqVO.getDefaultDailyWage());
        // 2. 更新：编码不允许修改，置空后 updateById 会保留数据库原值
        ErpWorkTypeDO updateObj = BeanUtils.toBean(updateReqVO, ErpWorkTypeDO.class);
        updateObj.setCode(null);
        workTypeMapper.updateById(updateObj);
    }

    @Override
    public void deleteWorkType(Long id) {
        // 1. 校验存在
        validateWorkTypeExists(id);
        // 2. 有效业务引用存在时提示改为停用
        if (referenceMapper.countWorkTypeReferences(id) > 0) {
            throw exception(WORK_TYPE_DELETE_HAS_REFERENCE, id);
        }
        try {
            workTypeMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(WORK_TYPE_DELETE_HAS_REFERENCE, id);
        }
    }

    @Override
    public ErpWorkTypeDO validateWorkTypeExists(Long id) {
        ErpWorkTypeDO workType = workTypeMapper.selectById(id);
        if (workType == null) {
            throw exception(WORK_TYPE_NOT_EXISTS);
        }
        return workType;
    }

    @Override
    public WorkTypeRespVO getWorkTypeVO(Long id) {
        return BeanUtils.toBean(validateWorkTypeExists(id), WorkTypeRespVO.class);
    }

    @Override
    public PageResult<WorkTypeRespVO> getWorkTypePage(WorkTypePageReqVO pageReqVO) {
        PageResult<ErpWorkTypeDO> pageResult = workTypeMapper.selectPage(pageReqVO);
        return BeanUtils.toBean(pageResult, WorkTypeRespVO.class);
    }

    @Override
    public List<ErpWorkTypeDO> getWorkTypeSimpleList(Integer status) {
        return workTypeMapper.selectSimpleList(status);
    }

    @Override
    public List<ErpWorkTypeDO> getWorkTypeList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return workTypeMapper.selectByIds(ids);
    }

    private void validateWorkTypeStatus(Integer status) {
        if (status != null && !WorkTypeStatusEnum.isValid(status)) {
            throw exception(WORK_TYPE_STATUS_INVALID, status);
        }
    }

    private void validateDailyWage(BigDecimal defaultDailyWage) {
        if (defaultDailyWage != null && defaultDailyWage.signum() < 0) {
            throw exception(WORK_TYPE_DAILY_WAGE_INVALID, defaultDailyWage);
        }
    }

}
