package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionCorrectReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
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
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockConsumptionCorrectCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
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
import java.util.ArrayList;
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
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_BATCH_WAREHOUSE_INVALID;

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
    private static final String CONSUMPTION_SOURCE_TYPE = "MEASUREMENT";
    private static final String CONSUMPTION_OWNER_A = "A";
    private static final String CONSUMPTION_OWNER_B = "B";
    private static final Integer CONSUMPTION_STATUS_DRAFT = 0;
    private static final Integer CONSUMPTION_STATUS_POSTED = 20;
    private static final Integer CONSUMPTION_STATUS_REVERSED = 40;
    private static final String PROJECT_CONSUMPTION_SOURCE_MEASUREMENT = "MEASUREMENT";

    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpStockLedgerService stockLedgerService;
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
        // 2.1 预校验材料消耗行（尚未插入，source_item_id 待明细插入后回填）
        List<List<ErpEngineeringConsumptionDO>> consumptions = buildConsumptionRows(
                createReqVO.getProjectId(), createReqVO.getItems());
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
        // 4. 插入明细与材料消耗子行
        for (int i = 0; i < items.size(); i++) {
            ErpFinMeasurementItemDO item = items.get(i);
            item.setMeasurementId(measurement.getId());
            measurementItemMapper.insert(item);
            insertConsumptionRows(measurement.getId(), item.getId(), consumptions.get(i));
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
        List<List<ErpEngineeringConsumptionDO>> consumptions = buildConsumptionRows(
                updateReqVO.getProjectId(), updateReqVO.getItems());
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
        // 5. 逻辑删除旧明细与草稿消耗行后整体重建
        deleteDraftConsumptionRows(updateReqVO.getId());
        measurementItemMapper.deleteByMeasurementId(updateReqVO.getId());
        for (int i = 0; i < items.size(); i++) {
            ErpFinMeasurementItemDO item = items.get(i);
            item.setMeasurementId(updateReqVO.getId());
            measurementItemMapper.insert(item);
            insertConsumptionRows(updateReqVO.getId(), item.getId(), consumptions.get(i));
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
        // 3. 逻辑删除明细与草稿消耗行
        deleteDraftConsumptionRows(id);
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
        // 3.5 材料消耗按实际用量绝对数 FIFO 扣减（A 只记数量，B 取批次成本）
        Integer consumptionPostingVersion = postMeasurementConsumptions(
                measurement, approvedQuantityMap);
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
        measurement.setConsumptionPostingVersion(consumptionPostingVersion);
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
        // 1.1 已做消耗更正的审定单不允许作废：更正流水与作废反冲无法安全叠加
        if (Objects.equals(measurement.getStatus(), MeasurementStatusEnum.APPROVED.getStatus())
                && hasCorrectedConsumptions(measurement)) {
            throw exception(MEASUREMENT_CONSUMPTION_CORRECTION_VOID_BLOCKED, id);
        }
        // 2. 草稿/已申报无下游，直接作废
        if (Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())
                || Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DECLARED.getStatus())) {
            Integer fromStatus = measurement.getStatus();
            markConsumptionsReversed(id);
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
        // 4.5 反冲材料消耗：按原批次精确回补，写 101 流水
        reverseMeasurementConsumptions(measurement);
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
        List<MeasurementItemRespVO> itemVOs = BeanUtils.toBean(
                measurementItemMapper.selectListByMeasurementId(id), MeasurementItemRespVO.class);
        fillConsumptions(id, itemVOs);
        respVO.setItems(itemVOs);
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
        List<MeasurementItemRespVO> itemVOs = BeanUtils.toBean(
                measurementItemMapper.selectListByMeasurementId(measurementId),
                MeasurementItemRespVO.class);
        fillConsumptions(measurementId, itemVOs);
        return itemVOs;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConsumptions(MeasurementConsumptionSaveReqVO updateReqVO) {
        // 1. 加锁计量头，仅草稿/已申报可改消耗
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(updateReqVO.getMeasurementId());
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())
                && !Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DECLARED.getStatus())) {
            throw exception(MEASUREMENT_CONSUMPTION_UPDATE_FAIL_STATUS, measurement.getId());
        }
        // 2. 计量行必须属于本单
        List<ErpFinMeasurementItemDO> items = measurementItemMapper
                .selectListByMeasurementIdForUpdate(measurement.getId());
        Set<Long> itemIds = convertSet(items, ErpFinMeasurementItemDO::getId);
        // 3. 校验并构建新的消耗行
        List<ErpEngineeringConsumptionDO> rows = buildConsumptionRows(measurement.getProjectId(),
                updateReqVO.getItems() != null ? updateReqVO.getItems() : Collections.emptyList(), itemIds);
        // 4. 整体替换草稿消耗行
        deleteDraftConsumptionRows(measurement.getId());
        insertConsumptionRows(measurement.getId(), null, rows);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, measurement.getId(),
                "UPDATE_CONSUMPTION", measurement.getStatus(), measurement.getStatus(), null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void correctConsumption(MeasurementConsumptionCorrectReqVO correctReqVO) {
        // 1. 按消耗行定位计量单，按固定锁序锁计量头 -> 消耗行
        ErpEngineeringConsumptionDO snapshot = consumptionMapper.selectById(
                correctReqVO.getConsumptionId());
        if (snapshot == null || !Objects.equals(snapshot.getSourceType(), CONSUMPTION_SOURCE_TYPE)) {
            throw exception(MEASUREMENT_CONSUMPTION_NOT_FOUND, correctReqVO.getConsumptionId());
        }
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(snapshot.getSourceId());
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        ErpEngineeringConsumptionDO row = consumptionMapper.selectOneForUpdate(
                ErpEngineeringConsumptionDO::getId, correctReqVO.getConsumptionId());
        if (row == null
                || !Objects.equals(row.getSourceType(), CONSUMPTION_SOURCE_TYPE)
                || !Objects.equals(row.getSourceId(), measurement.getId())) {
            throw exception(MEASUREMENT_CONSUMPTION_NOT_FOUND, correctReqVO.getConsumptionId());
        }
        if (correctReqVO.getQuantity() == null) {
            throw exception(MEASUREMENT_CONSUMPTION_CORRECTION_INVALID);
        }
        // 2. 仅已审定单据的已过账消耗行可更正
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.APPROVED.getStatus())
                || !Objects.equals(row.getStatus(), CONSUMPTION_STATUS_POSTED)) {
            throw exception(MEASUREMENT_CONSUMPTION_CORRECTION_STATUS, measurement.getId(), row.getId());
        }
        BigDecimal oldQuantity = nullToZero(row.getQuantity())
                .setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
        BigDecimal newQuantity = nullToZero(correctReqVO.getQuantity())
                .setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
        if (newQuantity.signum() < 0) {
            throw exception(MEASUREMENT_CONSUMPTION_CORRECTION_INVALID);
        }
        if (newQuantity.compareTo(oldQuantity) == 0) {
            return;
        }
        // 3. 只按差额补扣/退回原批次，写 104 流水
        int nextVersion = (row.getPostingVersion() != null ? row.getPostingVersion() : 0) + 1;
        stockLedgerService.correctConsumption(ErpStockConsumptionCorrectCmd.builder()
                .sourceType(CONSUMPTION_SOURCE_TYPE)
                .sourceId(measurement.getId())
                .sourceNo(measurement.getNo())
                .projectId(measurement.getProjectId())
                .contractId(measurement.getContractId())
                .warehouseId(row.getWarehouseId())
                .ownerType(row.getOwnerType())
                .boqItemId(row.getBoqItemId())
                .consumptionId(row.getId())
                .unit(row.getUnit())
                .itemCode(row.getItemCode())
                .itemName(row.getItemName())
                .oldQuantity(oldQuantity)
                .newQuantity(newQuantity)
                .batchItemId(correctReqVO.getBatchItemId())
                .postingVersion(nextVersion)
                .bizTime(LocalDateTime.now())
                .build());
        // 4. 更新消耗台账当前数量与版本
        consumptionMapper.updateById(new ErpEngineeringConsumptionDO().setId(row.getId())
                .setQuantity(newQuantity).setPostingVersion(nextVersion));
        // 5. 强制记录原因与前后数量
        documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, measurement.getId(),
                "CONSUMPTION_CORRECTION", measurement.getStatus(), measurement.getStatus(), null,
                correctReqVO.getReason(), "{\"consumptionId\":" + row.getId()
                        + ",\"oldQuantity\":\"" + oldQuantity.toPlainString()
                        + "\",\"newQuantity\":\"" + newQuantity.toPlainString() + "\"}");
    }

    // ==================== 材料消耗 ====================

    /**
     * 按计量明细构建消耗行模板（source_id/source_item_id 插入后回填），并校验项目消耗来源、单位、仓。
     */
    private List<List<ErpEngineeringConsumptionDO>> buildConsumptionRows(
            Long projectId, List<MeasurementItemSaveReqVO> items) {
        boolean hasConsumption = items.stream()
                .anyMatch(item -> CollUtil.isNotEmpty(item.getConsumptions()));
        List<List<ErpEngineeringConsumptionDO>> result = new ArrayList<>(items.size());
        if (!hasConsumption) {
            items.forEach(item -> result.add(Collections.emptyList()));
            return result;
        }
        validateConsumptionProject(projectId);
        Long defaultWarehouseId = resolveDefaultWarehouseId(projectId);
        Long sharedWarehouseId = null;
        for (MeasurementItemSaveReqVO item : items) {
            List<ErpEngineeringConsumptionDO> rows = new ArrayList<>();
            Set<String> keys = new HashSet<>();
            if (CollUtil.isNotEmpty(item.getConsumptions())) {
                for (MeasurementItemSaveReqVO.Consumption consumption : item.getConsumptions()) {
                    Long warehouseId = consumption.getWarehouseId() != null
                            ? consumption.getWarehouseId() : defaultWarehouseId;
                    ErpEngineeringConsumptionDO row = buildConsumptionRow(projectId, null,
                            consumption.getBoqItemId(), consumption.getOwnerType(), warehouseId,
                            consumption.getQuantity(), consumption.getRemark());
                    String key = row.getBoqItemId() + "|" + row.getOwnerType() + "|" + row.getWarehouseId();
                    if (!keys.add(key)) {
                        throw exception(MEASUREMENT_CONSUMPTION_DUPLICATE, row.getBoqItemId());
                    }
                    sharedWarehouseId = ensureSameWarehouse(sharedWarehouseId, warehouseId);
                    rows.add(row);
                }
            }
            result.add(rows);
        }
        return result;
    }

    /**
     * 按 update-consumptions 的扁平列表构建消耗行（已带 source_item_id）。
     */
    private List<ErpEngineeringConsumptionDO> buildConsumptionRows(
            Long projectId, List<MeasurementConsumptionSaveReqVO.Item> items, Set<Long> itemIds) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        validateConsumptionProject(projectId);
        Long defaultWarehouseId = resolveDefaultWarehouseId(projectId);
        Long sharedWarehouseId = null;
        Set<String> keys = new HashSet<>();
        List<ErpEngineeringConsumptionDO> rows = new ArrayList<>(items.size());
        for (MeasurementConsumptionSaveReqVO.Item consumption : items) {
            if (!itemIds.contains(consumption.getSourceItemId())) {
                throw exception(MEASUREMENT_CONSUMPTION_ITEM_MISMATCH, consumption.getSourceItemId());
            }
            Long warehouseId = consumption.getWarehouseId() != null
                    ? consumption.getWarehouseId() : defaultWarehouseId;
            ErpEngineeringConsumptionDO row = buildConsumptionRow(projectId, consumption.getSourceItemId(),
                    consumption.getBoqItemId(), consumption.getOwnerType(), warehouseId,
                    consumption.getQuantity(), consumption.getRemark());
            String key = row.getSourceItemId() + "|" + row.getBoqItemId() + "|"
                    + row.getOwnerType() + "|" + row.getWarehouseId();
            if (!keys.add(key)) {
                throw exception(MEASUREMENT_CONSUMPTION_DUPLICATE, row.getBoqItemId());
            }
            sharedWarehouseId = ensureSameWarehouse(sharedWarehouseId, warehouseId);
            rows.add(row);
        }
        return rows;
    }

    private ErpEngineeringConsumptionDO buildConsumptionRow(Long projectId, Long sourceItemId, Long boqItemId,
                                                            String ownerType, Long warehouseId,
                                                            BigDecimal quantity, String remark) {
        if (boqItemId == null || quantity == null || quantity.signum() <= 0
                || (!CONSUMPTION_OWNER_A.equals(ownerType) && !CONSUMPTION_OWNER_B.equals(ownerType))) {
            throw exception(MEASUREMENT_CONSUMPTION_ITEM_INVALID, sourceItemId);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
        ErpBoqItemDO boqItem = boqItemService.validateStockItemForProject(boqItemId, projectId);
        return ErpEngineeringConsumptionDO.builder()
                .sourceType(CONSUMPTION_SOURCE_TYPE)
                .sourceItemId(sourceItemId)
                .projectId(projectId)
                .boqItemId(boqItem.getId())
                .itemCode(boqItem.getItemCode())
                .itemName(boqItem.getItemName())
                .ownerType(ownerType)
                .warehouseId(warehouseId)
                .quantity(normalizeQuantity(quantity))
                .unit(boqItem.getStockUnit())
                .status(CONSUMPTION_STATUS_DRAFT)
                .postingVersion(0)
                .remark(remark)
                .build();
    }

    private void validateConsumptionProject(Long projectId) {
        ErpProjectDO project = projectService.validateProjectExists(projectId);
        if (!PROJECT_CONSUMPTION_SOURCE_MEASUREMENT.equals(project.getConsumptionSource())) {
            throw exception(MEASUREMENT_CONSUMPTION_SOURCE_INVALID, projectId,
                    project.getConsumptionSource() != null ? project.getConsumptionSource() : "NONE");
        }
    }

    private Long resolveDefaultWarehouseId(Long projectId) {
        ErpProjectWarehouseDO defaultWarehouse = projectWarehouseMapper.selectDefaultByProjectId(projectId);
        if (defaultWarehouse != null) {
            return defaultWarehouse.getWarehouseId();
        }
        List<ErpProjectWarehouseDO> warehouses = projectWarehouseMapper.selectListByProjectId(projectId);
        if (warehouses.size() == 1) {
            return warehouses.get(0).getWarehouseId();
        }
        throw exception(MEASUREMENT_CONSUMPTION_WAREHOUSE_MISSING, projectId);
    }

    private static Long ensureSameWarehouse(Long currentWarehouseId, Long warehouseId) {
        if (currentWarehouseId == null) {
            return warehouseId;
        }
        if (!Objects.equals(currentWarehouseId, warehouseId)) {
            throw exception(MEASUREMENT_CONSUMPTION_WAREHOUSE_MISMATCH, currentWarehouseId, warehouseId);
        }
        return currentWarehouseId;
    }

    private void insertConsumptionRows(Long measurementId, Long sourceItemId,
                                       List<ErpEngineeringConsumptionDO> rows) {
        if (CollUtil.isEmpty(rows)) {
            return;
        }
        for (ErpEngineeringConsumptionDO row : rows) {
            row.setSourceId(measurementId);
            if (sourceItemId != null) {
                row.setSourceItemId(sourceItemId);
            }
            consumptionMapper.insert(row);
        }
    }

    /**
     * 删除草稿消耗行；出现已过账行说明状态异常，拒绝重建以免破坏流水。
     */
    private void deleteDraftConsumptionRows(Long measurementId) {
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySource(
                CONSUMPTION_SOURCE_TYPE, measurementId);
        for (ErpEngineeringConsumptionDO row : rows) {
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_DRAFT)) {
                throw exception(MEASUREMENT_CONSUMPTION_UPDATE_FAIL_STATUS, measurementId);
            }
        }
        consumptionMapper.deleteBySource(CONSUMPTION_SOURCE_TYPE, measurementId);
    }

    private void markConsumptionsReversed(Long measurementId) {
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySource(
                CONSUMPTION_SOURCE_TYPE, measurementId);
        for (ErpEngineeringConsumptionDO row : rows) {
            if (Objects.equals(row.getStatus(), CONSUMPTION_STATUS_REVERSED)) {
                continue;
            }
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_DRAFT)) {
                throw exception(MEASUREMENT_CONSUMPTION_STATUS_INVALID, row.getId(), row.getStatus());
            }
            consumptionMapper.updateById(new ErpEngineeringConsumptionDO().setId(row.getId())
                    .setStatus(CONSUMPTION_STATUS_REVERSED));
        }
    }

    /**
     * 审定过账：按消耗行绝对数量 FIFO 扣减，写 100 流水；一条计量单共用过账版本。
     */
    private Integer postMeasurementConsumptions(ErpFinMeasurementDO measurement,
                                                Map<Long, BigDecimal> approvedQuantityMap) {
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySourceForUpdate(
                CONSUMPTION_SOURCE_TYPE, measurement.getId());
        if (CollUtil.isEmpty(rows)) {
            return measureConsumptionVersion(measurement);
        }
        List<ErpEngineeringConsumptionDO> activeRows = new ArrayList<>();
        for (ErpEngineeringConsumptionDO row : rows) {
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_REVERSED)) {
                activeRows.add(row);
            }
        }
        if (activeRows.isEmpty()) {
            return measureConsumptionVersion(measurement);
        }
        int nextVersion = measureConsumptionVersion(measurement) + 1;
        Long warehouseId = activeRows.get(0).getWarehouseId();
        // 同一计量单可能同时消耗 A/B 两货主，必须按货主拆成独立过账
        Map<String, List<ErpStockPostItem>> itemsByOwner = new LinkedHashMap<>();
        for (ErpEngineeringConsumptionDO row : activeRows) {
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_DRAFT)) {
                throw exception(MEASUREMENT_CONSUMPTION_STATUS_INVALID, row.getId(), row.getStatus());
            }
            BigDecimal approvedQuantity = nullToZero(approvedQuantityMap.get(row.getSourceItemId()));
            if (approvedQuantity.signum() <= 0) {
                throw exception(MEASUREMENT_CONSUMPTION_APPROVED_ZERO, row.getSourceItemId());
            }
            if (!Objects.equals(row.getWarehouseId(), warehouseId)) {
                throw exception(MEASUREMENT_CONSUMPTION_WAREHOUSE_MISMATCH,
                        warehouseId, row.getWarehouseId());
            }
            itemsByOwner.computeIfAbsent(row.getOwnerType(), key -> new ArrayList<>())
                    .add(ErpStockPostItem.builder()
                            .boqItemId(row.getBoqItemId())
                            .sourceItemId(row.getId())
                            .quantity(row.getQuantity())
                            .unit(row.getUnit())
                            .itemCode(row.getItemCode())
                            .itemName(row.getItemName())
                            .build());
        }
        for (Map.Entry<String, List<ErpStockPostItem>> entry : itemsByOwner.entrySet()) {
            stockLedgerService.post(ErpStockPostCmd.builder()
                    .direction("OUT")
                    .sourceType(ErpStockSourceTypeEnum.MEASUREMENT.getType())
                    .sourceId(measurement.getId())
                    .sourceNo(measurement.getNo())
                    .postingVersion(nextVersion)
                    .bizType(ErpStockRecordBizTypeEnum.MEASUREMENT_CONSUME.getType())
                    .bizTime(measurement.getMeasureDate() != null
                            ? measurement.getMeasureDate().atStartOfDay() : LocalDateTime.now())
                    .projectId(measurement.getProjectId())
                    .contractId(measurement.getContractId())
                    .warehouseId(warehouseId)
                    .ownerType(entry.getKey())
                    .items(entry.getValue())
                    .build());
        }
        for (ErpEngineeringConsumptionDO row : activeRows) {
            consumptionMapper.updateById(new ErpEngineeringConsumptionDO().setId(row.getId())
                    .setStatus(CONSUMPTION_STATUS_POSTED).setPostingVersion(nextVersion));
        }
        return nextVersion;
    }

    /**
     * 是否存在已更正的消耗行：已过账行版本高于计量头记录的统一过账版本。
     */
    private boolean hasCorrectedConsumptions(ErpFinMeasurementDO measurement) {
        if (measurement.getConsumptionPostingVersion() == null) {
            return false;
        }
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySource(
                CONSUMPTION_SOURCE_TYPE, measurement.getId());
        return rows.stream().anyMatch(row ->
                Objects.equals(row.getStatus(), CONSUMPTION_STATUS_POSTED)
                        && !Objects.equals(row.getPostingVersion(),
                        measurement.getConsumptionPostingVersion()));
    }

    /**
     * 作废反冲：按原 100 流水精确回补批次，写 101 流水；未过账的草稿行直接置 40。
     */
    private void reverseMeasurementConsumptions(ErpFinMeasurementDO measurement) {
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySourceForUpdate(
                CONSUMPTION_SOURCE_TYPE, measurement.getId());
        boolean hasPosted = rows.stream()
                .anyMatch(row -> Objects.equals(row.getStatus(), CONSUMPTION_STATUS_POSTED));
        if (hasPosted) {
            int version = measureConsumptionVersion(measurement);
            if (version <= 0) {
                throw exception(MEASUREMENT_CONSUMPTION_REVERSE_FAIL, measurement.getId());
            }
            stockLedgerService.reverse(ErpStockReverseCmd.builder()
                    .sourceType(ErpStockSourceTypeEnum.MEASUREMENT.getType())
                    .sourceId(measurement.getId())
                    .sourceNo(measurement.getNo())
                    .originalBizType(ErpStockRecordBizTypeEnum.MEASUREMENT_CONSUME.getType())
                    .reverseBizType(ErpStockRecordBizTypeEnum.MEASUREMENT_CONSUME_CANCEL.getType())
                    .postingVersion(version)
                    .bizTime(LocalDateTime.now())
                    .build());
        }
        for (ErpEngineeringConsumptionDO row : rows) {
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_REVERSED)) {
                consumptionMapper.updateById(new ErpEngineeringConsumptionDO().setId(row.getId())
                        .setStatus(CONSUMPTION_STATUS_REVERSED));
            }
        }
    }

    private void fillConsumptions(Long measurementId, List<MeasurementItemRespVO> itemVOs) {
        if (CollUtil.isEmpty(itemVOs)) {
            return;
        }
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySource(
                CONSUMPTION_SOURCE_TYPE, measurementId);
        Map<Long, List<MeasurementConsumptionRespVO>> consumptionMap = new LinkedHashMap<>();
        for (ErpEngineeringConsumptionDO row : rows) {
            consumptionMap.computeIfAbsent(row.getSourceItemId(), key -> new ArrayList<>())
                    .add(BeanUtils.toBean(row, MeasurementConsumptionRespVO.class));
        }
        itemVOs.forEach(itemVO -> itemVO.setConsumptions(
                consumptionMap.getOrDefault(itemVO.getId(), Collections.emptyList())));
    }

    private static int measureConsumptionVersion(ErpFinMeasurementDO measurement) {
        return measurement.getConsumptionPostingVersion() != null
                ? measurement.getConsumptionPostingVersion() : 0;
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
