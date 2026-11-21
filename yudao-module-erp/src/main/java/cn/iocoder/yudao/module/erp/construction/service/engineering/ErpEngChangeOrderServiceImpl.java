package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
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
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserNickname;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ALREADY_MEASURED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ATTACHMENT_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_CONFIRM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_CONTRACT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_CONTRACT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_DELETE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ITEM_DIRECTION_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ITEMS_EMPTY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_MEASUREMENT_CLAIM_FAILED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_UNCONFIRM_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_UPDATE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_VOID_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_DISABLED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_BELONG_CONTRACT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.QUOTA_NOT_EXISTS;

/**
 * erp 变更签证单 Service 实现类
 */
@Service
@Validated
public class ErpEngChangeOrderServiceImpl implements ErpEngChangeOrderService {

    private static final int AMOUNT_SCALE = 6;
    private static final int MONEY_SCALE = 2;
    private static final int DIRECTION_ADD = 1;
    private static final int DIRECTION_SUBTRACT = -1;

    @Resource
    private ErpEngChangeOrderMapper changeOrderMapper;
    @Resource
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Resource
    private ErpEngQuotaMapper quotaMapper;
    @Resource
    private ErpFinAttachmentMapper attachmentMapper;
    @Resource
    private ErpFinMeasurementMapper measurementMapper;
    @Resource
    private ErpBoqItemService boqItemService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    // ========== 管理后台 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createChangeOrder(EngChangeOrderSaveReqVO createReqVO) {
        // 1. 校验项目/合同/明细并汇总带符号净额
        ErpEngChangeOrderDO order = buildChangeOrderDO(createReqVO);
        List<ErpEngChangeOrderItemDO> items = buildChangeOrderItems(null, createReqVO.getProjectId(),
                createReqVO.getContractId(), createReqVO.getItems());
        order.setTotalAmount(sumItemAmounts(items));
        order.setNo(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX));
        order.setStatus(EngChangeStatusEnum.DRAFT.getStatus());
        order.setConfirmedBy("");
        // 2. 插入单头与明细
        changeOrderMapper.insert(order);
        saveChangeOrderItems(order.getId(), items);
        // 3. 附件整体替换
        replaceAttachments(order.getId(), createReqVO.getAttachments());
        return order.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndConfirmChangeOrder(EngChangeOrderSaveReqVO createReqVO) {
        Long id = createChangeOrder(createReqVO);
        confirmChangeOrder(id);
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateChangeOrder(EngChangeOrderSaveReqVO updateReqVO) {
        // 1. 行锁并校验草稿
        ErpEngChangeOrderDO oldOrder = changeOrderMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldOrder == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (!EngChangeStatusEnum.DRAFT.getStatus().equals(oldOrder.getStatus())) {
            throw exception(CHANGE_ORDER_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        // 2. 校验项目/合同/明细并汇总
        ErpEngChangeOrderDO updateObj = buildChangeOrderDO(updateReqVO);
        List<ErpEngChangeOrderItemDO> items = buildChangeOrderItems(updateReqVO.getId(),
                updateReqVO.getProjectId(), updateReqVO.getContractId(), updateReqVO.getItems());
        updateObj.setId(updateReqVO.getId());
        updateObj.setNo(null);
        updateObj.setTotalAmount(sumItemAmounts(items));
        // 3. 更新单头，整体替换明细与附件
        changeOrderMapper.updateById(updateObj);
        changeOrderItemMapper.deleteByChangeOrderId(updateReqVO.getId());
        saveChangeOrderItems(updateReqVO.getId(), items);
        replaceAttachments(updateReqVO.getId(), updateReqVO.getAttachments());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteChangeOrder(Long id) {
        // 1. 行锁并校验草稿
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (!EngChangeStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_DELETE_FAIL_STATUS, id);
        }
        // 2. 逻辑删除单头、明细与附件
        changeOrderMapper.deleteById(id);
        changeOrderItemMapper.deleteByChangeOrderId(id);
        attachmentMapper.deleteByBiz(DocumentBizTypeConstants.CHANGE_ORDER, id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmChangeOrder(Long id) {
        // 1. 行锁并校验草稿
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (!EngChangeStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_CONFIRM_FAIL_STATUS, id);
        }
        if (CollUtil.isEmpty(getChangeOrderItems(id))) {
            throw exception(CHANGE_ORDER_ITEMS_EMPTY);
        }
        // 2. 条件状态 0 -> 10，维护确认时间与确认人
        LocalDateTime confirmTime = LocalDateTime.now();
        String confirmedBy = StrUtil.blankToDefault(getLoginUserNickname(), "");
        int updated = changeOrderMapper.update(null, new LambdaUpdateWrapper<ErpEngChangeOrderDO>()
                .eq(ErpEngChangeOrderDO::getId, id)
                .eq(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.DRAFT.getStatus())
                .set(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.CONFIRMED.getStatus())
                .set(ErpEngChangeOrderDO::getConfirmTime, confirmTime)
                .set(ErpEngChangeOrderDO::getConfirmedBy, confirmedBy));
        if (updated == 0) {
            throw exception(CHANGE_ORDER_CONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmChangeOrder(Long id) {
        // 1. 行锁；已导入计量单严禁反确认
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (order.getMeasurementId() != null) {
            throw exception(CHANGE_ORDER_ALREADY_MEASURED, id);
        }
        if (!EngChangeStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_UNCONFIRM_FAIL_STATUS, id);
        }
        // 2. 条件状态 10 -> 0，清空确认时间与确认人（confirmed_by 非空约束，置空串）
        int updated = changeOrderMapper.update(null, new LambdaUpdateWrapper<ErpEngChangeOrderDO>()
                .eq(ErpEngChangeOrderDO::getId, id)
                .eq(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngChangeOrderDO::getMeasurementId)
                .set(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.DRAFT.getStatus())
                .set(ErpEngChangeOrderDO::getConfirmTime, null)
                .set(ErpEngChangeOrderDO::getConfirmedBy, ""));
        if (updated == 0) {
            throw exception(CHANGE_ORDER_UNCONFIRM_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidChangeOrder(Long id) {
        // 1. 行锁；已导入计量单严禁作废
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (order.getMeasurementId() != null) {
            throw exception(CHANGE_ORDER_ALREADY_MEASURED, id);
        }
        if (!EngChangeStatusEnum.DRAFT.getStatus().equals(order.getStatus())
                && !EngChangeStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_VOID_FAIL_STATUS, id);
        }
        // 2. 条件状态 0/10 -> 40
        int updated = changeOrderMapper.update(null, new LambdaUpdateWrapper<ErpEngChangeOrderDO>()
                .eq(ErpEngChangeOrderDO::getId, id)
                .in(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.DRAFT.getStatus(),
                        EngChangeStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngChangeOrderDO::getMeasurementId)
                .set(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.VOID.getStatus()));
        if (updated == 0) {
            throw exception(CHANGE_ORDER_VOID_FAIL_STATUS, id);
        }
    }

    @Override
    public EngChangeOrderRespVO getChangeOrderDetail(Long id) {
        ErpEngChangeOrderDO order = getChangeOrder(id);
        List<ErpEngChangeOrderItemDO> items = getChangeOrderItems(id);
        List<ErpFinAttachmentDO> attachments = attachmentMapper.selectListByBiz(
                DocumentBizTypeConstants.CHANGE_ORDER, id);
        EngChangeOrderRespVO respVO = BeanUtils.toBean(order, EngChangeOrderRespVO.class);
        fillChangeOrderNames(respVO);
        ErpProjectDO project = projectService.getProjectList(Collections.singleton(order.getProjectId()))
                .stream().findFirst().orElse(null);
        if (project != null) {
            respVO.setProjectName(project.getName());
        }
        ErpContractDO contract = contractMapper.selectById(order.getContractId());
        if (contract != null) {
            respVO.setContractNo(contract.getNo());
        }
        respVO.setItems(buildChangeOrderItemRespVOList(items));
        respVO.setAttachments(BeanUtils.toBean(attachments, EngChangeOrderAttachmentRespVO.class));
        return respVO;
    }

    @Override
    public PageResult<EngChangeOrderRespVO> getChangeOrderPage(EngChangeOrderPageReqVO pageReqVO) {
        PageResult<ErpEngChangeOrderDO> pageResult = changeOrderMapper.selectPage(pageReqVO);
        return new PageResult<>(buildChangeOrderRespVOList(pageResult.getList(), false), pageResult.getTotal());
    }

    @Override
    public List<EngChangeOrderRespVO> getUnmeasuredChangeOrderList(Long contractId, Long projectId) {
        return buildChangeOrderRespVOList(getUnmeasuredList(contractId, projectId), true);
    }

    // ========== 附件 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createChangeOrderAttachment(EngChangeOrderAttachmentSaveReqVO createReqVO) {
        // 1. 行锁校验变更签证单：草稿可传；已确认但尚未导入计量可补充证据；已计量/已作废禁止再改
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(createReqVO.getBizId());
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        boolean draft = EngChangeStatusEnum.DRAFT.getStatus().equals(order.getStatus());
        boolean confirmedUnmeasured = EngChangeStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())
                && order.getMeasurementId() == null;
        if (!draft && !confirmedUnmeasured) {
            throw exception(CHANGE_ORDER_ATTACHMENT_STATUS_INVALID, order.getId());
        }
        // 2. 插入附件，bizType 固定 CHANGE_ORDER
        ErpFinAttachmentDO attachment = BeanUtils.toBean(createReqVO, ErpFinAttachmentDO.class);
        attachment.setId(null);
        attachment.setBizType(DocumentBizTypeConstants.CHANGE_ORDER);
        attachment.setBizId(order.getId());
        attachmentMapper.insert(attachment);
        return attachment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteChangeOrderAttachment(Long id) {
        ErpFinAttachmentDO attachment = attachmentMapper.selectById(id);
        if (attachment == null
                || !DocumentBizTypeConstants.CHANGE_ORDER.equals(attachment.getBizType())) {
            throw exception(CHANGE_ORDER_ITEM_INVALID, id);
        }
        // 仅草稿可删除附件：确认后附件作为计量依据，不允许移除
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(attachment.getBizId());
        if (order == null || !EngChangeStatusEnum.DRAFT.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_ATTACHMENT_STATUS_INVALID, attachment.getBizId());
        }
        attachmentMapper.deleteById(id);
    }

    @Override
    public List<EngChangeOrderAttachmentRespVO> getChangeOrderAttachmentList(Long changeOrderId) {
        getChangeOrder(changeOrderId);
        return BeanUtils.toBean(
                attachmentMapper.selectListByBiz(DocumentBizTypeConstants.CHANGE_ORDER, changeOrderId),
                EngChangeOrderAttachmentRespVO.class);
    }

    // ========== 月度计量跨服务契约 ==========

    @Override
    public ErpEngChangeOrderDO getChangeOrder(Long id) {
        ErpEngChangeOrderDO order = id != null ? changeOrderMapper.selectById(id) : null;
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        return order;
    }

    @Override
    public List<ErpEngChangeOrderItemDO> getChangeOrderItems(Long changeOrderId) {
        return changeOrderItemMapper.selectListByChangeOrderId(changeOrderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngChangeOrderDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                                  Long currentMeasurementId) {
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (!Objects.equals(order.getContractId(), contractId)
                || !Objects.equals(order.getProjectId(), projectId)) {
            throw exception(CHANGE_ORDER_CONTRACT_MISMATCH, id);
        }
        if (!EngChangeStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_STATUS_INVALID, id, order.getStatus());
        }
        boolean claimedBySelf = currentMeasurementId != null
                && Objects.equals(order.getMeasurementId(), currentMeasurementId);
        if (order.getMeasurementId() != null && !claimedBySelf) {
            throw exception(CHANGE_ORDER_ALREADY_MEASURED, id);
        }
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpEngChangeOrderDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        // 1. 加行锁校验存在、项目/合同与状态
        ErpEngChangeOrderDO order = changeOrderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw exception(CHANGE_ORDER_NOT_EXISTS);
        }
        if (!Objects.equals(order.getContractId(), contractId)
                || !Objects.equals(order.getProjectId(), projectId)) {
            throw exception(CHANGE_ORDER_CONTRACT_MISMATCH, id);
        }
        if (!EngChangeStatusEnum.CONFIRMED.getStatus().equals(order.getStatus())) {
            throw exception(CHANGE_ORDER_STATUS_INVALID, id, order.getStatus());
        }
        if (order.getMeasurementId() != null) {
            throw exception(CHANGE_ORDER_ALREADY_MEASURED, id);
        }
        // 2. 原子条件 UPDATE，并发下影响行数必须为 1
        int updated = changeOrderMapper.claimForMeasurement(id, measurementId, contractId, projectId);
        if (updated != 1) {
            throw exception(CHANGE_ORDER_MEASUREMENT_CLAIM_FAILED, id);
        }
        return changeOrderMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseForMeasurement(Long measurementId) {
        if (measurementId != null) {
            changeOrderMapper.releaseForMeasurement(measurementId);
        }
    }

    @Override
    public List<ErpEngChangeOrderDO> getUnmeasuredList(Long contractId, Long projectId) {
        return changeOrderMapper.selectUnmeasuredList(contractId, projectId);
    }

    // ========== 内部构造与校验 ==========

    /**
     * 校验项目、业主合同并构造单头字段（不含明细金额汇总）
     */
    private ErpEngChangeOrderDO buildChangeOrderDO(EngChangeOrderSaveReqVO reqVO) {
        // 1. 项目必须存在
        projectService.validateProjectExists(reqVO.getProjectId());
        // 2. 合同必须属于该项目、已生效且为业主合同/补充协议
        validateOwnerContract(reqVO.getProjectId(), reqVO.getContractId());
        // 3. 单头字段
        return ErpEngChangeOrderDO.builder()
                .projectId(reqVO.getProjectId())
                .contractId(reqVO.getContractId())
                .changeType(reqVO.getChangeType())
                .title(StrUtil.blankToDefault(reqVO.getTitle(), ""))
                .occurDate(reqVO.getOccurDate())
                .periodYm(reqVO.getPeriodYm())
                .reason(StrUtil.blankToDefault(reqVO.getReason(), ""))
                .remark(StrUtil.blankToDefault(reqVO.getRemark(), ""))
                .build();
    }

    /**
     * 构建变更签证明细：BOQ 校验可计量并快照，QUOTA 校验启用并快照；行金额带方向符号
     */
    private List<ErpEngChangeOrderItemDO> buildChangeOrderItems(Long changeOrderId, Long projectId,
                                                               Long contractId,
                                                               List<EngChangeOrderItemSaveReqVO> itemReqVOs) {
        if (CollUtil.isEmpty(itemReqVOs)) {
            throw exception(CHANGE_ORDER_ITEMS_EMPTY);
        }
        List<ErpEngChangeOrderItemDO> items = new ArrayList<>(itemReqVOs.size());
        for (int i = 0; i < itemReqVOs.size(); i++) {
            EngChangeOrderItemSaveReqVO itemReqVO = itemReqVOs.get(i);
            int index = i + 1;
            // 1. 方向 ∈ {1, -1}
            Integer direction = itemReqVO.getDirection();
            if (!Objects.equals(direction, DIRECTION_ADD) && !Objects.equals(direction, DIRECTION_SUBTRACT)) {
                throw exception(CHANGE_ORDER_ITEM_DIRECTION_INVALID, direction);
            }
            // 2. 数量 > 0（按落库精度归一化后校验）
            BigDecimal quantity = normalizeQuantity(itemReqVO.getQuantity());
            if (quantity.signum() <= 0) {
                throw exception(CHANGE_ORDER_ITEM_INVALID, index);
            }
            // 3. 计价来源与快照
            String pricingSource = itemReqVO.getPricingSource();
            String itemCode;
            String itemName;
            String spec;
            String material;
            String unit;
            BigDecimal unitPrice;
            Long boqItemId = null;
            Long quotaId = null;
            if (MeasurementPricingSourceEnum.BOQ.getSource().equals(pricingSource)) {
                if (itemReqVO.getBoqItemId() == null) {
                    throw exception(CHANGE_ORDER_ITEM_INVALID, index);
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
                    // 定额归属当前项目/合同（兼容历史 contractId = 0 公共定额）
                    if (quota.getContractId() != null && quota.getContractId() != 0
                            && (!Objects.equals(quota.getProjectId(), projectId)
                            || !Objects.equals(quota.getContractId(), contractId))) {
                        throw exception(QUOTA_NOT_BELONG_CONTRACT, quota.getId());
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
                // 协商定价：不关联清单/定额，直接按工作内容 + 协商单价录入
                itemCode = itemReqVO.getItemCode();
                itemName = itemReqVO.getItemName();
                spec = itemReqVO.getSpec();
                material = itemReqVO.getMaterial();
                unit = itemReqVO.getUnit();
                unitPrice = itemReqVO.getUnitPrice();
            } else {
                throw exception(CHANGE_ORDER_ITEM_INVALID, index);
            }
            // 4. 名称必填、单价 >= 0，金额 = direction × round(quantity × unit_price, 2)
            if (StrUtil.isBlank(itemName) || unitPrice == null) {
                throw exception(CHANGE_ORDER_ITEM_INVALID, index);
            }
            BigDecimal normalizedUnitPrice = normalizeAmount(unitPrice);
            if (normalizedUnitPrice.signum() < 0) {
                throw exception(CHANGE_ORDER_AMOUNT_INVALID);
            }
            BigDecimal amount = quantity.multiply(normalizedUnitPrice)
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(direction));
            // 5. 组装明细
            items.add(ErpEngChangeOrderItemDO.builder()
                    .changeOrderId(changeOrderId)
                    .projectId(projectId)
                    .direction(direction)
                    .pricingSource(pricingSource)
                    .boqItemId(boqItemId)
                    .quotaId(quotaId)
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

    private void saveChangeOrderItems(Long changeOrderId, List<ErpEngChangeOrderItemDO> items) {
        for (ErpEngChangeOrderItemDO item : items) {
            item.setId(null);
            item.setChangeOrderId(changeOrderId);
            changeOrderItemMapper.insert(item);
        }
    }

    private void replaceAttachments(Long changeOrderId, List<EngChangeOrderAttachmentSaveReqVO> attachments) {
        attachmentMapper.deleteByBiz(DocumentBizTypeConstants.CHANGE_ORDER, changeOrderId);
        if (CollUtil.isEmpty(attachments)) {
            return;
        }
        for (EngChangeOrderAttachmentSaveReqVO attachmentReqVO : attachments) {
            ErpFinAttachmentDO attachment = BeanUtils.toBean(attachmentReqVO, ErpFinAttachmentDO.class);
            attachment.setId(null);
            attachment.setBizType(DocumentBizTypeConstants.CHANGE_ORDER);
            attachment.setBizId(changeOrderId);
            attachmentMapper.insert(attachment);
        }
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

    // ========== 内部转换 ==========

    private List<EngChangeOrderRespVO> buildChangeOrderRespVOList(List<ErpEngChangeOrderDO> list,
                                                                  boolean includeItems) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量填充项目名与合同编码
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpEngChangeOrderDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> contractIds = convertSet(list, ErpEngChangeOrderDO::getContractId);
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? new HashMap<>()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        // 1.1 批量填充已导入计量单号
        Set<Long> measurementIds = convertSet(list, ErpEngChangeOrderDO::getMeasurementId);
        Map<Long, ErpFinMeasurementDO> measurementMap = measurementIds.isEmpty() ? Collections.emptyMap()
                : convertMap(measurementMapper.selectBatchIds(measurementIds), ErpFinMeasurementDO::getId);
        // 2. 按需批量加载明细
        Map<Long, List<ErpEngChangeOrderItemDO>> itemMap = new HashMap<>();
        if (includeItems) {
            for (ErpEngChangeOrderItemDO item : changeOrderItemMapper.selectListByChangeOrderIds(
                    convertSet(list, ErpEngChangeOrderDO::getId))) {
                itemMap.computeIfAbsent(item.getChangeOrderId(), key -> new ArrayList<>()).add(item);
            }
        }
        // 3. 组装 VO
        List<EngChangeOrderRespVO> result = new ArrayList<>(list.size());
        for (ErpEngChangeOrderDO order : list) {
            EngChangeOrderRespVO respVO = BeanUtils.toBean(order, EngChangeOrderRespVO.class);
            fillChangeOrderNames(respVO);
            ErpProjectDO project = projectMap.get(order.getProjectId());
            if (project != null) {
                respVO.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(order.getContractId());
            if (contract != null) {
                respVO.setContractNo(contract.getNo());
            }
            ErpFinMeasurementDO measurement = measurementMap.get(order.getMeasurementId());
            if (measurement != null) {
                respVO.setMeasurementNo(measurement.getNo());
            }
            if (includeItems) {
                respVO.setItems(buildChangeOrderItemRespVOList(
                        itemMap.getOrDefault(order.getId(), Collections.emptyList())));
            }
            result.add(respVO);
        }
        return result;
    }

    private List<EngChangeOrderItemRespVO> buildChangeOrderItemRespVOList(
            List<ErpEngChangeOrderItemDO> items) {
        List<EngChangeOrderItemRespVO> result = new ArrayList<>(items.size());
        for (ErpEngChangeOrderItemDO item : items) {
            EngChangeOrderItemRespVO respVO = BeanUtils.toBean(item, EngChangeOrderItemRespVO.class);
            respVO.setDirectionName(Objects.equals(item.getDirection(), DIRECTION_SUBTRACT) ? "核减" : "增项");
            respVO.setPricingSourceName(resolvePricingSourceName(item.getPricingSource()));
            result.add(respVO);
        }
        return result;
    }

    private void fillChangeOrderNames(EngChangeOrderRespVO respVO) {
        respVO.setChangeTypeName(resolveChangeTypeName(respVO.getChangeType()));
        respVO.setStatusName(resolveStatusName(respVO.getStatus()));
    }

    private static String resolveChangeTypeName(String changeType) {
        for (EngChangeTypeEnum value : EngChangeTypeEnum.values()) {
            if (value.getType().equals(changeType)) {
                return value.getName();
            }
        }
        return "";
    }

    private static String resolveStatusName(Integer status) {
        for (EngChangeStatusEnum value : EngChangeStatusEnum.values()) {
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

    private static BigDecimal sumItemAmounts(List<ErpEngChangeOrderItemDO> items) {
        BigDecimal total = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        for (ErpEngChangeOrderItemDO item : items) {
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
