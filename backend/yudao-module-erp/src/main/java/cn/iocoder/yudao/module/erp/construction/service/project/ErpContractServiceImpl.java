package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPricingMethodEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 合同 Service 实现类
 */
@Service
@Validated
public class ErpContractServiceImpl implements ErpContractService {

    /**
     * 付款账期默认天数，与 erp_contract.payment_days 列的默认值保持一致
     */
    private static final int DEFAULT_PAYMENT_DAYS = 30;
    private static final BigDecimal MAX_TAX_PERCENT = new BigDecimal("100");

    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpMachineShiftMapper machineShiftMapper;
    @Resource
    private ErpMachineSettlementMapper machineSettlementMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public Long createContract(ContractSaveReqVO createReqVO) {
        // 1. 校验合同字段、项目、父合同、相对方
        validateContractFields(createReqVO);
        projectService.validateConstructionProject(createReqVO.getProjectId());
        validateParentContract(createReqVO);
        validateParty(createReqVO);
        // 2. 插入：编号由后端生成，忽略请求传入值；缺省字段补默认值
        ErpContractDO contract = BeanUtils.toBean(createReqVO, ErpContractDO.class);
        contract.setNo(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX));
        contract.setEmployerName(StrUtil.trimToNull(contract.getEmployerName()));
        contract.setContractorName(StrUtil.trimToNull(contract.getContractorName()));
        contract.setSignLocation(StrUtil.trimToNull(contract.getSignLocation()));
        if (contract.getContractAmount() == null) {
            contract.setContractAmount(BigDecimal.ZERO);
        }
        if (contract.getRetentionRate() == null) {
            contract.setRetentionRate(BigDecimal.ZERO);
        }
        if (contract.getInvoiceRequired() == null) {
            contract.setInvoiceRequired(Boolean.FALSE);
        }
        if (contract.getPricingMethod() == null) {
            contract.setPricingMethod(ContractPricingMethodEnum.BOQ.getMethod());
        }
        if (contract.getPaymentDays() == null) {
            contract.setPaymentDays(DEFAULT_PAYMENT_DAYS);
        }
        contractMapper.insert(contract);
        return contract.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContract(ContractSaveReqVO updateReqVO) {
        // 1. 校验存在
        ErpContractDO oldContract = validateContractExists(updateReqVO.getId());
        // 2. 校验合同字段、项目、父合同、相对方
        validateContractFields(updateReqVO);
        projectService.validateConstructionProject(updateReqVO.getProjectId());
        validateParentContract(updateReqVO);
        validateParty(updateReqVO);
        // 3. 存在子合同时，不允许变更所属项目（避免子合同与父合同跨项目）
        if (!Objects.equals(oldContract.getProjectId(), updateReqVO.getProjectId())
                && contractMapper.selectCountByParentContractId(updateReqVO.getId()) > 0) {
            throw exception(CONTRACT_UPDATE_FAIL_CHILD_EXISTS, updateReqVO.getId());
        }
        // 3.1 已被台班/机械月结引用的合同，禁止修改项目、合同类型或相对方（避免历史单据归属/供应商漂移）
        if (hasMachineReferences(updateReqVO.getId())
                && (!Objects.equals(oldContract.getProjectId(), updateReqVO.getProjectId())
                || !Objects.equals(oldContract.getContractType(), updateReqVO.getContractType())
                // partyId 为空表示本次不修改（updateById NOT_NULL 策略也不会清空）
                || (updateReqVO.getPartyId() != null
                && !Objects.equals(oldContract.getPartyId(), updateReqVO.getPartyId())))) {
            throw exception(CONTRACT_UPDATE_FAIL_REFERENCE, updateReqVO.getId());
        }
        // 4. 更新：编号不允许修改，置空后 updateById 会保留数据库原值
        ErpContractDO updateObj = BeanUtils.toBean(updateReqVO, ErpContractDO.class);
        updateObj.setNo(null);
        updateObj.setEmployerName(StrUtil.trimToNull(updateObj.getEmployerName()));
        updateObj.setContractorName(StrUtil.trimToNull(updateObj.getContractorName()));
        updateObj.setSignLocation(StrUtil.trimToNull(updateObj.getSignLocation()));
        if (updateObj.getContractAmount() == null) {
            updateObj.setContractAmount(BigDecimal.ZERO);
        }
        if (updateObj.getRetentionRate() == null) {
            updateObj.setRetentionRate(BigDecimal.ZERO);
        }
        contractMapper.updateById(updateObj);
        // 5. 状态变更时记录单据事件
        if (updateReqVO.getStatus() != null && !Objects.equals(oldContract.getStatus(), updateReqVO.getStatus())) {
            documentEventService.record(DocumentBizTypeConstants.CONTRACT, updateReqVO.getId(),
                    "STATUS_CHANGE", oldContract.getStatus(), updateReqVO.getStatus(),
                    null, null, null);
        }
    }

