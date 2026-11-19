package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 月度计量 Service 实现类
 *
 * 锁顺序：计量头 -> 计量明细 -> BOQ 行（id 升序）-> 质保金台账 -> 付款计划 -> 生成应收；
 * 作废顺序：计量头 -> 应收 -> BOQ 行 -> 质保金台账 -> 付款计划。
 */
@Service
@Validated
public class ErpMeasurementServiceImpl implements ErpMeasurementService {

    private static final int AMOUNT_SCALE = 6;
    private static final int QUANTITY_SCALE = 6;
    private static final int RATE_SCALE = 6;
    private static final String PLAN_STAGE_PROGRESS = "PROGRESS";
    private static final Integer PLAN_STATUS_PENDING = 0;
    private static final Integer PLAN_STATUS_GENERATED = 10;
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpBoqItemMapper boqItemMapper;
    @Resource
    private ErpFinPaymentPlanMapper paymentPlanMapper;
    @Resource
    private ErpFinReceivableMapper receivableMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpBoqItemService boqItemService;
    @Resource
    private ErpFinReceivableService receivableService;
    @Resource
    private ErpFinRetentionService retentionService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMeasurement(MeasurementSaveReqVO createReqVO) {
        // 1. 校验期间、明细、合同，并预检同合同+期间唯一
        validatePeriodYm(createReqVO.getPeriodYm());
        validateSaveItems(createReqVO.getItems());
        validateContract(createReqVO.getProjectId(), createReqVO.getContractId());
        validatePeriodAvailable(createReqVO.getContractId(), createReqVO.getPeriodYm(), null);
        // 2. 校验 BOQ 行可计量，并从 BOQ 快照单价生成明细
        Map<Long, ErpBoqItemDO> boqMap = validateMeasurableItems(createReqVO.getItems(),
                createReqVO.getContractId(), createReqVO.getProjectId());
        List<ErpFinMeasurementItemDO> items = buildMeasurementItems(createReqVO.getItems(), boqMap,
                createReqVO.getProjectId());
        // 3. 插入单头：单号后端生成，忽略请求值；草稿金额汇总明细
        ErpFinMeasurementDO measurement = ErpFinMeasurementDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX))
                .projectId(createReqVO.getProjectId())
                .contractId(createReqVO.getContractId())
                .periodYm(createReqVO.getPeriodYm())
                .measureDate(createReqVO.getMeasureDate())
                .declaredAmount(sumDeclaredAmount(items))
                .approvedAmount(zero())
                .deductAdvanceAmount(zero())
                .deductMaterialAmount(zero())
                .deductRetentionAmount(zero())
                .deductPenaltyAmount(zero())
                .deductOtherAmount(zero())
                .deductionAmount(zero())
                .netAmount(zero())
                .monthlyRetentionRate(zeroRate())
                .status(MeasurementStatusEnum.DRAFT.getStatus())
                .remark(createReqVO.getRemark())
                .build();
        try {
            measurementMapper.insert(measurement);
        } catch (DuplicateKeyException ex) {
            // 唯一索引 (contract_id, period_ym) 兜底并发重复创建
            throw exception(MEASUREMENT_PERIOD_EXISTS, createReqVO.getContractId(), createReqVO.getPeriodYm());
        }
        // 4. 插入明细
        for (ErpFinMeasurementItemDO item : items) {
            item.setMeasurementId(measurement.getId());
            measurementItemMapper.insert(item);
        }
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, measurement.getId(), "CREATE",
                null, MeasurementStatusEnum.DRAFT.getStatus(), null, null, null);
        return measurement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMeasurement(MeasurementSaveReqVO updateReqVO) {
        // 1. 加锁校验存在且为草稿
        ErpFinMeasurementDO oldMeasurement = measurementMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldMeasurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (!Objects.equals(oldMeasurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())) {
            throw exception(MEASUREMENT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 2. 校验期间、明细、合同，并预检同合同+期间唯一（排除自身）
        validatePeriodYm(updateReqVO.getPeriodYm());
        validateSaveItems(updateReqVO.getItems());
        validateContract(updateReqVO.getProjectId(), updateReqVO.getContractId());
        validatePeriodAvailable(updateReqVO.getContractId(), updateReqVO.getPeriodYm(), updateReqVO.getId());
        // 3. 重新快照 BOQ 行并整体替换明细
        Map<Long, ErpBoqItemDO> boqMap = validateMeasurableItems(updateReqVO.getItems(),
                updateReqVO.getContractId(), updateReqVO.getProjectId());
        List<ErpFinMeasurementItemDO> items = buildMeasurementItems(updateReqVO.getItems(), boqMap,
                updateReqVO.getProjectId());
        // 4. 带状态条件更新单头，抢占并发提交/删除
        ErpFinMeasurementDO updateObj = new ErpFinMeasurementDO();
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setContractId(updateReqVO.getContractId());
        updateObj.setPeriodYm(updateReqVO.getPeriodYm());
        updateObj.setMeasureDate(updateReqVO.getMeasureDate());
        updateObj.setDeclaredAmount(sumDeclaredAmount(items));
        updateObj.setApprovedAmount(zero());
        updateObj.setDeductAdvanceAmount(zero());
        updateObj.setDeductMaterialAmount(zero());
        updateObj.setDeductRetentionAmount(zero());
        updateObj.setDeductPenaltyAmount(zero());
        updateObj.setDeductOtherAmount(zero());
        updateObj.setDeductionAmount(zero());
        updateObj.setNetAmount(zero());
        updateObj.setMonthlyRetentionRate(zeroRate());
        updateObj.setRemark(updateReqVO.getRemark());
        int updated;
        try {
            updated = measurementMapper.update(updateObj, new LambdaUpdateWrapper<ErpFinMeasurementDO>()
                    .eq(ErpFinMeasurementDO::getId, updateReqVO.getId())
                    .eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.DRAFT.getStatus()));
        } catch (DuplicateKeyException ex) {
            throw exception(MEASUREMENT_PERIOD_EXISTS, updateReqVO.getContractId(), updateReqVO.getPeriodYm());
        }
        if (updated == 0) {
            throw exception(MEASUREMENT_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 5. 逻辑删除旧明细后插入新明细
        measurementItemMapper.deleteByMeasurementId(updateReqVO.getId());
        for (ErpFinMeasurementItemDO item : items) {
            item.setMeasurementId(updateReqVO.getId());
            measurementItemMapper.insert(item);
        }
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, updateReqVO.getId(), "UPDATE",
                MeasurementStatusEnum.DRAFT.getStatus(), MeasurementStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMeasurement(Long id) {
        // 1. 加锁校验存在且为草稿
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(id);
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())) {
            throw exception(MEASUREMENT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 带状态条件逻辑删除单头，避免并发提交后仍删除
        int deleted = measurementMapper.delete(new LambdaQueryWrapper<ErpFinMeasurementDO>()
                .eq(ErpFinMeasurementDO::getId, id)
                .eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(MEASUREMENT_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 3. 逻辑删除明细
        measurementItemMapper.deleteByMeasurementId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitMeasurement(Long id) {
        // 1. 加锁校验存在且为草稿
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(id);
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())) {
            throw exception(MEASUREMENT_SUBMIT_FAIL_STATUS, id);
        }
        List<ErpFinMeasurementItemDO> items = measurementItemMapper.selectListByMeasurementId(id);
        if (CollUtil.isEmpty(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        // 2. 重刷 BOQ 单价/名称/单位快照，并按最新单价重算申报金额
        BigDecimal declaredAmount = zero();
        for (ErpFinMeasurementItemDO item : items) {
            ErpBoqItemDO boqItem = validateMeasurableBoqItem(item.getBoqItemId(),
                    measurement.getContractId(), measurement.getProjectId());
            BigDecimal quantity = normalizeQuantity(item.getDeclaredQuantity());
            BigDecimal unitPrice = normalizeAmount(boqItem.getUnitPrice());
            item.setItemCode(boqItem.getItemCode());
            item.setItemName(boqItem.getItemName());
            item.setWbsCode(boqItem.getWbsCode());
            item.setUnit(boqItem.getUnit());
            item.setUnitPrice(unitPrice);
            item.setDeclaredQuantity(quantity);
            item.setDeclaredAmount(normalizeAmount(quantity.multiply(unitPrice)));
            item.setApprovedQuantity(zero());
            item.setApprovedAmount(zero());
            measurementItemMapper.updateById(item);
            declaredAmount = declaredAmount.add(item.getDeclaredAmount());
        }
        declaredAmount = normalizeAmount(declaredAmount);
        if (declaredAmount.signum() == 0) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        // 3. 快照当月质保金率，置已申报
        measurement.setDeclaredAmount(declaredAmount);
        measurement.setApprovedAmount(zero());
        measurement.setDeductAdvanceAmount(zero());
        measurement.setDeductMaterialAmount(zero());
        measurement.setDeductRetentionAmount(zero());
        measurement.setDeductPenaltyAmount(zero());
        measurement.setDeductOtherAmount(zero());
        measurement.setDeductionAmount(zero());
        measurement.setNetAmount(zero());
        measurement.setMonthlyRetentionRate(normalizeRate(
                retentionService.resolveMonthlyRetentionRate(measurement.getPeriodYm(), measurement.getContractId())));
        measurement.setStatus(MeasurementStatusEnum.DECLARED.getStatus());
        measurement.setSubmitTime(LocalDateTime.now());
        measurementMapper.updateById(measurement);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "SUBMIT",
                MeasurementStatusEnum.DRAFT.getStatus(), MeasurementStatusEnum.DECLARED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveMeasurement(MeasurementApproveReqVO approveReqVO) {
        // 1. 加锁计量头，必须为已申报
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(approveReqVO.getId());
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DECLARED.getStatus())) {
            throw exception(MEASUREMENT_APPROVE_FAIL_STATUS, approveReqVO.getId());
        }
        // 2. 锁定明细，校验请求明细一一对应、审定数量 0 <= approved <= declared
        List<ErpFinMeasurementItemDO> items = measurementItemMapper
                .selectListByMeasurementIdForUpdate(measurement.getId());
        if (CollUtil.isEmpty(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        Map<Long, BigDecimal> approvedQuantityMap = validateApproveItems(approveReqVO.getItems(), items);
        // 3. 按 id 升序锁定 BOQ 行，校验累计计量不超清单数量
        Set<Long> boqItemIds = convertSet(items, ErpFinMeasurementItemDO::getBoqItemId);
        List<ErpBoqItemDO> boqItems = boqItemService.getBoqItemListForUpdate(boqItemIds);
        Map<Long, ErpBoqItemDO> boqItemMap = convertMap(boqItems, ErpBoqItemDO::getId);
        for (ErpFinMeasurementItemDO item : items) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            if (boqItem == null
                    || !Objects.equals(boqItem.getContractId(), measurement.getContractId())
                    || !Objects.equals(boqItem.getProjectId(), measurement.getProjectId())) {
                throw exception(MEASUREMENT_ITEM_INVALID, item.getBoqItemId());
            }
            BigDecimal cumulative = normalizeQuantity(
                    nullToZero(measurementItemMapper.sumApprovedQuantityByBoqItemId(boqItem.getId())))
                    .add(approvedQuantityMap.get(item.getId()));
            if (cumulative.compareTo(nullToZero(boqItem.getQuantity())) > 0) {
                throw exception(BOQ_ITEM_OVER_MEASURE, boqItem.getId());
            }
        }
        // 4. 按提交时快照价计算行/表头审定金额；表头不得超过申报
        BigDecimal approvedAmount = zero();
        for (ErpFinMeasurementItemDO item : items) {
            BigDecimal approvedQuantity = approvedQuantityMap.get(item.getId());
            item.setApprovedQuantity(approvedQuantity);
            item.setApprovedAmount(normalizeAmount(approvedQuantity.multiply(nullToZero(item.getUnitPrice()))));
            approvedAmount = approvedAmount.add(item.getApprovedAmount());
        }
        approvedAmount = normalizeAmount(approvedAmount);
        if (approvedAmount.compareTo(nullToZero(measurement.getDeclaredAmount())) > 0) {
            throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
        }
        // 5. 扣款：四项请求值非负，质保金由服务端用月率快照计算并覆盖
        BigDecimal advanceAmount = validateDeduction(approveReqVO.getDeductAdvanceAmount());
        BigDecimal materialAmount = validateDeduction(approveReqVO.getDeductMaterialAmount());
        BigDecimal penaltyAmount = validateDeduction(approveReqVO.getDeductPenaltyAmount());
        BigDecimal otherAmount = validateDeduction(approveReqVO.getDeductOtherAmount());
        BigDecimal retentionAmount = normalizeAmount(approvedAmount.multiply(
                normalizeRate(measurement.getMonthlyRetentionRate())));
        BigDecimal deductionAmount = normalizeAmount(advanceAmount.add(materialAmount)
                .add(retentionAmount).add(penaltyAmount).add(otherAmount));
        BigDecimal netAmount = normalizeAmount(approvedAmount.subtract(deductionAmount));
        if (netAmount.signum() < 0) {
            throw exception(MEASUREMENT_NET_NEGATIVE);
        }
        // 6. 累计 BOQ 已计量，回写明细审定数量/金额
        for (ErpFinMeasurementItemDO item : items) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            boqItem.setMeasuredQuantity(normalizeQuantity(nullToZero(boqItem.getMeasuredQuantity())
                    .add(item.getApprovedQuantity())));
            boqItem.setMeasuredAmount(normalizeAmount(nullToZero(boqItem.getMeasuredAmount())
                    .add(item.getApprovedAmount())));
            boqItemMapper.updateById(boqItem);
        }
        for (ErpFinMeasurementItemDO item : items) {
            measurementItemMapper.updateById(item);
        }
        // 7. 累计质保金台账（首次自动建账）
        retentionService.addRetained(measurement.getContractId(), retentionAmount);
        // 8. 解析到期日：指定计划 > 自动匹配 PROGRESS 计划 > 手工到期日 > 合同账期
        PaymentPlanResolution planResolution = resolvePaymentPlan(measurement, approveReqVO);
        // 9. 生成 MEASUREMENT 应收：金额为净额、日期为计量日
        ErpFinReceivableDO receivable = receivableService.createAutoReceivable(
                ReceivableSourceTypeEnum.MEASUREMENT, measurement.getId(), measurement.getNo(),
                measurement.getProjectId(), measurement.getContractId(), measurement.getMeasureDate(),
                netAmount, planResolution.planId(), planResolution.dueDate(), planResolution.dueDateSource(),
                "月度计量 " + measurement.getNo());
        // 10. 回写付款计划：已执行并关联应收
        if (planResolution.plan() != null) {
            planResolution.plan().setStatus(PLAN_STATUS_GENERATED);
            planResolution.plan().setReceivableId(receivable.getId());
            paymentPlanMapper.updateById(planResolution.plan());
        }
        // 11. 回写计量头
        measurement.setApprovedAmount(approvedAmount);
        measurement.setDeductAdvanceAmount(advanceAmount);
        measurement.setDeductMaterialAmount(materialAmount);
        measurement.setDeductRetentionAmount(retentionAmount);
        measurement.setDeductPenaltyAmount(penaltyAmount);
        measurement.setDeductOtherAmount(otherAmount);
        measurement.setDeductionAmount(deductionAmount);
        measurement.setNetAmount(netAmount);
        measurement.setPaymentPlanId(planResolution.planId());
        measurement.setReceivableId(receivable.getId());
        measurement.setStatus(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setApproveTime(LocalDateTime.now());
        measurement.setApprovedBy(SecurityFrameworkUtils.getLoginUserId());
        measurement.setApproveRemark(approveReqVO.getComment());
        measurementMapper.updateById(measurement);
        // 12. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, measurement.getId(), "APPROVE",
                MeasurementStatusEnum.DECLARED.getStatus(), MeasurementStatusEnum.APPROVED.getStatus(),
                null, approveReqVO.getComment(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidMeasurement(Long id) {
        // 1. 加锁校验存在；重复作废返回状态错误
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(id);
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (Objects.equals(measurement.getStatus(), MeasurementStatusEnum.VOID.getStatus())) {
            throw exception(MEASUREMENT_VOID_FAIL_STATUS, id);
        }
        // 2. 草稿/已申报无下游，直接作废
        if (Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())
                || Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DECLARED.getStatus())) {
            Integer fromStatus = measurement.getStatus();
            measurement.setStatus(MeasurementStatusEnum.VOID.getStatus());
            measurementMapper.updateById(measurement);
            documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "VOID",
                    fromStatus, MeasurementStatusEnum.VOID.getStatus(), null, null, null);
            return;
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.APPROVED.getStatus())) {
            throw exception(MEASUREMENT_VOID_FAIL_STATUS, id);
        }
        // 3. 已审定：先锁应收，校验未收款且无有效分配
        ErpFinReceivableDO receivable = receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), id);
        if (receivable != null) {
            List<ErpFinReceivableDO> lockedReceivables = receivableMapper
                    .selectListByIdsForUpdate(Collections.singletonList(receivable.getId()));
            ErpFinReceivableDO lockedReceivable = CollUtil.isEmpty(lockedReceivables)
                    ? null : lockedReceivables.get(0);
            if (lockedReceivable != null
                    && !Objects.equals(lockedReceivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())
                    && (nullToZero(lockedReceivable.getReceivedAmount()).signum() > 0
                    || receiptAllocationMapper.selectCountActiveByReceivableId(lockedReceivable.getId()) > 0)) {
                throw exception(MEASUREMENT_VOID_FAIL_RECEIVED, id);
            }
            // 自动应收作废；并发收款竞态时把 092_006 统一转成 091_013
            try {
                receivableService.voidAutoReceivableBySource(
                        ReceivableSourceTypeEnum.MEASUREMENT.getSourceType(), id);
            } catch (ServiceException ex) {
                if (Objects.equals(ex.getCode(), RECEIVABLE_VOID_FAIL_RECEIVED.getCode())) {
                    throw exception(MEASUREMENT_VOID_FAIL_RECEIVED, id);
                }
                throw ex;
            }
        }
        // 4. 反向扣减 BOQ 已计量，不得为负
        List<ErpFinMeasurementItemDO> items = measurementItemMapper
                .selectListByMeasurementIdForUpdate(id);
        Set<Long> boqItemIds = convertSet(items, ErpFinMeasurementItemDO::getBoqItemId);
        List<ErpBoqItemDO> boqItems = boqItemService.getBoqItemListForUpdate(boqItemIds);
        Map<Long, ErpBoqItemDO> boqItemMap = convertMap(boqItems, ErpBoqItemDO::getId);
        for (ErpFinMeasurementItemDO item : items) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            if (boqItem == null) {
                // 历史数据：已删除的 BOQ 行 measured_quantity 必为 0，其各行审定量也必为 0，无金额可反冲
                continue;
            }
            BigDecimal measuredQuantity = normalizeQuantity(nullToZero(boqItem.getMeasuredQuantity())
                    .subtract(nullToZero(item.getApprovedQuantity())));
            BigDecimal measuredAmount = normalizeAmount(nullToZero(boqItem.getMeasuredAmount())
                    .subtract(nullToZero(item.getApprovedAmount())));
            if (measuredQuantity.signum() < 0 || measuredAmount.signum() < 0) {
                throw exception(BOQ_ITEM_OVER_MEASURE, boqItem.getId());
            }
            boqItem.setMeasuredQuantity(measuredQuantity);
            boqItem.setMeasuredAmount(measuredAmount);
            boqItemMapper.updateById(boqItem);
        }
        // 5. 反向扣减质保金，余额不得为负
        retentionService.reverseRetained(measurement.getContractId(),
                normalizeAmount(measurement.getDeductRetentionAmount()));
        // 6. 关联付款计划回置未执行、清空应收
        if (measurement.getPaymentPlanId() != null) {
            ErpFinPaymentPlanDO paymentPlan = paymentPlanMapper
                    .selectByIdForUpdate(measurement.getPaymentPlanId());
            Long voidedReceivableId = receivable != null ? receivable.getId() : measurement.getReceivableId();
            if (paymentPlan != null && (paymentPlan.getReceivableId() == null
                    || Objects.equals(paymentPlan.getReceivableId(), voidedReceivableId))) {
                // 显式 UpdateWrapper 才能把 receivable_id 置空（updateById 默认忽略 null 字段）
                int updated = paymentPlanMapper.update(null,
                        new LambdaUpdateWrapper<ErpFinPaymentPlanDO>()
                                .eq(ErpFinPaymentPlanDO::getId, paymentPlan.getId())
                                .eq(paymentPlan.getReceivableId() != null,
                                        ErpFinPaymentPlanDO::getReceivableId, voidedReceivableId)
                                .set(ErpFinPaymentPlanDO::getStatus, PLAN_STATUS_PENDING)
                                .set(ErpFinPaymentPlanDO::getReceivableId, null));
                if (updated > 0) {
                    paymentPlan.setStatus(PLAN_STATUS_PENDING);
                    paymentPlan.setReceivableId(null);
                }
            }
        }
        // 7. 计量置作废并记录事件
        measurement.setStatus(MeasurementStatusEnum.VOID.getStatus());
        measurementMapper.updateById(measurement);
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "VOID",
                MeasurementStatusEnum.APPROVED.getStatus(), MeasurementStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    @Override
    public MeasurementRespVO getMeasurement(Long id) {
        ErpFinMeasurementDO measurement = validateMeasurementExists(id);
        MeasurementRespVO respVO = buildMeasurementRespVOList(Collections.singletonList(measurement)).get(0);
        respVO.setItems(BeanUtils.toBean(measurementItemMapper.selectListByMeasurementId(id),
                MeasurementItemRespVO.class));
        return respVO;
    }

    @Override
    public PageResult<MeasurementRespVO> getMeasurementPage(MeasurementPageReqVO pageReqVO) {
        PageResult<ErpFinMeasurementDO> pageResult = measurementMapper.selectPage(pageReqVO,
                new LambdaQueryWrapperX<ErpFinMeasurementDO>()
                        .eqIfPresent(ErpFinMeasurementDO::getProjectId, pageReqVO.getProjectId())
                        .eqIfPresent(ErpFinMeasurementDO::getContractId, pageReqVO.getContractId())
                        .eqIfPresent(ErpFinMeasurementDO::getPeriodYm, pageReqVO.getPeriodYm())
                        .eqIfPresent(ErpFinMeasurementDO::getStatus, pageReqVO.getStatus())
                        .betweenIfPresent(ErpFinMeasurementDO::getMeasureDate, pageReqVO.getMeasureDate())
                        .orderByDesc(ErpFinMeasurementDO::getMeasureDate)
                        .orderByDesc(ErpFinMeasurementDO::getId));
        return new PageResult<>(buildMeasurementRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<MeasurementItemRespVO> getMeasurementItemList(Long measurementId) {
        validateMeasurementExists(measurementId);
        return BeanUtils.toBean(measurementItemMapper.selectListByMeasurementId(measurementId),
                MeasurementItemRespVO.class);
    }

    private ErpFinMeasurementDO validateMeasurementExists(Long id) {
        ErpFinMeasurementDO measurement = measurementMapper.selectById(id);
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        return measurement;
    }

    private void validatePeriodYm(String periodYm) {
        if (periodYm == null) {
            throw exception(MEASUREMENT_PERIOD_INVALID, periodYm);
        }
        try {
            YearMonth.parse(periodYm, PERIOD_FORMATTER);
        } catch (Exception ex) {
            throw exception(MEASUREMENT_PERIOD_INVALID, periodYm);
        }
    }

    private ErpContractDO validateContract(Long projectId, Long contractId) {
        projectService.validateProjectExists(projectId);
        ErpContractDO contract = contractMapper.selectById(contractId);
        boolean valid = contract != null
                && Objects.equals(contract.getProjectId(), projectId)
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()))
                && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType());
        if (!valid) {
            throw exception(MEASUREMENT_CONTRACT_INVALID, contractId);
        }
        return contract;
    }

    private void validatePeriodAvailable(Long contractId, String periodYm, Long excludeId) {
        ErpFinMeasurementDO existing = measurementMapper.selectByContractAndPeriod(contractId, periodYm);
        if (existing != null && !Objects.equals(existing.getId(), excludeId)) {
            throw exception(MEASUREMENT_PERIOD_EXISTS, contractId, periodYm);
        }
    }

    private void validateSaveItems(List<MeasurementItemSaveReqVO> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        Set<Long> boqItemIds = new HashSet<>();
        for (MeasurementItemSaveReqVO item : items) {
            if (item == null || item.getBoqItemId() == null || item.getDeclaredQuantity() == null
                    || item.getDeclaredQuantity().signum() < 0) {
                throw exception(MEASUREMENT_ITEM_INVALID, item != null ? item.getBoqItemId() : null);
            }
            if (!boqItemIds.add(item.getBoqItemId())) {
                throw exception(MEASUREMENT_ITEM_DUPLICATE, item.getBoqItemId());
            }
        }
    }

    private Map<Long, ErpBoqItemDO> validateMeasurableItems(List<MeasurementItemSaveReqVO> items,
                                                                 Long contractId, Long projectId) {
        Map<Long, ErpBoqItemDO> boqItemMap = new LinkedHashMap<>();
        for (MeasurementItemSaveReqVO item : items) {
            boqItemMap.put(item.getBoqItemId(),
                    validateMeasurableBoqItem(item.getBoqItemId(), contractId, projectId));
        }
        return boqItemMap;
    }

    /**
     * 校验 BOQ 行可计量；不属于同合同/项目时统一转为计量明细无效
     */
    private ErpBoqItemDO validateMeasurableBoqItem(Long boqItemId, Long contractId, Long projectId) {
        try {
            return boqItemService.validateBoqItemMeasurable(boqItemId, contractId, projectId);
        } catch (ServiceException ex) {
            if (Objects.equals(ex.getCode(), BOQ_ITEM_CONTRACT_INVALID.getCode())) {
                throw exception(MEASUREMENT_ITEM_INVALID, boqItemId);
            }
            throw ex;
        }
    }

    private static List<ErpFinMeasurementItemDO> buildMeasurementItems(
            List<MeasurementItemSaveReqVO> items, Map<Long, ErpBoqItemDO> boqItemMap, Long projectId) {
        return items.stream().map(item -> {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            BigDecimal quantity = normalizeQuantity(item.getDeclaredQuantity());
            BigDecimal unitPrice = normalizeAmount(boqItem.getUnitPrice());
            return ErpFinMeasurementItemDO.builder()
                    .projectId(projectId)
                    .boqItemId(boqItem.getId())
                    .itemCode(boqItem.getItemCode())
                    .itemName(boqItem.getItemName())
                    .wbsCode(boqItem.getWbsCode())
                    .unit(boqItem.getUnit())
                    .declaredQuantity(quantity)
                    .approvedQuantity(zero())
                    .unitPrice(unitPrice)
                    .declaredAmount(normalizeAmount(quantity.multiply(unitPrice)))
                    .approvedAmount(zero())
                    .remark(item.getRemark())
                    .build();
        }).toList();
    }

    private static BigDecimal sumDeclaredAmount(List<ErpFinMeasurementItemDO> items) {
        return normalizeAmount(items.stream()
                .map(ErpFinMeasurementItemDO::getDeclaredAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private Map<Long, BigDecimal> validateApproveItems(List<MeasurementApproveItemReqVO> reqItems,
                                                       List<ErpFinMeasurementItemDO> items) {
        if (CollUtil.isEmpty(reqItems) || reqItems.size() != items.size()) {
            throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
        }
        Map<Long, BigDecimal> approvedQuantityMap = new LinkedHashMap<>();
        for (MeasurementApproveItemReqVO reqItem : reqItems) {
            if (reqItem == null || reqItem.getId() == null) {
                throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
            }
            if (reqItem.getApprovedQuantity() == null) {
                throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
            }
            if (approvedQuantityMap.put(reqItem.getId(),
                    normalizeQuantity(reqItem.getApprovedQuantity())) != null) {
                throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
            }
        }
        Map<Long, ErpFinMeasurementItemDO> itemMap = convertMap(items,
                ErpFinMeasurementItemDO::getId);
        for (Map.Entry<Long, BigDecimal> entry : approvedQuantityMap.entrySet()) {
            ErpFinMeasurementItemDO item = itemMap.get(entry.getKey());
            if (item == null) {
                throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
            }
            if (entry.getValue().signum() < 0
                    || entry.getValue().compareTo(nullToZero(item.getDeclaredQuantity())) > 0) {
                throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
            }
        }
        return approvedQuantityMap;
    }

    private static BigDecimal validateDeduction(BigDecimal amount) {
        BigDecimal deduction = normalizeAmount(amount);
        if (deduction.signum() < 0) {
            throw exception(MEASUREMENT_DEDUCTION_INVALID);
        }
        return deduction;
    }

    /**
     * 解析应收到期日：指定计划 > 自动匹配 PROGRESS 计划 > 手工到期日 > 合同账期。
     *
     * 计划在质保金累计后加锁，符合「质保金台账 -> 付款计划」顺序；
     * 应收在计划锁定后插入，保证一个计划只关联一张应收。
     */
    private PaymentPlanResolution resolvePaymentPlan(ErpFinMeasurementDO measurement,
                                                     MeasurementApproveReqVO approveReqVO) {
        // 1. 指定计划：必须同合同、待执行、未关联应收
        if (approveReqVO.getPaymentPlanId() != null) {
            ErpFinPaymentPlanDO paymentPlan = paymentPlanMapper
                    .selectByIdForUpdate(approveReqVO.getPaymentPlanId());
            if (paymentPlan == null
                    || !Objects.equals(paymentPlan.getContractId(), measurement.getContractId())) {
                throw exception(MEASUREMENT_CONTRACT_INVALID, measurement.getContractId());
            }
            if (!Objects.equals(paymentPlan.getStatus(), PLAN_STATUS_PENDING)
                    || paymentPlan.getReceivableId() != null) {
                throw exception(MEASUREMENT_STATUS_INVALID, paymentPlan.getStatus());
            }
            if (paymentPlan.getDueDate() == null) {
                throw exception(RECEIVABLE_DUE_DATE_INVALID);
            }
            return new PaymentPlanResolution(paymentPlan, paymentPlan.getDueDate(), DueDateSourceEnum.PLAN);
        }
        // 2. 自动匹配：同合同、待执行、PROGRESS、到期日不早于计量日，按到期日/排序/编号升序
        List<ErpFinPaymentPlanDO> candidates = paymentPlanMapper.selectListPendingByContractAndStage(
                measurement.getContractId(), PLAN_STAGE_PROGRESS, measurement.getMeasureDate());
        for (ErpFinPaymentPlanDO candidate : candidates) {
            if (candidate.getId() == null) {
                continue;
            }
            ErpFinPaymentPlanDO paymentPlan = paymentPlanMapper.selectByIdForUpdate(candidate.getId());
            if (paymentPlan == null
                    || !Objects.equals(paymentPlan.getStatus(), PLAN_STATUS_PENDING)
                    || paymentPlan.getReceivableId() != null
                    || !Objects.equals(paymentPlan.getContractId(), measurement.getContractId())
                    || paymentPlan.getDueDate() == null
                    || paymentPlan.getDueDate().isBefore(measurement.getMeasureDate())) {
                continue;
            }
            return new PaymentPlanResolution(paymentPlan, paymentPlan.getDueDate(), DueDateSourceEnum.PLAN);
        }
        // 3. 请求手工到期日
        if (approveReqVO.getDueDate() != null) {
            return new PaymentPlanResolution(null, approveReqVO.getDueDate(), DueDateSourceEnum.MANUAL);
        }
        // 4. 合同账期
        return new PaymentPlanResolution(null,
                receivableService.calculateDueDate(measurement.getMeasureDate(), measurement.getContractId()),
                DueDateSourceEnum.TERMS);
    }

    /**
     * 将计量单 DO 列表转换为 VO，并批量填充项目、合同名称
     */
    private List<MeasurementRespVO> buildMeasurementRespVOList(List<ErpFinMeasurementDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinMeasurementDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinMeasurementDO::getContractId)),
                ErpContractDO::getId);
        return BeanUtils.toBean(list, MeasurementRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
        });
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeQuantity(BigDecimal value) {
        return nullToZero(value).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeRate(BigDecimal value) {
        return nullToZero(value).setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zeroRate() {
        return BigDecimal.ZERO.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private record PaymentPlanResolution(ErpFinPaymentPlanDO plan, LocalDate dueDate,
                                         DueDateSourceEnum dueDateSource) {

        private Long planId() {
            return plan != null ? plan.getId() : null;
        }

    }

}
