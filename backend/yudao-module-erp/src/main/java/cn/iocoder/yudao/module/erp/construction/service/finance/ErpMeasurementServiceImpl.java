package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementWorkCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PricingScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngQuotaService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_BATCH_WAREHOUSE_INVALID;

/**
 * erp 月度计量 Service 实现类
 *
 * 四分类：NEW_INSTALL 装新 / DEMOLITION 拆除 / CHANGE_VISA 签证变更 / REWORK 返工计量；
 * 计价来源：BOQ 合同清单价 / QUOTA 定额价。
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
    private static final int PRICE_SCALE = 2;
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
    private static final Integer ACTIVE = 1;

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
    @Resource
    private ErpEngQuotaMapper engQuotaMapper;
    @Resource
    private ErpEngChangeOrderService engChangeOrderService;
    @Resource
    private ErpEngDailyMeasureService engDailyMeasureService;
    @Resource
    private ErpEngReworkService engReworkService;
    @Resource
    private ErpEngQuotaService engQuotaService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMeasurement(MeasurementSaveReqVO createReqVO) {
        // 1. 校验期间、明细、合同，并预检同合同+期间唯一
        validatePeriodYm(createReqVO.getPeriodYm());
        validateContract(createReqVO.getProjectId(), createReqVO.getContractId());
        validatePeriodAvailable(createReqVO.getContractId(), createReqVO.getPeriodYm(), null);
        // 2. 直接录入明细：快照清单/定额，校验可计量
        List<ErpFinMeasurementItemDO> manualItems = buildManualItems(createReqVO.getItems(),
                createReqVO.getContractId(), createReqVO.getProjectId());
        List<List<ErpEngineeringConsumptionDO>> consumptions = buildConsumptionRows(
                createReqVO.getProjectId(), createReqVO.getItems() == null
                        ? Collections.emptyList() : createReqVO.getItems());
        // 3. 来源单整单导入：读取每日计量/每日签证/历史返工明细（草稿态即可见，正式占用在单头插入后）
        SourceDocBundle sourceDocs = loadSourceDocs(createReqVO.getDailyMeasureIds(),
                createReqVO.getChangeOrderIds(), createReqVO.getReworkIds(),
                createReqVO.getContractId(), createReqVO.getProjectId(), null);
        List<ErpFinMeasurementItemDO> items = new ArrayList<>(manualItems);
        items.addAll(sourceDocs.items());
        if (items.isEmpty()) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        CategoryAmounts declared = sumDeclaredAmounts(items);
        if (declared.total().signum() < 0) {
            throw exception(MEASUREMENT_DECLARED_NEGATIVE, declared.total().toPlainString());
        }
        if (declared.total().signum() == 0 && !hasChangeVisaItems(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        // 4. 插入单头
        ErpFinMeasurementDO measurement = ErpFinMeasurementDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.MEASUREMENT_NO_PREFIX))
                .projectId(createReqVO.getProjectId())
                .contractId(createReqVO.getContractId())
                .periodYm(createReqVO.getPeriodYm())
                .measureDate(createReqVO.getMeasureDate())
                .declaredAmount(declared.total())
                .newInstallDeclaredAmount(declared.newInstall())
                .demolitionDeclaredAmount(declared.demolition())
                .changeVisaDeclaredAmount(declared.changeVisa())
                .reworkDeclaredAmount(declared.rework())
                .approvedAmount(zero())
                .newInstallApprovedAmount(zero())
                .demolitionApprovedAmount(zero())
                .changeVisaApprovedAmount(zero())
                .reworkApprovedAmount(zero())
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
        // 5. 原子占用来源单，再插入明细与材料消耗子行
        claimSourceDocs(sourceDocs, measurement.getId());
        for (int i = 0; i < manualItems.size(); i++) {
            ErpFinMeasurementItemDO item = manualItems.get(i);
            item.setMeasurementId(measurement.getId());
            measurementItemMapper.insert(item);
            insertConsumptionRows(measurement.getId(), item.getId(), consumptions.get(i));
        }
        for (ErpFinMeasurementItemDO item : sourceDocs.items()) {
            item.setMeasurementId(measurement.getId());
            measurementItemMapper.insert(item);
        }
        // 6. 记录单据事件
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
        // 2. 快照独立接口维护的草稿消耗行：重建明细后按来源身份回挂，避免保存草稿时被静默清空
        DraftConsumptionSnapshot consumptionSnapshot = captureDraftConsumptions(updateReqVO.getId());
        // 3. 校验期间、明细、合同，并预检同合同+期间唯一（排除自身）
        validatePeriodYm(updateReqVO.getPeriodYm());
        validateContract(updateReqVO.getProjectId(), updateReqVO.getContractId());
        validatePeriodAvailable(updateReqVO.getContractId(), updateReqVO.getPeriodYm(), updateReqVO.getId());
        // 3. 重新快照手工明细并读取来源单（允许沿用本单已占用的来源单）
        List<ErpFinMeasurementItemDO> manualItems = buildManualItems(updateReqVO.getItems(),
                updateReqVO.getContractId(), updateReqVO.getProjectId());
        List<List<ErpEngineeringConsumptionDO>> consumptions = buildConsumptionRows(
                updateReqVO.getProjectId(), updateReqVO.getItems() == null
                        ? Collections.emptyList() : updateReqVO.getItems());
        SourceDocBundle sourceDocs = loadSourceDocs(updateReqVO.getDailyMeasureIds(),
                updateReqVO.getChangeOrderIds(), updateReqVO.getReworkIds(),
                updateReqVO.getContractId(), updateReqVO.getProjectId(), updateReqVO.getId());
        List<ErpFinMeasurementItemDO> items = new ArrayList<>(manualItems);
        items.addAll(sourceDocs.items());
        if (items.isEmpty()) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        CategoryAmounts declared = sumDeclaredAmounts(items);
        if (declared.total().signum() < 0) {
            throw exception(MEASUREMENT_DECLARED_NEGATIVE, declared.total().toPlainString());
        }
        if (declared.total().signum() == 0 && !hasChangeVisaItems(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        // 4. 带状态条件更新单头，抢占并发提交/删除
        ErpFinMeasurementDO updateObj = new ErpFinMeasurementDO();
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setContractId(updateReqVO.getContractId());
        updateObj.setPeriodYm(updateReqVO.getPeriodYm());
        updateObj.setMeasureDate(updateReqVO.getMeasureDate());
        updateObj.setDeclaredAmount(declared.total());
        updateObj.setNewInstallDeclaredAmount(declared.newInstall());
        updateObj.setDemolitionDeclaredAmount(declared.demolition());
        updateObj.setChangeVisaDeclaredAmount(declared.changeVisa());
        updateObj.setReworkDeclaredAmount(declared.rework());
        resetApprovedAndDeduction(updateObj);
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
        // 5. 删除旧明细/草稿消耗行，释放旧来源单，再重新占用并整体重建
        deleteDraftConsumptionRows(updateReqVO.getId());
        measurementItemMapper.deleteByMeasurementId(updateReqVO.getId());
        releaseSourceDocs(updateReqVO.getId());
        claimSourceDocs(sourceDocs, updateReqVO.getId());
        for (int i = 0; i < manualItems.size(); i++) {
            ErpFinMeasurementItemDO item = manualItems.get(i);
            item.setMeasurementId(updateReqVO.getId());
            measurementItemMapper.insert(item);
            List<ErpEngineeringConsumptionDO> builtRows = consumptions.get(i);
            if (CollUtil.isNotEmpty(builtRows)) {
                insertConsumptionRows(updateReqVO.getId(), item.getId(), builtRows);
            } else if (isConsumptionsFieldAbsent(updateReqVO.getItems(), i)) {
                // 请求未显式携带消耗字段：保留通过独立接口维护的草稿消耗行
                restoreConsumptionRows(updateReqVO.getId(), item.getId(),
                        consumptionSnapshot.byManualKey().get(manualConsumptionKey(item)));
            }
        }
        for (ErpFinMeasurementItemDO item : sourceDocs.items()) {
            item.setMeasurementId(updateReqVO.getId());
            measurementItemMapper.insert(item);
            // 来源单行不在表单请求中，其材料消耗必须按来源明细身份原样保留
            restoreConsumptionRows(updateReqVO.getId(), item.getId(),
                    consumptionSnapshot.bySourceDocKey().get(sourceDocConsumptionKey(item)));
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
        // 3. 逻辑删除明细与草稿消耗行，释放来源单回到待计量池
        deleteDraftConsumptionRows(id);
        measurementItemMapper.deleteByMeasurementId(id);
        releaseSourceDocs(id);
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
        // 2. 刷新快照：直接录入手工行按最新清单/定额价，来源单行保持来源单快照
        for (ErpFinMeasurementItemDO item : items) {
            refreshItemSnapshot(item, measurement);
            item.setApprovedQuantity(zero());
            item.setApprovedUnitPrice(null);
            item.setApprovedAmount(zero());
            measurementItemMapper.updateById(item);
        }
        CategoryAmounts declared = sumDeclaredAmounts(items);
        if (declared.total().signum() < 0) {
            throw exception(MEASUREMENT_DECLARED_NEGATIVE, declared.total().toPlainString());
        }
        if (declared.total().signum() == 0 && !hasChangeVisaItems(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        // 3. 快照当月质保金率，置已申报
        measurement.setDeclaredAmount(declared.total());
        measurement.setNewInstallDeclaredAmount(declared.newInstall());
        measurement.setDemolitionDeclaredAmount(declared.demolition());
        measurement.setChangeVisaDeclaredAmount(declared.changeVisa());
        measurement.setReworkDeclaredAmount(declared.rework());
        resetApprovedAndDeduction(measurement);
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
        // 2. 锁定明细，校验请求明细一一对应、正负行审定数量区间与审定单价
        List<ErpFinMeasurementItemDO> items = measurementItemMapper
                .selectListByMeasurementIdForUpdate(measurement.getId());
        if (CollUtil.isEmpty(items)) {
            throw exception(MEASUREMENT_ITEM_EMPTY);
        }
        Map<Long, ApprovedItem> approvedMap = validateApproveItems(approveReqVO.getItems(), items);
        // 3. 仅 装新+清单价 锁定 BOQ 行，校验累计计量不超清单数量
        List<ErpFinMeasurementItemDO> boqLockItems = items.stream()
                .filter(ErpMeasurementServiceImpl::isNewInstallBoq)
                .toList();
        Map<Long, ErpBoqItemDO> boqItemMap = lockAndValidateBoqItems(boqLockItems, measurement);
        for (ErpFinMeasurementItemDO item : boqLockItems) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            BigDecimal approvedQuantity = approvedMap.get(item.getId()).quantity();
            BigDecimal cumulative = normalizeQuantity(
                    nullToZero(measurementItemMapper.sumApprovedQuantityByBoqItemId(boqItem.getId())))
                    .add(approvedQuantity);
            if (cumulative.compareTo(nullToZero(boqItem.getQuantity())) > 0) {
                throw exception(BOQ_ITEM_OVER_MEASURE, boqItem.getId());
            }
            // 装新+清单价：审定单价锁定合同清单现价，不接受审定弹窗篡改
            BigDecimal contractUnitPrice = normalizeAmount(boqItem.getUnitPrice());
            approvedMap.put(item.getId(), new ApprovedItem(approvedQuantity, contractUnitPrice));
        }
        // 4. 计算行审定金额（审定单价留空沿用申报价，0 为零价），先确认审定净额非负，
        //    再扣减材料消耗，避免负审定单产生库存扣减后才发现净额为负。
        BigDecimal approvedAmount = zero();
        for (ErpFinMeasurementItemDO item : items) {
            ApprovedItem approved = approvedMap.get(item.getId());
            item.setApprovedQuantity(approved.quantity());
            item.setApprovedUnitPrice(approved.unitPrice());
            item.setApprovedAmount(roundMoney(approved.quantity().multiply(approved.unitPrice())));
            approvedAmount = approvedAmount.add(item.getApprovedAmount());
        }
        approvedAmount = normalizeAmount(approvedAmount);
        if (approvedAmount.signum() < 0) {
            throw exception(MEASUREMENT_APPROVED_NEGATIVE, approvedAmount.toPlainString());
        }
        CategoryAmounts approved = sumApprovedAmounts(items);
        if (approved.total().compareTo(approvedAmount) != 0) {
            throw exception(MEASUREMENT_SUM_MISMATCH);
        }
        // 4.1 材料消耗按实际用量绝对数 FIFO 扣减（A 只记数量，B 取批次成本）
        Map<Long, BigDecimal> approvedQuantityMap = new LinkedHashMap<>();
        approvedMap.forEach((itemId, approvedItem) ->
                approvedQuantityMap.put(itemId, approvedItem.quantity()));
        Integer consumptionPostingVersion = postMeasurementConsumptions(measurement, approvedQuantityMap);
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
        // 6. 累计 BOQ 已计量（仅装新+清单价），回写明细审定数量/金额
        for (ErpFinMeasurementItemDO item : boqLockItems) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            boqItem.setMeasuredQuantity(normalizeQuantity(nullToZero(boqItem.getMeasuredQuantity())
                    .add(item.getApprovedQuantity())));
            boqItem.setMeasuredAmount(normalizeAmount(nullToZero(boqItem.getMeasuredAmount())
                    .add(item.getApprovedAmount())));
            boqItemMapper.updateById(boqItem);
        }
        // 6.1 清单外/拆除定额行累计已审定计量（不占合同清单量）；统一计价清单行同步累计
        accumulateQuotaMeasured(items, false);
        accumulatePricingMeasured(items, false);
        for (ErpFinMeasurementItemDO item : items) {
            measurementItemMapper.updateById(item);
        }
        // 7. 累计质保金台账（首次自动建账）
        retentionService.addRetained(measurement.getContractId(), retentionAmount);
        // 8. 解析到期日：指定计划 > 自动匹配 PROGRESS 计划 > 手工到期日 > 合同账期
        PaymentPlanResolution planResolution = resolvePaymentPlan(measurement, approveReqVO);
        // 9. 生成 MEASUREMENT 应收：金额为净额、日期为计量日；净额为 0 时跳过零元应收
        ErpFinReceivableDO receivable = null;
        if (netAmount.signum() > 0) {
            receivable = receivableService.createAutoReceivable(
                    ReceivableSourceTypeEnum.MEASUREMENT, measurement.getId(), measurement.getNo(),
                    measurement.getProjectId(), measurement.getContractId(), measurement.getMeasureDate(),
                    netAmount, planResolution.planId(), planResolution.dueDate(), planResolution.dueDateSource(),
                    "月度计量 " + measurement.getNo());
        }
        // 10. 回写付款计划：已执行并关联应收
        if (planResolution.plan() != null && receivable != null) {
            planResolution.plan().setStatus(PLAN_STATUS_GENERATED);
            planResolution.plan().setReceivableId(receivable.getId());
            paymentPlanMapper.updateById(planResolution.plan());
        }
        // 11. 回写计量头四分类 + 审定
        measurement.setApprovedAmount(approvedAmount);
        measurement.setNewInstallApprovedAmount(approved.newInstall());
        measurement.setDemolitionApprovedAmount(approved.demolition());
        measurement.setChangeVisaApprovedAmount(approved.changeVisa());
        measurement.setReworkApprovedAmount(approved.rework());
        measurement.setDeductAdvanceAmount(advanceAmount);
        measurement.setDeductMaterialAmount(materialAmount);
        measurement.setDeductRetentionAmount(retentionAmount);
        measurement.setDeductPenaltyAmount(penaltyAmount);
        measurement.setDeductOtherAmount(otherAmount);
        measurement.setDeductionAmount(deductionAmount);
        measurement.setNetAmount(netAmount);
        measurement.setPaymentPlanId(receivable != null ? planResolution.planId() : null);
        measurement.setReceivableId(receivable != null ? receivable.getId() : null);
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
    public void returnMeasurement(Long id) {
        // 1. 加锁校验存在；已申报或已审定可退回草稿
        ErpFinMeasurementDO measurement = measurementMapper.selectByIdForUpdate(id);
        if (measurement == null) {
            throw exception(MEASUREMENT_NOT_EXISTS);
        }
        Integer fromStatus = measurement.getStatus();
        if (Objects.equals(fromStatus, MeasurementStatusEnum.DECLARED.getStatus())) {
            measurementMapper.update(null, new LambdaUpdateWrapper<ErpFinMeasurementDO>()
                    .eq(ErpFinMeasurementDO::getId, id)
                    .eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.DECLARED.getStatus())
                    .set(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.DRAFT.getStatus())
                    .set(ErpFinMeasurementDO::getSubmitTime, null));
            documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "RETURN",
                    fromStatus, MeasurementStatusEnum.DRAFT.getStatus(), null, null, null);
            return;
        }
        if (!Objects.equals(fromStatus, MeasurementStatusEnum.APPROVED.getStatus())) {
            throw exception(MEASUREMENT_VOID_FAIL_STATUS, id);
        }
        if (hasCorrectedConsumptions(measurement)) {
            throw exception(MEASUREMENT_CONSUMPTION_CORRECTION_VOID_BLOCKED, id);
        }
        reverseApprovedMeasurementEffects(measurement, true);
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
        // 2. 草稿/已申报无下游，直接作废并释放来源单
        if (Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DRAFT.getStatus())
                || Objects.equals(measurement.getStatus(), MeasurementStatusEnum.DECLARED.getStatus())) {
            Integer fromStatus = measurement.getStatus();
            markConsumptionsReversed(id);
            measurementItemMapper.deactivateByMeasurementId(id);
            releaseSourceDocs(id);
            measurement.setStatus(MeasurementStatusEnum.VOID.getStatus());
            measurementMapper.updateById(measurement);
            documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "VOID",
                    fromStatus, MeasurementStatusEnum.VOID.getStatus(), null, null, null);
            return;
        }
        if (!Objects.equals(measurement.getStatus(), MeasurementStatusEnum.APPROVED.getStatus())) {
            throw exception(MEASUREMENT_VOID_FAIL_STATUS, id);
        }
        reverseApprovedMeasurementEffects(measurement, false);
    }

    private void reverseApprovedMeasurementEffects(ErpFinMeasurementDO measurement, boolean returnToDraft) {
        Long id = measurement.getId();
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
            // 自动应收删除/作废；并发收款竞态时把 092_006 统一转成 091_013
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
        // 4. 反向扣减 BOQ 已计量：仅 装新+清单价 行，不得为负
        List<ErpFinMeasurementItemDO> items = measurementItemMapper
                .selectListByMeasurementIdForUpdate(id);
        List<ErpFinMeasurementItemDO> boqReverseItems = items.stream()
                .filter(ErpMeasurementServiceImpl::isNewInstallBoq)
                .toList();
        Map<Long, ErpBoqItemDO> boqItemMap = lockBoqItems(boqReverseItems);
        for (ErpFinMeasurementItemDO item : boqReverseItems) {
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
        // 4.1 反扣定额与计价清单已审定计量；回扣下限为 0
        accumulateQuotaMeasured(items, true);
        accumulatePricingMeasured(items, true);
        // 4.5 反冲材料消耗：按原批次精确回补，写 101 流水（退回草稿时恢复消耗子行为草稿可继续改）
        reverseMeasurementConsumptions(measurement,
                returnToDraft ? CONSUMPTION_STATUS_DRAFT : CONSUMPTION_STATUS_REVERSED);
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
        if (returnToDraft) {
            // 7a. 退回草稿：保留计量明细与消耗子行供修改，清空审定结果及下游关联
            measurementMapper.update(null, new LambdaUpdateWrapper<ErpFinMeasurementDO>()
                    .eq(ErpFinMeasurementDO::getId, id)
                    .eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.APPROVED.getStatus())
                    .set(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.DRAFT.getStatus())
                    .set(ErpFinMeasurementDO::getReceivableId, null)
                    .set(ErpFinMeasurementDO::getPaymentPlanId, null)
                    .set(ErpFinMeasurementDO::getApproveTime, null)
                    .set(ErpFinMeasurementDO::getApprovedBy, null)
                    .set(ErpFinMeasurementDO::getApproveRemark, null)
                    .set(ErpFinMeasurementDO::getSubmitTime, null));
            documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "RETURN",
                    MeasurementStatusEnum.APPROVED.getStatus(), MeasurementStatusEnum.DRAFT.getStatus(),
                    null, null, null);
        } else {
            // 7b. 明细失效释放来源单防重，计量置作废并记录事件
            measurementItemMapper.deactivateByMeasurementId(id);
            releaseSourceDocs(id);
            measurement.setStatus(MeasurementStatusEnum.VOID.getStatus());
            measurementMapper.updateById(measurement);
            documentEventService.record(DocumentBizTypeConstants.MEASUREMENT, id, "VOID",
                    MeasurementStatusEnum.APPROVED.getStatus(), MeasurementStatusEnum.VOID.getStatus(),
                    null, null, null);
        }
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
        String stage = StrUtil.trimToNull(pageReqVO.getStage());
        LambdaQueryWrapperX<ErpFinMeasurementDO> wrapper = new LambdaQueryWrapperX<ErpFinMeasurementDO>()
                .eqIfPresent(ErpFinMeasurementDO::getProjectId, pageReqVO.getProjectId())
                .eqIfPresent(ErpFinMeasurementDO::getContractId, pageReqVO.getContractId())
                .eqIfPresent(ErpFinMeasurementDO::getPeriodYm, pageReqVO.getPeriodYm())
                .betweenIfPresent(ErpFinMeasurementDO::getMeasureDate, pageReqVO.getMeasureDate());
        if ("IN_PROGRESS".equalsIgnoreCase(stage)) {
            wrapper.in(ErpFinMeasurementDO::getStatus, Arrays.asList(
                    MeasurementStatusEnum.DRAFT.getStatus(),
                    MeasurementStatusEnum.DECLARED.getStatus()));
        } else if ("APPROVED".equalsIgnoreCase(stage)) {
            wrapper.eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.APPROVED.getStatus());
        } else {
            wrapper.eqIfPresent(ErpFinMeasurementDO::getStatus, pageReqVO.getStatus());
        }
        wrapper.orderByDesc(ErpFinMeasurementDO::getMeasureDate)
                .orderByDesc(ErpFinMeasurementDO::getId);
        PageResult<ErpFinMeasurementDO> pageResult = measurementMapper.selectPage(pageReqVO, wrapper);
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
        String effectiveSource = StrUtil.isNotBlank(row.getItemSource())
                ? row.getItemSource() : ErpStockItemSourceEnum.resolveByOwnerType(row.getOwnerType());
        Long effectiveItemId = row.getItemId() != null ? row.getItemId() : row.getBoqItemId();
        stockLedgerService.correctConsumption(ErpStockConsumptionCorrectCmd.builder()
                .sourceType(CONSUMPTION_SOURCE_TYPE)
                .sourceId(measurement.getId())
                .sourceNo(measurement.getNo())
                .projectId(measurement.getProjectId())
                .contractId(measurement.getContractId())
                .warehouseId(row.getWarehouseId())
                .ownerType(row.getOwnerType())
                .itemSource(effectiveSource)
                .itemId(effectiveItemId)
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

    // ==================== 四分类明细构建 ====================

    /**
     * 构建直接录入的装新/拆除明细；来源单行由 {@link #loadSourceDocs} 构建。
     */
    private List<ErpFinMeasurementItemDO> buildManualItems(List<MeasurementItemSaveReqVO> items,
                                                           Long contractId, Long projectId) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        Set<String> keys = new HashSet<>();
        List<ErpFinMeasurementItemDO> result = new ArrayList<>(items.size());
        for (MeasurementItemSaveReqVO item : items) {
            String category = defaultString(item.getWorkCategory(),
                    MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory());
            if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)
                    && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(category)) {
                throw exception(MEASUREMENT_WORK_CATEGORY_INVALID, category);
            }
            String defaultPricing = MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(category)
                    ? MeasurementPricingSourceEnum.QUOTA.getSource()
                    : MeasurementPricingSourceEnum.BOQ.getSource();
            String pricing = defaultString(item.getPricingSource(), defaultPricing);
            if (!MeasurementPricingSourceEnum.isValid(pricing)
                    || MeasurementPricingSourceEnum.NEGOTIATED.getSource().equals(pricing)) {
                // 手工行只允许 BOQ / QUOTA；协商定价仅来自已确认的变更/返工单
                throw exception(MEASUREMENT_ITEM_PRICING_SOURCE_INVALID, pricing);
            }
            BigDecimal quantity = normalizeQuantity(item.getDeclaredQuantity());
            if (quantity.signum() < 0) {
                throw exception(MEASUREMENT_ITEM_QUANTITY_INVALID,
                        item.getPricingItemId() != null ? item.getPricingItemId() : item.getBoqItemId(),
                        quantity.toPlainString());
            }
            if (item.getPricingItemId() != null) {
                String pricingKey = category + "|PRICING|" + item.getPricingItemId();
                if (!keys.add(pricingKey)) {
                    throw exception(MEASUREMENT_ITEM_DUPLICATE, item.getPricingItemId());
                }
                ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                        item.getPricingItemId(), projectId, contractId);
                boolean contractIn = PricingScopeTypeEnum.CONTRACT_IN.getScopeType()
                        .equals(pricingItem.getScopeType());
                String resolvedPricing = contractIn
                        ? MeasurementPricingSourceEnum.BOQ.getSource()
                        : MeasurementPricingSourceEnum.QUOTA.getSource();
                if (!contractIn && item.getUnitPrice() != null
                        && normalizeAmount(item.getUnitPrice()).signum() < 0) {
                    throw exception(MEASUREMENT_ITEM_PRICE_NEGATIVE);
                }
                BigDecimal unitPrice = contractIn || item.getUnitPrice() == null
                        ? normalizeAmount(pricingItem.getUnitPrice())
                        : normalizeAmount(item.getUnitPrice());
                result.add(ErpFinMeasurementItemDO.builder()
                        .projectId(projectId)
                        .workCategory(category)
                        .pricingSource(resolvedPricing)
                        .boqItemId(contractIn ? pricingItem.getBoqItemId() : null)
                        .quotaId(contractIn ? null : pricingItem.getLegacyQuotaId())
                        .pricingItemId(pricingItem.getId())
                        .quotaCode(contractIn ? null : pricingItem.getCode())
                        .itemCode(pricingItem.getCode())
                        .itemName(pricingItem.getName())
                        .spec(ErpPricingItemService.buildSnapshotSpec(pricingItem))
                        .material(pricingItem.getMaterial())
                        .unit(pricingItem.getUnit())
                        .declaredQuantity(quantity)
                        .approvedQuantity(zero())
                        .unitPrice(unitPrice)
                        .declaredAmount(roundMoney(quantity.multiply(unitPrice)))
                        .approvedAmount(zero())
                        .isActive(ACTIVE)
                        .remark(item.getRemark())
                        .build());
            } else if (MeasurementPricingSourceEnum.BOQ.getSource().equals(pricing)) {
                if (item.getBoqItemId() == null) {
                    throw exception(MEASUREMENT_ITEM_BOQ_OR_QUOTA_REQUIRED, item.getBoqItemId());
                }
                String key = category + "|BOQ|" + item.getBoqItemId();
                if (!keys.add(key)) {
                    throw exception(MEASUREMENT_ITEM_DUPLICATE, item.getBoqItemId());
                }
                ErpBoqItemDO boqItem = validateMeasurableBoqItem(
                        item.getBoqItemId(), contractId, projectId);
                result.add(ErpFinMeasurementItemDO.builder()
                        .projectId(projectId)
                        .workCategory(category)
                        .pricingSource(pricing)
                        .boqItemId(boqItem.getId())
                        .itemCode(boqItem.getItemCode())
                        .itemName(boqItem.getItemName())
                        .spec(boqItem.getSpec())
                        .material(boqItem.getMaterial())
                        .wbsCode(boqItem.getWbsCode())
                        .unit(boqItem.getUnit())
                        .declaredQuantity(quantity)
                        .approvedQuantity(zero())
                        .unitPrice(normalizeAmount(boqItem.getUnitPrice()))
                        .declaredAmount(roundMoney(quantity.multiply(nullToZero(boqItem.getUnitPrice()))))
                        .approvedAmount(zero())
                        .isActive(ACTIVE)
                        .remark(item.getRemark())
                        .build());
            } else {
                if (item.getQuotaId() == null) {
                    throw exception(MEASUREMENT_ITEM_BOQ_OR_QUOTA_REQUIRED, item.getQuotaId());
                }
                String key = category + "|QUOTA|" + item.getQuotaId();
                if (!keys.add(key)) {
                    throw exception(MEASUREMENT_ITEM_DUPLICATE, item.getQuotaId());
                }
                ErpEngQuotaDO quota = validateQuota(item.getQuotaId(), projectId, contractId);
                // 申报时可微调定额价；未填则带出定额单价，负数拒绝
                if (item.getUnitPrice() != null && normalizeAmount(item.getUnitPrice()).signum() < 0) {
                    throw exception(MEASUREMENT_ITEM_PRICE_NEGATIVE);
                }
                BigDecimal unitPrice = item.getUnitPrice() != null
                        ? normalizeAmount(item.getUnitPrice()) : normalizeAmount(quota.getUnitPrice());
                result.add(ErpFinMeasurementItemDO.builder()
                        .projectId(projectId)
                        .workCategory(category)
                        .pricingSource(pricing)
                        .quotaId(quota.getId())
                        .quotaCode(quota.getCode())
                        .itemCode(quota.getCode())
                        .itemName(quota.getName())
                        .spec(quota.getSpec())
                        .material(quota.getMaterial())
                        .unit(quota.getUnit())
                        .declaredQuantity(quantity)
                        .approvedQuantity(zero())
                        .unitPrice(unitPrice)
                        .declaredAmount(roundMoney(quantity.multiply(unitPrice)))
                        .approvedAmount(zero())
                        .isActive(ACTIVE)
                        .remark(item.getRemark())
                        .build());
            }
        }
        return result;
    }

    /**
     * 读取每日计量/每日签证（变更单）/历史返工单并展开成计量明细；整单全量导入，不允许半单拆分。
     *
     * @param currentMeasurementId 更新草稿时传入自身编号，允许沿用本单已占用的来源单
     */
    private SourceDocBundle loadSourceDocs(List<Long> dailyMeasureIds,
                                           List<Long> changeOrderIds, List<Long> reworkIds,
                                           Long contractId, Long projectId,
                                           Long currentMeasurementId) {
        List<ErpFinMeasurementItemDO> items = new ArrayList<>();
        List<Long> lockedDailyMeasures = new ArrayList<>();
        List<Long> lockedChangeOrders = new ArrayList<>();
        List<Long> lockedReworks = new ArrayList<>();
        // 按来源单编号升序先加行锁再读取明细；整个计量事务持有锁直到提交，
        // 避免读取后、占用前被并发确认/反确认/其他计量单导入（TOCTOU），并统一锁序防死锁。
        if (CollUtil.isNotEmpty(dailyMeasureIds)) {
            for (Long id : new TreeSet<>(dailyMeasureIds)) {
                if (engDailyMeasureService == null) {
                    throw exception(MEASUREMENT_SOURCE_DOC_LOCKED, DocumentBizTypeConstants.DAILY_MEASURE, id);
                }
                ErpEngDailyMeasureDO dm;
                try {
                    dm = engDailyMeasureService.lockForMeasurement(
                            id, contractId, projectId, currentMeasurementId);
                } catch (ServiceException ex) {
                    throw mapSourceDocLockException(ex, DocumentBizTypeConstants.DAILY_MEASURE, id);
                }
                List<ErpEngDailyMeasureItemDO> dmItems = engDailyMeasureService.getDailyMeasureItems(id);
                if (CollUtil.isEmpty(dmItems)) {
                    throw exception(MEASUREMENT_SOURCE_DOC_ITEM_INVALID,
                            DocumentBizTypeConstants.DAILY_MEASURE, id);
                }
                for (ErpEngDailyMeasureItemDO dmItem : dmItems) {
                    items.add(buildDailyMeasureMeasurementItem(dm, dmItem, projectId));
                }
                lockedDailyMeasures.add(id);
            }
        }
        if (CollUtil.isNotEmpty(changeOrderIds)) {
            for (Long id : new TreeSet<>(changeOrderIds)) {
                ErpEngChangeOrderDO order;
                try {
                    order = engChangeOrderService.lockForMeasurement(
                            id, contractId, projectId, currentMeasurementId);
                } catch (ServiceException ex) {
                    throw mapSourceDocLockException(ex,
                            DocumentBizTypeConstants.CHANGE_ORDER, id);
                }
                List<ErpEngChangeOrderItemDO> orderItems = engChangeOrderService.getChangeOrderItems(id);
                if (CollUtil.isNotEmpty(orderItems)) {
                    for (ErpEngChangeOrderItemDO orderItem : orderItems) {
                        items.add(buildChangeOrderMeasurementItem(order, orderItem, projectId));
                    }
                } else if (StrUtil.isNotBlank(order.getWorkContent())) {
                    // 新式每日签证：无明细子行时，直接按签证单头生成 1 条 CHANGE_VISA 明细
                    items.add(buildDailyVisaHeaderMeasurementItem(order, projectId));
                } else {
                    throw exception(MEASUREMENT_SOURCE_DOC_ITEM_INVALID,
                            DocumentBizTypeConstants.CHANGE_ORDER, id);
                }
                lockedChangeOrders.add(id);
            }
        }
        if (CollUtil.isNotEmpty(reworkIds)) {
            for (Long id : new TreeSet<>(reworkIds)) {
                ErpEngReworkDO rework;
                try {
                    rework = engReworkService.lockForMeasurement(
                            id, contractId, projectId, currentMeasurementId);
                } catch (ServiceException ex) {
                    throw mapSourceDocLockException(ex, DocumentBizTypeConstants.REWORK, id);
                }
                List<ErpEngReworkItemDO> reworkItems = engReworkService.getReworkItems(id);
                if (CollUtil.isEmpty(reworkItems)) {
                    throw exception(MEASUREMENT_SOURCE_DOC_ITEM_INVALID,
                            DocumentBizTypeConstants.REWORK, id);
                }
                for (ErpEngReworkItemDO reworkItem : reworkItems) {
                    items.add(buildReworkMeasurementItem(rework, reworkItem, projectId));
                }
                lockedReworks.add(id);
            }
        }
        // 来源单行补全定额编码快照
        fillQuotaCodes(items);
        return new SourceDocBundle(lockedDailyMeasures, lockedChangeOrders, lockedReworks,
                items, contractId, projectId);
    }

    private void fillQuotaCodes(List<ErpFinMeasurementItemDO> items) {
        Set<Long> quotaIds = new HashSet<>();
        for (ErpFinMeasurementItemDO item : items) {
            if (item.getQuotaId() != null) {
                quotaIds.add(item.getQuotaId());
            }
        }
        if (quotaIds.isEmpty()) {
            return;
        }
        Map<Long, ErpEngQuotaDO> quotaMap = engQuotaService.getQuotaMap(quotaIds);
        for (ErpFinMeasurementItemDO item : items) {
            ErpEngQuotaDO quota = quotaMap.get(item.getQuotaId());
            if (quota != null) {
                item.setQuotaCode(quota.getCode());
            }
        }
    }

    private ErpFinMeasurementItemDO buildChangeOrderMeasurementItem(ErpEngChangeOrderDO order,
                                                                    ErpEngChangeOrderItemDO orderItem,
                                                                    Long projectId) {
        int direction = orderItem.getDirection() != null ? orderItem.getDirection() : 1;
        BigDecimal signedQuantity = normalizeQuantity(nullToZero(orderItem.getQuantity())
                .multiply(BigDecimal.valueOf(direction)));
        return ErpFinMeasurementItemDO.builder()
                .projectId(projectId)
                .workCategory(MeasurementWorkCategoryEnum.CHANGE_VISA.getCategory())
                .pricingSource(orderItem.getPricingSource())
                .boqItemId(orderItem.getBoqItemId())
                .quotaId(orderItem.getQuotaId())
                .pricingItemId(orderItem.getPricingItemId())
                .itemCode(orderItem.getItemCode())
                .itemName(orderItem.getItemName())
                .spec(orderItem.getSpec())
                .material(orderItem.getMaterial())
                .unit(orderItem.getUnit())
                .declaredQuantity(signedQuantity)
                .approvedQuantity(zero())
                .unitPrice(normalizeAmount(orderItem.getUnitPrice()))
                .declaredAmount(normalizeAmount(orderItem.getAmount()))
                .approvedAmount(zero())
                .sourceDocType(DocumentBizTypeConstants.CHANGE_ORDER)
                .sourceDocId(order.getId())
                .sourceDocNo(order.getNo())
                .sourceDocItemId(orderItem.getId())
                .isActive(ACTIVE)
                .remark(orderItem.getRemark())
                .build();
    }

    private ErpFinMeasurementItemDO buildReworkMeasurementItem(ErpEngReworkDO rework,
                                                               ErpEngReworkItemDO reworkItem,
                                                               Long projectId) {
        return ErpFinMeasurementItemDO.builder()
                .projectId(projectId)
                .workCategory(MeasurementWorkCategoryEnum.REWORK.getCategory())
                .pricingSource(reworkItem.getPricingSource())
                .boqItemId(reworkItem.getBoqItemId())
                .quotaId(reworkItem.getQuotaId())
                .pricingItemId(reworkItem.getPricingItemId())
                .itemCode(reworkItem.getItemCode())
                .itemName(reworkItem.getItemName())
                .spec(reworkItem.getSpec())
                .material(reworkItem.getMaterial())
                .unit(reworkItem.getUnit())
                .declaredQuantity(normalizeQuantity(reworkItem.getQuantity()))
                .approvedQuantity(zero())
                .unitPrice(normalizeAmount(reworkItem.getUnitPrice()))
                .declaredAmount(normalizeAmount(reworkItem.getAmount()))
                .approvedAmount(zero())
                .sourceDocType(DocumentBizTypeConstants.REWORK)
                .sourceDocId(rework.getId())
                .sourceDocNo(rework.getNo())
                .sourceDocItemId(reworkItem.getId())
                .isActive(ACTIVE)
                .remark(reworkItem.getRemark())
                .build();
    }

    private ErpFinMeasurementItemDO buildDailyMeasureMeasurementItem(ErpEngDailyMeasureDO dm,
                                                                     ErpEngDailyMeasureItemDO dmItem,
                                                                     Long projectId) {
        String workCategory = MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(dmItem.getWorkCategory())
                ? MeasurementWorkCategoryEnum.DEMOLITION.getCategory()
                : MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory();
        String pricingSource;
        if ("CUSTOM".equals(dmItem.getSourceMode())) {
            pricingSource = MeasurementPricingSourceEnum.NEGOTIATED.getSource();
        } else if (dmItem.getBoqItemId() != null) {
            pricingSource = MeasurementPricingSourceEnum.BOQ.getSource();
        } else {
            pricingSource = MeasurementPricingSourceEnum.QUOTA.getSource();
        }
        return ErpFinMeasurementItemDO.builder()
                .projectId(projectId)
                .workCategory(workCategory)
                .pricingSource(pricingSource)
                .boqItemId(dmItem.getBoqItemId())
                .quotaId(null)
                .pricingItemId(dmItem.getPricingItemId())
                .itemCode(dmItem.getItemCode())
                .itemName(dmItem.getItemName())
                .spec(dmItem.getSpec())
                .material(dmItem.getMaterial())
                .unit(dmItem.getUnit())
                .declaredQuantity(normalizeQuantity(dmItem.getQuantity()))
                .approvedQuantity(zero())
                .unitPrice(normalizeAmount(dmItem.getUnitPrice()))
                .declaredAmount(normalizeAmount(dmItem.getAmount()))
                .approvedAmount(zero())
                .sourceDocType(DocumentBizTypeConstants.DAILY_MEASURE)
                .sourceDocId(dm.getId())
                .sourceDocNo(dm.getNo())
                .sourceDocItemId(dmItem.getId())
                .isActive(ACTIVE)
                .remark(dmItem.getRemark())
                .build();
    }

    private ErpFinMeasurementItemDO buildDailyVisaHeaderMeasurementItem(ErpEngChangeOrderDO order,
                                                                         Long projectId) {
        BigDecimal hours = order.getWorkHours() != null && order.getWorkHours().signum() > 0
                ? order.getWorkHours() : null;
        BigDecimal workers = order.getWorkerCount() != null && order.getWorkerCount().signum() > 0
                ? order.getWorkerCount() : null;
        List<String> specParts = new ArrayList<>(2);
        if (workers != null) {
            specParts.add(workers.stripTrailingZeros().toPlainString() + "人");
        }
        if (hours != null) {
            specParts.add(hours.stripTrailingZeros().toPlainString() + "工时");
        }
        String spec = String.join(" · ", specParts);
        BigDecimal declaredAmount = roundMoney(nullToZero(order.getTotalAmount()));
        BigDecimal qty;
        String unit;
        BigDecimal unitPrice;
        if (hours != null && order.getHourlyRate() != null
                && roundMoney(hours.multiply(order.getHourlyRate())).compareTo(declaredAmount) == 0) {
            qty = normalizeQuantity(hours);
            unit = "工时";
            unitPrice = normalizeAmount(order.getHourlyRate());
        } else {
            qty = BigDecimal.ONE.setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
            unit = "项";
            unitPrice = declaredAmount;
        }
        String itemName = StrUtil.blankToDefault(
                StrUtil.trimToNull(order.getTitle()), StrUtil.subPre(order.getWorkContent(), 60));
        return ErpFinMeasurementItemDO.builder()
                .projectId(projectId)
                .workCategory(MeasurementWorkCategoryEnum.CHANGE_VISA.getCategory())
                .pricingSource(MeasurementPricingSourceEnum.NEGOTIATED.getSource())
                .itemCode(order.getNo())
                .itemName(itemName)
                .spec(spec)
                .material("")
                .unit(unit)
                .declaredQuantity(qty)
                .approvedQuantity(zero())
                .unitPrice(unitPrice)
                .declaredAmount(declaredAmount)
                .approvedAmount(zero())
                .sourceDocType(DocumentBizTypeConstants.CHANGE_ORDER)
                .sourceDocId(order.getId())
                .sourceDocNo(order.getNo())
                .sourceDocItemId(order.getId())
                .isActive(ACTIVE)
                .remark(StrUtil.blankToDefault(order.getWorkContent(), order.getRemark()))
                .build();
    }

    private static boolean hasChangeVisaItems(List<ErpFinMeasurementItemDO> items) {
        return items.stream().anyMatch(item ->
                MeasurementWorkCategoryEnum.CHANGE_VISA.getCategory().equals(categoryOf(item)));
    }

    /**
     * 来源单锁定校验异常统一转换为“来源单据不可导入”，避免向计量页面暴露内部单号状态码。
     */
    private static ServiceException mapSourceDocLockException(ServiceException ex, String docType, Long id) {
        int code = ex.getCode();
        if (code == DAILY_MEASURE_STATUS_INVALID.getCode()
                || code == DAILY_MEASURE_ALREADY_MEASURED.getCode()
                || code == DAILY_MEASURE_CONTRACT_MISMATCH.getCode()
                || code == CHANGE_ORDER_STATUS_INVALID.getCode()
                || code == CHANGE_ORDER_ALREADY_MEASURED.getCode()
                || code == CHANGE_ORDER_CONTRACT_MISMATCH.getCode()
                || code == REWORK_STATUS_INVALID.getCode()
                || code == REWORK_ALREADY_MEASURED.getCode()
                || code == REWORK_CONTRACT_REQUIRED.getCode()
                || code == REWORK_NOT_OWNER_LIABILITY.getCode()) {
            return exception(MEASUREMENT_SOURCE_DOC_LOCKED, docType, id);
        }
        return ex;
    }

    private void claimSourceDocs(SourceDocBundle bundle, Long measurementId) {
        for (Long dmId : new TreeSet<>(bundle.dailyMeasureIds())) {
            try {
                engDailyMeasureService.claimForMeasurement(dmId, measurementId,
                        bundle.contractId(), bundle.projectId());
            } catch (ServiceException ex) {
                if (Objects.equals(ex.getCode(), DAILY_MEASURE_MEASUREMENT_CLAIM_FAILED.getCode())) {
                    throw exception(MEASUREMENT_SOURCE_DOC_LOCKED,
                            DocumentBizTypeConstants.DAILY_MEASURE, dmId);
                }
                throw ex;
            }
        }
        for (Long orderId : new TreeSet<>(bundle.changeOrderIds())) {
            try {
                engChangeOrderService.claimForMeasurement(orderId, measurementId,
                        bundle.contractId(), bundle.projectId());
            } catch (ServiceException ex) {
                if (Objects.equals(ex.getCode(), CHANGE_ORDER_MEASUREMENT_CLAIM_FAILED.getCode())) {
                    throw exception(MEASUREMENT_SOURCE_DOC_LOCKED,
                            DocumentBizTypeConstants.CHANGE_ORDER, orderId);
                }
                throw ex;
            }
        }
        for (Long reworkId : new TreeSet<>(bundle.reworkIds())) {
            try {
                engReworkService.claimForMeasurement(reworkId, measurementId,
                        bundle.contractId(), bundle.projectId());
            } catch (ServiceException ex) {
                if (Objects.equals(ex.getCode(), REWORK_MEASUREMENT_CLAIM_FAILED.getCode())) {
                    throw exception(MEASUREMENT_SOURCE_DOC_LOCKED,
                            DocumentBizTypeConstants.REWORK, reworkId);
                }
                throw ex;
            }
        }
    }

    private void releaseSourceDocs(Long measurementId) {
        if (engDailyMeasureService != null) {
            engDailyMeasureService.releaseForMeasurement(measurementId);
        }
        engChangeOrderService.releaseForMeasurement(measurementId);
        engReworkService.releaseForMeasurement(measurementId);
    }

    /**
     * 申报提交时刷新快照：手工行按最新清单/定额价重算；来源单行保持来源单快照。
     */
    private void refreshItemSnapshot(ErpFinMeasurementItemDO item, ErpFinMeasurementDO measurement) {
        if (item.getSourceDocId() != null) {
            item.setDeclaredAmount(roundMoney(nullToZero(item.getDeclaredQuantity())
                    .multiply(nullToZero(item.getUnitPrice()))));
            return;
        }
        if (item.getPricingItemId() != null) {
            ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                    item.getPricingItemId(), measurement.getProjectId(), measurement.getContractId());
            boolean contractIn = PricingScopeTypeEnum.CONTRACT_IN.getScopeType()
                    .equals(pricingItem.getScopeType());
            item.setPricingSource(contractIn
                    ? MeasurementPricingSourceEnum.BOQ.getSource()
                    : MeasurementPricingSourceEnum.QUOTA.getSource());
            item.setBoqItemId(contractIn ? pricingItem.getBoqItemId() : null);
            item.setQuotaId(contractIn ? null : pricingItem.getLegacyQuotaId());
            item.setQuotaCode(contractIn ? null : pricingItem.getCode());
            item.setItemCode(pricingItem.getCode());
            item.setItemName(pricingItem.getName());
            item.setSpec(ErpPricingItemService.buildSnapshotSpec(pricingItem));
            item.setMaterial(pricingItem.getMaterial());
            item.setUnit(pricingItem.getUnit());
            if (contractIn || item.getUnitPrice() == null) {
                item.setUnitPrice(normalizeAmount(pricingItem.getUnitPrice()));
            }
        } else if (MeasurementPricingSourceEnum.QUOTA.getSource().equals(item.getPricingSource())) {
            ErpEngQuotaDO quota = validateQuota(item.getQuotaId(),
                    measurement.getProjectId(), measurement.getContractId());
            item.setQuotaCode(quota.getCode());
            item.setItemCode(quota.getCode());
            item.setItemName(quota.getName());
            item.setSpec(quota.getSpec());
            item.setMaterial(quota.getMaterial());
            item.setUnit(quota.getUnit());
            // 申报时微调过的定额单价保留；为空才回退定额单价
            if (item.getUnitPrice() == null) {
                item.setUnitPrice(normalizeAmount(quota.getUnitPrice()));
            }
        } else {
            ErpBoqItemDO boqItem = validateMeasurableBoqItem(item.getBoqItemId(),
                    measurement.getContractId(), measurement.getProjectId());
            item.setItemCode(boqItem.getItemCode());
            item.setItemName(boqItem.getItemName());
            item.setSpec(boqItem.getSpec());
            item.setMaterial(boqItem.getMaterial());
            item.setWbsCode(boqItem.getWbsCode());
            item.setUnit(boqItem.getUnit());
            item.setUnitPrice(normalizeAmount(boqItem.getUnitPrice()));
        }
        item.setDeclaredQuantity(normalizeQuantity(item.getDeclaredQuantity()));
        item.setDeclaredAmount(roundMoney(nullToZero(item.getDeclaredQuantity())
                .multiply(nullToZero(item.getUnitPrice()))));
    }

    private ErpEngQuotaDO validateQuota(Long quotaId) {
        ErpEngQuotaDO quota = quotaId != null ? engQuotaMapper.selectById(quotaId) : null;
        if (quota == null || !Objects.equals(quota.getStatus(), CommonStatusEnum.ENABLE.getStatus())) {
            throw exception(MEASUREMENT_QUOTA_NOT_EXISTS, quotaId);
        }
        return quota;
    }

    /**
     * 定额行校验：存在、启用，且归属当前计量单项目/合同（兼容历史 contractId = 0 公共定额）。
     */
    private ErpEngQuotaDO validateQuota(Long quotaId, Long projectId, Long contractId) {
        ErpEngQuotaDO quota = validateQuota(quotaId);
        if (quota.getContractId() != null && quota.getContractId() != 0
                && (!Objects.equals(quota.getProjectId(), projectId)
                || !Objects.equals(quota.getContractId(), contractId))) {
            throw exception(MEASUREMENT_ITEM_INVALID, quotaId);
        }
        return quota;
    }

    private Map<Long, ErpBoqItemDO> lockAndValidateBoqItems(List<ErpFinMeasurementItemDO> items,
                                                            ErpFinMeasurementDO measurement) {
        Map<Long, ErpBoqItemDO> boqItemMap = lockBoqItems(items);
        for (ErpFinMeasurementItemDO item : items) {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            if (boqItem == null
                    || !Objects.equals(boqItem.getContractId(), measurement.getContractId())
                    || !Objects.equals(boqItem.getProjectId(), measurement.getProjectId())) {
                throw exception(MEASUREMENT_ITEM_INVALID, item.getBoqItemId());
            }
        }
        return boqItemMap;
    }

    private Map<Long, ErpBoqItemDO> lockBoqItems(List<ErpFinMeasurementItemDO> items) {
        Set<Long> boqItemIds = convertSet(items, ErpFinMeasurementItemDO::getBoqItemId);
        boqItemIds.remove(null);
        if (boqItemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return convertMap(boqItemService.getBoqItemListForUpdate(boqItemIds), ErpBoqItemDO::getId);
    }

    /**
     * 审定/作废时按定额编号升序累计或回扣 measured_*；同一定额多行合并后一次写入。
     *
     * <p>仅统计人工录入的清单外装新/拆除定额行（sourceDocId 为空且非负），
     * 避免变更签证/返工来源行（尤其是核减负行）污染定额累计已计量台账。</p>
     */
    private void accumulateQuotaMeasured(List<ErpFinMeasurementItemDO> items, boolean reverse) {
        Map<Long, BigDecimal[]> deltas = new TreeMap<>();
        for (ErpFinMeasurementItemDO item : items) {
            if (item.getPricingItemId() != null
                    || !MeasurementPricingSourceEnum.QUOTA.getSource().equals(item.getPricingSource())
                    || item.getQuotaId() == null
                    || item.getSourceDocId() != null
                    || item.getSourceDocType() != null) {
                continue;
            }
            String category = categoryOf(item);
            if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)
                    && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(category)) {
                continue;
            }
            BigDecimal quantityDelta = nullToZero(item.getApprovedQuantity());
            BigDecimal amountDelta = nullToZero(item.getApprovedAmount());
            if (quantityDelta.signum() < 0 || amountDelta.signum() < 0) {
                continue;
            }
            if (reverse) {
                quantityDelta = quantityDelta.negate();
                amountDelta = amountDelta.negate();
            }
            BigDecimal[] delta = deltas.computeIfAbsent(item.getQuotaId(),
                    key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            delta[0] = delta[0].add(quantityDelta);
            delta[1] = delta[1].add(amountDelta);
        }
        deltas.forEach((quotaId, delta) -> engQuotaService.accumulateMeasured(
                quotaId, normalizeQuantity(delta[0]), normalizeAmount(delta[1])));
    }

    /**
     * 审定/作废时按计价清单编号升序累计或回扣 measured_*（覆盖装新与拆除人工录入行）。
     */
    private void accumulatePricingMeasured(List<ErpFinMeasurementItemDO> items, boolean reverse) {
        Map<Long, BigDecimal[]> deltas = new TreeMap<>();
        for (ErpFinMeasurementItemDO item : items) {
            if (item.getPricingItemId() == null
                    || (item.getSourceDocType() != null
                    && !DocumentBizTypeConstants.DAILY_MEASURE.equals(item.getSourceDocType()))) {
                continue;
            }
            String category = categoryOf(item);
            if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)
                    && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(category)) {
                continue;
            }
            BigDecimal quantityDelta = nullToZero(item.getApprovedQuantity());
            BigDecimal amountDelta = nullToZero(item.getApprovedAmount());
            if (quantityDelta.signum() < 0 || amountDelta.signum() < 0) {
                continue;
            }
            if (reverse) {
                quantityDelta = quantityDelta.negate();
                amountDelta = amountDelta.negate();
            }
            BigDecimal[] delta = deltas.computeIfAbsent(item.getPricingItemId(),
                    key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            delta[0] = delta[0].add(quantityDelta);
            delta[1] = delta[1].add(amountDelta);
        }
        deltas.forEach((pricingItemId, delta) -> pricingItemService.accumulateMeasured(
                pricingItemId, normalizeQuantity(delta[0]), normalizeAmount(delta[1])));
    }

    private static boolean isNewInstallBoq(ErpFinMeasurementItemDO item) {
        // 历史行字段为空时按「装新 + 清单价」处理，保持阶段一/二行为
        String category = item.getWorkCategory() != null
                ? item.getWorkCategory() : MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory();
        String pricing = item.getPricingSource() != null
                ? item.getPricingSource() : MeasurementPricingSourceEnum.BOQ.getSource();
        return MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(category)
                && MeasurementPricingSourceEnum.BOQ.getSource().equals(pricing)
                && item.getBoqItemId() != null;
    }

    private static String categoryOf(ErpFinMeasurementItemDO item) {
        return item.getWorkCategory() != null
                ? item.getWorkCategory() : MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory();
    }

    private static CategoryAmounts sumDeclaredAmounts(List<ErpFinMeasurementItemDO> items) {
        BigDecimal newInstall = zero();
        BigDecimal demolition = zero();
        BigDecimal changeVisa = zero();
        BigDecimal rework = zero();
        for (ErpFinMeasurementItemDO item : items) {
            BigDecimal amount = normalizeAmount(item.getDeclaredAmount());
            switch (categoryOf(item)) {
                case "DEMOLITION" -> demolition = demolition.add(amount);
                case "CHANGE_VISA" -> changeVisa = changeVisa.add(amount);
                case "REWORK" -> rework = rework.add(amount);
                default -> newInstall = newInstall.add(amount);
            }
        }
        return new CategoryAmounts(newInstall, demolition, changeVisa, rework);
    }

    private static CategoryAmounts sumApprovedAmounts(List<ErpFinMeasurementItemDO> items) {
        BigDecimal newInstall = zero();
        BigDecimal demolition = zero();
        BigDecimal changeVisa = zero();
        BigDecimal rework = zero();
        for (ErpFinMeasurementItemDO item : items) {
            BigDecimal amount = normalizeAmount(item.getApprovedAmount());
            switch (categoryOf(item)) {
                case "DEMOLITION" -> demolition = demolition.add(amount);
                case "CHANGE_VISA" -> changeVisa = changeVisa.add(amount);
                case "REWORK" -> rework = rework.add(amount);
                default -> newInstall = newInstall.add(amount);
            }
        }
        return new CategoryAmounts(newInstall, demolition, changeVisa, rework);
    }

    private static void resetApprovedAndDeduction(ErpFinMeasurementDO measurement) {
        measurement.setApprovedAmount(zero());
        measurement.setNewInstallApprovedAmount(zero());
        measurement.setDemolitionApprovedAmount(zero());
        measurement.setChangeVisaApprovedAmount(zero());
        measurement.setReworkApprovedAmount(zero());
        measurement.setDeductAdvanceAmount(zero());
        measurement.setDeductMaterialAmount(zero());
        measurement.setDeductRetentionAmount(zero());
        measurement.setDeductPenaltyAmount(zero());
        measurement.setDeductOtherAmount(zero());
        measurement.setDeductionAmount(zero());
        measurement.setNetAmount(zero());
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
                            consumption.getItemSource(), consumption.getItemId(), consumption.getBoqItemId(),
                            consumption.getOwnerType(), warehouseId,
                            consumption.getQuantity(), consumption.getRemark());
                    String key = row.getItemSource() + "|" + row.getItemId() + "|"
                            + row.getOwnerType() + "|" + row.getWarehouseId();
                    if (!keys.add(key)) {
                        throw exception(MEASUREMENT_CONSUMPTION_DUPLICATE, row.getItemId());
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
                    consumption.getItemSource(), consumption.getItemId(), consumption.getBoqItemId(),
                    consumption.getOwnerType(), warehouseId,
                    consumption.getQuantity(), consumption.getRemark());
            String key = row.getSourceItemId() + "|" + row.getItemSource() + "|" + row.getItemId() + "|"
                    + row.getOwnerType() + "|" + row.getWarehouseId();
            if (!keys.add(key)) {
                throw exception(MEASUREMENT_CONSUMPTION_DUPLICATE, row.getItemId());
            }
            sharedWarehouseId = ensureSameWarehouse(sharedWarehouseId, warehouseId);
            rows.add(row);
        }
        return rows;
    }

    private ErpEngineeringConsumptionDO buildConsumptionRow(Long projectId, Long sourceItemId,
                                                            String itemSource, Long itemId, Long boqItemId,
                                                            String ownerType, Long warehouseId,
                                                            BigDecimal quantity, String remark) {
        Long effectiveId = itemId != null ? itemId : boqItemId;
        String effectiveSource = StrUtil.isNotBlank(itemSource)
                ? itemSource : ErpStockItemSourceEnum.resolveByOwnerType(ownerType);
        if (effectiveId == null || !ErpStockItemSourceEnum.isValid(effectiveSource)
                || quantity == null || quantity.signum() <= 0
                || (!CONSUMPTION_OWNER_A.equals(ownerType) && !CONSUMPTION_OWNER_B.equals(ownerType))) {
            throw exception(MEASUREMENT_CONSUMPTION_ITEM_INVALID, sourceItemId);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(projectId, warehouseId) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, warehouseId, projectId);
        }
        String itemCode;
        String itemName;
        String unit;
        Long resolvedBoqItemId;
        if (ErpStockItemSourceEnum.PRICING.getSource().equals(effectiveSource)) {
            ErpPricingItemDO pricing = pricingItemService.validatePricingItemUsable(
                    effectiveId, projectId, null);
            itemCode = pricing.getCode();
            itemName = pricing.getName();
            unit = pricing.getUnit();
            resolvedBoqItemId = pricing.getBoqItemId();
        } else if (ErpStockItemSourceEnum.CATALOG.getSource().equals(effectiveSource)) {
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.validatePurchaseCatalogUsable(effectiveId);
            itemCode = catalog.getCode();
            itemName = catalog.getName();
            unit = catalog.getUnit();
            resolvedBoqItemId = null;
        } else {
            ErpBoqItemDO boqItem = boqItemService.validateStockConsumptionItem(
                    effectiveId, projectId, ownerType);
            itemCode = boqItem.getItemCode();
            itemName = boqItem.getItemName();
            unit = boqItemService.resolveEffectiveStockUnit(boqItem);
            resolvedBoqItemId = boqItem.getId();
        }
        return ErpEngineeringConsumptionDO.builder()
                .sourceType(CONSUMPTION_SOURCE_TYPE)
                .sourceItemId(sourceItemId)
                .projectId(projectId)
                .itemSource(effectiveSource)
                .itemId(effectiveId)
                .boqItemId(resolvedBoqItemId)
                .itemCode(itemCode)
                .itemName(itemName)
                .ownerType(ownerType)
                .warehouseId(warehouseId)
                .quantity(normalizeQuantity(quantity))
                .unit(unit)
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

    /**
     * 快照草稿计量单现有的材料消耗行，按「手工行业务键」或「来源单明细键」分组。
     *
     * 更新草稿会删除并重建全部计量明细，明细 id 随之变化；因此重建后必须按业务身份
     * 把独立入口（update-consumptions）维护的消耗行重新挂到新明细上，不能静默清空。
     */
    private DraftConsumptionSnapshot captureDraftConsumptions(Long measurementId) {
        List<ErpFinMeasurementItemDO> oldItems = measurementItemMapper
                .selectListByMeasurementId(measurementId);
        if (CollUtil.isEmpty(oldItems)) {
            return DraftConsumptionSnapshot.empty();
        }
        List<ErpEngineeringConsumptionDO> rows = consumptionMapper.selectListBySource(
                CONSUMPTION_SOURCE_TYPE, measurementId);
        if (CollUtil.isEmpty(rows)) {
            return DraftConsumptionSnapshot.empty();
        }
        Map<Long, ErpFinMeasurementItemDO> itemMap = convertMap(oldItems, ErpFinMeasurementItemDO::getId);
        Map<String, List<ErpEngineeringConsumptionDO>> byManualKey = new LinkedHashMap<>();
        Map<String, List<ErpEngineeringConsumptionDO>> bySourceDocKey = new LinkedHashMap<>();
        for (ErpEngineeringConsumptionDO row : rows) {
            // 非草稿行不允许重建，deleteDraftConsumptionRows 会明确拒绝
            if (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_DRAFT)) {
                continue;
            }
            ErpFinMeasurementItemDO item = itemMap.get(row.getSourceItemId());
            if (item == null) {
                continue;
            }
            if (item.getSourceDocId() != null) {
                bySourceDocKey.computeIfAbsent(sourceDocConsumptionKey(item), key -> new ArrayList<>())
                        .add(row);
            } else {
                byManualKey.computeIfAbsent(manualConsumptionKey(item), key -> new ArrayList<>())
                        .add(row);
            }
        }
        return new DraftConsumptionSnapshot(byManualKey, bySourceDocKey);
    }

    /**
     * 将旧草稿消耗行复制到重建后的计量明细下，保持材料/货主/仓库/数量与备注不变。
     */
    private void restoreConsumptionRows(Long measurementId, Long sourceItemId,
                                        List<ErpEngineeringConsumptionDO> rows) {
        if (CollUtil.isEmpty(rows)) {
            return;
        }
        for (ErpEngineeringConsumptionDO old : rows) {
            consumptionMapper.insert(ErpEngineeringConsumptionDO.builder()
                    .sourceType(CONSUMPTION_SOURCE_TYPE)
                    .sourceId(measurementId)
                    .sourceItemId(sourceItemId)
                    .projectId(old.getProjectId())
                    .itemSource(old.getItemSource())
                    .itemId(old.getItemId())
                    .boqItemId(old.getBoqItemId())
                    .itemCode(old.getItemCode())
                    .itemName(old.getItemName())
                    .ownerType(old.getOwnerType())
                    .warehouseId(old.getWarehouseId())
                    .quantity(old.getQuantity())
                    .unit(old.getUnit())
                    .status(CONSUMPTION_STATUS_DRAFT)
                    .postingVersion(0)
                    .remark(old.getRemark())
                    .build());
        }
    }

    private static boolean isConsumptionsFieldAbsent(List<MeasurementItemSaveReqVO> items, int index) {
        return items == null || index >= items.size()
                || items.get(index).getConsumptions() == null;
    }

    private static String manualConsumptionKey(ErpFinMeasurementItemDO item) {
        String category = item.getWorkCategory() != null
                ? item.getWorkCategory() : MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory();
        String pricing = item.getPricingSource() != null
                ? item.getPricingSource() : MeasurementPricingSourceEnum.BOQ.getSource();
        Long refId = item.getBoqItemId() != null
                ? item.getBoqItemId()
                : (item.getQuotaId() != null ? item.getQuotaId() : item.getPricingItemId());
        return category + "|" + pricing + "|" + refId;
    }

    private static String sourceDocConsumptionKey(ErpFinMeasurementItemDO item) {
        return item.getSourceDocType() + "|" + item.getSourceDocId() + "|" + item.getSourceDocItemId();
    }

    private record DraftConsumptionSnapshot(
            Map<String, List<ErpEngineeringConsumptionDO>> byManualKey,
            Map<String, List<ErpEngineeringConsumptionDO>> bySourceDocKey) {

        private static DraftConsumptionSnapshot empty() {
            return new DraftConsumptionSnapshot(Collections.emptyMap(), Collections.emptyMap());
        }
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
            String effectiveSource = StrUtil.isNotBlank(row.getItemSource())
                    ? row.getItemSource() : ErpStockItemSourceEnum.resolveByOwnerType(row.getOwnerType());
            Long effectiveItemId = row.getItemId() != null ? row.getItemId() : row.getBoqItemId();
            itemsByOwner.computeIfAbsent(row.getOwnerType(), key -> new ArrayList<>())
                    .add(ErpStockPostItem.builder()
                            .itemSource(effectiveSource)
                            .itemId(effectiveItemId)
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
    private void reverseMeasurementConsumptions(ErpFinMeasurementDO measurement, Integer postReverseStatus) {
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
            if (Objects.equals(row.getStatus(), CONSUMPTION_STATUS_POSTED)
                    || (!Objects.equals(row.getStatus(), CONSUMPTION_STATUS_REVERSED)
                    && Objects.equals(postReverseStatus, CONSUMPTION_STATUS_REVERSED))) {
                consumptionMapper.updateById(new ErpEngineeringConsumptionDO().setId(row.getId())
                        .setStatus(postReverseStatus));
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
        // V30 口径：甲方 = 项目主体，不再强制合同 party_type = CUSTOMER
        boolean valid = contract != null
                && Objects.equals(contract.getProjectId(), projectId)
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()));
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

    /**
     * 审定明细校验：返回每个明细的审定数量与有效审定单价（留空沿用申报价）。
     *
     * <p>正向行：0 ≤ 审定 ≤ 申报；负向行（负变更）：申报 ≤ 审定 ≤ 0。
     */
    private Map<Long, ApprovedItem> validateApproveItems(List<MeasurementApproveItemReqVO> reqItems,
                                                         List<ErpFinMeasurementItemDO> items) {
        if (CollUtil.isEmpty(reqItems) || reqItems.size() != items.size()) {
            throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
        }
        Map<Long, MeasurementApproveItemReqVO> reqMap = new LinkedHashMap<>();
        for (MeasurementApproveItemReqVO reqItem : reqItems) {
            if (reqItem == null || reqItem.getId() == null
                    || reqMap.put(reqItem.getId(), reqItem) != null) {
                throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
            }
        }
        Map<Long, ApprovedItem> result = new LinkedHashMap<>();
        for (ErpFinMeasurementItemDO item : items) {
            MeasurementApproveItemReqVO reqItem = reqMap.get(item.getId());
            if (reqItem == null || reqItem.getApprovedQuantity() == null) {
                throw exception(MEASUREMENT_APPROVE_ITEM_MISMATCH);
            }
            BigDecimal declared = normalizeQuantity(item.getDeclaredQuantity());
            BigDecimal approved = normalizeQuantity(reqItem.getApprovedQuantity());
            if (declared.signum() >= 0) {
                if (approved.signum() < 0) {
                    throw exception(MEASUREMENT_APPROVED_SIGN_INVALID,
                            approved.toPlainString(), declared.toPlainString());
                }
                if (approved.compareTo(declared) > 0) {
                    throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
                }
            } else {
                if (approved.signum() > 0) {
                    throw exception(MEASUREMENT_APPROVED_SIGN_INVALID,
                            approved.toPlainString(), declared.toPlainString());
                }
                if (approved.compareTo(declared) < 0) {
                    throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
                }
            }
            BigDecimal unitPrice = reqItem.getApprovedUnitPrice() != null
                    ? normalizeAmount(reqItem.getApprovedUnitPrice())
                    : normalizeAmount(item.getUnitPrice());
            if (unitPrice.signum() < 0) {
                throw exception(MEASUREMENT_ITEM_PRICE_NEGATIVE);
            }
            // 装新 + 合同清单价：审定单价锁定合同单价；显式传入不同价格直接拒绝
            if (isNewInstallBoq(item)) {
                BigDecimal contractUnitPrice = normalizeAmount(item.getUnitPrice());
                if (reqItem.getApprovedUnitPrice() != null
                        && normalizeAmount(reqItem.getApprovedUnitPrice()).compareTo(contractUnitPrice) != 0) {
                    throw exception(MEASUREMENT_APPROVED_PRICE_LOCKED);
                }
                unitPrice = contractUnitPrice;
            }
            // 负数行（拆除/核减）除数量方向外，审定金额绝对值也不得超过申报金额绝对值，
            // 防止通过抬价放大核减额度。
            if (declared.signum() < 0) {
                BigDecimal approvedAmount = roundMoney(approved.multiply(unitPrice));
                BigDecimal declaredAmount = normalizeAmount(item.getDeclaredAmount());
                if (approvedAmount.abs().compareTo(declaredAmount.abs()) > 0) {
                    throw exception(MEASUREMENT_APPROVED_EXCEED_DECLARED);
                }
            }
            result.put(item.getId(), new ApprovedItem(approved, unitPrice));
        }
        return result;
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

    private static String defaultString(String value, String defaultValue) {
        return value != null && !value.isBlank() ? value : defaultValue;
    }

    private static BigDecimal roundMoney(BigDecimal value) {
        return normalizeAmount(nullToZero(value).setScale(PRICE_SCALE, RoundingMode.HALF_UP));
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

    private record CategoryAmounts(BigDecimal newInstall, BigDecimal demolition,
                                   BigDecimal changeVisa, BigDecimal rework) {

        private BigDecimal total() {
            return normalizeAmount(newInstall.add(demolition).add(changeVisa).add(rework));
        }

    }

    private record ApprovedItem(BigDecimal quantity, BigDecimal unitPrice) {
    }

    /**
     * 来源单占用清单：claim 时需要合同/项目做二次校验。
     */
    private record SourceDocBundle(List<Long> dailyMeasureIds,
                                   List<Long> changeOrderIds, List<Long> reworkIds,
                                   List<ErpFinMeasurementItemDO> items,
                                   Long contractId, Long projectId) {
    }

}