    @Override
    public void deleteContract(Long id) {
        // 1. 校验存在
        validateContractExists(id);
        // 2. 存在子合同时拒绝删除
        if (contractMapper.selectCountByParentContractId(id) > 0) {
            throw exception(CONTRACT_DELETE_FAIL_CHILD_EXISTS, id);
        }
        // 2.1 已被台班/机械月结引用的合同拒绝删除，避免月结详情合同号丢失
        if (hasMachineReferences(id)) {
            throw exception(CONTRACT_DELETE_FAIL_REFERENCE, id);
        }
        // 3. 删除
        if (contractMapper.deleteById(id) == 0) {
            throw exception(CONTRACT_DELETE_FAIL, id);
        }
    }

    private boolean hasMachineReferences(Long contractId) {
        return machineShiftMapper.selectCountByContractId(contractId) > 0
                || machineSettlementMapper.selectCountByContractId(contractId) > 0;
    }

    @Override
    public ErpContractDO validateContractExists(Long id) {
        ErpContractDO contract = contractMapper.selectById(id);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return contract;
    }

    @Override
    public ContractRespVO getContractVO(Long id) {
        ErpContractDO contract = validateContractExists(id);
        return buildContractRespVOList(Collections.singletonList(contract)).get(0);
    }

    @Override
    public List<ContractRespVO> getContractListByProjectId(Long projectId) {
        return buildContractRespVOList(contractMapper.selectListByProjectId(projectId));
    }

    @Override
    public List<ErpContractDO> getContractSimpleList(Long projectId) {
        return contractMapper.selectSimpleList(projectId);
    }

