package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.util.ErpMaskUtils;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 工人 Service 实现类
 */
@Service
@Validated
public class ErpWorkerServiceImpl implements ErpWorkerService {

    private static final String SENSITIVE_PERMISSION = "erp:worker:sensitive";

    @Resource
    private ErpWorkerMapper workerMapper;
    @Resource
    private ErpWorkTypeMapper workTypeMapper;
    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Resource
    private ErpFinLoanMapper finLoanMapper;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;

    @Override
    public Long createWorker(WorkerSaveReqVO createReqVO) {
        // 1. 校验状态、身份证必填且唯一
        validateWorkerStatus(createReqVO.getStatus());
        String idCard = StrUtil.trim(createReqVO.getIdCard());
        if (StrUtil.isBlank(idCard) || idCard.contains("*")) {
            throw exception(WORKER_ID_CARD_REQUIRED);
        }
        String idCardHash = DigestUtil.sha256Hex(idCard);
        validateWorkerIdCardUnique(null, idCardHash);
        // 2. 校验个税类型、工种、默认日工价
        validateWorkerTaxType(createReqVO.getTaxType());
        validateWorkerReferences(createReqVO.getWorkTypeId());
        validateWorkerDailyWage(createReqVO.getDefaultDailyWage());
        // 3. 插入：工号由数据库序列从 50001 起自增生成，忽略请求传入值
        ErpWorkerDO worker = BeanUtils.toBean(createReqVO, ErpWorkerDO.class);
        worker.setNo(String.valueOf(workerMapper.nextWorkerNo()));
        worker.setIdCard(idCard);
        worker.setIdCardHash(idCardHash);
        if (isBlankOrMasked(worker.getBankAccount())) {
            worker.setBankAccount(null);
        }
        if (StrUtil.isBlank(worker.getTaxType())) {
            worker.setTaxType(TaxTypeEnum.NONE.getType());
        }
        if (worker.getStatus() == null) {
            worker.setStatus(WorkerStatusEnum.ACTIVE.getStatus());
        }
        workerMapper.insert(worker);
        return worker.getId();
    }

    @Override
    public void updateWorker(WorkerSaveReqVO updateReqVO) {
        // 1. 校验存在、状态
        ErpWorkerDO oldWorker = validateWorkerExists(updateReqVO.getId());
        validateWorkerStatus(updateReqVO.getStatus());
        validateWorkerTaxType(updateReqVO.getTaxType());
        validateWorkerReferences(updateReqVO.getWorkTypeId());
        validateWorkerDailyWage(updateReqVO.getDefaultDailyWage());
        // 1.1 退场前检查未结清借支：有余额则拒绝，先走结清流程
        if (WorkerStatusEnum.LEFT.getStatus().equals(updateReqVO.getStatus())
                && !WorkerStatusEnum.LEFT.getStatus().equals(oldWorker.getStatus())) {
            boolean hasOutstandingLoan = finLoanMapper.selectListOutstanding(updateReqVO.getId()).stream()
                    .anyMatch(loan -> loan.getBalanceAmount() != null
                            && loan.getBalanceAmount().signum() > 0);
            if (hasOutstandingLoan) {
                throw exception(WORKER_LEAVE_HAS_LOAN, updateReqVO.getId());
            }
        }
        // 2. 身份证、银行卡传空（或回传脱敏值）表示不修改；传值时计算 hash 并校验唯一
        ErpWorkerDO updateObj = BeanUtils.toBean(updateReqVO, ErpWorkerDO.class);
        updateObj.setNo(null); // 工号不允许修改，置空后 updateById 会保留数据库原值
        if (isBlankOrMasked(updateReqVO.getIdCard())) {
            updateObj.setIdCard(null);
            updateObj.setIdCardHash(null);
        } else {
            String idCard = StrUtil.trim(updateReqVO.getIdCard());
            String idCardHash = DigestUtil.sha256Hex(idCard);
            validateWorkerIdCardUnique(updateReqVO.getId(), idCardHash);
            updateObj.setIdCard(idCard);
            updateObj.setIdCardHash(idCardHash);
        }
        if (isBlankOrMasked(updateReqVO.getBankAccount())) {
            updateObj.setBankAccount(null);
        }
        if (StrUtil.isBlank(updateReqVO.getTaxType())) {
            updateObj.setTaxType(null);
        }
        // 3. 更新
        workerMapper.updateById(updateObj);
    }

    @Override
    public void deleteWorker(Long id) {
        // 1. 校验存在
        validateWorkerExists(id);
        // 2. 有效业务引用存在时提示改为停用
        if (referenceMapper.countWorkerReferences(id) > 0) {
            throw exception(WORKER_DELETE_HAS_REFERENCE, id);
        }
        try {
            workerMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(WORKER_DELETE_HAS_REFERENCE, id);
        }
    }

    @Override
    public ErpWorkerDO validateWorkerExists(Long id) {
        ErpWorkerDO worker = workerMapper.selectById(id);
        if (worker == null) {
            throw exception(WORKER_NOT_EXISTS);
        }
        return worker;
    }

