package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkLinkDeductReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.PricingScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.DocumentAttachmentCreateReq;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_CONTRACT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_DISABLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_BELONG_CONTRACT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_ALREADY_MEASURED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_CONFIRM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_CONTRACT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_EXCEED_TOTAL;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_SOURCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_SOURCE_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_LIABILITY_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_ATTACHMENT_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DELETE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_HAS_DEDUCT_CANNOT_CHANGE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_ITEM_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_ITEMS_EMPTY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_LIABILITY_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_MEASUREMENT_CLAIM_FAILED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_NOT_OWNER_LIABILITY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_SUPPLIER_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_UNCONFIRM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_UPDATE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_VOID_FAIL_STATUS;

/**
 * erp 返工单 Service 实现类
 */
@Service
@Validated
public class ErpEngReworkServiceImpl implements ErpEngReworkService {

    private static final int AMOUNT_SCALE = 6;
    private static final int MONEY_SCALE = 2;

    @Resource
    private ErpEngReworkMapper reworkMapper;
    @Resource
    private ErpEngReworkItemMapper reworkItemMapper;
    @Resource
    private ErpEngQuotaMapper quotaMapper;
    @Resource
    private ErpDocumentAttachmentService documentAttachmentService;
    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpBoqItemService boqItemService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpConfirmUserSupport confirmUserSupport;

