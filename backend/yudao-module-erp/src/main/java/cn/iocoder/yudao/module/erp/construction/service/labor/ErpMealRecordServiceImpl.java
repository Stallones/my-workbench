package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordBatchConfirmRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordMonthStatusRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 餐费统计 Service 实现类
 */
@Service
@Validated
public class ErpMealRecordServiceImpl implements ErpMealRecordService {

    private static final int AMOUNT_SCALE = 6;
    private static final int PAYMENT_STATUS_UNPAID = 0;
    private static final int PAYMENT_STATUS_PARTIAL = 10;
    private static final int PAYMENT_STATUS_PAID = 20;

    @Resource
    private ErpMealRecordMapper mealRecordMapper;
    @Resource
    private ErpMealRecordItemMapper mealRecordItemMapper;
    @Resource
    private ErpMealSettlementMapper mealSettlementMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpWorkTypeService workTypeService;
    @Resource
    private ErpWorkLogMapper workLogMapper;
    @Resource
    private ErpWorkLogItemMapper workLogItemMapper;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpArchiveLookupMapper archiveLookupMapper;

    @Override
    public List<MealRecordCandidateRespVO> getCandidates(Long projectId, LocalDate mealDate) {
        projectService.validateProjectExists(projectId);
        List<ErpWorkerDO> workers = workerService.getCheckInWorkerList(mealDate);
        if (CollUtil.isEmpty(workers)) {
            return Collections.emptyList();
        }
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                workTypeService.getWorkTypeList(convertSet(workers, ErpWorkerDO::getWorkTypeId)),
                ErpWorkTypeDO::getId);
        Set<Long> checkedInWorkerIds = loadCheckedInWorkerIds(projectId, mealDate);
        List<MealRecordCandidateRespVO> result = new ArrayList<>(workers.size());
        for (ErpWorkerDO worker : workers) {
            MealRecordCandidateRespVO vo = new MealRecordCandidateRespVO();
            vo.setWorkerId(worker.getId());
            vo.setWorkerNo(worker.getNo());
            vo.setWorkerName(worker.getName());
            vo.setWorkTypeId(worker.getWorkTypeId());
            ErpWorkTypeDO workType = workTypeMap.get(worker.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
            vo.setCheckedInToday(checkedInWorkerIds.contains(worker.getId()));
            result.add(vo);
        }
        return result;
    }

    @Override
    public BigDecimal getDefaultUnitPrice(Long projectId, String mealType) {
        if (projectId == null) {
            return null;
        }
        if (StrUtil.isNotBlank(mealType)) {
            validateMealType(mealType);
            ErpMealRecordDO latestSameType = mealRecordMapper.selectLatestByProjectAndType(projectId, mealType);
            if (latestSameType != null && latestSameType.getUnitPrice() != null
                    && latestSameType.getUnitPrice().signum() > 0) {
                return scale(latestSameType.getUnitPrice());
            }
        }
        ErpMealRecordDO latestAny = mealRecordMapper.selectLatestByProjectAndType(projectId, null);
        if (latestAny != null && latestAny.getUnitPrice() != null && latestAny.getUnitPrice().signum() > 0) {
            return scale(latestAny.getUnitPrice());
        }
        return null;
    }

    @Override
    public MealRecordRespVO getMealRecordByDate(Long projectId, LocalDate mealDate, String mealType) {
        validateMealType(mealType);
        ErpMealRecordDO record = mealRecordMapper.selectByUnique(projectId, mealDate, mealType);
        if (record == null) {
            return null;
        }
        return buildDetailRespVO(record);
    }

    @Override
    public List<MealRecordMonthStatusRespVO> getMonthStatus(Long projectId, String monthYm) {
        if (projectId == null || StrUtil.isBlank(monthYm)) {
            return Collections.emptyList();
        }
        YearMonth ym = YearMonth.parse(monthYm.trim());
        List<ErpMealRecordDO> records = mealRecordMapper.selectListByMonth(
                projectId, ym.atDay(1), ym.atEndOfMonth());
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        Map<LocalDate, MealRecordMonthStatusRespVO> map = new LinkedHashMap<>();
        for (ErpMealRecordDO record : records) {
            MealRecordMonthStatusRespVO vo = map.computeIfAbsent(record.getMealDate(), date -> {
                MealRecordMonthStatusRespVO item = new MealRecordMonthStatusRespVO();
                item.setMealDate(date);
                return item;
            });
            if (MealTypeEnum.LUNCH.getType().equals(record.getMealType())) {
                vo.setLunchStatus(record.getStatus());
                vo.setLunchCount(record.getMealCount());
                vo.setLunchAmount(scale(record.getTotalAmount()));
            } else if (MealTypeEnum.DINNER.getType().equals(record.getMealType())) {
                vo.setDinnerStatus(record.getStatus());
                vo.setDinnerCount(record.getMealCount());
                vo.setDinnerAmount(scale(record.getTotalAmount()));
            }
        }
        return new ArrayList<>(map.values());
    }

    @Override
    public MealRecordRespVO getMealRecord(Long id) {
        ErpMealRecordDO record = validateMealRecordExists(id);
        return buildDetailRespVO(record);
    }