    @Override
    public WorkerRespVO getWorkerVO(Long id) {
        return buildWorkerRespVOList(Collections.singletonList(validateWorkerExists(id))).get(0);
    }

    @Override
    public PageResult<WorkerRespVO> getWorkerPage(WorkerPageReqVO pageReqVO) {
        PageResult<ErpWorkerDO> pageResult = workerMapper.selectPage(pageReqVO);
        List<WorkerRespVO> voList = buildWorkerRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    public List<WorkerSimpleRespVO> getWorkerSimpleList(Integer status) {
        List<ErpWorkerDO> list = workerMapper.selectSimpleList(status);
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpWorkTypeDO> workTypeMap = getWorkTypeMap(convertSet(list, ErpWorkerDO::getWorkTypeId));
        return BeanUtils.toBean(list, WorkerSimpleRespVO.class, vo -> {
            ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
            vo.setEffectiveDailyWage(resolveEffectiveDailyWage(vo.getDefaultDailyWage(), workType));
        });
    }

    @Override
    public List<ErpWorkerDO> getWorkerList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return workerMapper.selectByIds(ids);
    }

    @Override
    public List<ErpWorkerDO> getCheckInWorkerList(LocalDate workDate) {
        return workerMapper.selectCheckInList(workDate);
    }

    /**
     * 将工人 DO 列表转换为 VO，并批量填充工种名称、日工价
     *
     * 敏感字段默认脱敏；当前登录用户拥有 erp:worker:sensitive 权限时返回明文。
     *
     * @param list 工人列表
     * @return 工人 VO 列表
     */
    private List<WorkerRespVO> buildWorkerRespVOList(List<ErpWorkerDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量加载工种
        Map<Long, ErpWorkTypeDO> workTypeMap = getWorkTypeMap(convertSet(list, ErpWorkerDO::getWorkTypeId));
        // 2. 判断敏感字段权限
        boolean sensitive = securityFrameworkService.hasPermission(SENSITIVE_PERMISSION);
        // 3. 转换并填充
        return BeanUtils.toBean(list, WorkerRespVO.class, vo -> {
            ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
                vo.setWorkTypeDefaultDailyWage(workType.getDefaultDailyWage());
            }
            vo.setEffectiveDailyWage(resolveEffectiveDailyWage(vo.getDefaultDailyWage(), workType));
            if (!sensitive) {
                vo.setIdCard(ErpMaskUtils.maskIdCard(vo.getIdCard()));
                vo.setBankAccount(ErpMaskUtils.maskBankAccount(vo.getBankAccount()));
            }
        });
    }

    /**
     * 计算有效日工价：工人个人默认优先，否则回退工种默认
     *
     * @param workerDailyWage 工人默认日工价
     * @param workType        工种
     * @return 有效日工价，可能为空
     */
    private static BigDecimal resolveEffectiveDailyWage(BigDecimal workerDailyWage, ErpWorkTypeDO workType) {
        // 0 表示未配置，继续回退工种默认
        if (workerDailyWage != null && workerDailyWage.signum() > 0) {
            return workerDailyWage;
        }
        if (workType != null && workType.getDefaultDailyWage() != null
                && workType.getDefaultDailyWage().signum() > 0) {
            return workType.getDefaultDailyWage();
        }
        return null;
    }

    private Map<Long, ErpWorkTypeDO> getWorkTypeMap(Set<Long> workTypeIds) {
        if (CollUtil.isEmpty(workTypeIds)) {
            return Collections.emptyMap();
        }
        return convertMap(workTypeMapper.selectByIds(workTypeIds), ErpWorkTypeDO::getId);
    }

    /**
     * 判断敏感字段是否为“未修改”：空值或前端回传的脱敏值（包含 *）
     *
     * @param value 身份证号或银行卡号
     * @return 是否视为未修改
     */
    private boolean isBlankOrMasked(String value) {
        return StrUtil.isBlank(value) || value.contains("*");
    }

    private void validateWorkerIdCardUnique(Long id, String idCardHash) {
        ErpWorkerDO worker = workerMapper.selectByIdCardHash(idCardHash);
        if (worker != null && !worker.getId().equals(id)) {
            throw exception(WORKER_ID_CARD_EXISTS);
        }
    }

    private void validateWorkerStatus(Integer status) {
        if (status != null && !WorkerStatusEnum.isValid(status)) {
            throw exception(WORKER_STATUS_INVALID, status);
        }
    }

    private void validateWorkerTaxType(String taxType) {
        if (StrUtil.isNotBlank(taxType) && !TaxTypeEnum.isValid(taxType)) {
            throw exception(WORKER_TAX_TYPE_INVALID, taxType);
        }
    }

    private void validateWorkerReferences(Long workTypeId) {
        if (workTypeId != null && workTypeMapper.selectById(workTypeId) == null) {
            throw exception(WORK_TYPE_NOT_EXISTS);
        }
    }

    private void validateWorkerDailyWage(BigDecimal defaultDailyWage) {
        if (defaultDailyWage != null && defaultDailyWage.signum() < 0) {
            throw exception(WORKER_DAILY_WAGE_INVALID, defaultDailyWage);
        }
    }

}
