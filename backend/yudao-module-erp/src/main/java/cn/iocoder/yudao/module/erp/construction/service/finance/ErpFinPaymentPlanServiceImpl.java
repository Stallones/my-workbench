package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentPlanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentPlanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentPlanStageEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentPlanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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
 * erp 付款计划 Service 实现类
 *
 * 生成应收：锁计划 -> 校验未执行/金额>0 -> 生成应收 -> 回写 status=10、receivable_id。
 * 计划阶段到应收来源映射：ADVANCE->ADVANCE、SETTLEMENT->SETTLEMENT、RETAINAGE->RETAINAGE、其余->OTHER。
 */
@Service
@Validated
public class ErpFinPaymentPlanServiceImpl implements ErpFinPaymentPlanService {

    private static final int AMOUNT_SCALE = 6;
    private static final int RATE_SCALE = 6;
    private static final BigDecimal PERCENT_MIN = BigDecimal.ZERO;
    private static final BigDecimal PERCENT_MAX = BigDecimal.ONE;

    @Resource
    private ErpFinPaymentPlanMapper paymentPlanMapper;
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
    public Long createPaymentPlan(PaymentPlanSaveReqVO createReqVO) {
        // 1. 校验阶段/金额/到期日/比例，合同必须生效且同项目
        validatePlanFields(createReqVO);
        validateContract(createReqVO.getProjectId(), createReqVO.getContractId());
        // 2. 插入：单号后端生成，忽略请求值；初始未执行
        ErpFinPaymentPlanDO plan = BeanUtils.toBean(createReqVO, ErpFinPaymentPlanDO.class);
        plan.setId(null);
        plan.setNo(noRedisDAO.generate(ErpNoRedisDAO.PAYMENT_PLAN_NO_PREFIX));
        plan.setAmount(normalizeAmount(createReqVO.getAmount()));
        plan.setPercent(normalizePercent(createReqVO.getPercent()));
        plan.setStatus(PaymentPlanStatusEnum.PENDING.getStatus());
        plan.setReceivableId(null);
        plan.setSort(createReqVO.getSort() != null ? createReqVO.getSort() : 0);
        paymentPlanMapper.insert(plan);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT_PLAN, plan.getId(), "CREATE",
                null, plan.getStatus(), null, null, null);
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePaymentPlan(PaymentPlanSaveReqVO updateReqVO) {
        // 1. 加锁并校验仅未执行、未关联应收可改
        ErpFinPaymentPlanDO oldPlan = validatePlanEditable(updateReqVO.getId(),
                PAYMENT_PLAN_UPDATE_FAIL_LINKED);
        // 2. 校验字段与合同
        validatePlanFields(updateReqVO);
        validateContract(updateReqVO.getProjectId(), updateReqVO.getContractId());
        // 3. 更新业务字段，单号/状态/应收关联保持不变
        ErpFinPaymentPlanDO updateObj = new ErpFinPaymentPlanDO();
        updateObj.setId(oldPlan.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setContractId(updateReqVO.getContractId());
        updateObj.setPlanStage(updateReqVO.getPlanStage());
        updateObj.setPlanName(updateReqVO.getPlanName());
        updateObj.setDueDate(updateReqVO.getDueDate());
        updateObj.setAmount(normalizeAmount(updateReqVO.getAmount()));
        updateObj.setPercent(normalizePercent(updateReqVO.getPercent()));
        updateObj.setPaymentCondition(updateReqVO.getPaymentCondition());
        // 排序仅在请求显式传入时更新，避免 null 被当成 0 重置
        if (updateReqVO.getSort() != null) {
            updateObj.setSort(updateReqVO.getSort());
        }
        updateObj.setRemark(updateReqVO.getRemark());
        paymentPlanMapper.updateById(updateObj);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT_PLAN, oldPlan.getId(), "UPDATE",
                PaymentPlanStatusEnum.PENDING.getStatus(), PaymentPlanStatusEnum.PENDING.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePaymentPlan(Long id) {
        // 1. 加锁并校验仅未执行、未关联应收可删
        ErpFinPaymentPlanDO plan = validatePlanEditable(id, PAYMENT_PLAN_DELETE_FAIL_LINKED);
        // 2. 带状态条件逻辑删除，避免并发生成后仍删除
        int deleted = paymentPlanMapper.delete(new LambdaQueryWrapper<ErpFinPaymentPlanDO>()
                .eq(ErpFinPaymentPlanDO::getId, plan.getId())
                .eq(ErpFinPaymentPlanDO::getStatus, PaymentPlanStatusEnum.PENDING.getStatus())
                .isNull(ErpFinPaymentPlanDO::getReceivableId));
        if (deleted == 0) {
            throw exception(PAYMENT_PLAN_DELETE_FAIL_LINKED, id);
        }
    }

    @Override
    public PaymentPlanRespVO getPaymentPlan(Long id) {
        ErpFinPaymentPlanDO plan = paymentPlanMapper.selectById(id);
        if (plan == null) {
            throw exception(PAYMENT_PLAN_NOT_EXISTS);
        }
        return buildPlanRespVOList(Collections.singletonList(plan)).get(0);
    }

    @Override
    public PageResult<PaymentPlanRespVO> getPaymentPlanPage(PaymentPlanPageReqVO pageReqVO) {
        PageResult<ErpFinPaymentPlanDO> pageResult = paymentPlanMapper.selectPage(pageReqVO,
                new LambdaQueryWrapperX<ErpFinPaymentPlanDO>()
                        .eqIfPresent(ErpFinPaymentPlanDO::getProjectId, pageReqVO.getProjectId())
                        .eqIfPresent(ErpFinPaymentPlanDO::getContractId, pageReqVO.getContractId())
                        .eqIfPresent(ErpFinPaymentPlanDO::getPlanStage, pageReqVO.getPlanStage())
                        .eqIfPresent(ErpFinPaymentPlanDO::getStatus, pageReqVO.getStatus())
                        .betweenIfPresent(ErpFinPaymentPlanDO::getDueDate, pageReqVO.getDueDate())
                        .orderByAsc(ErpFinPaymentPlanDO::getDueDate)
                        .orderByAsc(ErpFinPaymentPlanDO::getSort)
                        .orderByAsc(ErpFinPaymentPlanDO::getId));
        return new PageResult<>(buildPlanRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpFinReceivableDO generateReceivable(Long id) {
        // 1. 锁计划，必须未执行且未关联应收（重复生成幂等报错）
        ErpFinPaymentPlanDO plan = paymentPlanMapper.selectByIdForUpdate(id);
        if (plan == null) {
            throw exception(PAYMENT_PLAN_NOT_EXISTS);
        }
        if (!Objects.equals(plan.getStatus(), PaymentPlanStatusEnum.PENDING.getStatus())
                || plan.getReceivableId() != null) {
            throw exception(PAYMENT_PLAN_GENERATE_FAIL_STATUS, id);
        }
        // 2. 校验金额、到期日与合同
        BigDecimal amount = normalizeAmount(plan.getAmount());
        if (amount.signum() <= 0) {
            throw exception(PAYMENT_PLAN_AMOUNT_INVALID);
        }
        if (plan.getDueDate() == null) {
            throw exception(PAYMENT_PLAN_DUE_DATE_INVALID);
        }
        ErpContractDO contract = validateContract(plan.getProjectId(), plan.getContractId());
        // 3. 按阶段映射应收来源，到期日取计划到期日（dueDateSource=PLAN）
        ReceivableSourceTypeEnum sourceType = resolveReceivableSourceType(plan.getPlanStage());
        ErpFinReceivableDO receivable = createReceivableFromPlan(plan, contract, sourceType, amount);
        // 4. 回写计划：已生成应收
        plan.setStatus(PaymentPlanStatusEnum.GENERATED.getStatus());
        plan.setReceivableId(receivable.getId());
        paymentPlanMapper.updateById(plan);
        // 5. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.PAYMENT_PLAN, plan.getId(), "GENERATE",
                PaymentPlanStatusEnum.PENDING.getStatus(), PaymentPlanStatusEnum.GENERATED.getStatus(),
                null, "生成应收 " + receivable.getNo(), null);
        return receivable;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPlanByReceivableId(Long receivableId) {
        if (receivableId == null) {
            return;
        }
        // 1. 查询关联该应收的计划；无关联时幂等返回
        List<ErpFinPaymentPlanDO> plans = paymentPlanMapper.selectList(
                new LambdaQueryWrapper<ErpFinPaymentPlanDO>()
                        .eq(ErpFinPaymentPlanDO::getReceivableId, receivableId));
        if (CollUtil.isEmpty(plans)) {
            return;
        }
        // 2. 逐个加锁回置，保持与生成时相同的单行锁粒度
        for (ErpFinPaymentPlanDO candidate : plans) {
            ErpFinPaymentPlanDO plan = paymentPlanMapper.selectByIdForUpdate(candidate.getId());
            if (plan == null
                    || !Objects.equals(plan.getReceivableId(), receivableId)
                    || !Objects.equals(plan.getStatus(), PaymentPlanStatusEnum.GENERATED.getStatus())) {
                continue;
            }
            // 显式 UpdateWrapper 才能把 receivable_id 置空（updateById 默认忽略 null 字段）
            int updated = paymentPlanMapper.update(null,
                    new LambdaUpdateWrapper<ErpFinPaymentPlanDO>()
                            .eq(ErpFinPaymentPlanDO::getId, plan.getId())
                            .eq(ErpFinPaymentPlanDO::getReceivableId, receivableId)
                            .set(ErpFinPaymentPlanDO::getStatus,
                                    PaymentPlanStatusEnum.PENDING.getStatus())
                            .set(ErpFinPaymentPlanDO::getReceivableId, null));
            if (updated == 0) {
                continue;
            }
            plan.setStatus(PaymentPlanStatusEnum.PENDING.getStatus());
            plan.setReceivableId(null);
            documentEventService.record(DocumentBizTypeConstants.PAYMENT_PLAN, plan.getId(), "UPDATE",
                    PaymentPlanStatusEnum.GENERATED.getStatus(), PaymentPlanStatusEnum.PENDING.getStatus(),
                    null, "应收作废回置", null);
        }
    }

    /**
     * 生成计划来源应收。
     *
     * 所有阶段均直接落库：source_id/source_no 留空，只写 payment_plan_id，避免与
     * RETAINAGE 释放单等真实源单的 source_id 命名空间冲突；计划行锁 + 状态校验作为幂等。
     */
    private ErpFinReceivableDO createReceivableFromPlan(ErpFinPaymentPlanDO plan,
                                                              ErpContractDO contract,
                                                              ReceivableSourceTypeEnum sourceType,
                                                              BigDecimal amount) {
        ErpFinReceivableDO receivable = ErpFinReceivableDO.builder()
                .no(noRedisDAO.generate(ErpNoRedisDAO.RECEIVABLE_NO_PREFIX))
                .projectId(plan.getProjectId())
                .contractId(plan.getContractId())
                .customerId(resolveCustomerId(contract))
                .sourceType(sourceType.getSourceType())
                .sourceId(null)
                .sourceNo(null)
                .receivableDate(LocalDate.now())
                .dueDate(plan.getDueDate())
                .dueDateSource(DueDateSourceEnum.PLAN.getDueDateSource())
                .paymentPlanId(plan.getId())
                .amount(amount)
                .receivedAmount(zero())
                .unreceivedAmount(amount)
                .status(ReceivableStatusEnum.PENDING.getStatus())
                .remark("付款计划 " + plan.getNo())
                .build();
        receivableMapper.insert(receivable);
        documentEventService.record(DocumentBizTypeConstants.RECEIVABLE, receivable.getId(), "CREATE",
                null, receivable.getStatus(), null, null, null);
        return receivable;
    }

    private ErpFinPaymentPlanDO validatePlanEditable(Long id, ErrorCode linkedErrorCode) {
        ErpFinPaymentPlanDO plan = paymentPlanMapper.selectByIdForUpdate(id);
        if (plan == null) {
            throw exception(PAYMENT_PLAN_NOT_EXISTS);
        }
        if (plan.getReceivableId() != null) {
            throw exception(linkedErrorCode, id);
        }
        if (!Objects.equals(plan.getStatus(), PaymentPlanStatusEnum.PENDING.getStatus())) {
            throw exception(PAYMENT_PLAN_STATUS_INVALID, plan.getStatus());
        }
        return plan;
    }

    private void validatePlanFields(PaymentPlanSaveReqVO reqVO) {
        if (!PaymentPlanStageEnum.isValid(reqVO.getPlanStage())) {
            throw exception(PAYMENT_PLAN_STAGE_INVALID, reqVO.getPlanStage());
        }
        if (reqVO.getAmount() == null || reqVO.getAmount().signum() < 0) {
            throw exception(PAYMENT_PLAN_AMOUNT_INVALID);
        }
        if (reqVO.getDueDate() == null) {
            throw exception(PAYMENT_PLAN_DUE_DATE_INVALID);
        }
        // 比例超出 0..1 复用金额非法错误码（095 段未单独定义 RATE_INVALID）
        if (reqVO.getPercent() != null
                && (reqVO.getPercent().compareTo(PERCENT_MIN) < 0
                || reqVO.getPercent().compareTo(PERCENT_MAX) > 0)) {
            throw exception(PAYMENT_PLAN_AMOUNT_INVALID);
        }
    }

    private ErpContractDO validateContract(Long projectId, Long contractId) {
        projectService.validateProjectExists(projectId);
        ErpContractDO contract = contractMapper.selectById(contractId);
        if (contract == null
                || !Objects.equals(contract.getProjectId(), projectId)
                || !Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())) {
            throw exception(PAYMENT_PLAN_CONTRACT_INVALID, contractId);
        }
        return contract;
    }

    private static ReceivableSourceTypeEnum resolveReceivableSourceType(String planStage) {
        if (PaymentPlanStageEnum.ADVANCE.getPlanStage().equals(planStage)) {
            return ReceivableSourceTypeEnum.ADVANCE;
        }
        if (PaymentPlanStageEnum.SETTLEMENT.getPlanStage().equals(planStage)) {
            return ReceivableSourceTypeEnum.SETTLEMENT;
        }
        if (PaymentPlanStageEnum.RETENTION.getPlanStage().equals(planStage)) {
            return ReceivableSourceTypeEnum.RETAINAGE;
        }
        return ReceivableSourceTypeEnum.OTHER;
    }

    private static Long resolveCustomerId(ErpContractDO contract) {
        if (contract != null && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())) {
            return contract.getPartyId();
        }
        return null;
    }

    /**
     * 将计划 DO 列表转换为 VO，并批量填充项目、合同、关联应收单号
     */
    private List<PaymentPlanRespVO> buildPlanRespVOList(List<ErpFinPaymentPlanDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinPaymentPlanDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpFinPaymentPlanDO::getContractId)),
                ErpContractDO::getId);
        Set<Long> receivableIds = new HashSet<>(convertSet(list, ErpFinPaymentPlanDO::getReceivableId));
        receivableIds.remove(null);
        Map<Long, ErpFinReceivableDO> receivableMap = CollUtil.isEmpty(receivableIds)
                ? Collections.emptyMap() : convertMap(receivableMapper.selectByIds(receivableIds),
                ErpFinReceivableDO::getId);
        return BeanUtils.toBean(list, PaymentPlanRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            ErpFinReceivableDO receivable = receivableMap.get(vo.getReceivableId());
            if (receivable != null) {
                vo.setReceivableNo(receivable.getNo());
            }
        });
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizePercent(BigDecimal value) {
        return value != null ? value.setScale(RATE_SCALE, RoundingMode.HALF_UP) : null;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