    @Override
    public PageResult<MealRecordRespVO> getMealRecordPage(MealRecordPageReqVO pageReqVO) {
        PageResult<ErpMealRecordDO> pageResult = mealRecordMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public MealRecordSummaryRespVO getMealRecordSummary(MealRecordPageReqVO reqVO) {
        List<ErpMealRecordDO> list = mealRecordMapper.selectList(reqVO);
        MealRecordSummaryRespVO summary = new MealRecordSummaryRespVO();
        summary.setRecordCount((long) list.size());
        long totalMealCount = 0L;
        long lunchCount = 0L;
        long dinnerCount = 0L;
        BigDecimal totalAmount = zero();
        BigDecimal paidAmount = zero();
        BigDecimal draftAmount = zero();
        BigDecimal confirmedAmount = zero();
        for (ErpMealRecordDO record : list) {
            long count = record.getMealCount() != null ? record.getMealCount() : 0L;
            totalMealCount += count;
            if (MealTypeEnum.LUNCH.getType().equals(record.getMealType())) {
                lunchCount += count;
            } else if (MealTypeEnum.DINNER.getType().equals(record.getMealType())) {
                dinnerCount += count;
            }
            BigDecimal amount = scale(record.getTotalAmount());
            totalAmount = totalAmount.add(amount);
            paidAmount = paidAmount.add(scale(record.getPaidAmount()));
            if (MealRecordStatusEnum.CONFIRMED.getStatus().equals(record.getStatus())) {
                confirmedAmount = confirmedAmount.add(amount);
            } else {
                draftAmount = draftAmount.add(amount);
            }
        }
        summary.setTotalMealCount(totalMealCount);
        summary.setLunchCount(lunchCount);
        summary.setDinnerCount(dinnerCount);
        summary.setTotalAmount(scale(totalAmount));
        summary.setPaidAmount(scale(paidAmount));
        summary.setUnpaidAmount(scale(totalAmount.subtract(paidAmount).max(BigDecimal.ZERO)));
        summary.setDraftAmount(scale(draftAmount));
        summary.setConfirmedAmount(scale(confirmedAmount));
        return summary;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveMealRecord(MealRecordSaveReqVO reqVO) {
        projectService.validateProjectExists(reqVO.getProjectId());
        validateMealType(reqVO.getMealType());
        if (reqVO.getUnitPrice() == null || reqVO.getUnitPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(MEAL_RECORD_UNIT_PRICE_INVALID);
        }
        if (CollUtil.isEmpty(reqVO.getItems())) {
            throw exception(MEAL_RECORD_ITEMS_EMPTY);
        }

        BigDecimal unitPrice = scale(reqVO.getUnitPrice());
        List<ErpMealRecordItemDO> items = buildItems(reqVO.getItems(), unitPrice);
        int mealCount = items.stream().mapToInt(item -> item.getMealPortions() != null ? item.getMealPortions() : 1).sum();
        BigDecimal totalAmount = items.stream()
                .map(ErpMealRecordItemDO::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        totalAmount = scale(totalAmount);
        String payeeName = StrUtil.trimToEmpty(reqVO.getPayeeName());
        String remark = StrUtil.trimToEmpty(reqVO.getRemark());
        Long recorderUserId = SecurityFrameworkUtils.getLoginUserId();

        ErpMealRecordDO existing = mealRecordMapper.selectByUnique(
                reqVO.getProjectId(), reqVO.getMealDate(), reqVO.getMealType());
        if (existing != null) {
            ErpMealRecordDO locked = validateMealRecordExistsForUpdate(existing.getId());
            if (!MealRecordStatusEnum.DRAFT.getStatus().equals(locked.getStatus())) {
                throw exception(MEAL_RECORD_UPDATE_FAIL_STATUS, locked.getId());
            }
            int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                    .eq(ErpMealRecordDO::getId, locked.getId())
                    .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.DRAFT.getStatus())
                    .set(ErpMealRecordDO::getMealCount, mealCount)
                    .set(ErpMealRecordDO::getUnitPrice, unitPrice)
                    .set(ErpMealRecordDO::getTotalAmount, totalAmount)
                    .set(ErpMealRecordDO::getPayeeName, payeeName)
                    .set(ErpMealRecordDO::getRecorderUserId, recorderUserId)
                    .set(ErpMealRecordDO::getRemark, remark));
            if (updated == 0) {
                throw exception(MEAL_RECORD_UPDATE_FAIL_STATUS, locked.getId());
            }
            mealRecordItemMapper.deleteByRecordId(locked.getId());
            insertItems(locked.getId(), items);
            return locked.getId();
        }

        ErpMealRecordDO record = ErpMealRecordDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.MEAL_RECORD_NO_PREFIX))
                .projectId(reqVO.getProjectId())
                .mealDate(reqVO.getMealDate())
                .mealType(reqVO.getMealType())
                .mealCount(mealCount)
                .unitPrice(unitPrice)
                .totalAmount(totalAmount)
                .payeeName(payeeName)
                .status(MealRecordStatusEnum.DRAFT.getStatus())
                .paidAmount(zero())
                .recorderUserId(recorderUserId)
                .remark(remark)
                .build();
        mealRecordMapper.insert(record);
        insertItems(record.getId(), items);
        documentEventService.record(DocumentBizTypeConstants.MEAL_RECORD, record.getId(), "CREATE",
                null, MealRecordStatusEnum.DRAFT.getStatus(), null, null, null);
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveAndConfirmMealRecord(MealRecordSaveReqVO reqVO) {
        Long recordId = saveMealRecord(reqVO);
        confirmMealRecord(recordId);
        return recordId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmMealRecord(Long id) {
        confirmMealRecordBatch(Collections.singletonList(id), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MealRecordBatchConfirmRespVO confirmMealRecordBatch(Collection<Long> ids) {
        return confirmMealRecordBatch(ids, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MealRecordBatchConfirmRespVO confirmMealRecordBatch(Collection<Long> ids, String remark) {
        MealRecordBatchConfirmRespVO resp = new MealRecordBatchConfirmRespVO();
        resp.setConfirmedRecordCount(0);
        resp.setSettlementCount(0);
        resp.setSettlementIds(Collections.emptyList());
        resp.setSettlementNos(Collections.emptyList());
        if (CollUtil.isEmpty(ids)) {
            return resp;
        }
        List<Long> sortedIds = new ArrayList<>(new TreeSet<>(ids));
        List<ErpMealRecordDO> lockedRecords = new ArrayList<>(sortedIds.size());
        for (Long id : sortedIds) {
            ErpMealRecordDO record = validateMealRecordExistsForUpdate(id);
            if (!MealRecordStatusEnum.DRAFT.getStatus().equals(record.getStatus())
                    || record.getSettlementId() != null) {
                throw exception(MEAL_RECORD_CONFIRM_FAIL_STATUS, id);
            }
            lockedRecords.add(record);
        }

        // 按 (projectId, normalizedPayeeName) 分组，同组多条合并为 1 张餐费汇总应付单
        Map<String, List<ErpMealRecordDO>> groups = new LinkedHashMap<>();
        for (ErpMealRecordDO record : lockedRecords) {
            String payee = StrUtil.trimToEmpty(record.getPayeeName());
            String key = record.getProjectId() + "|" + payee;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(record);
        }

        LocalDateTime confirmTime = LocalDateTime.now();
        Long confirmUserId = SecurityFrameworkUtils.getLoginUserId();
        String trimmedRemark = StrUtil.trimToEmpty(remark);
        List<Long> settlementIds = new ArrayList<>(groups.size());
        List<String> settlementNos = new ArrayList<>(groups.size());

        for (List<ErpMealRecordDO> group : groups.values()) {
            ErpMealRecordDO first = group.get(0);
            Long projectId = first.getProjectId();
            String payeeName = StrUtil.trimToEmpty(first.getPayeeName());
            LocalDate startDate = null;
            LocalDate endDate = null;
            int totalMealCount = 0;
            int lunchCount = 0;
            int dinnerCount = 0;
            BigDecimal totalAmount = zero();
            for (ErpMealRecordDO record : group) {
                LocalDate mealDate = record.getMealDate();
                if (mealDate != null) {
                    if (startDate == null || mealDate.isBefore(startDate)) {
                        startDate = mealDate;
                    }
                    if (endDate == null || mealDate.isAfter(endDate)) {
                        endDate = mealDate;
                    }
                }
                int count = record.getMealCount() != null ? record.getMealCount() : 0;
                totalMealCount += count;
                if (MealTypeEnum.LUNCH.getType().equals(record.getMealType())) {
                    lunchCount += count;
                } else if (MealTypeEnum.DINNER.getType().equals(record.getMealType())) {
                    dinnerCount += count;
                }
                totalAmount = totalAmount.add(scale(record.getTotalAmount()));
            }
            totalAmount = scale(totalAmount);

            ErpMealSettlementDO settlement = ErpMealSettlementDO.builder()
                    .no(noRedisDAO.generate(ErpNoRedisDAO.MEAL_SETTLEMENT_NO_PREFIX))
                    .projectId(projectId)
                    .payeeName(payeeName)
                    .startDate(startDate != null ? startDate : confirmTime.toLocalDate())
                    .endDate(endDate != null ? endDate : confirmTime.toLocalDate())
                    .recordCount(group.size())
                    .mealCount(totalMealCount)
                    .lunchCount(lunchCount)
                    .dinnerCount(dinnerCount)
                    .totalAmount(totalAmount)
                    .paidAmount(zero())
                    .status(MealRecordStatusEnum.CONFIRMED.getStatus())
                    .confirmUserId(confirmUserId)
                    .confirmTime(confirmTime)
                    .remark(trimmedRemark)
                    .build();
            mealSettlementMapper.insert(settlement);

            for (ErpMealRecordDO record : group) {
                int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                        .eq(ErpMealRecordDO::getId, record.getId())
                        .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.DRAFT.getStatus())
                        .isNull(ErpMealRecordDO::getSettlementId)
                        .set(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                        .set(ErpMealRecordDO::getSettlementId, settlement.getId())
                        .set(ErpMealRecordDO::getConfirmUserId, confirmUserId)
                        .set(ErpMealRecordDO::getConfirmTime, confirmTime));
                if (updated == 0) {
                    throw exception(MEAL_RECORD_CONFIRM_FAIL_STATUS, record.getId());
                }
                documentEventService.record(DocumentBizTypeConstants.MEAL_RECORD, record.getId(), "CONFIRM",
                        MealRecordStatusEnum.DRAFT.getStatus(), MealRecordStatusEnum.CONFIRMED.getStatus(),
                        null, null, "汇总单 " + settlement.getNo());
            }

            // 按汇总单写 1 笔项目费用成本分录；付款过账仅回写汇总单已付金额，不重复记成本。
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(projectId);
            costReqVO.setCostType(CostTypeEnum.EXPENSE.getCostType());
            costReqVO.setCostCodeId(0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.MEAL_SETTLEMENT);
            costReqVO.setSourceId(settlement.getId());
            costReqVO.setSourceItemId(0L);
            costReqVO.setAmount(totalAmount);
            costReqVO.setBusinessDate(settlement.getEndDate());
            costReqVO.setPostingVersion(0);
            costReqVO.setRemark(buildSettlementCostRemark(settlement));
            projectCostService.repostCost(costReqVO);

            documentEventService.record(DocumentBizTypeConstants.MEAL_SETTLEMENT, settlement.getId(), "CONFIRM",
                    null, MealRecordStatusEnum.CONFIRMED.getStatus(), null, null,
                    "含 " + group.size() + " 条餐费记录");

            settlementIds.add(settlement.getId());
            settlementNos.add(settlement.getNo());
        }

        resp.setConfirmedRecordCount(lockedRecords.size());
        resp.setSettlementCount(settlementIds.size());
        resp.setSettlementIds(settlementIds);
        resp.setSettlementNos(settlementNos);
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmMealRecord(Long id) {
        unconfirmMealRecord(id, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmMealRecord(Long id, String returnReason) {
        ErpMealRecordDO record = validateMealRecordExistsForUpdate(id);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(record.getStatus())) {
            throw exception(MEAL_RECORD_UNCONFIRM_FAIL_STATUS, id);
        }
        if (record.getSettlementId() != null) {
            ErpMealSettlementDO settlement = mealSettlementMapper.selectById(record.getSettlementId());
            String settlementNo = settlement != null ? settlement.getNo() : String.valueOf(record.getSettlementId());
            throw exception(MEAL_RECORD_SETTLED_USE_SETTLEMENT_RETURN, id, settlementNo);
        }
        if (hasPendingPayment(id)) {
            throw exception(MEAL_RECORD_PENDING_PAYMENT_EXISTS, id);
        }
        if (scale(record.getPaidAmount()).signum() > 0) {
            throw exception(MEAL_RECORD_PAID_CANNOT_UNCONFIRM, id);
        }
        projectCostService.reverseCost(DocumentBizTypeConstants.MEAL_RECORD, id);
        int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getId, id)
                .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMealRecordDO::getSettlementId)
                .set(ErpMealRecordDO::getStatus, MealRecordStatusEnum.DRAFT.getStatus())
                .set(ErpMealRecordDO::getConfirmUserId, null)
                .set(ErpMealRecordDO::getConfirmTime, null));
        if (updated == 0) {
            throw exception(MEAL_RECORD_UNCONFIRM_FAIL_STATUS, id);
        }
        documentEventService.record(DocumentBizTypeConstants.MEAL_RECORD, id, "RETURN",
                MealRecordStatusEnum.CONFIRMED.getStatus(), MealRecordStatusEnum.DRAFT.getStatus(),
                null, StrUtil.trimToNull(returnReason), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnMealSettlement(Long settlementId) {
        returnMealSettlement(settlementId, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnMealSettlement(Long settlementId, String returnReason) {
        ErpMealSettlementDO settlement = getMealSettlementForUpdate(settlementId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(settlement.getStatus())) {
            throw exception(MEAL_SETTLEMENT_RETURN_FAIL_STATUS, settlementId);
        }
        if (hasPendingSettlementPayment(settlementId)) {
            throw exception(MEAL_SETTLEMENT_PENDING_PAYMENT_EXISTS, settlementId);
        }
        if (scale(settlement.getPaidAmount()).signum() > 0) {
            throw exception(MEAL_SETTLEMENT_PAID_CANNOT_RETURN, settlementId);
        }

        String trimmedReason = StrUtil.trimToNull(returnReason);
        String childComment = "汇总单 " + settlement.getNo() + " 退回"
                + (trimmedReason != null ? "：" + trimmedReason : "");

        // 严格先按升序锁并解绑所有子记录，再逻辑删除汇总单（满足 fk_meal_rec_settle_live）
        List<ErpMealRecordDO> records = mealRecordMapper.selectListBySettlementId(settlementId);
        if (CollUtil.isNotEmpty(records)) {
            List<Long> sortedIds = new ArrayList<>(new TreeSet<>(convertSet(records, ErpMealRecordDO::getId)));
            for (Long recordId : sortedIds) {
                ErpMealRecordDO locked = validateMealRecordExistsForUpdate(recordId);
                if (!Objects.equals(locked.getSettlementId(), settlementId)) {
                    continue;
                }
                int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                        .eq(ErpMealRecordDO::getId, recordId)
                        .eq(ErpMealRecordDO::getSettlementId, settlementId)
                        .set(ErpMealRecordDO::getStatus, MealRecordStatusEnum.DRAFT.getStatus())
                        .set(ErpMealRecordDO::getSettlementId, null)
                        .set(ErpMealRecordDO::getConfirmUserId, null)
                        .set(ErpMealRecordDO::getConfirmTime, null));
                if (updated == 0) {
                    throw exception(MEAL_SETTLEMENT_RETURN_FAIL_STATUS, settlementId);
                }
                documentEventService.record(DocumentBizTypeConstants.MEAL_RECORD, recordId, "RETURN",
                        MealRecordStatusEnum.CONFIRMED.getStatus(), MealRecordStatusEnum.DRAFT.getStatus(),
                        null, childComment, null);
            }
        }

        projectCostService.reverseCost(DocumentBizTypeConstants.MEAL_SETTLEMENT, settlementId);
        documentEventService.record(DocumentBizTypeConstants.MEAL_SETTLEMENT, settlementId, "RETURN",
                MealRecordStatusEnum.CONFIRMED.getStatus(), MealRecordStatusEnum.DRAFT.getStatus(),
                null, trimmedReason, null);
        mealSettlementMapper.deleteById(settlementId);
    }

    @Override
    public MealSettlementRespVO getMealSettlement(Long id) {
        ErpMealSettlementDO settlement = mealSettlementMapper.selectById(id);
        if (settlement == null) {
            throw exception(MEAL_SETTLEMENT_NOT_EXISTS);
        }
        List<MealSettlementRespVO> list = buildSettlementRespVOList(Collections.singletonList(settlement));
        MealSettlementRespVO vo = list.get(0);
        List<ErpMealRecordDO> records = mealRecordMapper.selectListBySettlementId(id);
        if (CollUtil.isEmpty(records)) {
            vo.setRecords(Collections.emptyList());
            return vo;
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(Collections.singletonList(settlement.getProjectId())),
                ErpProjectDO::getId);
        Integer settlementPaymentStatus = resolvePaymentStatus(
                scale(settlement.getTotalAmount()), scale(settlement.getPaidAmount()));
        List<MealRecordRespVO> recordVOs = BeanUtils.toBean(records, MealRecordRespVO.class, recordVO -> {
            ErpProjectDO project = projectMap.get(recordVO.getProjectId());
            if (project != null) {
                recordVO.setProjectName(project.getName());
            }
            recordVO.setMealTypeName(MealTypeEnum.getNameByType(recordVO.getMealType()));
            recordVO.setSettlementNo(settlement.getNo());
            recordVO.setSettlementRecordCount(settlement.getRecordCount());
            recordVO.setTotalAmount(scale(recordVO.getTotalAmount()));
            recordVO.setPaidAmount(scale(recordVO.getPaidAmount()));
            recordVO.setUnpaidAmount(scale(recordVO.getTotalAmount().subtract(recordVO.getPaidAmount()).max(BigDecimal.ZERO)));
            recordVO.setPaymentStatus(settlementPaymentStatus);
        });
        vo.setRecords(recordVOs);
        return vo;
    }

    @Override
    public PageResult<MealSettlementRespVO> getMealSettlementPage(MealSettlementPageReqVO pageReqVO) {
        PageResult<ErpMealSettlementDO> pageResult = mealSettlementMapper.selectPage(pageReqVO);
        return new PageResult<>(buildSettlementRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public MealSettlementSummaryRespVO getMealSettlementSummary(MealSettlementPageReqVO reqVO) {
        List<ErpMealSettlementDO> list = mealSettlementMapper.selectList(reqVO);
        MealSettlementSummaryRespVO summary = new MealSettlementSummaryRespVO();
        summary.setSettlementCount((long) list.size());
        long recordCount = 0L;
        long totalMealCount = 0L;
        long lunchCount = 0L;
        long dinnerCount = 0L;
        BigDecimal totalAmount = zero();
        BigDecimal paidAmount = zero();
        for (ErpMealSettlementDO item : list) {
            recordCount += item.getRecordCount() != null ? item.getRecordCount() : 0L;
            totalMealCount += item.getMealCount() != null ? item.getMealCount() : 0L;
            lunchCount += item.getLunchCount() != null ? item.getLunchCount() : 0L;
            dinnerCount += item.getDinnerCount() != null ? item.getDinnerCount() : 0L;
            totalAmount = totalAmount.add(scale(item.getTotalAmount()));
            paidAmount = paidAmount.add(scale(item.getPaidAmount()));
        }
        summary.setRecordCount(recordCount);
        summary.setTotalMealCount(totalMealCount);
        summary.setLunchCount(lunchCount);
        summary.setDinnerCount(dinnerCount);
        summary.setTotalAmount(scale(totalAmount));
        summary.setPaidAmount(scale(paidAmount));
        summary.setUnpaidAmount(scale(totalAmount.subtract(paidAmount).max(BigDecimal.ZERO)));
        return summary;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMealRecord(Long id) {
        ErpMealRecordDO record = validateMealRecordExistsForUpdate(id);
        if (!MealRecordStatusEnum.DRAFT.getStatus().equals(record.getStatus())) {
            throw exception(MEAL_RECORD_DELETE_FAIL_STATUS, id);
        }
        mealRecordItemMapper.deleteByRecordId(id);
        mealRecordMapper.deleteById(id);
    }

    @Override
    public ErpMealRecordDO getMealRecordForUpdate(Long id) {
        ErpMealRecordDO record = mealRecordMapper.selectByIdForUpdate(id);
        if (record == null) {
            throw exception(MEAL_RECORD_NOT_EXISTS);
        }
        return record;
    }

    @Override
    public ErpMealSettlementDO getMealSettlementForUpdate(Long id) {
        ErpMealSettlementDO settlement = mealSettlementMapper.selectByIdForUpdate(id);
        if (settlement == null) {
            throw exception(MEAL_SETTLEMENT_NOT_EXISTS);
        }
        return settlement;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyPayment(Long recordId, BigDecimal amount, Long paymentId) {
        ErpMealRecordDO record = getMealRecordForUpdate(recordId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(record.getStatus())) {
            throw exception(MEAL_RECORD_APPLY_PAYMENT_STATUS, recordId);
        }
        BigDecimal paymentAmount = scale(amount);
        BigDecimal paidAmount = scale(record.getPaidAmount());
        BigDecimal totalAmount = scale(record.getTotalAmount());
        if (paymentAmount.signum() <= 0) {
            throw exception(MEAL_RECORD_OVER_PAID, recordId, totalAmount.subtract(paidAmount));
        }
        if (paidAmount.add(paymentAmount).compareTo(totalAmount) > 0) {
            throw exception(MEAL_RECORD_OVER_PAID, recordId,
                    totalAmount.subtract(paidAmount).max(BigDecimal.ZERO));
        }
        int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getId, recordId)
                .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .set(ErpMealRecordDO::getPaidAmount, paidAmount.add(paymentAmount)));
        if (updated == 0) {
            throw exception(MEAL_RECORD_APPLY_PAYMENT_STATUS, recordId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reversePayment(Long recordId, BigDecimal amount, Long paymentId) {
        ErpMealRecordDO record = getMealRecordForUpdate(recordId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(record.getStatus())) {
            throw exception(MEAL_RECORD_APPLY_PAYMENT_STATUS, recordId);
        }
        BigDecimal paymentAmount = scale(amount).abs();
        BigDecimal paidAmount = scale(record.getPaidAmount());
        if (paidAmount.compareTo(paymentAmount) < 0) {
            throw exception(MEAL_RECORD_REVERSE_AMOUNT_INVALID, recordId,
                    paymentAmount.toPlainString(), paidAmount.toPlainString());
        }
        int updated = mealRecordMapper.update(null, new LambdaUpdateWrapper<ErpMealRecordDO>()
                .eq(ErpMealRecordDO::getId, recordId)
                .eq(ErpMealRecordDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .set(ErpMealRecordDO::getPaidAmount, paidAmount.subtract(paymentAmount)));
        if (updated == 0) {
            throw exception(MEAL_RECORD_APPLY_PAYMENT_STATUS, recordId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applySettlementPayment(Long settlementId, BigDecimal amount, Long paymentId) {
        ErpMealSettlementDO settlement = getMealSettlementForUpdate(settlementId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(settlement.getStatus())) {
            throw exception(MEAL_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
        BigDecimal paymentAmount = scale(amount);
        BigDecimal paidAmount = scale(settlement.getPaidAmount());
        BigDecimal totalAmount = scale(settlement.getTotalAmount());
        if (paymentAmount.signum() <= 0) {
            throw exception(MEAL_SETTLEMENT_OVER_PAID, settlementId, totalAmount.subtract(paidAmount));
        }
        if (paidAmount.add(paymentAmount).compareTo(totalAmount) > 0) {
            throw exception(MEAL_SETTLEMENT_OVER_PAID, settlementId,
                    totalAmount.subtract(paidAmount).max(BigDecimal.ZERO));
        }
        int updated = mealSettlementMapper.update(null, new LambdaUpdateWrapper<ErpMealSettlementDO>()
                .eq(ErpMealSettlementDO::getId, settlementId)
                .eq(ErpMealSettlementDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .set(ErpMealSettlementDO::getPaidAmount, paidAmount.add(paymentAmount)));
        if (updated == 0) {
            throw exception(MEAL_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseSettlementPayment(Long settlementId, BigDecimal amount, Long paymentId) {
        ErpMealSettlementDO settlement = getMealSettlementForUpdate(settlementId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(settlement.getStatus())) {
            throw exception(MEAL_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
        BigDecimal paymentAmount = scale(amount).abs();
        BigDecimal paidAmount = scale(settlement.getPaidAmount());
        if (paidAmount.compareTo(paymentAmount) < 0) {
            throw exception(MEAL_SETTLEMENT_REVERSE_AMOUNT_INVALID, settlementId,
                    paymentAmount.toPlainString(), paidAmount.toPlainString());
        }
        int updated = mealSettlementMapper.update(null, new LambdaUpdateWrapper<ErpMealSettlementDO>()
                .eq(ErpMealSettlementDO::getId, settlementId)
                .eq(ErpMealSettlementDO::getStatus, MealRecordStatusEnum.CONFIRMED.getStatus())
                .set(ErpMealSettlementDO::getPaidAmount, paidAmount.subtract(paymentAmount)));
        if (updated == 0) {
            throw exception(MEAL_SETTLEMENT_APPLY_PAYMENT_STATUS, settlementId);
        }
    }

    private ErpMealRecordDO validateMealRecordExists(Long id) {
        ErpMealRecordDO record = mealRecordMapper.selectById(id);
        if (record == null) {
            throw exception(MEAL_RECORD_NOT_EXISTS);
        }
        return record;
    }

    private ErpMealRecordDO validateMealRecordExistsForUpdate(Long id) {
        ErpMealRecordDO record = mealRecordMapper.selectByIdForUpdate(id);
        if (record == null) {
            throw exception(MEAL_RECORD_NOT_EXISTS);
        }
        return record;
    }

    private static void validateMealType(String mealType) {
        if (!MealTypeEnum.isValid(mealType)) {
            throw exception(MEAL_RECORD_MEAL_TYPE_INVALID, mealType);
        }
    }

    private Set<Long> loadCheckedInWorkerIds(Long projectId, LocalDate mealDate) {
        if (workLogMapper == null || workLogItemMapper == null) {
            return Collections.emptySet();
        }
        ErpWorkLogDO workLog = workLogMapper.selectByUnique(projectId, mealDate);
        if (workLog == null) {
            return Collections.emptySet();
        }
        List<ErpWorkLogItemDO> items = workLogItemMapper.selectListByLogId(workLog.getId());
        if (CollUtil.isEmpty(items)) {
            return Collections.emptySet();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (ErpWorkLogItemDO item : items) {
            if (item.getWorkerId() != null
                    && !AttendanceTypeEnum.LEAVE.getType().equals(item.getAttendanceType())) {
                ids.add(item.getWorkerId());
            }
        }
        return ids;
    }

    private List<ErpMealRecordItemDO> buildItems(List<MealRecordItemSaveReqVO> reqItems, BigDecimal unitPrice) {
        Set<Long> workerIds = convertSet(reqItems, MealRecordItemSaveReqVO::getWorkerId);
        Map<Long, ErpWorkerDO> workerMap = convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Set<Long> seenWorkers = new LinkedHashSet<>();
        List<ErpMealRecordItemDO> result = new ArrayList<>(reqItems.size());
        for (MealRecordItemSaveReqVO reqItem : reqItems) {
            Long workerId = reqItem.getWorkerId();
            if (!seenWorkers.add(workerId)) {
                throw exception(MEAL_RECORD_WORKER_DUPLICATE, workerId);
            }
            ErpWorkerDO worker = workerMap.get(workerId);
            if (worker == null) {
                throw exception(MEAL_RECORD_WORKER_NOT_EXISTS, workerId);
            }
            int portions = reqItem.getMealPortions() != null ? reqItem.getMealPortions() : 1;
            if (portions < 1) {
                throw exception(MEAL_RECORD_PORTIONS_INVALID, worker.getName());
            }
            BigDecimal amount = scale(unitPrice.multiply(BigDecimal.valueOf(portions)));
            result.add(ErpMealRecordItemDO.builder()
                    .workerId(workerId)
                    .workTypeId(worker.getWorkTypeId())
                    .mealPortions(portions)
                    .unitPrice(unitPrice)
                    .amount(amount)
                    .remark(StrUtil.trimToEmpty(reqItem.getRemark()))
                    .build());
        }
        return result;
    }

    private void insertItems(Long recordId, List<ErpMealRecordItemDO> items) {
        for (ErpMealRecordItemDO item : items) {
            item.setRecordId(recordId);
            mealRecordItemMapper.insert(item);
        }
    }

    private boolean hasPendingPayment(Long recordId) {
        return paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(PaymentItemBizTypeEnum.MEAL_RECORD.getBizType(), recordId);
    }

    private boolean hasPendingSettlementPayment(Long settlementId) {
        return paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(PaymentItemBizTypeEnum.MEAL_SETTLEMENT.getBizType(), settlementId);
    }

    private static String buildSettlementCostRemark(ErpMealSettlementDO settlement) {
        String dateRange = Objects.equals(settlement.getStartDate(), settlement.getEndDate())
                ? String.valueOf(settlement.getStartDate())
                : settlement.getStartDate() + "~" + settlement.getEndDate();
        return "餐费汇总 " + settlement.getNo() + "（" + dateRange + "，"
                + settlement.getRecordCount() + " 条/" + settlement.getMealCount() + " 餐）确认";
    }

    private MealRecordRespVO buildDetailRespVO(ErpMealRecordDO record) {
        List<MealRecordRespVO> list = buildRespVOList(Collections.singletonList(record));
        MealRecordRespVO vo = list.get(0);
        List<ErpMealRecordItemDO> items = mealRecordItemMapper.selectListByRecordId(record.getId());
        if (CollUtil.isEmpty(items)) {
            vo.setItems(Collections.emptyList());
            return vo;
        }
        Map<Long, ErpArchiveLookupMapper.ArchiveNameRow> workerMap = convertMap(
                archiveLookupMapper.selectWorkersIncludingDeleted(
                        convertSet(items, ErpMealRecordItemDO::getWorkerId)),
                ErpArchiveLookupMapper.ArchiveNameRow::getId);
        Map<Long, ErpArchiveLookupMapper.ArchiveNameRow> workTypeMap = convertMap(
                archiveLookupMapper.selectWorkTypesIncludingDeleted(
                        convertSet(items, ErpMealRecordItemDO::getWorkTypeId)),
                ErpArchiveLookupMapper.ArchiveNameRow::getId);
        List<MealRecordItemRespVO> itemVOs = BeanUtils.toBean(items, MealRecordItemRespVO.class, itemVO -> {
            ErpArchiveLookupMapper.ArchiveNameRow worker = workerMap.get(itemVO.getWorkerId());
            if (worker != null) {
                itemVO.setWorkerNo(worker.getNo());
                itemVO.setWorkerName(StrUtil.nullToEmpty(worker.getName()));
            }
            ErpArchiveLookupMapper.ArchiveNameRow workType = workTypeMap.get(itemVO.getWorkTypeId());
            if (workType != null) {
                itemVO.setWorkTypeName(StrUtil.nullToEmpty(workType.getName()));
            }
        });
        vo.setItems(itemVOs);
        return vo;
    }

    private List<MealRecordRespVO> buildRespVOList(List<ErpMealRecordDO> records) {
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(records, ErpMealRecordDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> settlementIds = convertSet(records, ErpMealRecordDO::getSettlementId);
        settlementIds.removeIf(Objects::isNull);
        Map<Long, ErpMealSettlementDO> settlementMap = (settlementIds.isEmpty() || mealSettlementMapper == null)
                ? Collections.emptyMap()
                : convertMap(mealSettlementMapper.selectBatchIds(settlementIds), ErpMealSettlementDO::getId);
        return BeanUtils.toBean(records, MealRecordRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            vo.setMealTypeName(MealTypeEnum.getNameByType(vo.getMealType()));
            BigDecimal total = scale(vo.getTotalAmount());
            BigDecimal paid = scale(vo.getPaidAmount());
            BigDecimal unpaid = scale(total.subtract(paid).max(BigDecimal.ZERO));
            vo.setTotalAmount(total);
            vo.setPaidAmount(paid);
            vo.setUnpaidAmount(unpaid);
            ErpMealSettlementDO settlement = vo.getSettlementId() != null ? settlementMap.get(vo.getSettlementId()) : null;
            if (settlement != null) {
                vo.setSettlementNo(settlement.getNo());
                vo.setSettlementRecordCount(settlement.getRecordCount());
                vo.setPaymentStatus(resolvePaymentStatus(scale(settlement.getTotalAmount()), scale(settlement.getPaidAmount())));
            } else {
                vo.setPaymentStatus(resolvePaymentStatus(total, paid));
            }
        });
    }

    private List<MealSettlementRespVO> buildSettlementRespVOList(List<ErpMealSettlementDO> settlements) {
        if (CollUtil.isEmpty(settlements)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(settlements, ErpMealSettlementDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> ids = convertSet(settlements, ErpMealSettlementDO::getId);
        Map<Long, PendingPaymentReservation> reservationMap = (paymentReservationQuery == null || ids.isEmpty())
                ? Collections.emptyMap()
                : paymentReservationQuery.getPendingReservations(
                        PaymentItemBizTypeEnum.MEAL_SETTLEMENT.getBizType(), ids);
        return BeanUtils.toBean(settlements, MealSettlementRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            BigDecimal total = scale(vo.getTotalAmount());
            BigDecimal paid = scale(vo.getPaidAmount());
            BigDecimal unpaid = scale(total.subtract(paid).max(BigDecimal.ZERO));
            vo.setTotalAmount(total);
            vo.setPaidAmount(paid);
            vo.setUnpaidAmount(unpaid);
            vo.setPaymentStatus(resolvePaymentStatus(total, paid));
            PendingPaymentReservation reservation = reservationMap.get(vo.getId());
            if (reservation != null) {
                vo.setPendingPaymentAmount(scale(reservation.absAmount()));
                vo.setPendingPaymentNos(reservation.paymentNos());
            } else {
                vo.setPendingPaymentAmount(zero());
                vo.setPendingPaymentNos(Collections.emptyList());
            }
        });
    }

    private static Integer resolvePaymentStatus(BigDecimal totalAmount, BigDecimal paidAmount) {
        if (totalAmount.signum() <= 0 || paidAmount.compareTo(totalAmount) >= 0) {
            return PAYMENT_STATUS_PAID;
        }
        return paidAmount.signum() > 0 ? PAYMENT_STATUS_PARTIAL : PAYMENT_STATUS_UNPAID;
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

}
