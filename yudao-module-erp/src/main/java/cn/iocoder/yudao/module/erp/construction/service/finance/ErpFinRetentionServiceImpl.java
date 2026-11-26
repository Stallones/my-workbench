package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleasePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionQuickReleaseReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionAdjustmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionRateDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionReleaseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionAdjustmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionRateMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionReleaseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionAdjustmentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionDocStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionReleaseTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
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
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 质保金 Service 实现类
 *
 * P2a：台账与当月比率；P2b：释放（审批生成 RETAINAGE 应收）、调整（有符号多退少补）、竣工结算。
 * 锁顺序：释放单 -> 下游应收 -> 台账；调整单 -> 台账；结算直接锁台账。
 */
@Service
@Validated
public class ErpFinRetentionServiceImpl implements ErpFinRetentionService {

    private static final int AMOUNT_SCALE = 6;
    private static final int RATE_SCALE = 6;
    private static final Integer RATE_STATUS_ENABLED = 0;
    private static final Integer RATE_STATUS_DISABLED = 20;

    @Resource
    private ErpFinRetentionMapper retentionMapper;
    @Resource
    private ErpFinRetentionRateMapper retentionRateMapper;
    @Resource
    private ErpFinRetentionReleaseMapper retentionReleaseMapper;
    @Resource
    private ErpFinRetentionAdjustmentMapper retentionAdjustmentMapper;
    @Resource
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpFinReceivableService receivableService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public PageResult<RetentionRespVO> getRetentionPage(RetentionPageReqVO pageReqVO) {
        PageResult<ErpFinRetentionDO> pageResult = retentionMapper.selectPage(pageReqVO);
        return new PageResult<>(buildRetentionRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public RetentionRespVO getRetention(Long id, Long contractId) {
        ErpFinRetentionDO retention;
        if (id != null) {
            retention = retentionMapper.selectById(id);
        } else if (contractId != null) {
            retention = retentionMapper.selectByContractIdAndType(contractId,
                    RetentionTypeEnum.QUALITY.getRetentionType());
        } else {
            throw exception(RETENTION_NOT_EXISTS);
        }
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        return buildRetentionRespVOList(Collections.singletonList(retention)).get(0);
    }

    @Override
    public PageResult<RetentionRateRespVO> getRetentionRatePage(RetentionRatePageReqVO pageReqVO) {
        PageResult<ErpFinRetentionRateDO> pageResult = retentionRateMapper.selectPage(pageReqVO);
        return new PageResult<>(BeanUtils.toBean(pageResult.getList(), RetentionRateRespVO.class),
                pageResult.getTotal());
    }

    @Override
    public RetentionRateRespVO getRetentionRate(String periodYm) {
        ErpFinRetentionRateDO rate = retentionRateMapper.selectByPeriod(periodYm);
        return rate != null ? BeanUtils.toBean(rate, RetentionRateRespVO.class) : null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveRetentionRate(RetentionRateSaveReqVO saveReqVO) {
        // 1. 校验期间、比率、状态
        validatePeriodYm(saveReqVO.getPeriodYm());
        if (saveReqVO.getRate() == null) {
            throw exception(RETENTION_RATE_INVALID);
        }
        BigDecimal rate = normalizeRate(saveReqVO.getRate());
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw exception(RETENTION_RATE_INVALID);
        }
        if (saveReqVO.getStatus() != null
                && !RATE_STATUS_ENABLED.equals(saveReqVO.getStatus())
                && !RATE_STATUS_DISABLED.equals(saveReqVO.getStatus())) {
            throw exception(RETENTION_RATE_INVALID);
        }
        // 2. 期间级事务咨询锁：并发 upsert 串行化，后到请求待前者提交后重读走更新分支
        retentionRateMapper.lockPeriod(saveReqVO.getPeriodYm());
        // 3. 按期间 upsert（同一期间只保留一行）
        ErpFinRetentionRateDO existing = retentionRateMapper.selectByPeriodForUpdate(saveReqVO.getPeriodYm());
        if (existing != null) {
            existing.setRate(rate);
            existing.setStatus(saveReqVO.getStatus() != null ? saveReqVO.getStatus() : existing.getStatus());
            existing.setRemark(saveReqVO.getRemark());
            retentionRateMapper.updateById(existing);
            return existing.getId();
        }
        ErpFinRetentionRateDO rateDO = ErpFinRetentionRateDO.builder()
                .periodYm(saveReqVO.getPeriodYm())
                .rate(rate)
                .status(saveReqVO.getStatus() != null ? saveReqVO.getStatus() : RATE_STATUS_ENABLED)
                .remark(saveReqVO.getRemark())
                .build();
        try {
            retentionRateMapper.insert(rateDO);
        } catch (DuplicateKeyException ex) {
            // 已有咨询锁仍冲突说明存在异常并发路径，直接抛业务异常（事务已中止，不可再查询）
            throw exception(RETENTION_RATE_EXISTS, saveReqVO.getPeriodYm());
        }
        return rateDO.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRetentionRate(Long id) {
        ErpFinRetentionRateDO rate = retentionRateMapper.selectById(id);
        if (rate == null) {
            throw exception(RETENTION_RATE_NOT_EXISTS);
        }
        retentionRateMapper.deleteById(id);
    }

    // ========== P2b：质保金释放 ==========

    @Override
    public PageResult<RetentionReleaseRespVO> getRetentionReleasePage(RetentionReleasePageReqVO pageReqVO) {
        PageResult<ErpFinRetentionReleaseDO> pageResult = retentionReleaseMapper.selectPage(pageReqVO);
        return new PageResult<>(buildReleaseRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public RetentionReleaseRespVO getRetentionRelease(Long id) {
        ErpFinRetentionReleaseDO release = retentionReleaseMapper.selectById(id);
        if (release == null) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        validateReleaseOwnership(release);
        return buildReleaseRespVOList(Collections.singletonList(release)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createRetentionRelease(RetentionReleaseSaveReqVO createReqVO) {
        // 1. 台账必须存在且已竣工结算（先结算后释放），项目/合同与余额以台账为准
        ErpFinRetentionDO retention = validateRetentionExists(createReqVO.getRetentionId());
        validateRetentionSettled(retention);
        validateNoPendingSettlementAdjustment(retention);
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        validateReleaseFields(createReqVO.getReleaseType(), amount, retention);
        // 2. 插入草稿，单号后端生成
        ErpFinRetentionReleaseDO release = ErpFinRetentionReleaseDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX))
                .retentionId(retention.getId())
                .projectId(retention.getProjectId())
                .contractId(retention.getContractId())
                .releaseDate(createReqVO.getReleaseDate())
                .releaseType(createReqVO.getReleaseType())
                .amount(amount)
                .status(RetentionDocStatusEnum.DRAFT.getStatus())
                .remark(createReqVO.getRemark())
                .build();
        retentionReleaseMapper.insert(release);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(), "CREATE",
                null, release.getStatus(), null, null, null);
        return release.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRetentionRelease(RetentionReleaseSaveReqVO updateReqVO) {
        // 1. 加锁，仅草稿可改
        ErpFinRetentionReleaseDO release = retentionReleaseMapper.selectByIdForUpdate(updateReqVO.getId());
        if (release == null) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        if (!Objects.equals(release.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_RELEASE_STATUS_INVALID, updateReqVO.getId());
        }
        // 2. 重新校验台账（必须已结算）与金额
        ErpFinRetentionDO retention = validateRetentionExists(updateReqVO.getRetentionId());
        validateRetentionSettled(retention);
        validateNoPendingSettlementAdjustment(retention);
        BigDecimal amount = normalizeAmount(updateReqVO.getAmount());
        validateReleaseFields(updateReqVO.getReleaseType(), amount, retention);
        // 3. 更新业务字段，编号/状态/应收关联保持不变
        release.setRetentionId(retention.getId());
        release.setProjectId(retention.getProjectId());
        release.setContractId(retention.getContractId());
        release.setReleaseDate(updateReqVO.getReleaseDate());
        release.setReleaseType(updateReqVO.getReleaseType());
        release.setAmount(amount);
        release.setRemark(updateReqVO.getRemark());
        retentionReleaseMapper.updateById(release);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(), "UPDATE",
                RetentionDocStatusEnum.DRAFT.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRetentionRelease(Long id) {
        ErpFinRetentionReleaseDO release = retentionReleaseMapper.selectByIdForUpdate(id);
        if (release == null) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        if (!Objects.equals(release.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_RELEASE_STATUS_INVALID, id);
        }
        retentionReleaseMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveRetentionRelease(Long id) {
        // 1. 加锁释放单，必须为草稿；重复审批返回已生成应收
        ErpFinRetentionReleaseDO release = retentionReleaseMapper.selectByIdForUpdate(id);
        if (release == null) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        if (!Objects.equals(release.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            if (Objects.equals(release.getStatus(), RetentionDocStatusEnum.APPROVED.getStatus())) {
                throw exception(RETENTION_RELEASE_RECEIVABLE_EXISTS, id);
            }
            throw exception(RETENTION_RELEASE_STATUS_INVALID, id);
        }
        if (release.getReceivableId() != null) {
            throw exception(RETENTION_RELEASE_RECEIVABLE_EXISTS, id);
        }
        // 2. 锁台账并复核结算状态与余额（草稿创建后台账可能已被回退/改变）
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(release.getRetentionId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        validateRetentionSettled(retention);
        validateNoPendingSettlementAdjustment(retention);
        BigDecimal amount = normalizeAmount(release.getAmount());
        validateReleaseFields(release.getReleaseType(), amount, retention);
        // 3. 生成 RETAINAGE 应收：到期日按合同账期，不关联付款计划
        LocalDate dueDate = receivableService.calculateDueDate(release.getReleaseDate(), retention.getContractId());
        ErpFinReceivableDO receivable;
        try {
            receivable = receivableService.createAutoReceivable(ReceivableSourceTypeEnum.RETAINAGE,
                    release.getId(), release.getNo(), retention.getProjectId(), retention.getContractId(),
                    release.getReleaseDate(), amount, null, dueDate, DueDateSourceEnum.TERMS,
                    "质保金释放 " + release.getNo());
        } catch (ServiceException ex) {
            // 并发重复审批由来源唯一索引兜底，统一转为 094_015
            if (Objects.equals(ex.getCode(), RECEIVABLE_SOURCE_EXISTS.getCode())) {
                throw exception(RETENTION_RELEASE_RECEIVABLE_EXISTS, id);
            }
            throw ex;
        }
        // 4. 累计已释放并重算余额；余额清零且已释放时置已释放完毕
        BigDecimal releasedAmount = normalizeAmount(nullToZero(retention.getReleasedAmount()).add(amount));
        retention.setReleasedAmount(releasedAmount);
        recalculateBalance(retention);
        if (retention.getBalanceAmount().signum() == 0 && releasedAmount.signum() > 0) {
            retention.setStatus(RetentionStatusEnum.RELEASED.getStatus());
        }
        retentionMapper.updateById(retention);
        // 5. 回写释放单
        release.setReceivableId(receivable.getId());
        release.setStatus(RetentionDocStatusEnum.APPROVED.getStatus());
        release.setApproveTime(LocalDateTime.now());
        release.setApprovedBy(SecurityFrameworkUtils.getLoginUserId());
        retentionReleaseMapper.updateById(release);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(), "APPROVE",
                RetentionDocStatusEnum.DRAFT.getStatus(), RetentionDocStatusEnum.APPROVED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnRetentionRelease(Long id) {
        reverseApprovedRetentionRelease(id, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidRetentionRelease(Long id) {
        reverseApprovedRetentionRelease(id, false);
    }

    private void reverseApprovedRetentionRelease(Long id, boolean returnToDraft) {
        // 1. 加锁释放单，仅已审批可退回/作废
        ErpFinRetentionReleaseDO release = retentionReleaseMapper.selectByIdForUpdate(id);
        if (release == null) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        if (!Objects.equals(release.getStatus(), RetentionDocStatusEnum.APPROVED.getStatus())) {
            throw exception(RETENTION_RELEASE_STATUS_INVALID, id);
        }
        // 2. 下游应收必须未收款且无有效分配，再按来源回滚/删除
        ErpFinReceivableDO receivable = receivableService.getReceivableBySource(
                ReceivableSourceTypeEnum.RETAINAGE.getSourceType(), id);
        if (receivable != null
                && !Objects.equals(receivable.getStatus(), ReceivableStatusEnum.VOID.getStatus())) {
            if (normalizeAmount(receivable.getReceivedAmount()).signum() > 0
                    || receiptAllocationMapper.selectCountActiveByReceivableId(receivable.getId()) > 0) {
                throw exception(RETENTION_RELEASE_VOID_FAIL_RECEIVED, id);
            }
            try {
                receivableService.voidAutoReceivableBySource(
                        ReceivableSourceTypeEnum.RETAINAGE.getSourceType(), id);
            } catch (ServiceException ex) {
                // 并发收款竞态时把 092_006 统一转成 094_009
                if (Objects.equals(ex.getCode(), RECEIVABLE_VOID_FAIL_RECEIVED.getCode())) {
                    throw exception(RETENTION_RELEASE_VOID_FAIL_RECEIVED, id);
                }
                throw ex;
            }
        }
        // 3. 反减已释放并重算余额
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(release.getRetentionId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        BigDecimal releasedAmount = normalizeAmount(nullToZero(retention.getReleasedAmount())
                .subtract(normalizeAmount(release.getAmount())));
        if (releasedAmount.signum() < 0) {
            throw exception(RETENTION_BALANCE_NEGATIVE);
        }
        retention.setReleasedAmount(releasedAmount);
        recalculateBalance(retention);
        // 4. 恢复台账状态：有余额按是否已结算回 10/0；无余额且仍有释放记录回 20
        applyRetentionStatus(retention);
        retentionMapper.updateById(retention);
        // 5. 释放单回退草稿或置作废并记录事件
        if (returnToDraft) {
            retentionReleaseMapper.update(null, new LambdaUpdateWrapper<ErpFinRetentionReleaseDO>()
                    .eq(ErpFinRetentionReleaseDO::getId, release.getId())
                    .eq(ErpFinRetentionReleaseDO::getStatus, RetentionDocStatusEnum.APPROVED.getStatus())
                    .set(ErpFinRetentionReleaseDO::getStatus, RetentionDocStatusEnum.DRAFT.getStatus())
                    .set(ErpFinRetentionReleaseDO::getReceivableId, null)
                    .set(ErpFinRetentionReleaseDO::getApproveTime, null)
                    .set(ErpFinRetentionReleaseDO::getApprovedBy, null));
            documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(), "RETURN",
                    RetentionDocStatusEnum.APPROVED.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus(),
                    null, null, null);
        } else {
            release.setStatus(RetentionDocStatusEnum.VOID.getStatus());
            retentionReleaseMapper.updateById(release);
            documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(), "VOID",
                    RetentionDocStatusEnum.APPROVED.getStatus(), RetentionDocStatusEnum.VOID.getStatus(),
                    null, null, null);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long quickReleaseRetention(RetentionQuickReleaseReqVO reqVO) {
        // 1. 锁台账：必须已结算且有可释放余额
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(reqVO.getRetentionId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        validateRetentionSettled(retention);
        validateNoPendingSettlementAdjustment(retention);
        BigDecimal balance = normalizeAmount(retention.getBalanceAmount());
        if (balance.signum() <= 0) {
            throw exception(RETENTION_RELEASE_AMOUNT_INVALID);
        }
        // 2. 金额为空释放全部余额，否则校验 0 < 金额 <= 余额
        BigDecimal amount = reqVO.getAmount() != null
                ? normalizeAmount(reqVO.getAmount()) : balance;
        if (amount.signum() <= 0) {
            throw exception(RETENTION_RELEASE_AMOUNT_INVALID);
        }
        if (amount.compareTo(balance) > 0) {
            throw exception(RETENTION_RELEASE_EXCEED_BALANCE, amount, balance);
        }
        String releaseType = amount.compareTo(balance) == 0
                ? RetentionReleaseTypeEnum.FULL.getReleaseType()
                : RetentionReleaseTypeEnum.PARTIAL.getReleaseType();
        // 3. 直接插入已审批释放单，不经过草稿
        ErpFinRetentionReleaseDO release = ErpFinRetentionReleaseDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX))
                .retentionId(retention.getId())
                .projectId(retention.getProjectId())
                .contractId(retention.getContractId())
                .releaseDate(reqVO.getReleaseDate())
                .releaseType(releaseType)
                .amount(amount)
                .status(RetentionDocStatusEnum.APPROVED.getStatus())
                .approveTime(LocalDateTime.now())
                .approvedBy(SecurityFrameworkUtils.getLoginUserId())
                .remark(reqVO.getRemark())
                .build();
        retentionReleaseMapper.insert(release);
        // 4. 生成 RETAINAGE 应收，来源为本次释放单
        LocalDate dueDate = receivableService.calculateDueDate(
                release.getReleaseDate(), retention.getContractId());
        ErpFinReceivableDO receivable;
        try {
            receivable = receivableService.createAutoReceivable(ReceivableSourceTypeEnum.RETAINAGE,
                    release.getId(), release.getNo(), retention.getProjectId(), retention.getContractId(),
                    release.getReleaseDate(), amount, null, dueDate, DueDateSourceEnum.TERMS,
                    "质保金释放 " + release.getNo());
        } catch (ServiceException ex) {
            if (Objects.equals(ex.getCode(), RECEIVABLE_SOURCE_EXISTS.getCode())) {
                throw exception(RETENTION_RELEASE_RECEIVABLE_EXISTS, release.getId());
            }
            throw ex;
        }
        // 5. 累计已释放、重算余额并同步状态
        release.setReceivableId(receivable.getId());
        retentionReleaseMapper.updateById(release);
        BigDecimal releasedAmount = normalizeAmount(
                nullToZero(retention.getReleasedAmount()).add(amount));
        retention.setReleasedAmount(releasedAmount);
        recalculateBalance(retention);
        if (retention.getBalanceAmount().signum() == 0) {
            retention.setStatus(RetentionStatusEnum.RELEASED.getStatus());
        } else {
            retention.setStatus(RetentionStatusEnum.SETTLED.getStatus());
        }
        retentionMapper.updateById(retention);
        // 6. 记录快速释放事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_RELEASE, release.getId(),
                "QUICK_RELEASE", null, RetentionDocStatusEnum.APPROVED.getStatus(),
                null, reqVO.getRemark(), null);
        return release.getId();
    }

    // ========== P2b：质保金调整 ==========

    @Override
    public PageResult<RetentionAdjustmentRespVO> getRetentionAdjustmentPage(RetentionAdjustmentPageReqVO pageReqVO) {
        PageResult<ErpFinRetentionAdjustmentDO> pageResult = retentionAdjustmentMapper.selectPage(pageReqVO);
        return new PageResult<>(buildAdjustmentRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public RetentionAdjustmentRespVO getRetentionAdjustment(Long id) {
        ErpFinRetentionAdjustmentDO adjustment = retentionAdjustmentMapper.selectById(id);
        if (adjustment == null) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        validateAdjustmentOwnership(adjustment);
        return buildAdjustmentRespVOList(Collections.singletonList(adjustment)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createRetentionAdjustment(RetentionAdjustmentSaveReqVO createReqVO) {
        // 1. 手工创建只允许 MANUAL；SETTLEMENT 仅竣工结算生成
        validateManualAdjustmentType(createReqVO.getAdjustmentType());
        BigDecimal amount = normalizeAmount(createReqVO.getAmount());
        validateAdjustmentFields(amount, createReqVO.getReason());
        // 2. 台账必须存在，项目/合同取台账
        ErpFinRetentionDO retention = validateRetentionExists(createReqVO.getRetentionId());
        // 3. 插入草稿，单号后端生成
        ErpFinRetentionAdjustmentDO adjustment = ErpFinRetentionAdjustmentDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_ADJUSTMENT_NO_PREFIX))
                .retentionId(retention.getId())
                .projectId(retention.getProjectId())
                .contractId(retention.getContractId())
                .adjustmentType(RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType())
                .adjustmentDate(createReqVO.getAdjustmentDate())
                .amount(amount)
                .reason(createReqVO.getReason())
                .status(RetentionDocStatusEnum.DRAFT.getStatus())
                .remark(createReqVO.getRemark())
                .build();
        retentionAdjustmentMapper.insert(adjustment);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_ADJUSTMENT, adjustment.getId(), "CREATE",
                null, adjustment.getStatus(), null, null, null);
        return adjustment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRetentionAdjustment(RetentionAdjustmentSaveReqVO updateReqVO) {
        // 1. 加锁；竣工结算生成的调整单锁定，仅草稿的 MANUAL 可改
        ErpFinRetentionAdjustmentDO adjustment = retentionAdjustmentMapper
                .selectByIdForUpdate(updateReqVO.getId());
        if (adjustment == null) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        validateAdjustmentMutable(adjustment);
        if (!Objects.equals(adjustment.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_ADJUSTMENT_STATUS_INVALID, updateReqVO.getId());
        }
        // 2. 调整类型不可变更（SETTLEMENT 只能由竣工结算生成）
        if (!RetentionAdjustmentTypeEnum.isValid(updateReqVO.getAdjustmentType())
                || !Objects.equals(adjustment.getAdjustmentType(), updateReqVO.getAdjustmentType())) {
            throw exception(RETENTION_ADJUSTMENT_TYPE_INVALID, updateReqVO.getAdjustmentType());
        }
        BigDecimal amount = normalizeAmount(updateReqVO.getAmount());
        validateAdjustmentFields(amount, updateReqVO.getReason());
        // 3. 台账必须存在，项目/合同取台账
        ErpFinRetentionDO retention = validateRetentionExists(updateReqVO.getRetentionId());
        adjustment.setRetentionId(retention.getId());
        adjustment.setProjectId(retention.getProjectId());
        adjustment.setContractId(retention.getContractId());
        adjustment.setAdjustmentDate(updateReqVO.getAdjustmentDate());
        adjustment.setAmount(amount);
        adjustment.setReason(updateReqVO.getReason());
        adjustment.setRemark(updateReqVO.getRemark());
        retentionAdjustmentMapper.updateById(adjustment);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_ADJUSTMENT, adjustment.getId(), "UPDATE",
                RetentionDocStatusEnum.DRAFT.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRetentionAdjustment(Long id) {
        ErpFinRetentionAdjustmentDO adjustment = retentionAdjustmentMapper.selectByIdForUpdate(id);
        if (adjustment == null) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        validateAdjustmentMutable(adjustment);
        if (!Objects.equals(adjustment.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_ADJUSTMENT_STATUS_INVALID, id);
        }
        retentionAdjustmentMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveRetentionAdjustment(Long id) {
        // 1. 加锁调整单，仅草稿可审批
        ErpFinRetentionAdjustmentDO adjustment = retentionAdjustmentMapper.selectByIdForUpdate(id);
        if (adjustment == null) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        if (!Objects.equals(adjustment.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_ADJUSTMENT_STATUS_INVALID, id);
        }
        // 2. 锁台账，累计有符号调整并重算余额，余额不得为负
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(adjustment.getRetentionId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        retention.setAdjustedAmount(normalizeAmount(nullToZero(retention.getAdjustedAmount())
                .add(normalizeAmount(adjustment.getAmount()))));
        recalculateBalance(retention);
        // 余额变化后同步状态：已释放完毕的台账被正数调整恢复余额时应回已结算，
        // 否则账龄质保金只统计 0/10 会漏计
        applyRetentionStatus(retention);
        retentionMapper.updateById(retention);
        // 3. 回写调整单
        adjustment.setStatus(RetentionDocStatusEnum.APPROVED.getStatus());
        adjustment.setApproveTime(LocalDateTime.now());
        adjustment.setApprovedBy(SecurityFrameworkUtils.getLoginUserId());
        retentionAdjustmentMapper.updateById(adjustment);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.RETENTION_ADJUSTMENT, adjustment.getId(), "APPROVE",
                RetentionDocStatusEnum.DRAFT.getStatus(), RetentionDocStatusEnum.APPROVED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidRetentionAdjustment(Long id) {
        // 1. 加锁调整单；竣工结算生成的调整单锁定；已审批不可作废，仅草稿可作废
        ErpFinRetentionAdjustmentDO adjustment = retentionAdjustmentMapper.selectByIdForUpdate(id);
        if (adjustment == null) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        validateAdjustmentMutable(adjustment);
        if (Objects.equals(adjustment.getStatus(), RetentionDocStatusEnum.APPROVED.getStatus())) {
            throw exception(RETENTION_ADJUSTMENT_APPROVED_NOT_VOIDABLE);
        }
        if (!Objects.equals(adjustment.getStatus(), RetentionDocStatusEnum.DRAFT.getStatus())) {
            throw exception(RETENTION_ADJUSTMENT_STATUS_INVALID, id);
        }
        // 2. 逻辑删除并记录事件（不再保留作废状态）
        retentionAdjustmentMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.RETENTION_ADJUSTMENT, adjustment.getId(), "DELETE",
                RetentionDocStatusEnum.DRAFT.getStatus(), null,
                null, null, null);
    }

    // ========== P2b：竣工结算 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long settleRetention(RetentionSettleReqVO settleReqVO) {
        // 1. 锁台账：计提中可首次结算，已结算且未释放可重算；已释放拒绝
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(settleReqVO.getRetentionId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        if (!Objects.equals(retention.getStatus(), RetentionStatusEnum.ACCRUING.getStatus())
                && !Objects.equals(retention.getStatus(), RetentionStatusEnum.SETTLED.getStatus())) {
            throw exception(RETENTION_SETTLE_FAIL_STATUS, settleReqVO.getRetentionId());
        }
        if (normalizeAmount(retention.getReleasedAmount()).signum() != 0) {
            throw exception(RETENTION_SETTLE_FAIL_RELEASED, settleReqVO.getRetentionId());
        }
        // 2. 最终结算金额 > 0；比例默认合同 retention_rate，允许覆盖但必须在 0..1
        BigDecimal finalSettlementAmount = normalizeAmount(settleReqVO.getFinalSettlementAmount());
        if (finalSettlementAmount.signum() <= 0) {
            throw exception(RETENTION_SETTLE_AMOUNT_INVALID);
        }
        BigDecimal rate = resolveSettlementRate(settleReqVO.getContractRetentionRate(), retention);
        // 3. 目标金额 = 最终结算金额 × 比例；差额直接累计到调整金额
        BigDecimal targetAmount = normalizeAmount(finalSettlementAmount.multiply(rate));
        BigDecimal currentAmount = normalizeAmount(nullToZero(retention.getRetainedAmount())
                .add(nullToZero(retention.getAdjustedAmount())));
        BigDecimal adjustmentAmount = normalizeAmount(targetAmount.subtract(currentAmount));
        // 4. 回写结算快照并直接落账，重算后余额应等于目标金额
        retention.setFinalSettlementAmount(finalSettlementAmount);
        retention.setContractRetentionRate(rate);
        retention.setTargetAmount(targetAmount);
        retention.setAdjustedAmount(normalizeAmount(
                nullToZero(retention.getAdjustedAmount()).add(adjustmentAmount)));
        recalculateBalance(retention);
        retention.setStatus(RetentionStatusEnum.SETTLED.getStatus());
        retention.setSettledDate(LocalDate.now());
        retentionMapper.updateById(retention);
        return retention.getId();
    }

    private BigDecimal resolveSettlementRate(BigDecimal requestedRate, ErpFinRetentionDO retention) {
        BigDecimal rate;
        if (requestedRate != null) {
            rate = normalizeRate(requestedRate);
        } else {
            // 默认取合同 retention_rate；合同缺失时回退台账快照
            ErpContractDO contract = contractMapper.selectById(retention.getContractId());
            BigDecimal contractRate = contract != null ? contract.getRetentionRate() : null;
            rate = normalizeRate(contractRate != null ? contractRate : retention.getContractRetentionRate());
        }
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw exception(RETENTION_RATE_INVALID);
        }
        return rate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpFinRetentionDO getOrCreateRetention(Long contractId) {
        // 1. 先锁合同行，串行化同合同首次建账，避免并发插入触发唯一索引后事务已中止
        ErpContractDO contract = contractMapper.selectByIdForUpdate(contractId);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        // 2. 已有的 QUALITY 台账直接返回
        ErpFinRetentionDO existing = retentionMapper.selectByContractIdAndType(contractId,
                RetentionTypeEnum.QUALITY.getRetentionType());
        if (existing != null) {
            return existing;
        }
        // 3. 首次创建：项目取合同，合同比例快照，余额 0
        ErpFinRetentionDO retention = ErpFinRetentionDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_NO_PREFIX))
                .projectId(contract.getProjectId())
                .contractId(contractId)
                .retentionType(RetentionTypeEnum.QUALITY.getRetentionType())
                .finalSettlementAmount(zero())
                .contractRetentionRate(normalizeRate(contract.getRetentionRate()))
                .targetAmount(zero())
                .retainedAmount(zero())
                .adjustedAmount(zero())
                .releasedAmount(zero())
                .balanceAmount(zero())
                .status(RetentionStatusEnum.ACCRUING.getStatus())
                .build();
        retentionMapper.insert(retention);
        return retention;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpFinRetentionDO addRetained(Long contractId, BigDecimal amount) {
        // 1. 确保台账存在并加锁
        ErpFinRetentionDO created = getOrCreateRetention(contractId);
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(created.getId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        BigDecimal delta = normalizeAmount(amount);
        if (delta.signum() < 0) {
            throw exception(RETENTION_BALANCE_NEGATIVE);
        }
        if (delta.signum() == 0) {
            return retention;
        }
        // 2. 累计已扣并重算余额
        retention.setRetainedAmount(normalizeAmount(nullToZero(retention.getRetainedAmount()).add(delta)));
        recalculateBalance(retention);
        retentionMapper.updateById(retention);
        return retention;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpFinRetentionDO reverseRetained(Long contractId, BigDecimal amount) {
        // 1. 台账不存在：金额为 0 时幂等返回，否则拒绝
        ErpFinRetentionDO existing = retentionMapper.selectByContractIdAndType(contractId,
                RetentionTypeEnum.QUALITY.getRetentionType());
        BigDecimal delta = normalizeAmount(amount);
        if (existing == null) {
            if (delta.signum() <= 0) {
                return null;
            }
            throw exception(RETENTION_NOT_EXISTS);
        }
        // 2. 加锁校验并反向扣减
        ErpFinRetentionDO retention = retentionMapper.selectByIdForUpdate(existing.getId());
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        if (delta.signum() < 0) {
            throw exception(RETENTION_BALANCE_NEGATIVE);
        }
        if (delta.signum() == 0) {
            return retention;
        }
        BigDecimal newRetained = normalizeAmount(nullToZero(retention.getRetainedAmount()).subtract(delta));
        if (newRetained.signum() < 0) {
            throw exception(RETENTION_BALANCE_NEGATIVE);
        }
        retention.setRetainedAmount(newRetained);
        recalculateBalance(retention);
        retentionMapper.updateById(retention);
        return retention;
    }

    @Override
    public BigDecimal resolveMonthlyRetentionRate(String periodYm, Long contractId) {
        // 1. 合同比例优先
        ErpContractDO contract = contractId != null ? contractMapper.selectById(contractId) : null;
        if (contract != null && contract.getRetentionRate() != null) {
            return normalizeRate(contract.getRetentionRate());
        }
        // 2. 合同为空/无比例时才回退当月有效比率
        ErpFinRetentionRateDO rate = retentionRateMapper.selectByPeriod(periodYm);
        if (rate != null && RATE_STATUS_ENABLED.equals(rate.getStatus()) && rate.getRate() != null) {
            return normalizeRate(rate.getRate());
        }
        // 3. 均无为 0
        return zeroRate();
    }

    private void validatePeriodYm(String periodYm) {
        if (periodYm == null) {
            throw exception(RETENTION_RATE_INVALID);
        }
        try {
            YearMonth.parse(periodYm);
        } catch (DateTimeParseException ex) {
            throw exception(RETENTION_RATE_INVALID);
        }
    }

    private static void recalculateBalance(ErpFinRetentionDO retention) {
        BigDecimal balance = normalizeAmount(nullToZero(retention.getRetainedAmount())
                .add(nullToZero(retention.getAdjustedAmount()))
                .subtract(nullToZero(retention.getReleasedAmount())));
        if (balance.signum() < 0) {
            throw exception(RETENTION_BALANCE_NEGATIVE);
        }
        retention.setBalanceAmount(balance);
    }

    /**
     * 按余额、释放与结算日期同步台账状态：
     * 余额为 0 且已发生释放 -> 已释放完毕(20)；否则已结算 -> 已结算(10)；否则 -> 计提中(0)。
     */
    private static void applyRetentionStatus(ErpFinRetentionDO retention) {
        if (normalizeAmount(retention.getBalanceAmount()).signum() == 0
                && normalizeAmount(retention.getReleasedAmount()).signum() > 0) {
            retention.setStatus(RetentionStatusEnum.RELEASED.getStatus());
        } else if (retention.getSettledDate() != null) {
            retention.setStatus(RetentionStatusEnum.SETTLED.getStatus());
        } else {
            retention.setStatus(RetentionStatusEnum.ACCRUING.getStatus());
        }
    }

    private ErpFinRetentionDO validateRetentionExists(Long retentionId) {
        ErpFinRetentionDO retention = retentionId != null ? retentionMapper.selectById(retentionId) : null;
        if (retention == null) {
            throw exception(RETENTION_NOT_EXISTS);
        }
        return retention;
    }

    /**
     * 释放单归属校验：台账必须存在，且释放单的项目/合同必须与台账一致
     */
    private ErpFinRetentionDO validateReleaseOwnership(ErpFinRetentionReleaseDO release) {
        ErpFinRetentionDO retention = retentionMapper.selectById(release.getRetentionId());
        if (retention == null
                || !Objects.equals(retention.getProjectId(), release.getProjectId())
                || !Objects.equals(retention.getContractId(), release.getContractId())) {
            throw exception(RETENTION_RELEASE_NOT_EXISTS);
        }
        return retention;
    }

    /**
     * 调整单归属校验：台账必须存在，且调整单的项目/合同必须与台账一致
     */
    private ErpFinRetentionDO validateAdjustmentOwnership(ErpFinRetentionAdjustmentDO adjustment) {
        ErpFinRetentionDO retention = retentionMapper.selectById(adjustment.getRetentionId());
        if (retention == null
                || !Objects.equals(retention.getProjectId(), adjustment.getProjectId())
                || !Objects.equals(retention.getContractId(), adjustment.getContractId())) {
            throw exception(RETENTION_ADJUSTMENT_NOT_EXISTS);
        }
        return retention;
    }

    /**
     * 释放前置校验：台账必须已完成竣工结算（先结算后释放）。
     * 否则未结算台账释放后，下游应收若已收款将无法作废，台账又因 released>0 无法结算。
     */
    private static void validateRetentionSettled(ErpFinRetentionDO retention) {
        if (!Objects.equals(retention.getStatus(), RetentionStatusEnum.SETTLED.getStatus())) {
            throw exception(RETENTION_RELEASE_FAIL_NOT_SETTLED, retention.getId());
        }
    }

    /**
     * 竣工结算差额调整审批前禁止释放：负差额（多扣退还）会把结算后余额全部提前释放，
     * 待调整审批时余额已不足，导致调整无法落账。必须先审批调整再释放。
     */
    private void validateNoPendingSettlementAdjustment(ErpFinRetentionDO retention) {
        Long pendingCount = retentionAdjustmentMapper.selectCountByRetentionIdAndTypeAndStatus(
                retention.getId(), RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(),
                RetentionDocStatusEnum.DRAFT.getStatus());
        if (pendingCount != null && pendingCount > 0) {
            throw exception(RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING, retention.getId());
        }
    }

    private static void validateReleaseFields(String releaseType, BigDecimal amount,
                                              ErpFinRetentionDO retention) {
        if (!RetentionReleaseTypeEnum.isValid(releaseType)) {
            throw exception(RETENTION_RELEASE_TYPE_INVALID, releaseType);
        }
        if (amount.signum() <= 0) {
            throw exception(RETENTION_RELEASE_AMOUNT_INVALID);
        }
        BigDecimal balance = normalizeAmount(retention.getBalanceAmount());
        if (RetentionReleaseTypeEnum.FULL.getReleaseType().equals(releaseType)) {
            if (amount.compareTo(balance) != 0) {
                throw exception(RETENTION_RELEASE_FULL_AMOUNT_INVALID, amount, balance);
            }
        } else if (amount.compareTo(balance) > 0) {
            throw exception(RETENTION_RELEASE_EXCEED_BALANCE, amount, balance);
        }
    }

    /**
     * 竣工结算生成的 SETTLEMENT 调整单已写入 target_amount 快照，修改/删除/作废会让
     * adjusted_amount 无法落账且台账不可重复结算，因此只允许审批或通过重新结算处理。
     */
    private static void validateAdjustmentMutable(ErpFinRetentionAdjustmentDO adjustment) {
        if (RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType()
                .equals(adjustment.getAdjustmentType())) {
            throw exception(RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED, adjustment.getId());
        }
    }

    private static void validateManualAdjustmentType(String adjustmentType) {
        if (!RetentionAdjustmentTypeEnum.isValid(adjustmentType)
                || !RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType().equals(adjustmentType)) {
            throw exception(RETENTION_ADJUSTMENT_TYPE_INVALID, adjustmentType);
        }
    }

    private static void validateAdjustmentFields(BigDecimal amount, String reason) {
        if (amount.signum() == 0) {
            throw exception(RETENTION_ADJUSTMENT_AMOUNT_INVALID);
        }
        if (StrUtil.isBlank(reason)) {
            throw exception(RETENTION_ADJUSTMENT_REASON_REQUIRED);
        }
    }

    /**
     * 将台账 DO 列表转换为 VO，并批量填充项目、合同名称
     */
    private List<RetentionRespVO> buildRetentionRespVOList(List<ErpFinRetentionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinRetentionDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinRetentionDO::getContractId)),
                ErpContractDO::getId);
        return BeanUtils.toBean(list, RetentionRespVO.class, vo -> {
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

    /**
     * 将释放单 DO 列表转换为 VO，并批量填充项目、合同名称
     */
    private List<RetentionReleaseRespVO> buildReleaseRespVOList(List<ErpFinRetentionReleaseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinRetentionReleaseDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinRetentionReleaseDO::getContractId)),
                ErpContractDO::getId);
        return BeanUtils.toBean(list, RetentionReleaseRespVO.class, vo -> {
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

    /**
     * 将调整单 DO 列表转换为 VO，并批量填充项目、合同名称
     */
    private List<RetentionAdjustmentRespVO> buildAdjustmentRespVOList(List<ErpFinRetentionAdjustmentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinRetentionAdjustmentDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinRetentionAdjustmentDO::getContractId)),
                ErpContractDO::getId);
        return BeanUtils.toBean(list, RetentionAdjustmentRespVO.class, vo -> {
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

}
