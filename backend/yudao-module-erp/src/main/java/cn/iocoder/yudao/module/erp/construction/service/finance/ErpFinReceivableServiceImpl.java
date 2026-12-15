package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 应收 Service 实现类
 */
@Service
@Validated
public class ErpFinReceivableServiceImpl implements ErpFinReceivableService {

    private static final int AMOUNT_SCALE = 6;
    private static final int DEFAULT_PAYMENT_DAYS = 30;
    private static final String STAGE_PENDING_PUSH = "PENDING_PUSH";
    private static final String STAGE_IN_TRANSIT = "IN_TRANSIT";
    private static final String STAGE_RECEIVED = "RECEIVED";
    private static final String STAGE_ALL = "ALL";

    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    /**
     * 付款计划服务；@Lazy 打破与 ErpFinPaymentPlanServiceImpl 的循环依赖
     */
    @Lazy
    @Resource
    private ErpFinPaymentPlanService paymentPlanService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createManualReceivable(ReceivableSaveReqVO createReqVO) {
        // 1. 校验来源、金额、日期、项目/合同
        validateManualReceivableFields(createReqVO);
        ErpContractDO contract = validateProjectContract(createReqVO.getProjectId(), createReqVO.getContractId());
        // 2. 插入：单号后端生成，忽略请求值；未收款、待收款、手工到期日来源
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        ErpFinReceivableDO receivable = BeanUtils.toBean(createReqVO, ErpFinReceivableDO.class);
        receivable.setNo(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX));
        receivable.setCustomerId(resolveCustomerId(createReqVO.getCustomerId(), contract));
        receivable.setSourceId(null);
        receivable.setSourceNo(null);
        receivable.setDueDateSource(DueDateSourceEnum.MANUAL.getDueDateSource());
        receivable.setPaymentPlanId(null);
        receivable.setAmount(amount);
        receivable.setReceivedAmount(zero());
        receivable.setUnreceivedAmount(amount);
        receivable.setStatus(ReceivableStatusEnum.PENDING.getStatus());
        receivableMapper.insert(receivable);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, receivable.getId(), "CREATE",
                null, receivable.getStatus(), null, null, null);
        return receivable.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceivable(ReceivableSaveReqVO updateReqVO) {
        // 1. 加锁校验存在，自动来源不允许手工修改
        ErpFinReceivableDO oldReceivable = receivableMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldReceivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        if (!ReceivableSourceTypeEnum.isManual(oldReceivable.getSourceType())) {
            throw exception(RECEIVABLE_VOID_FAIL_SOURCE);
        }
        if (Objects.equals(oldReceivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            throw exception(RECEIVABLE_STATUS_INVALID, oldReceivable.getStatus());
        }
        // 2. 项目/合同/来源/应收日期创建后不可修改，避免客户快照过期
        if (!Objects.equals(updateReqVO.getProjectId(), oldReceivable.getProjectId())
                || !Objects.equals(updateReqVO.getContractId(), oldReceivable.getContractId())
                || !Objects.equals(updateReqVO.getSourceType(), oldReceivable.getSourceType())
                || !Objects.equals(updateReqVO.getReceivableDate(), oldReceivable.getReceivableDate())) {
            throw exception(RECEIVABLE_UPDATE_FAIL_IMMUTABLE, updateReqVO.getId());
        }
        // 3. 校验字段；按原合同重算客户快照
        validateManualReceivableFields(updateReqVO);
        ErpContractDO contract = validateProjectContract(oldReceivable.getProjectId(),
                oldReceivable.getContractId());
        // 4. 已收款：只能改客户/备注，不能改金额、到期日
        BigDecimal receivedAmount = nullToZero(oldReceivable.getReceivedAmount());
        BigDecimal amount = normalizeAmount(updateReqVO.getAmount());
        if (receivedAmount.signum() > 0
                && (amount.compareTo(nullToZero(oldReceivable.getAmount())) != 0
                || !Objects.equals(updateReqVO.getDueDate(), oldReceivable.getDueDate()))) {
            throw exception(RECEIVABLE_UPDATE_FAIL_RECEIVED, updateReqVO.getId());
        }
        if (receivedAmount.compareTo(amount) > 0) {
            throw exception(RECEIVABLE_RECEIVED_AMOUNT_INVALID);
        }
        // 5. 更新金额与状态，编号不允许修改；客户未解析时保留原快照
        ErpFinReceivableDO updateObj = BeanUtils.toBean(updateReqVO, ErpFinReceivableDO.class);
        updateObj.setNo(null);
        updateObj.setDueDateSource(DueDateSourceEnum.MANUAL.getDueDateSource());
        Long resolvedCustomerId = resolveCustomerId(updateReqVO.getCustomerId(), contract);
        updateObj.setCustomerId(resolvedCustomerId != null ? resolvedCustomerId : oldReceivable.getCustomerId());
        updateObj.setAmount(amount);
        updateObj.setReceivedAmount(receivedAmount);
        updateObj.setUnreceivedAmount(normalizeAmount(amount.subtract(receivedAmount)));
        updateObj.setStatus(resolveStatus(amount, receivedAmount));
        receivableMapper.updateById(updateObj);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, updateReqVO.getId(), "UPDATE",
                oldReceivable.getStatus(), updateObj.getStatus(), null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReceivable(Long id) {
        // 1. 加锁校验存在
        ErpFinReceivableDO receivable = receivableMapper.selectByIdForUpdate(id);
        if (receivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        // 2. 自动来源不允许手工删除；已收款/有分配不允许删除
        if (receivable.getSourceId() != null || !ReceivableSourceTypeEnum.isManual(receivable.getSourceType())) {
            throw exception(RECEIVABLE_VOID_FAIL_SOURCE);
        }
        if (nullToZero(receivable.getReceivedAmount()).signum() > 0
                || receiptAllocationMapper.selectCountActiveByReceivableId(id) > 0) {
            throw exception(RECEIVABLE_DELETE_FAIL_RECEIVED, id);
        }
        // 3. 逻辑删除
        receivableMapper.deleteById(id);
        // 4. 付款计划生成的应收：删除后回置计划
        if (receivable.getPaymentPlanId() != null) {
            paymentPlanService.resetPlanByReceivableId(id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidReceivable(Long id) {
        // 1. 加锁校验存在，自动来源必须通过源单作废
        ErpFinReceivableDO receivable = receivableMapper.selectByIdForUpdate(id);
        if (receivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        // 自动来源且有真实源单的应收必须走源单作废；付款计划生成应收 sourceId 为空，可手工作废
        if (!ReceivableSourceTypeEnum.isManual(receivable.getSourceType()) && receivable.getSourceId() != null) {
            throw exception(RECEIVABLE_VOID_FAIL_SOURCE);
        }
        if (Objects.equals(receivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            throw exception(RECEIVABLE_STATUS_INVALID, receivable.getStatus());
        }
        // 2. 已收款/有分配不允许作废
        if (nullToZero(receivable.getReceivedAmount()).signum() > 0
                || receiptAllocationMapper.selectCountActiveByReceivableId(id) > 0) {
            throw exception(RECEIVABLE_VOID_FAIL_RECEIVED, id);
        }
        // 3. 逻辑删除并记录事件（不再保留作废状态）
        Integer fromStatus = receivable.getStatus();
        receivableMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, id, "DELETE",
                fromStatus, null, null, null, null);
        // 4. 付款计划生成的应收：删除后回置计划
        if (receivable.getPaymentPlanId() != null) {
            paymentPlanService.resetPlanByReceivableId(id);
        }
    }

    @Override
    public ReceivableRespVO getReceivable(Long id) {
        ErpFinReceivableDO receivable = receivableMapper.selectById(id);
        if (receivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        return buildReceivableRespVOList(Collections.singletonList(receivable)).get(0);
    }

    @Override
    public PageResult<ReceivableRespVO> getReceivablePage(ReceivablePageReqVO pageReqVO) {
        String stage = pageReqVO.getStage();
        if (StrUtil.isBlank(stage) || STAGE_ALL.equalsIgnoreCase(stage)) {
            PageResult<ErpFinReceivableDO> pageResult = receivableMapper.selectPage(pageReqVO);
            return new PageResult<>(buildReceivableRespVOList(pageResult.getList()), pageResult.getTotal());
        }
        List<ReceivableRespVO> rows = buildReceivableRespVOList(receivableMapper.selectListByReq(pageReqVO));
        List<ReceivableRespVO> filtered = filterByStage(rows, stage);
        return page(pageReqVO, filtered);
    }

    @Override
    public List<ReceivableSimpleRespVO> getUnreceivedReceivableList(Long projectId, Long contractId) {
        return BeanUtils.toBean(receivableMapper.selectListUnreceived(projectId, contractId),
                ReceivableSimpleRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyReceiptAllocation(Long receivableId, BigDecimal amount) {
        // 1. 金额 > 0
        BigDecimal normalizedAmount = normalizeAmount(amount);
        if (normalizedAmount.signum() <= 0) {
            throw exception(RECEIPT_ALLOCATION_AMOUNT_INVALID);
        }
        // 2. 行锁应收，复核状态可核销
        ErpFinReceivableDO receivable = receivableMapper.selectByIdForUpdate(receivableId);
        if (receivable == null || !isAllocatableStatus(receivable.getStatus())) {
            throw exception(RECEIPT_ALLOCATION_RECEIVABLE_INVALID, receivableId);
        }
        // 3. 金额与未收金额校验
        if (normalizedAmount.compareTo(normalizeAmount(receivable.getUnreceivedAmount())) > 0) {
            throw exception(RECEIPT_ALLOCATION_EXCEED_UNRECEIVED, receivableId);
        }
        // 4. 回写已收/未收/状态，保证 0 <= received <= amount
        BigDecimal totalAmount = normalizeAmount(receivable.getAmount());
        BigDecimal receivedAmount = normalizeAmount(receivable.getReceivedAmount()).add(normalizedAmount);
        if (receivedAmount.compareTo(totalAmount) > 0) {
            throw exception(RECEIVABLE_RECEIVED_AMOUNT_INVALID);
        }
        receivable.setReceivedAmount(receivedAmount);
        receivable.setUnreceivedAmount(normalizeAmount(totalAmount.subtract(receivedAmount)));
        receivable.setStatus(resolveStatus(totalAmount, receivedAmount));
        receivableMapper.updateById(receivable);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseReceiptAllocation(Long receivableId, BigDecimal amount) {
        // 1. 金额 > 0
        BigDecimal normalizedAmount = normalizeAmount(amount);
        if (normalizedAmount.signum() <= 0) {
            throw exception(RECEIPT_ALLOCATION_AMOUNT_INVALID);
        }
        // 2. 行锁应收，已作废应收不允许反冲
        ErpFinReceivableDO receivable = receivableMapper.selectByIdForUpdate(receivableId);
        if (receivable == null) {
            throw exception(RECEIVABLE_NOT_EXISTS);
        }
        if (Objects.equals(receivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            throw exception(RECEIVABLE_STATUS_INVALID, receivable.getStatus());
        }
        // 3. 反冲后已收不得为负
        BigDecimal totalAmount = normalizeAmount(receivable.getAmount());
        BigDecimal receivedAmount = normalizeAmount(receivable.getReceivedAmount()).subtract(normalizedAmount);
        if (receivedAmount.signum() < 0) {
            throw exception(RECEIVABLE_RECEIVED_AMOUNT_INVALID);
        }
        // 4. 回退未收并重算状态
        receivable.setReceivedAmount(receivedAmount);
        receivable.setUnreceivedAmount(normalizeAmount(totalAmount.subtract(receivedAmount)));
        receivable.setStatus(resolveStatus(totalAmount, receivedAmount));
        receivableMapper.updateById(receivable);
    }

    private static boolean isAllocatableStatus(Integer status) {
        return Objects.equals(status, ReceivableStatusEnum.PENDING.getStatus())
                || Objects.equals(status, ReceivableStatusEnum.PARTIAL.getStatus());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpFinReceivableDO createAutoReceivable(ReceivableSourceTypeEnum sourceType, Long sourceId,
                                                         String sourceNo, Long projectId, Long contractId,
                                                         LocalDate receivableDate, BigDecimal amount,
                                                         Long paymentPlanId, LocalDate dueDate,
                                                         DueDateSourceEnum dueDateSource, String remark) {
        // 1. 校验来源、金额、到期日、项目/合同
        if (sourceType == null || !ReceivableSourceTypeEnum.isAuto(sourceType.getSourceType())) {
            throw exception(RECEIVABLE_SOURCE_TYPE_INVALID, sourceType != null ? sourceType.getSourceType() : null);
        }
        if (amount == null || amount.signum() < 0) {
            throw exception(RECEIVABLE_AMOUNT_INVALID);
        }
        if (dueDate == null) {
            throw exception(RECEIVABLE_DUE_DATE_INVALID);
        }
        if (receivableDate == null) {
            throw exception(RECEIVABLE_DUE_DATE_INVALID);
        }
        ErpContractDO contract = validateProjectContract(projectId, contractId);
        // 2. 幂等预检：同一来源只允许一张有效应收
        if (receivableMapper.selectBySource(sourceType.getSourceType(), sourceId) != null) {
            throw exception(RECEIVABLE_SOURCE_EXISTS, sourceType.getSourceType(), sourceId);
        }
        // 3. 插入
        BigDecimal normalizedAmount = normalizeAmount(amount);
        ErpFinReceivableDO receivable = ErpFinReceivableDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX))
                .projectId(projectId)
                .contractId(contractId)
                .customerId(resolveCustomerId(null, contract))
                .sourceType(sourceType.getSourceType())
                .sourceId(sourceId)
                .sourceNo(sourceNo)
                .receivableDate(receivableDate)
                .dueDate(dueDate)
                .dueDateSource(dueDateSource != null
                        ? dueDateSource.getDueDateSource() : DueDateSourceEnum.TERMS.getDueDateSource())
                .paymentPlanId(paymentPlanId)
                .amount(normalizedAmount)
                .receivedAmount(zero())
                .unreceivedAmount(normalizedAmount)
                .status(ReceivableStatusEnum.PENDING.getStatus())
                .remark(remark)
                .build();
        try {
            receivableMapper.insert(receivable);
        } catch (DuplicateKeyException ex) {
            // 唯一索引 (source_type, source_id) 兜底并发重复生成
            throw exception(RECEIVABLE_SOURCE_EXISTS, sourceType.getSourceType(), sourceId);
        }
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, receivable.getId(), "CREATE",
                null, receivable.getStatus(), null, null, null);
        return receivable;
    }

    @Override
    public ErpFinReceivableDO getReceivableBySource(String sourceType, Long sourceId) {
        return receivableMapper.selectBySource(sourceType, sourceId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidAutoReceivableBySource(String sourceType, Long sourceId) {
        // 1. 按来源查询；源单未生成应收时幂等返回
        ErpFinReceivableDO receivable = receivableMapper.selectBySource(sourceType, sourceId);
        if (receivable == null) {
            return;
        }
        // 2. 加锁并校验未收款、无有效分配
        ErpFinReceivableDO locked = receivableMapper.selectByIdForUpdate(receivable.getId());
        if (locked == null || Objects.equals(locked.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            return;
        }
        if (nullToZero(locked.getReceivedAmount()).signum() > 0
                || receiptAllocationMapper.selectCountActiveByReceivableId(locked.getId()) > 0) {
            throw exception(RECEIVABLE_VOID_FAIL_RECEIVED, locked.getId());
        }
        // 3. 逻辑删除并记录事件（不再保留作废状态）
        Integer fromStatus = locked.getStatus();
        receivableMapper.deleteById(locked.getId());
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, locked.getId(), "DELETE",
                fromStatus, null, null, null, null);
    }

    @Override
    public LocalDate calculateDueDate(LocalDate baseDate, Long contractId) {
        if (baseDate == null) {
            throw exception(RECEIVABLE_DUE_DATE_INVALID);
        }
        ErpContractDO contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        int paymentDays = contract.getPaymentDays() != null
                ? contract.getPaymentDays() : DEFAULT_PAYMENT_DAYS;
        return baseDate.plusDays(paymentDays);
    }

    private void validateManualReceivableFields(ReceivableSaveReqVO reqVO) {
        // 1. 手动创建只允许非自动来源
        if (!ReceivableSourceTypeEnum.isValid(reqVO.getSourceType())
                || !ReceivableSourceTypeEnum.isManual(reqVO.getSourceType())) {
            throw exception(RECEIVABLE_SOURCE_TYPE_INVALID, reqVO.getSourceType());
        }
        // 2. 金额 > 0
        if (reqVO.getAmount() == null || reqVO.getAmount().signum() <= 0) {
            throw exception(RECEIVABLE_AMOUNT_INVALID);
        }
        // 3. 到期日必填
        if (reqVO.getDueDate() == null) {
            throw exception(RECEIVABLE_DUE_DATE_INVALID);
        }
    }

    private ErpContractDO validateProjectContract(Long projectId, Long contractId) {
        projectService.validateProjectExists(projectId);
        ErpContractDO contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        if (!Objects.equals(contract.getProjectId(), projectId)) {
            throw exception(RECEIVABLE_PROJECT_MISMATCH);
        }
        return contract;
    }

    private static Long resolveCustomerId(Long requestedCustomerId, ErpContractDO contract) {
        if (requestedCustomerId != null) {
            return requestedCustomerId;
        }
        if (contract != null && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())) {
            return contract.getPartyId();
        }
        return null;
    }

    /**
     * 将应收 DO 列表转换为 VO，并批量填充项目、合同、客户名称
     */
    private List<ReceivableRespVO> buildReceivableRespVOList(List<ErpFinReceivableDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinReceivableDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinReceivableDO::getContractId)),
                ErpContractDO::getId);
        Set<Long> customerIds = new HashSet<>(convertSet(list, ErpFinReceivableDO::getCustomerId));
        customerIds.remove(null);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        List<ReceivableRespVO> voList = BeanUtils.toBean(list, ReceivableRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            ErpCustomerDO customer = customerMap.get(vo.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
        });
        fillPendingReceiptReservations(voList);
        return voList;
    }

    private void fillPendingReceiptReservations(List<ReceivableRespVO> list) {
        if (CollUtil.isEmpty(list)) {
            return;
        }
        if (ownerReceiptMapper == null || receiptAllocationMapper == null) {
            list.forEach(vo -> {
                boolean voided = Objects.equals(vo.getStatus(), ReceivableStatusEnum.VOID.getStatus());
                BigDecimal unreceived = normalizeAmount(vo.getUnreceivedAmount());
                vo.setPendingReceiptAmount(zero());
                vo.setAvailableAmount(voided || unreceived.signum() <= 0 ? zero() : unreceived);
                vo.setPendingReceiptNos(Collections.emptyList());
            });
            return;
        }
        List<ErpFinOwnerReceiptDO> draftReceipts = ownerReceiptMapper.selectListDraft();
        Map<Long, BigDecimal> reservedAmountMap = new LinkedHashMap<>();
        Map<Long, Set<String>> reservedNosMap = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(draftReceipts)) {
            Map<Long, ErpFinOwnerReceiptDO> receiptMap = convertMap(draftReceipts, ErpFinOwnerReceiptDO::getId);
            List<ErpFinReceiptAllocationDO> allocations = receiptAllocationMapper
                    .selectListActiveByReceiptIds(receiptMap.keySet());
            for (ErpFinReceiptAllocationDO allocation : allocations) {
                if (allocation.getReceivableId() == null) {
                    continue;
                }
                ErpFinOwnerReceiptDO receipt = receiptMap.get(allocation.getReceiptId());
                if (receipt == null) {
                    continue;
                }
                reservedAmountMap.merge(allocation.getReceivableId(),
                        normalizeAmount(allocation.getAmount()), BigDecimal::add);
                String docNo = StrUtil.isNotBlank(receipt.getNo())
                        ? receipt.getNo() : "#" + receipt.getId();
                reservedNosMap.computeIfAbsent(allocation.getReceivableId(),
                        ignored -> new LinkedHashSet<>()).add(docNo);
            }
        }
        for (ReceivableRespVO vo : list) {
            BigDecimal unreceived = normalizeAmount(vo.getUnreceivedAmount());
            if (Objects.equals(vo.getStatus(), ReceivableStatusEnum.VOID.getStatus())
                    || unreceived.signum() <= 0) {
                vo.setPendingReceiptAmount(zero());
                vo.setAvailableAmount(zero());
                vo.setPendingReceiptNos(Collections.emptyList());
                continue;
            }
            BigDecimal rawPending = normalizeAmount(reservedAmountMap.get(vo.getId()));
            BigDecimal pending = rawPending.max(BigDecimal.ZERO).min(unreceived);
            BigDecimal available = normalizeAmount(unreceived.subtract(pending));
            Set<String> rawNos = reservedNosMap.getOrDefault(vo.getId(), Collections.emptySet());
            vo.setPendingReceiptAmount(pending);
            vo.setAvailableAmount(available);
            vo.setPendingReceiptNos(pending.signum() > 0 && !rawNos.isEmpty()
                    ? new ArrayList<>(rawNos) : Collections.emptyList());
        }
    }

    private static List<ReceivableRespVO> filterByStage(List<ReceivableRespVO> rows, String stage) {
        if (STAGE_PENDING_PUSH.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(vo -> isAllocatableStatus(vo.getStatus())
                            && normalizeAmount(vo.getAvailableAmount()).signum() > 0)
                    .toList();
        }
        if (STAGE_IN_TRANSIT.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(vo -> normalizeAmount(vo.getPendingReceiptAmount()).signum() > 0)
                    .toList();
        }
        if (STAGE_RECEIVED.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(vo -> Objects.equals(vo.getStatus(), ReceivableStatusEnum.RECEIVED.getStatus()))
                    .toList();
        }
        return rows;
    }

    private static <T> PageResult<T> page(PageParam pageParam, List<T> rows) {
        int total = rows.size();
        if (PageParam.PAGE_SIZE_NONE.equals(pageParam.getPageSize())) {
            return new PageResult<>(rows, (long) total);
        }
        int fromIndex = Math.min((pageParam.getPageNo() - 1) * pageParam.getPageSize(), total);
        int toIndex = Math.min(fromIndex + pageParam.getPageSize(), total);
        return new PageResult<>(rows.subList(fromIndex, toIndex), (long) total);
    }

    private static Integer resolveStatus(BigDecimal amount, BigDecimal receivedAmount) {
        if (receivedAmount.signum() <= 0) {
            return ReceivableStatusEnum.PENDING.getStatus();
        }
        if (receivedAmount.compareTo(amount) >= 0) {
            return ReceivableStatusEnum.RECEIVED.getStatus();
        }
        return ReceivableStatusEnum.PARTIAL.getStatus();
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