    // ========== 管理后台 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createRework(EngReworkSaveReqVO createReqVO) {
        // 1. 校验项目/责任归属/合同/供应商/班组工人
        ErpEngReworkDO rework = buildReworkDO(createReqVO);
        // 2. 构建明细并汇总
        List<ErpEngReworkItemDO> items = buildReworkItems(null, createReqVO.getProjectId(),
                rework.getContractId(), createReqVO.getItems());
        rework.setTotalAmount(sumItemAmounts(items));
        rework.setNo(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX));
        rework.setStatus(EngReworkStatusEnum.DRAFT.getStatus());
        rework.setConfirmedBy("");
        // 3. 插入单头与明细
        reworkMapper.insert(rework);
        saveReworkItems(rework.getId(), items);
        // 4. 附件整体替换
        replaceAttachments(rework.getId(), createReqVO.getAttachments());
        return rework.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndConfirmRework(EngReworkSaveReqVO createReqVO) {
        Long id = createRework(createReqVO);
        confirmRework(id);
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRework(EngReworkSaveReqVO updateReqVO) {
        // 1. 行锁并校验草稿
        ErpEngReworkDO oldRework = reworkMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldRework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkStatusEnum.DRAFT.getStatus().equals(oldRework.getStatus())) {
            throw exception(REWORK_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        // 2. 校验并构建新字段
        ErpEngReworkDO updateObj = buildReworkDO(updateReqVO);
        List<ErpEngReworkItemDO> items = buildReworkItems(updateReqVO.getId(),
                updateReqVO.getProjectId(), updateObj.getContractId(), updateReqVO.getItems());
        updateObj.setId(updateReqVO.getId());
        updateObj.setNo(null);
        updateObj.setTotalAmount(sumItemAmounts(items));
        // 3. 显式 set 全部可编辑字段：updateById 默认 NOT_NULL 策略无法清空合同/供应商/班组/工人等可空字段
        int updated = reworkMapper.update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, updateReqVO.getId())
                .eq(ErpEngReworkDO::getStatus, EngReworkStatusEnum.DRAFT.getStatus())
                .set(ErpEngReworkDO::getProjectId, updateObj.getProjectId())
                .set(ErpEngReworkDO::getContractId, updateObj.getContractId())
                .set(ErpEngReworkDO::getLiabilityType, updateObj.getLiabilityType())
                .set(ErpEngReworkDO::getSupplierId, updateObj.getSupplierId())
                .set(ErpEngReworkDO::getTeamId, updateObj.getTeamId())
                .set(ErpEngReworkDO::getWorkerId, updateObj.getWorkerId())
                .set(ErpEngReworkDO::getTitle, updateObj.getTitle())
                .set(ErpEngReworkDO::getOccurDate, updateObj.getOccurDate())
                .set(ErpEngReworkDO::getPeriodYm, updateObj.getPeriodYm())
                .set(ErpEngReworkDO::getTotalAmount, updateObj.getTotalAmount())
                .set(ErpEngReworkDO::getResponsiblePartyName, updateObj.getResponsiblePartyName())
                .set(ErpEngReworkDO::getReason, updateObj.getReason())
                .set(ErpEngReworkDO::getRemark, updateObj.getRemark()));
        if (updated == 0) {
            throw exception(REWORK_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        // 4. 整体替换明细与附件
        reworkItemMapper.deleteByReworkId(updateReqVO.getId());
        saveReworkItems(updateReqVO.getId(), items);
        replaceAttachments(updateReqVO.getId(), updateReqVO.getAttachments());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRework(Long id) {
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkStatusEnum.DRAFT.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_DELETE_FAIL_STATUS, id);
        }
        // 已登记赔款/扣款时禁止删除，避免关联收支单后续作废永久卡死
        if (normalizeAmount(rework.getDeductAmount()).signum() > 0) {
            throw exception(REWORK_HAS_DEDUCT_CANNOT_CHANGE, id);
        }
        reworkMapper.deleteById(id);
        reworkItemMapper.deleteByReworkId(id);
        documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.REWORK, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmRework(Long id) {
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkStatusEnum.DRAFT.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_CONFIRM_FAIL_STATUS, id);
        }
        if (CollUtil.isEmpty(getReworkItems(id))) {
            throw exception(REWORK_ITEMS_EMPTY);
        }
        ErpConfirmUserSupport.ConfirmStamp confirmStamp = confirmUserSupport.currentStamp();
        int updated = reworkMapper.update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, id)
                .eq(ErpEngReworkDO::getStatus, EngReworkStatusEnum.DRAFT.getStatus())
                .set(ErpEngReworkDO::getStatus, EngReworkStatusEnum.CONFIRMED.getStatus())
                .set(ErpEngReworkDO::getConfirmTime, confirmStamp.confirmTime())
                .set(ErpEngReworkDO::getConfirmUserId, confirmStamp.userId())
                .set(ErpEngReworkDO::getConfirmedBy, confirmStamp.nickname()));
        if (updated == 0) {
            throw exception(REWORK_CONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmRework(Long id) {
        // 1. 行锁；已导入计量单严禁反确认
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (rework.getMeasurementId() != null) {
            throw exception(REWORK_ALREADY_MEASURED, id);
        }
        if (!EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_UNCONFIRM_FAIL_STATUS, id);
        }
        // 已登记赔款/扣款时禁止反确认，避免后续无法修改/删除也永远挂不回草稿
        if (normalizeAmount(rework.getDeductAmount()).signum() > 0) {
            throw exception(REWORK_HAS_DEDUCT_CANNOT_CHANGE, id);
        }
        int updated = reworkMapper.update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, id)
                .eq(ErpEngReworkDO::getStatus, EngReworkStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngReworkDO::getMeasurementId)
                .set(ErpEngReworkDO::getStatus, EngReworkStatusEnum.DRAFT.getStatus())
                .set(ErpEngReworkDO::getConfirmTime, null)
                .set(ErpEngReworkDO::getConfirmUserId, null)
                .set(ErpEngReworkDO::getConfirmedBy, ""));
        if (updated == 0) {
            throw exception(REWORK_UNCONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidRework(Long id) {
        // 1. 行锁；已导入计量单严禁作废
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (rework.getMeasurementId() != null) {
            throw exception(REWORK_ALREADY_MEASURED, id);
        }
        if (!EngReworkStatusEnum.DRAFT.getStatus().equals(rework.getStatus())
                && !EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_VOID_FAIL_STATUS, id);
        }
        // 2. 已有赔款/扣款时必须先作废关联赔款
        if (nullToZero(rework.getDeductAmount()).signum() > 0) {
            throw exception(REWORK_VOID_FAIL_STATUS, id);
        }
        int updated = reworkMapper.update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, id)
                .in(ErpEngReworkDO::getStatus, EngReworkStatusEnum.DRAFT.getStatus(),
                        EngReworkStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngReworkDO::getMeasurementId)
                .set(ErpEngReworkDO::getStatus, EngReworkStatusEnum.VOID.getStatus()));
        if (updated == 0) {
            throw exception(REWORK_VOID_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkDeduct(EngReworkLinkDeductReqVO reqVO) {
        // 1. 行锁返工单
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(reqVO.getReworkId());
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        // 2. OTHER_ENTRY 赔款必须由其他收支单系统联动登记，禁止手工伪造
        if (DocumentBizTypeConstants.OTHER_ENTRY.equals(StrUtil.trimToNull(reqVO.getSourceType()))) {
            throw exception(REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN);
        }
        // 3. 只有已确认的本方/供应商责任返工才可登记扣款/追偿；
        //    甲方责任返工走计量产值，草稿/作废返工不得提前挂账
        if (!EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_DEDUCT_STATUS_INVALID, rework.getId());
        }
        if (!EngReworkLiabilityEnum.SELF.getType().equals(rework.getLiabilityType())
                && !EngReworkLiabilityEnum.SUPPLIER.getType().equals(rework.getLiabilityType())) {
            throw exception(REWORK_DEDUCT_LIABILITY_INVALID, rework.getId(),
                    rework.getLiabilityType());
        }
        // 4. 金额 > 0，累计不超 total_amount，来源类型不可变更
        doLinkDeduct(rework, reqVO.getSourceType(), reqVO.getSourceId(), reqVO.getAmount(), reqVO.getNote());
    }

    @Override
    public EngReworkRespVO getReworkDetail(Long id) {
        ErpEngReworkDO rework = getRework(id);
        List<ErpEngReworkItemDO> items = getReworkItems(id);
        List<ErpFinAttachmentDO> attachments = documentAttachmentService.listByBiz(
                DocumentBizTypeConstants.REWORK, id);
        EngReworkRespVO respVO = buildReworkRespVO(rework);
        respVO.setItems(buildReworkItemRespVOList(items));
        respVO.setAttachments(BeanUtils.toBean(attachments, EngReworkAttachmentRespVO.class));
        return respVO;
    }

    @Override
    public PageResult<EngReworkRespVO> getReworkPage(EngReworkPageReqVO pageReqVO) {
        PageResult<ErpEngReworkDO> pageResult = reworkMapper.selectPage(pageReqVO);
        return new PageResult<>(buildReworkRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<EngReworkRespVO> getUnmeasuredOwnerReworkList(Long contractId, Long projectId) {
        List<ErpEngReworkDO> list = getUnmeasuredOwnerList(contractId, projectId);
        List<EngReworkRespVO> result = buildReworkRespVOList(list);
        if (result.isEmpty()) {
            return result;
        }
        // 一次性批量加载明细，避免逐单查询
        Map<Long, List<ErpEngReworkItemDO>> itemMap = new HashMap<>();
        for (ErpEngReworkItemDO item : reworkItemMapper.selectListByReworkIds(
                convertSet(list, ErpEngReworkDO::getId))) {
            itemMap.computeIfAbsent(item.getReworkId(), key -> new ArrayList<>()).add(item);
        }
        for (EngReworkRespVO respVO : result) {
            respVO.setItems(buildReworkItemRespVOList(
                    itemMap.getOrDefault(respVO.getId(), Collections.emptyList())));
        }
        return result;
    }

    // ========== 附件 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReworkAttachment(EngReworkAttachmentSaveReqVO createReqVO) {
        // 上传限制：草稿可传；已确认但尚未导入计量可补充证据；已导入计量/已作废禁止再改附件
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(createReqVO.getBizId());
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        boolean draft = EngReworkStatusEnum.DRAFT.getStatus().equals(rework.getStatus());
        boolean confirmedUnmeasured = EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())
                && rework.getMeasurementId() == null;
        if (!draft && !confirmedUnmeasured) {
            throw exception(REWORK_ATTACHMENT_STATUS_INVALID, rework.getId());
        }
        return documentAttachmentService.create(DocumentBizTypeConstants.REWORK,
                rework.getId(), toAttachmentCreateReq(createReqVO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReworkAttachment(Long id) {
        ErpFinAttachmentDO attachment = documentAttachmentService.getOwnedAttachment(
                DocumentBizTypeConstants.REWORK, id);
        if (attachment == null) {
            throw exception(REWORK_ITEM_INVALID, id);
        }
        // 仅草稿可删除附件：确认后附件作为计量依据，不允许移除
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(attachment.getBizId());
        if (rework == null
                || !EngReworkStatusEnum.DRAFT.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_ATTACHMENT_STATUS_INVALID, attachment.getBizId());
        }
        documentAttachmentService.deleteById(id);
    }

    @Override
    public List<EngReworkAttachmentRespVO> getReworkAttachmentList(Long reworkId) {
        getRework(reworkId);
        return BeanUtils.toBean(
                documentAttachmentService.listByBiz(DocumentBizTypeConstants.REWORK, reworkId),
                EngReworkAttachmentRespVO.class);
    }

    // ========== 月度计量跨服务契约 ==========

    @Override
    public ErpEngReworkDO getRework(Long id) {
        ErpEngReworkDO rework = id != null ? reworkMapper.selectById(id) : null;
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        return rework;
    }

    @Override
    public List<ErpEngReworkItemDO> getReworkItems(Long reworkId) {
        return reworkItemMapper.selectListByReworkId(reworkId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngReworkDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                             Long currentMeasurementId) {
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkLiabilityEnum.OWNER.getType().equals(rework.getLiabilityType())) {
            throw exception(REWORK_NOT_OWNER_LIABILITY, id);
        }
        if (rework.getContractId() == null
                || !Objects.equals(rework.getContractId(), contractId)
                || !Objects.equals(rework.getProjectId(), projectId)) {
            throw exception(REWORK_CONTRACT_REQUIRED);
        }
        if (!EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID, id, rework.getStatus());
        }
        boolean claimedBySelf = currentMeasurementId != null
                && Objects.equals(rework.getMeasurementId(), currentMeasurementId);
        if (rework.getMeasurementId() != null && !claimedBySelf) {
            throw exception(REWORK_ALREADY_MEASURED, id);
        }
        return rework;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngReworkDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        // 1. 加行锁校验存在、责任归属、合同/项目与状态
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(id);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkLiabilityEnum.OWNER.getType().equals(rework.getLiabilityType())) {
            throw exception(REWORK_NOT_OWNER_LIABILITY, id);
        }
        if (rework.getContractId() == null) {
            throw exception(REWORK_CONTRACT_REQUIRED);
        }
        if (!Objects.equals(rework.getContractId(), contractId)
                || !Objects.equals(rework.getProjectId(), projectId)) {
            throw exception(REWORK_CONTRACT_REQUIRED);
        }
        if (!EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID, id, rework.getStatus());
        }
        if (rework.getMeasurementId() != null) {
            throw exception(REWORK_ALREADY_MEASURED, id);
        }
        // 2. 原子条件 UPDATE，并发下影响行数必须为 1
        int updated = reworkMapper.claimForMeasurement(id, measurementId, contractId, projectId);
        if (updated != 1) {
            throw exception(REWORK_MEASUREMENT_CLAIM_FAILED, id);
        }
        return reworkMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseForMeasurement(Long measurementId) {
        if (measurementId != null) {
            reworkMapper.releaseForMeasurement(measurementId);
        }
    }

    @Override
    public List<ErpEngReworkDO> getUnmeasuredOwnerList(Long contractId, Long projectId) {
        return reworkMapper.selectUnmeasuredOwnerList(contractId, projectId);
    }

    // ========== 其他收支赔款跨服务契约 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addDeductClaim(Long reworkId, String sourceType, Long sourceId, BigDecimal amount) {
        // 1. 行锁并校验已确认、供应商责任
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(reworkId);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        if (!EngReworkLiabilityEnum.SUPPLIER.getType().equals(rework.getLiabilityType())) {
            throw exception(REWORK_LIABILITY_INVALID, rework.getLiabilityType());
        }
        if (!EngReworkStatusEnum.CONFIRMED.getStatus().equals(rework.getStatus())) {
            throw exception(REWORK_STATUS_INVALID, reworkId, rework.getStatus());
        }
        // 2. 累加赔款/扣款
        doLinkDeduct(rework, sourceType, sourceId, amount, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseDeductClaim(Long reworkId, String sourceType, Long sourceId, BigDecimal amount) {
        // 1. 行锁并校验可反冲余额
        ErpEngReworkDO rework = reworkMapper.selectByIdForUpdate(reworkId);
        if (rework == null) {
            throw exception(REWORK_NOT_EXISTS);
        }
        BigDecimal normalizedAmount = normalizeAmount(amount);
        if (normalizedAmount.signum() <= 0) {
            throw exception(REWORK_DEDUCT_AMOUNT_INVALID);
        }
        validateDeductSource(rework, sourceType, sourceId);
        BigDecimal current = normalizeAmount(rework.getDeductAmount());
        if (current.compareTo(normalizedAmount) < 0) {
            throw exception(REWORK_DEDUCT_EXCEED_TOTAL, current.toPlainString(),
                    normalizedAmount.toPlainString());
        }
        // 2. 递减；减到 0 时清空来源类型与来源编号
        BigDecimal newDeduct = current.subtract(normalizedAmount);
        LambdaUpdateWrapper<ErpEngReworkDO> wrapper = new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, reworkId)
                .set(ErpEngReworkDO::getDeductAmount, newDeduct);
        if (newDeduct.signum() == 0) {
            wrapper.set(ErpEngReworkDO::getDeductSourceType, null)
                    .set(ErpEngReworkDO::getDeductSourceId, null);
        }
        reworkMapper.update(null, wrapper);
    }

    // ========== 内部构造与校验 ==========

    /**
     * 校验项目、责任归属及关联主数据并构造单头字段（不含明细金额汇总）
     */
    private ErpEngReworkDO buildReworkDO(EngReworkSaveReqVO reqVO) {
        // 1. 项目必须存在
        projectService.validateProjectExists(reqVO.getProjectId());
        // 2. 责任归属合法
        String liabilityType = reqVO.getLiabilityType();
        if (!EngReworkLiabilityEnum.isValid(liabilityType)) {
            throw exception(REWORK_LIABILITY_INVALID, liabilityType);
        }
        Long contractId = reqVO.getContractId();
        Long supplierId = null;
        Long teamId = null;
        Long workerId = null;
        if (EngReworkLiabilityEnum.OWNER.getType().equals(liabilityType)) {
            // 甲方原因必须选择该项目下已生效的业主合同/补充协议
            if (contractId == null) {
                throw exception(REWORK_CONTRACT_REQUIRED);
            }
            validateOwnerContract(reqVO.getProjectId(), contractId);
        } else {
            // 非甲方原因如填写合同也须有效
            if (contractId != null) {
                validateOwnerContract(reqVO.getProjectId(), contractId);
            }
            if (EngReworkLiabilityEnum.SUPPLIER.getType().equals(liabilityType)) {
                // 供应商原因必须选择责任供应商
                if (reqVO.getSupplierId() == null) {
                    throw exception(REWORK_SUPPLIER_REQUIRED);
                }
                erpAdapter.validateSupplier(reqVO.getSupplierId());
                supplierId = reqVO.getSupplierId();
            } else {
                // 乙方自责可选责任班组/工人，引用必须存在
                if (reqVO.getTeamId() != null) {
                    teamService.validateTeamExists(reqVO.getTeamId());
                    teamId = reqVO.getTeamId();
                }
                if (reqVO.getWorkerId() != null) {
                    workerService.validateWorkerExists(reqVO.getWorkerId());
                    workerId = reqVO.getWorkerId();
                }
            }
        }
        // 3. 单头字段
        return ErpEngReworkDO.builder()
                .projectId(reqVO.getProjectId())
                .contractId(contractId)
                .liabilityType(liabilityType)
                .supplierId(supplierId)
                .teamId(teamId)
                .workerId(workerId)
                .title(StrUtil.blankToDefault(reqVO.getTitle(), ""))
                .occurDate(reqVO.getOccurDate())
                .periodYm(reqVO.getPeriodYm())
                .deductAmount(BigDecimal.ZERO)
                .responsiblePartyName(StrUtil.blankToDefault(reqVO.getResponsiblePartyName(), ""))
                .reason(StrUtil.blankToDefault(reqVO.getReason(), ""))
                .linkedDeductNote("")
                .remark(StrUtil.blankToDefault(reqVO.getRemark(), ""))
                .build();
    }

    /**
     * 构建返工明细：BOQ 校验可计量并快照，QUOTA 校验启用并快照；金额恒为正值
     */
    private List<ErpEngReworkItemDO> buildReworkItems(Long reworkId, Long projectId, Long contractId,
                                                      List<EngReworkItemSaveReqVO> itemReqVOs) {
        if (CollUtil.isEmpty(itemReqVOs)) {
            throw exception(REWORK_ITEMS_EMPTY);
        }
        List<ErpEngReworkItemDO> items = new ArrayList<>(itemReqVOs.size());
        for (int i = 0; i < itemReqVOs.size(); i++) {
            EngReworkItemSaveReqVO itemReqVO = itemReqVOs.get(i);
            int index = i + 1;
            // 1. 数量 > 0（按落库精度归一化后校验）
            BigDecimal quantity = normalizeQuantity(itemReqVO.getQuantity());
            if (quantity.signum() <= 0) {
                throw exception(REWORK_ITEM_INVALID, index);
            }
            // 2. 计价来源与快照（未指定默认 NEGOTIATED）
            String pricingSource = StrUtil.blankToDefault(
                    StrUtil.trimToNull(itemReqVO.getPricingSource()),
                    MeasurementPricingSourceEnum.NEGOTIATED.getSource());
            String itemCode;
            String itemName;
            String spec;
            String material;
            String unit;
            BigDecimal unitPrice;
            Long boqItemId = null;
            Long quotaId = null;
            Long pricingItemId = itemReqVO.getPricingItemId();
            if (pricingItemId != null) {
                ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                        pricingItemId, projectId, contractId);
                if (PricingScopeTypeEnum.CONTRACT_IN.getScopeType().equals(pricingItem.getScopeType())) {
                    pricingSource = MeasurementPricingSourceEnum.BOQ.getSource();
                    boqItemId = pricingItem.getBoqItemId();
                } else {
                    pricingSource = MeasurementPricingSourceEnum.QUOTA.getSource();
                    quotaId = pricingItem.getLegacyQuotaId();
                }
                itemCode = pricingItem.getCode();
                itemName = pricingItem.getName();
                spec = ErpPricingItemService.buildSnapshotSpec(pricingItem);
                material = pricingItem.getMaterial();
                unit = pricingItem.getUnit();
                unitPrice = itemReqVO.getUnitPrice() == null ? pricingItem.getUnitPrice() : itemReqVO.getUnitPrice();
            } else if (MeasurementPricingSourceEnum.BOQ.getSource().equals(pricingSource)) {
                if (itemReqVO.getBoqItemId() == null) {
                    throw exception(REWORK_ITEM_INVALID, index);
                }
                ErpBoqItemDO boqItem = boqItemService.validateBoqItemMeasurable(
                        itemReqVO.getBoqItemId(), contractId, projectId);
                boqItemId = boqItem.getId();
                itemCode = boqItem.getItemCode();
                itemName = boqItem.getItemName();
                spec = boqItem.getSpec();
                material = boqItem.getMaterial();
                unit = boqItem.getUnit();
                unitPrice = itemReqVO.getUnitPrice() == null ? boqItem.getUnitPrice() : itemReqVO.getUnitPrice();
            } else if (MeasurementPricingSourceEnum.QUOTA.getSource().equals(pricingSource)) {
                if (itemReqVO.getQuotaId() == null) {
                    // 定额关联可选：未关联时按手工清单外行录入手工编码/名称/单价
                    itemCode = itemReqVO.getItemCode();
                    itemName = itemReqVO.getItemName();
                    spec = itemReqVO.getSpec();
                    material = itemReqVO.getMaterial();
                    unit = itemReqVO.getUnit();
                    unitPrice = itemReqVO.getUnitPrice();
                } else {
                    ErpEngQuotaDO quota = quotaMapper.selectById(itemReqVO.getQuotaId());
                    if (quota == null) {
                        throw exception(QUOTA_NOT_EXISTS);
                    }
                    if (!CommonStatusEnum.isEnable(quota.getStatus())) {
                        throw exception(QUOTA_DISABLED, quota.getId());
                    }
                    // 定额归属当前项目/合同（兼容历史 contractId = 0 公共定额；本方/供应商返工无合同时仅校验项目归属）
                    if (quota.getContractId() != null && quota.getContractId() != 0) {
                        if (contractId == null) {
                            if (!Objects.equals(quota.getProjectId(), 0L)
                                    && !Objects.equals(quota.getProjectId(), projectId)) {
                                throw exception(QUOTA_NOT_BELONG_CONTRACT, quota.getId());
                            }
                        } else if (!Objects.equals(quota.getProjectId(), projectId)
                                || !Objects.equals(quota.getContractId(), contractId)) {
                            throw exception(QUOTA_NOT_BELONG_CONTRACT, quota.getId());
                        }
                    }
                    quotaId = quota.getId();
                    itemCode = quota.getCode();
                    itemName = quota.getName();
                    spec = quota.getSpec();
                    material = quota.getMaterial();
                    unit = quota.getUnit();
                    unitPrice = itemReqVO.getUnitPrice() == null ? quota.getUnitPrice() : itemReqVO.getUnitPrice();
                }
            } else if (MeasurementPricingSourceEnum.NEGOTIATED.getSource().equals(pricingSource)) {
                // 协商定价：不关联清单/定额，直接按工作内容 + 协商单价录入；单位留空默认「项」
                itemCode = itemReqVO.getItemCode();
                itemName = itemReqVO.getItemName();
                spec = itemReqVO.getSpec();
                material = itemReqVO.getMaterial();
                unit = StrUtil.blankToDefault(itemReqVO.getUnit(), "项");
                unitPrice = itemReqVO.getUnitPrice();
            } else {
                throw exception(REWORK_ITEM_INVALID, index);
            }
            // 3. 名称必填、单价 >= 0，金额 = round(quantity × unit_price, 2)
            if (StrUtil.isBlank(itemName) || unitPrice == null) {
                throw exception(REWORK_ITEM_INVALID, index);
            }
            BigDecimal normalizedUnitPrice = normalizeAmount(unitPrice);
            if (normalizedUnitPrice.signum() < 0) {
                throw exception(REWORK_ITEM_INVALID, index);
            }
            BigDecimal amount = quantity.multiply(normalizedUnitPrice)
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            // 4. 组装明细
            items.add(ErpEngReworkItemDO.builder()
                    .reworkId(reworkId)
                    .projectId(projectId)
                    .pricingSource(pricingSource)
                    .boqItemId(boqItemId)
                    .quotaId(quotaId)
                    .pricingItemId(pricingItemId)
                    .itemCode(StrUtil.blankToDefault(itemCode, ""))
                    .itemName(StrUtil.blankToDefault(itemName, ""))
                    .spec(StrUtil.blankToDefault(spec, ""))
                    .material(StrUtil.blankToDefault(material, ""))
                    .unit(StrUtil.blankToDefault(unit, ""))
                    .quantity(quantity)
                    .unitPrice(normalizedUnitPrice)
                    .amount(amount)
                    .remark(StrUtil.blankToDefault(itemReqVO.getRemark(), ""))
                    .build());
        }
        return items;
    }

    private void saveReworkItems(Long reworkId, List<ErpEngReworkItemDO> items) {
        for (ErpEngReworkItemDO item : items) {
            item.setId(null);
            item.setReworkId(reworkId);
            reworkItemMapper.insert(item);
        }
    }

    private void replaceAttachments(Long reworkId, List<EngReworkAttachmentSaveReqVO> attachments) {
        List<DocumentAttachmentCreateReq> reqs = CollUtil.isEmpty(attachments)
                ? Collections.emptyList()
                : attachments.stream().map(ErpEngReworkServiceImpl::toAttachmentCreateReq).toList();
        documentAttachmentService.replaceAll(DocumentBizTypeConstants.REWORK, reworkId, reqs);
    }

    private static DocumentAttachmentCreateReq toAttachmentCreateReq(EngReworkAttachmentSaveReqVO reqVO) {
        return DocumentAttachmentCreateReq.from(reqVO.getFileId(), reqVO.getFileUrl(),
                reqVO.getFileName(), reqVO.getFileSize(), reqVO.getRemark());
    }

    private void validateOwnerContract(Long projectId, Long contractId) {
        ErpContractDO contract = contractId != null ? contractMapper.selectById(contractId) : null;
        boolean valid = contract != null
                && Objects.equals(contract.getProjectId(), projectId)
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()));
        if (!valid) {
            throw exception(CHANGE_ORDER_CONTRACT_INVALID, contractId);
        }
    }

    /**
     * 累加扣款/追偿：金额 > 0、来源类型一致、累计不超返工核算金额
     */
    private void doLinkDeduct(ErpEngReworkDO rework, String sourceType, Long sourceId,
                              BigDecimal amount, String note) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        if (normalizedAmount.signum() <= 0) {
            throw exception(REWORK_DEDUCT_AMOUNT_INVALID);
        }
        String trimmedSourceType = StrUtil.trimToNull(sourceType);
        validateDeductSource(rework, trimmedSourceType, sourceId);
        BigDecimal total = normalizeAmount(rework.getTotalAmount());
        BigDecimal newDeduct = normalizeAmount(rework.getDeductAmount()).add(normalizedAmount);
        if (newDeduct.compareTo(total) > 0) {
            throw exception(REWORK_DEDUCT_EXCEED_TOTAL, newDeduct.toPlainString(), total.toPlainString());
        }
        LambdaUpdateWrapper<ErpEngReworkDO> wrapper = new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, rework.getId())
                .set(ErpEngReworkDO::getDeductAmount, newDeduct)
                .set(ErpEngReworkDO::getDeductSourceType, trimmedSourceType)
                .set(ErpEngReworkDO::getLinkedDeductNote,
                        StrUtil.blankToDefault(note, StrUtil.blankToDefault(rework.getLinkedDeductNote(), "")));
        // 保留首个来源编号用于审计；同一返工单允许关联多笔 OTHER_ENTRY 赔款，
        // 后续反冲不再依赖 deduct_source_id 精确匹配。
        if (sourceId != null && rework.getDeductSourceId() == null) {
            wrapper.set(ErpEngReworkDO::getDeductSourceId, sourceId);
        }
        reworkMapper.update(null, wrapper);
    }

    /**
     * 扣款来源校验：类型必填，已登记来源类型不可变更；来源编号如已登记也不可变更
     */
    private static void validateDeductSource(ErpEngReworkDO rework, String sourceType, Long sourceId) {
        String trimmedSourceType = StrUtil.trimToNull(sourceType);
        if (trimmedSourceType == null) {
            throw exception(REWORK_DEDUCT_SOURCE_INVALID, sourceType, sourceId);
        }
        if (StrUtil.isNotBlank(rework.getDeductSourceType())
                && !rework.getDeductSourceType().equals(trimmedSourceType)) {
            throw exception(REWORK_DEDUCT_SOURCE_MISMATCH, trimmedSourceType,
                    rework.getDeductSourceType());
        }
        // OTHER_ENTRY 允许同一返工单分期登记多笔其他收支单，只校验来源类型一致；
        // 其他来源仍锁定单一来源编号，防止跨单据串用。
        if (!DocumentBizTypeConstants.OTHER_ENTRY.equals(trimmedSourceType)
                && rework.getDeductSourceId() != null && sourceId != null
                && !Objects.equals(rework.getDeductSourceId(), sourceId)) {
            throw exception(REWORK_DEDUCT_SOURCE_MISMATCH, sourceId, rework.getDeductSourceId());
        }
    }

    // ========== 内部转换 ==========

    private List<EngReworkRespVO> buildReworkRespVOList(List<ErpEngReworkDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量填充项目名、合同编码、供应商名称
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpEngReworkDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> contractIds = convertSet(list, ErpEngReworkDO::getContractId);
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? new HashMap<>()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        Set<Long> supplierIds = convertSet(list, ErpEngReworkDO::getSupplierId);
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? new HashMap<>()
                : erpAdapter.getSupplierMap(supplierIds);
        // 1.1 批量填充班组、工人、已导入计量单号，避免逐行查询
        Set<Long> teamIds = convertSet(list, ErpEngReworkDO::getTeamId);
        Map<Long, ErpTeamDO> teamMap = teamIds.isEmpty() ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Set<Long> workerIds = convertSet(list, ErpEngReworkDO::getWorkerId);
        Map<Long, ErpWorkerDO> workerMap = workerIds.isEmpty() ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Set<Long> measurementIds = convertSet(list, ErpEngReworkDO::getMeasurementId);
        Map<Long, ErpFinMeasurementDO> measurementMap = measurementIds.isEmpty() ? Collections.emptyMap()
                : convertMap(measurementMapper.selectBatchIds(measurementIds), ErpFinMeasurementDO::getId);
        // 2. 组装 VO
        List<EngReworkRespVO> result = new ArrayList<>(list.size());
        for (ErpEngReworkDO rework : list) {
            EngReworkRespVO respVO = BeanUtils.toBean(rework, EngReworkRespVO.class);
            fillReworkNames(respVO);
            ErpProjectDO project = projectMap.get(rework.getProjectId());
            if (project != null) {
                respVO.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(rework.getContractId());
            if (contract != null) {
                respVO.setContractNo(contract.getNo());
            }
            ErpSupplierDO supplier = supplierMap.get(rework.getSupplierId());
            if (supplier != null) {
                respVO.setSupplierName(supplier.getName());
            }
            ErpTeamDO team = teamMap.get(rework.getTeamId());
            if (team != null) {
                respVO.setTeamName(team.getName());
            }
            ErpWorkerDO worker = workerMap.get(rework.getWorkerId());
            if (worker != null) {
                respVO.setWorkerName(worker.getName());
            }
            ErpFinMeasurementDO measurement = measurementMap.get(rework.getMeasurementId());
            if (measurement != null) {
                respVO.setMeasurementNo(measurement.getNo());
            }
            result.add(respVO);
        }
        fillConfirmUserNames(list, result);
        return result;
    }

    private EngReworkRespVO buildReworkRespVO(ErpEngReworkDO rework) {
        EngReworkRespVO respVO = BeanUtils.toBean(rework, EngReworkRespVO.class);
        fillReworkNames(respVO);
        ErpProjectDO project = projectService.getProjectList(Collections.singleton(rework.getProjectId()))
                .stream().findFirst().orElse(null);
        if (project != null) {
            respVO.setProjectName(project.getName());
        }
        ErpContractDO contract = rework.getContractId() != null
                ? contractMapper.selectById(rework.getContractId()) : null;
        if (contract != null) {
            respVO.setContractNo(contract.getNo());
        }
        ErpSupplierDO supplier = rework.getSupplierId() != null
                ? erpAdapter.getSupplier(rework.getSupplierId()) : null;
        if (supplier != null) {
            respVO.setSupplierName(supplier.getName());
        }
        if (rework.getTeamId() != null) {
            ErpTeamDO team = teamService.getTeamList(Collections.singleton(rework.getTeamId()))
                    .stream().findFirst().orElse(null);
            if (team != null) {
                respVO.setTeamName(team.getName());
            }
        }
        if (rework.getWorkerId() != null) {
            ErpWorkerDO worker = workerService.getWorkerList(Collections.singleton(rework.getWorkerId()))
                    .stream().findFirst().orElse(null);
            if (worker != null) {
                respVO.setWorkerName(worker.getName());
            }
        }
        if (rework.getMeasurementId() != null) {
            ErpFinMeasurementDO measurement = measurementMapper.selectById(rework.getMeasurementId());
            if (measurement != null) {
                respVO.setMeasurementNo(measurement.getNo());
            }
        }
        fillConfirmUserNames(Collections.singletonList(rework),
                Collections.singletonList(respVO));
        return respVO;
    }

    private void fillConfirmUserNames(List<ErpEngReworkDO> reworks,
                                      List<EngReworkRespVO> result) {
        Set<Long> confirmUserIds = convertSet(reworks, ErpEngReworkDO::getConfirmUserId);
        confirmUserIds.remove(null);
        Map<Long, String> confirmUserNicknameMap =
                confirmUserSupport.resolveUserNicknameMap(confirmUserIds);
        for (int i = 0; i < reworks.size(); i++) {
            ErpEngReworkDO rework = reworks.get(i);
            EngReworkRespVO respVO = result.get(i);
            respVO.setConfirmUserId(rework.getConfirmUserId());
            respVO.setConfirmedBy(confirmUserSupport.resolveDisplayConfirmedBy(
                    rework.getConfirmUserId(), rework.getConfirmedBy(), confirmUserNicknameMap));
        }
    }

    private List<EngReworkItemRespVO> buildReworkItemRespVOList(List<ErpEngReworkItemDO> items) {
        List<EngReworkItemRespVO> result = new ArrayList<>(items.size());
        for (ErpEngReworkItemDO item : items) {
            EngReworkItemRespVO respVO = BeanUtils.toBean(item, EngReworkItemRespVO.class);
            respVO.setPricingSourceName(resolvePricingSourceName(item.getPricingSource()));
            result.add(respVO);
        }
        return result;
    }

    private void fillReworkNames(EngReworkRespVO respVO) {
        respVO.setLiabilityTypeName(resolveLiabilityName(respVO.getLiabilityType()));
        respVO.setStatusName(resolveStatusName(respVO.getStatus()));
        respVO.setUndeductedAmount(normalizeAmount(nullToZero(respVO.getTotalAmount())
                .subtract(nullToZero(respVO.getDeductAmount()))));
    }

    private static String resolveLiabilityName(String liabilityType) {
        for (EngReworkLiabilityEnum value : EngReworkLiabilityEnum.values()) {
            if (value.getType().equals(liabilityType)) {
                return value.getName();
            }
        }
        return "";
    }

    private static String resolveStatusName(Integer status) {
        for (EngReworkStatusEnum value : EngReworkStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return "";
    }

    private static String resolvePricingSourceName(String pricingSource) {
        for (MeasurementPricingSourceEnum value : MeasurementPricingSourceEnum.values()) {
            if (value.getSource().equals(pricingSource)) {
                return value.getName();
            }
        }
        return "";
    }

    private static BigDecimal sumItemAmounts(List<ErpEngReworkItemDO> items) {
        BigDecimal total = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        for (ErpEngReworkItemDO item : items) {
            total = total.add(item.getAmount());
        }
        return total;
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeQuantity(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
