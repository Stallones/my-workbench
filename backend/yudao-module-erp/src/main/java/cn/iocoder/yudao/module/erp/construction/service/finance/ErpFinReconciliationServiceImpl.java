package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationAdjustmentItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReconciliationItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReconciliationItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReconciliationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReconciliationBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReconciliationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 甲方对账 Service 实现类
 *
 * 明细来源：CONTRACT（仅备注 direction=0）、MEASUREMENT（审定）、RECEIVABLE（非计量来源）、
 * RECEIPT（已过账，direction=-1）、ADJUSTMENT（手工）；INVOICE P2 预留不生成。
 * 期初 = 期前应收合计 - 期前已过账收款合计；期末 = 期初 + 本期我方净额。
 */
@Service
@Validated
public class ErpFinReconciliationServiceImpl implements ErpFinReconciliationService {

    private static final int AMOUNT_SCALE = 6;
    private static final Integer RECEIPT_STATUS_POSTED = 10;

    @Resource
    private ErpFinReconciliationMapper reconciliationMapper;
    @Resource
    private ErpFinReconciliationItemMapper reconciliationItemMapper;
    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Resource
    private ErpFinReceivableMapper receivableMapper;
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReconciliation(ReconciliationSaveReqVO createReqVO) {
        // 1. 校验期间、合同、同合同期间不重复/不重叠
        validatePeriod(createReqVO.getPeriodStart(), createReqVO.getPeriodEnd());
        ErpContractDO contract = validateContract(createReqVO.getProjectId(), createReqVO.getContractId());
        validatePeriodAvailable(createReqVO.getContractId(), createReqVO.getPeriodStart(),
                createReqVO.getPeriodEnd(), null);
        // 2. 插入：单号后端生成，忽略请求值；草稿、金额清零
        ErpFinReconciliationDO reconciliation = ErpFinReconciliationDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RECONCILIATION_NO_PREFIX))
                .projectId(createReqVO.getProjectId())
                .contractId(createReqVO.getContractId())
                .customerId(resolveCustomerId(contract))
                .periodStart(createReqVO.getPeriodStart())
                .periodEnd(createReqVO.getPeriodEnd())
                .openingBalance(zero())
                .ourAmount(zero())
                .theirAmount(zero())
                .differenceAmount(zero())
                .closingBalance(zero())
                .status(ReconciliationStatusEnum.DRAFT.getStatus())
                .remark(createReqVO.getRemark())
                .build();
        try {
            reconciliationMapper.insert(reconciliation);
        } catch (DuplicateKeyException ex) {
            // 唯一索引 (contract_id, period_start, period_end) 兜底并发重复创建
            throw exception(RECONCILIATION_PERIOD_EXISTS, createReqVO.getContractId(),
                    periodText(createReqVO.getPeriodStart(), createReqVO.getPeriodEnd()));
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, reconciliation.getId(), "CREATE",
                null, reconciliation.getStatus(), null, null, null);
        return reconciliation.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReconciliation(ReconciliationSaveReqVO updateReqVO) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO oldReconciliation = reconciliationMapper
                .selectByIdForUpdate(updateReqVO.getId());
        if (oldReconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        validateDraftForUpdate(oldReconciliation, RECONCILIATION_UPDATE_FAIL_CONFIRMED);
        // 2. 校验期间、合同、同合同期间不重复/不重叠（排除自身）
        validatePeriod(updateReqVO.getPeriodStart(), updateReqVO.getPeriodEnd());
        ErpContractDO contract = validateContract(updateReqVO.getProjectId(), updateReqVO.getContractId());
        validatePeriodAvailable(updateReqVO.getContractId(), updateReqVO.getPeriodStart(),
                updateReqVO.getPeriodEnd(), updateReqVO.getId());
        // 3. 合同/期间变化时清空旧明细与汇总，避免确认陈旧数据
        boolean scopeChanged = !Objects.equals(oldReconciliation.getContractId(), updateReqVO.getContractId())
                || !Objects.equals(oldReconciliation.getPeriodStart(), updateReqVO.getPeriodStart())
                || !Objects.equals(oldReconciliation.getPeriodEnd(), updateReqVO.getPeriodEnd());
        ErpFinReconciliationDO updateObj = new ErpFinReconciliationDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setContractId(updateReqVO.getContractId());
        updateObj.setCustomerId(resolveCustomerId(contract));
        updateObj.setPeriodStart(updateReqVO.getPeriodStart());
        updateObj.setPeriodEnd(updateReqVO.getPeriodEnd());
        updateObj.setRemark(updateReqVO.getRemark());
        if (scopeChanged) {
            reconciliationItemMapper.deleteByReconciliationId(updateReqVO.getId());
            updateObj.setOpeningBalance(zero());
            updateObj.setOurAmount(zero());
            updateObj.setTheirAmount(zero());
            updateObj.setDifferenceAmount(zero());
            updateObj.setClosingBalance(zero());
        }
        try {
            reconciliationMapper.updateById(updateObj);
        } catch (DuplicateKeyException ex) {
            // 唯一索引 (contract_id, period_start, period_end) 兜底并发期间变更
            throw exception(RECONCILIATION_PERIOD_EXISTS, updateReqVO.getContractId(),
                    periodText(updateReqVO.getPeriodStart(), updateReqVO.getPeriodEnd()));
        }
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, updateReqVO.getId(), "UPDATE",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReconciliation(Long id) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO reconciliation = reconciliationMapper.selectByIdForUpdate(id);
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        validateDraftForUpdate(reconciliation, RECONCILIATION_DELETE_FAIL_CONFIRMED);
        // 2. 逻辑删除明细与单头
        reconciliationItemMapper.deleteByReconciliationId(id);
        reconciliationMapper.deleteById(id);
    }

    @Override
    public ReconciliationRespVO getReconciliation(Long id) {
        ErpFinReconciliationDO reconciliation = reconciliationMapper.selectById(id);
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        ReconciliationRespVO respVO = buildReconciliationRespVOList(
                Collections.singletonList(reconciliation)).get(0);
        respVO.setItems(BeanUtils.toBean(reconciliationItemMapper.selectListByReconciliationId(id),
                ReconciliationItemRespVO.class));
        return respVO;
    }

    @Override
    public PageResult<ReconciliationRespVO> getReconciliationPage(ReconciliationPageReqVO pageReqVO) {
        PageResult<ErpFinReconciliationDO> pageResult = reconciliationMapper.selectPage(pageReqVO,
                new LambdaQueryWrapperX<ErpFinReconciliationDO>()
                        .likeIfPresent(ErpFinReconciliationDO::getNo, pageReqVO.getNo())
                        .eqIfPresent(ErpFinReconciliationDO::getProjectId, pageReqVO.getProjectId())
                        .eqIfPresent(ErpFinReconciliationDO::getContractId, pageReqVO.getContractId())
                        .eqIfPresent(ErpFinReconciliationDO::getCustomerId, pageReqVO.getCustomerId())
                        .eqIfPresent(ErpFinReconciliationDO::getStatus, pageReqVO.getStatus())
                        // 期间筛选按重叠查询：已有开始 <= 查询结束 且 已有结束 >= 查询开始
                        .leIfPresent(ErpFinReconciliationDO::getPeriodStart, pageReqVO.getPeriodEnd())
                        .geIfPresent(ErpFinReconciliationDO::getPeriodEnd, pageReqVO.getPeriodStart())
                        .orderByDesc(ErpFinReconciliationDO::getPeriodEnd)
                        .orderByDesc(ErpFinReconciliationDO::getId));
        return new PageResult<>(buildReconciliationRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void generateReconciliation(Long id) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO reconciliation = reconciliationMapper.selectByIdForUpdate(id);
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        validateDraftForUpdate(reconciliation, RECONCILIATION_STATUS_INVALID);
        ErpContractDO contract = contractMapper.selectById(reconciliation.getContractId());
        if (contract == null || !Objects.equals(contract.getProjectId(), reconciliation.getProjectId())) {
            throw exception(RECONCILIATION_CONTRACT_INVALID, reconciliation.getContractId());
        }
        // 2. 逻辑删除旧明细后按来源重新生成
        reconciliationItemMapper.deleteByReconciliationId(id);
        List<ErpFinReconciliationItemDO> items = new ArrayList<>();
        // 2.1 CONTRACT：合同额，仅备注不参与期末
        BigDecimal contractAmount = normalizeAmount(contract.getContractAmount());
        items.add(buildItem(id, ReconciliationBizTypeEnum.CONTRACT, contract.getId(), contract.getNo(), null,
                0, contractAmount, contractAmount, "合同额"));
        // 2.2 MEASUREMENT：已审定且 approve_time 在期间内
        for (ErpFinMeasurementDO measurement : loadApprovedMeasurements(reconciliation)) {
            BigDecimal amount = normalizeAmount(measurement.getNetAmount());
            LocalDate bizDate = measurement.getApproveTime() != null
                    ? measurement.getApproveTime().toLocalDate() : measurement.getMeasureDate();
            items.add(buildItem(id, ReconciliationBizTypeEnum.MEASUREMENT, measurement.getId(),
                    measurement.getNo(), bizDate, 1,
                    amount, amount, "本期计量 " + measurement.getNo()));
        }
        // 2.3 RECEIVABLE：非 MEASUREMENT 来源、非作废、receivable_date 在期间内
        for (ErpFinReceivableDO receivable : loadOtherReceivables(reconciliation)) {
            BigDecimal amount = normalizeAmount(receivable.getAmount());
            items.add(buildItem(id, ReconciliationBizTypeEnum.RECEIVABLE, receivable.getId(),
                    receivable.getNo(), receivable.getReceivableDate(), 1,
                    amount, amount, "本期应收 " + receivable.getNo()));
        }
        // 2.4 RECEIPT：已过账、receipt_date 在期间内（含非现金），减少应收
        for (ErpFinOwnerReceiptDO receipt : loadPostedReceipts(reconciliation)) {
            BigDecimal amount = normalizeAmount(receipt.getAmount());
            items.add(buildItem(id, ReconciliationBizTypeEnum.RECEIPT, receipt.getId(),
                    receipt.getNo(), receipt.getReceiptDate(), -1,
                    amount, amount, "本期收款 " + receipt.getNo()));
        }
        // 2.5 INVOICE P2 预留，不生成
        for (ErpFinReconciliationItemDO item : items) {
            reconciliationItemMapper.insert(item);
        }
        // 3. 重算期初与表头汇总
        BigDecimal openingBalance = calculateOpeningBalance(reconciliation);
        Summary summary = summarize(items, openingBalance);
        applySummary(reconciliation, openingBalance, summary);
        reconciliationMapper.updateById(reconciliation);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, id, "GENERATE",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReconciliationItems(ReconciliationItemUpdateReqVO reqVO) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO reconciliation = reconciliationMapper
                .selectByIdForUpdate(reqVO.getReconciliationId());
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        validateDraftForUpdate(reconciliation, RECONCILIATION_UPDATE_FAIL_CONFIRMED);
        List<ErpFinReconciliationItemDO> items = reconciliationItemMapper
                .selectListByReconciliationId(reqVO.getReconciliationId());
        Map<Long, ErpFinReconciliationItemDO> itemMap = convertMap(items,
                ErpFinReconciliationItemDO::getId);
        // 2. 逐行更新甲方金额/说明，差异自动重算
        for (ReconciliationItemUpdateReqVO.Item reqItem : reqVO.getItems()) {
            ErpFinReconciliationItemDO item = itemMap.get(reqItem.getId());
            if (item == null) {
                throw exception(RECONCILIATION_ITEM_AMOUNT_INVALID);
            }
            // theirAmount 为空时保留原甲方金额，不得按 0 覆盖
            BigDecimal theirAmount = reqItem.getTheirAmount() != null
                    ? normalizeAmount(reqItem.getTheirAmount())
                    : normalizeAmount(item.getTheirAmount());
            if (theirAmount.signum() < 0) {
                throw exception(RECONCILIATION_ITEM_AMOUNT_INVALID);
            }
            item.setTheirAmount(theirAmount);
            item.setDifferenceAmount(normalizeAmount(nullToZero(item.getOurAmount()).subtract(theirAmount)));
            if (reqItem.getDescription() != null) {
                item.setDescription(reqItem.getDescription());
            }
            reconciliationItemMapper.updateById(item);
        }
        // 3. 重算表头汇总（期初不变）
        List<ErpFinReconciliationItemDO> updatedItems = reconciliationItemMapper
                .selectListByReconciliationId(reqVO.getReconciliationId());
        Summary summary = summarize(updatedItems, normalizeAmount(reconciliation.getOpeningBalance()));
        applySummary(reconciliation, normalizeAmount(reconciliation.getOpeningBalance()), summary);
        reconciliationMapper.updateById(reconciliation);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, reconciliation.getId(), "UPDATE",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus(),
                null, "更新对账明细", null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addAdjustmentItem(ReconciliationAdjustmentItemReqVO reqVO) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO reconciliation = reconciliationMapper
                .selectByIdForUpdate(reqVO.getReconciliationId());
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        validateDraftForUpdate(reconciliation, RECONCILIATION_UPDATE_FAIL_CONFIRMED);
        // 2. 校验方向 ±1 与金额非负
        if (reqVO.getDirection() == null
                || (reqVO.getDirection() != 1 && reqVO.getDirection() != -1)) {
            throw exception(RECONCILIATION_ITEM_AMOUNT_INVALID);
        }
        if (reqVO.getOurAmount() == null || reqVO.getOurAmount().signum() < 0) {
            throw exception(RECONCILIATION_ITEM_AMOUNT_INVALID);
        }
        BigDecimal ourAmount = normalizeAmount(reqVO.getOurAmount());
        BigDecimal theirAmount = reqVO.getTheirAmount() != null
                ? normalizeAmount(reqVO.getTheirAmount()) : ourAmount;
        if (theirAmount.signum() < 0) {
            throw exception(RECONCILIATION_ITEM_AMOUNT_INVALID);
        }
        // 3. 插入调整行（biz_id 为空，可多条）
        ErpFinReconciliationItemDO item = buildItem(reconciliation.getId(),
                ReconciliationBizTypeEnum.ADJUSTMENT, null, null,
                reqVO.getBizDate() != null ? reqVO.getBizDate() : LocalDate.now(),
                reqVO.getDirection(), ourAmount, theirAmount,
                StringUtils.hasText(reqVO.getDescription()) ? reqVO.getDescription() : "调整");
        item.setRemark(reqVO.getRemark());
        reconciliationItemMapper.insert(item);
        // 4. 重算表头汇总
        List<ErpFinReconciliationItemDO> items = reconciliationItemMapper
                .selectListByReconciliationId(reconciliation.getId());
        Summary summary = summarize(items, normalizeAmount(reconciliation.getOpeningBalance()));
        applySummary(reconciliation, normalizeAmount(reconciliation.getOpeningBalance()), summary);
        reconciliationMapper.updateById(reconciliation);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, reconciliation.getId(), "UPDATE",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus(),
                null, "新增调整行", null);
        return item.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReconciliation(Long id, String comment) {
        // 1. 加锁并校验草稿
        ErpFinReconciliationDO reconciliation = reconciliationMapper.selectByIdForUpdate(id);
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        if (!Objects.equals(reconciliation.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus())) {
            throw exception(RECONCILIATION_CONFIRM_FAIL_STATUS, id);
        }
        // 2. 重算期初/表头，明细不能为空
        List<ErpFinReconciliationItemDO> items = reconciliationItemMapper
                .selectListByReconciliationId(id);
        if (CollUtil.isEmpty(items)) {
            throw exception(RECONCILIATION_ITEM_EMPTY);
        }
        BigDecimal openingBalance = calculateOpeningBalance(reconciliation);
        Summary summary = summarize(items, openingBalance);
        applySummary(reconciliation, openingBalance, summary);
        // 3. 差异非 0 必须有备注（确认意见可覆盖备注）
        if (StringUtils.hasText(comment)) {
            reconciliation.setRemark(comment);
        }
        if (summary.difference().signum() != 0 && !StringUtils.hasText(reconciliation.getRemark())) {
            // 096 段未单独定义「差异说明必填」，复用余额不一致错误码
            throw exception(RECONCILIATION_BALANCE_MISMATCH);
        }
        // 4. 锁定：置已确认并记录确认人与时间
        reconciliation.setStatus(ReconciliationStatusEnum.CONFIRMED.getStatus());
        reconciliation.setConfirmTime(LocalDateTime.now());
        reconciliation.setConfirmedBy(SecurityFrameworkUtils.getLoginUserId());
        reconciliationMapper.updateById(reconciliation);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, id, "CONFIRM",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.CONFIRMED.getStatus(),
                reconciliation.getConfirmedBy(), comment, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidReconciliation(Long id) {
        // 1. 加锁并校验未确认、未作废（仅草稿可作废）
        ErpFinReconciliationDO reconciliation = reconciliationMapper.selectByIdForUpdate(id);
        if (reconciliation == null) {
            throw exception(RECONCILIATION_NOT_EXISTS);
        }
        if (Objects.equals(reconciliation.getStatus(), ReconciliationStatusEnum.CONFIRMED.getStatus())) {
            throw exception(RECONCILIATION_VOID_FAIL_CONFIRMED, id);
        }
        if (!Objects.equals(reconciliation.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus())) {
            throw exception(RECONCILIATION_STATUS_INVALID, reconciliation.getStatus());
        }
        // 2. 置作废并记录事件
        reconciliation.setStatus(ReconciliationStatusEnum.VOID.getStatus());
        reconciliationMapper.updateById(reconciliation);
        documentEventService.record(DocumentBizTypeConstants.RECONCILIATION, id, "VOID",
                ReconciliationStatusEnum.DRAFT.getStatus(), ReconciliationStatusEnum.VOID.getStatus(),
                null, null, null);
    }

    // ========== 明细生成与汇总 ==========

    private List<ErpFinMeasurementDO> loadApprovedMeasurements(ErpFinReconciliationDO reconciliation) {
        return measurementMapper.selectList(new LambdaQueryWrapperX<ErpFinMeasurementDO>()
                .eq(ErpFinMeasurementDO::getContractId, reconciliation.getContractId())
                .eq(ErpFinMeasurementDO::getStatus, MeasurementStatusEnum.APPROVED.getStatus())
                .ge(ErpFinMeasurementDO::getApproveTime, startOfDay(reconciliation.getPeriodStart()))
                .lt(ErpFinMeasurementDO::getApproveTime, startOfDay(reconciliation.getPeriodEnd().plusDays(1)))
                .orderByAsc(ErpFinMeasurementDO::getApproveTime)
                .orderByAsc(ErpFinMeasurementDO::getId));
    }

    private List<ErpFinReceivableDO> loadOtherReceivables(ErpFinReconciliationDO reconciliation) {
        return receivableMapper.selectList(new LambdaQueryWrapperX<ErpFinReceivableDO>()
                .eq(ErpFinReceivableDO::getContractId, reconciliation.getContractId())
                .ne(ErpFinReceivableDO::getSourceType, ReceivableSourceTypeEnum.MEASUREMENT.getSourceType())
                .ne(ErpFinReceivableDO::getStatus, ReceivableStatusEnum.VOID.getStatus())
                .between(ErpFinReceivableDO::getReceivableDate,
                        reconciliation.getPeriodStart(), reconciliation.getPeriodEnd())
                .orderByAsc(ErpFinReceivableDO::getReceivableDate)
                .orderByAsc(ErpFinReceivableDO::getId));
    }

    private List<ErpFinOwnerReceiptDO> loadPostedReceipts(ErpFinReconciliationDO reconciliation) {
        return ownerReceiptMapper.selectList(new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                .eq(ErpFinOwnerReceiptDO::getContractId, reconciliation.getContractId())
                .eq(ErpFinOwnerReceiptDO::getStatus, RECEIPT_STATUS_POSTED)
                .between(ErpFinOwnerReceiptDO::getReceiptDate,
                        reconciliation.getPeriodStart(), reconciliation.getPeriodEnd())
                .orderByAsc(ErpFinOwnerReceiptDO::getReceiptDate)
                .orderByAsc(ErpFinOwnerReceiptDO::getId));
    }

    /**
     * 期初（往来净额口径）= 期前应收合计 - 期前已过账收款合计；允许为负
     */
    private BigDecimal calculateOpeningBalance(ErpFinReconciliationDO reconciliation) {
        List<ErpFinReceivableDO> priorReceivables = receivableMapper.selectList(
                new LambdaQueryWrapperX<ErpFinReceivableDO>()
                        .eq(ErpFinReceivableDO::getContractId, reconciliation.getContractId())
                        .ne(ErpFinReceivableDO::getStatus, ReceivableStatusEnum.VOID.getStatus())
                        .lt(ErpFinReceivableDO::getReceivableDate, reconciliation.getPeriodStart()));
        List<ErpFinOwnerReceiptDO> priorReceipts = ownerReceiptMapper.selectList(
                new LambdaQueryWrapperX<ErpFinOwnerReceiptDO>()
                        .eq(ErpFinOwnerReceiptDO::getContractId, reconciliation.getContractId())
                        .eq(ErpFinOwnerReceiptDO::getStatus, RECEIPT_STATUS_POSTED)
                        .lt(ErpFinOwnerReceiptDO::getReceiptDate, reconciliation.getPeriodStart()));
        BigDecimal receivableTotal = priorReceivables.stream()
                .map(item -> normalizeAmount(item.getAmount()))
                .reduce(zero(), BigDecimal::add);
        BigDecimal receiptTotal = priorReceipts.stream()
                .map(item -> normalizeAmount(item.getAmount()))
                .reduce(zero(), BigDecimal::add);
        return normalizeAmount(receivableTotal.subtract(receiptTotal));
    }

    private static Summary summarize(List<ErpFinReconciliationItemDO> items, BigDecimal openingBalance) {
        BigDecimal ourAmount = zero();
        BigDecimal theirAmount = zero();
        for (ErpFinReconciliationItemDO item : items) {
            // direction=0 的合同备注行不参与期末
            int direction = item.getDirection() != null ? item.getDirection() : 1;
            ourAmount = ourAmount.add(normalizeAmount(item.getOurAmount())
                    .multiply(BigDecimal.valueOf(direction)));
            theirAmount = theirAmount.add(normalizeAmount(item.getTheirAmount())
                    .multiply(BigDecimal.valueOf(direction)));
        }
        ourAmount = normalizeAmount(ourAmount);
        theirAmount = normalizeAmount(theirAmount);
        BigDecimal differenceAmount = normalizeAmount(ourAmount.subtract(theirAmount));
        BigDecimal closingBalance = normalizeAmount(nullToZero(openingBalance).add(ourAmount));
        return new Summary(ourAmount, theirAmount, differenceAmount, closingBalance);
    }

    private static void applySummary(ErpFinReconciliationDO reconciliation, BigDecimal openingBalance,
                                     Summary summary) {
        reconciliation.setOpeningBalance(normalizeAmount(openingBalance));
        reconciliation.setOurAmount(summary.ourAmount());
        reconciliation.setTheirAmount(summary.theirAmount());
        reconciliation.setDifferenceAmount(summary.difference());
        reconciliation.setClosingBalance(summary.closing());
    }

    private static ErpFinReconciliationItemDO buildItem(Long reconciliationId,
                                                              ReconciliationBizTypeEnum bizType,
                                                              Long bizId, String bizNo, LocalDate bizDate,
                                                              Integer direction, BigDecimal ourAmount,
                                                              BigDecimal theirAmount, String description) {
        BigDecimal normalizedOur = normalizeAmount(ourAmount);
        BigDecimal normalizedTheir = normalizeAmount(theirAmount);
        return ErpFinReconciliationItemDO.builder()
                .reconciliationId(reconciliationId)
                .bizType(bizType.getBizType())
                .bizId(bizId)
                .bizNo(bizNo)
                .bizDate(bizDate)
                .direction(direction)
                .ourAmount(normalizedOur)
                .theirAmount(normalizedTheir)
                .differenceAmount(normalizeAmount(normalizedOur.subtract(normalizedTheir)))
                .description(description)
                .build();
    }

    // ========== 校验与转换 ==========

    private static void validatePeriod(LocalDate periodStart, LocalDate periodEnd) {
        if (periodStart == null || periodEnd == null || periodStart.isAfter(periodEnd)) {
            throw exception(RECONCILIATION_PERIOD_INVALID);
        }
    }

    private ErpContractDO validateContract(Long projectId, Long contractId) {
        projectService.validateProjectExists(projectId);
        // 锁合同行，串行化同合同的期间唯一/重叠校验，避免并发创建重叠对账单
        ErpContractDO contract = contractMapper.selectByIdForUpdate(contractId);
        if (contract == null || !Objects.equals(contract.getProjectId(), projectId)) {
            throw exception(RECONCILIATION_CONTRACT_INVALID, contractId);
        }
        return contract;
    }

    private void validatePeriodAvailable(Long contractId, LocalDate periodStart, LocalDate periodEnd,
                                         Long excludeId) {
        ErpFinReconciliationDO exact = reconciliationMapper
                .selectByContractAndPeriod(contractId, periodStart, periodEnd);
        if (exact != null && !Objects.equals(exact.getId(), excludeId)) {
            throw exception(RECONCILIATION_PERIOD_EXISTS, contractId, periodText(periodStart, periodEnd));
        }
        List<ErpFinReconciliationDO> overlapping = reconciliationMapper
                .selectListOverlapping(contractId, periodStart, periodEnd, excludeId);
        if (CollUtil.isNotEmpty(overlapping)) {
            throw exception(RECONCILIATION_PERIOD_OVERLAP, contractId, periodText(periodStart, periodEnd));
        }
    }

    private static void validateDraftForUpdate(ErpFinReconciliationDO reconciliation,
                                               ErrorCode confirmedErrorCode) {
        if (Objects.equals(reconciliation.getStatus(), ReconciliationStatusEnum.CONFIRMED.getStatus())) {
            throw exception(confirmedErrorCode, reconciliation.getId());
        }
        if (!Objects.equals(reconciliation.getStatus(), ReconciliationStatusEnum.DRAFT.getStatus())) {
            throw exception(RECONCILIATION_STATUS_INVALID, reconciliation.getStatus());
        }
    }

    private static Long resolveCustomerId(ErpContractDO contract) {
        if (contract != null && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())) {
            return contract.getPartyId();
        }
        return null;
    }

    private static String periodText(LocalDate periodStart, LocalDate periodEnd) {
        return periodStart + "~" + periodEnd;
    }

    private static LocalDateTime startOfDay(LocalDate date) {
        return date.atStartOfDay();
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

    /**
     * 将对账单 DO 列表转换为 VO，并批量填充项目、合同、客户名称
     */
    private List<ReconciliationRespVO> buildReconciliationRespVOList(
            List<ErpFinReconciliationDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinReconciliationDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinReconciliationDO::getContractId)),
                ErpContractDO::getId);
        Set<Long> customerIds = new HashSet<>(convertSet(list, ErpFinReconciliationDO::getCustomerId));
        customerIds.remove(null);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        return BeanUtils.toBean(list, ReconciliationRespVO.class, vo -> {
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
    }

    private record Summary(BigDecimal ourAmount, BigDecimal theirAmount,
                           BigDecimal difference, BigDecimal closing) {
    }

}