    @Override
    public PageResult<ContractRespVO> getContractPage(ContractPageReqVO pageReqVO) {
        PageResult<ErpContractDO> pageResult = contractMapper.selectPage(pageReqVO);
        List<ContractRespVO> voList = buildContractRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    /**
     * 将合同 DO 列表转换为 VO，并批量填充项目名称、相对方名称、父合同编码
     *
     * @param list 合同列表
     * @return 合同 VO 列表
     */
    private List<ContractRespVO> buildContractRespVOList(List<ErpContractDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量加载项目
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpContractDO::getProjectId)),
                ErpProjectDO::getId);
        // 2. 批量加载相对方：CUSTOMER 取客户，SUPPLIER 取供应商
        Set<Long> customerIds = convertSet(list, contract -> ContractPartyTypeEnum.CUSTOMER.getPartyType()
                .equals(contract.getPartyType()) ? contract.getPartyId() : null);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        Set<Long> supplierIds = convertSet(list, contract -> ContractPartyTypeEnum.SUPPLIER.getPartyType()
                .equals(contract.getPartyType()) ? contract.getPartyId() : null);
        Map<Long, ErpSupplierDO> supplierMap = CollUtil.isEmpty(supplierIds)
                ? Collections.emptyMap() : erpAdapter.getSupplierMap(supplierIds);
        // 3. 批量加载父合同
        Set<Long> parentIds = convertSet(list, ErpContractDO::getParentContractId);
        Map<Long, ErpContractDO> parentMap = CollUtil.isEmpty(parentIds)
                ? Collections.emptyMap()
                : convertMap(contractMapper.selectByIds(parentIds), ErpContractDO::getId);
        // 4. 转换并填充
        return BeanUtils.toBean(list, ContractRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            if (ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(vo.getPartyType())) {
                ErpCustomerDO customer = customerMap.get(vo.getPartyId());
                if (customer != null) {
                    vo.setPartyName(customer.getName());
                }
            } else if (ContractPartyTypeEnum.SUPPLIER.getPartyType().equals(vo.getPartyType())) {
                ErpSupplierDO supplier = supplierMap.get(vo.getPartyId());
                if (supplier != null) {
                    vo.setPartyName(supplier.getName());
                }
            }
            ErpContractDO parentContract = parentMap.get(vo.getParentContractId());
            if (parentContract != null) {
                vo.setParentContractNo(parentContract.getNo());
            }
        });
    }

    private void validateContractFields(ContractSaveReqVO reqVO) {
        // 合同类型
        if (!ContractTypeEnum.isValid(reqVO.getContractType())) {
            throw exception(CONTRACT_TYPE_INVALID, reqVO.getContractType());
        }
        // 相对方类型：业主/补充合同的甲方即项目主体，不要求相对方
        if (!isPartyOptional(reqVO.getContractType())
                && !ContractPartyTypeEnum.isValid(reqVO.getPartyType())) {
            throw exception(CONTRACT_PARTY_TYPE_INVALID, reqVO.getPartyType());
        }
        // 计价方式：为空时使用数据库默认值 BOQ
        if (reqVO.getPricingMethod() != null && !ContractPricingMethodEnum.isValid(reqVO.getPricingMethod())) {
            throw exception(CONTRACT_PRICING_METHOD_INVALID, reqVO.getPricingMethod());
        }
        // 合同状态：为空时使用数据库默认值 0
        if (reqVO.getStatus() != null && !ContractStatusEnum.isValid(reqVO.getStatus())) {
            throw exception(CONTRACT_STATUS_INVALID, reqVO.getStatus());
        }
        // 质保金比例必须在 0 到 1 之间
        BigDecimal retentionRate = reqVO.getRetentionRate();
        if (retentionRate != null && (retentionRate.compareTo(BigDecimal.ZERO) < 0
                || retentionRate.compareTo(BigDecimal.ONE) > 0)) {
            throw exception(CONTRACT_RETENTION_RATE_INVALID);
        }
        // 税点（百分比）必须在 0 到 100 之间
        BigDecimal taxPercent = reqVO.getTaxPercent();
        if (taxPercent != null && (taxPercent.compareTo(BigDecimal.ZERO) < 0
                || taxPercent.compareTo(MAX_TAX_PERCENT) > 0)) {
            throw exception(CONTRACT_TAX_PERCENT_INVALID);
        }
    }

    private void validateParentContract(ContractSaveReqVO reqVO) {
        if (reqVO.getParentContractId() == null) {
            return;
        }
        // 不能以自身作为父合同
        if (reqVO.getParentContractId().equals(reqVO.getId())) {
            throw exception(CONTRACT_PARENT_SELF);
        }
        // 父合同必须存在且属于同一项目
        ErpContractDO parentContract = contractMapper.selectById(reqVO.getParentContractId());
        if (parentContract == null || !parentContract.getProjectId().equals(reqVO.getProjectId())) {
            throw exception(CONTRACT_PARENT_INVALID, reqVO.getParentContractId());
        }
    }

    /**
     * 校验合同相对方
     *
     * 业主/补充合同的甲方即项目主体，不要求也不校验 partyType/partyId；
     * 供应商合同必须选择供应商；其余相对方类型（如分包的 OTHER）不校验。
     */
    private void validateParty(ContractSaveReqVO reqVO) {
        if (isPartyOptional(reqVO.getContractType())) {
            return;
        }
        if (ContractTypeEnum.LEASE.getType().equals(reqVO.getContractType())
                && !ContractPartyTypeEnum.SUPPLIER.getPartyType().equals(reqVO.getPartyType())) {
            throw exception(CONTRACT_SUPPLIER_REQUIRED);
        }
        if (ContractPartyTypeEnum.SUPPLIER.getPartyType().equals(reqVO.getPartyType())) {
            if (reqVO.getPartyId() == null) {
                throw exception(CONTRACT_SUPPLIER_REQUIRED);
            }
            erpAdapter.validateSupplier(reqVO.getPartyId());
        } else if (ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(reqVO.getPartyType())
                && reqVO.getPartyId() != null) {
            erpAdapter.validateCustomer(reqVO.getPartyId());
        }
    }

    /**
     * 是否允许不填相对方：业主/补充合同的甲方为项目主体
     */
    private boolean isPartyOptional(String contractType) {
        return ContractTypeEnum.OWNER.getType().equals(contractType)
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contractType);
    }

}
