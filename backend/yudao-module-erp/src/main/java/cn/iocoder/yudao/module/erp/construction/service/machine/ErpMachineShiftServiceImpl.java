package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftUnsettleListReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 机械台班 Service 实现类
 *
 * 台班确认后直接写项目成本并进入统一应付池；付款过账回写已付金额。
 */
@Service
@Validated
public class ErpMachineShiftServiceImpl implements ErpMachineShiftService {

    private static final int AMOUNT_SCALE = 6;
    private static final int AMOUNT_ROUND_SCALE = 2;
    private static final BigDecimal MAX_DAILY_SHIFT_DAYS = BigDecimal.ONE;

    @Resource
    private ErpMachineShiftMapper shiftMapper;
    @Resource
    private ErpMachineSettlementMapper settlementMapper;
    @Resource
    private ErpMachineService machineService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpProjectCostService projectCostService;
    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private ErpConfirmUserSupport confirmUserSupport;
    @Autowired(required = false)
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createShift(MachineShiftSaveReqVO createReqVO) {
        // 1. 校验基础字段、项目、机械（必须启用外租）
        validateShiftFields(createReqVO);
        projectService.validateProjectExists(createReqVO.getProjectId());
        // 先锁机械行，保证同机同日累计天数校验与插入串行化（与批量录入同序）
        machineService.getMachineForUpdate(createReqVO.getMachineId());
        ErpMachineDO machine = machineService.validateLeasedEnabledMachine(createReqVO.getMachineId());
        // 2. 校验可选租赁合同
        validateContract(createReqVO.getContractId(), createReqVO.getProjectId(), machine.getSupplierId());
        // 3. 构造并校验同机同日累计天数
        ErpMachineShiftDO shift = buildShiftDO(createReqVO, machine);
        BigDecimal existingDays = sumShiftDays(
                shiftMapper.selectListByMachineAndDate(shift.getMachineId(), shift.getWorkDate()));
        validateOvertime(existingDays.add(shift.getShiftDays()), shift);
        // 4. 插入
        insertShift(shift);
        return shift.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Long> batchCreateShifts(List<MachineShiftSaveReqVO> items) {
        // 1. 批量空校验与基础字段校验
        if (CollUtil.isEmpty(items)) {
            throw exception(MACHINE_SHIFT_BATCH_EMPTY);
        }
        for (MachineShiftSaveReqVO item : items) {
            validateShiftFields(item);
        }
        // 2. 项目批量校验（同一项目只查一次）
        Set<Long> projectIds = new HashSet<>();
        for (MachineShiftSaveReqVO item : items) {
            if (projectIds.add(item.getProjectId())) {
                projectService.validateProjectExists(item.getProjectId());
            }
        }
        // 3. 按 machineId 升序先锁机械行，避免并发批量录入互相死锁
        Set<Long> machineIds = new TreeSet<>();
        for (MachineShiftSaveReqVO item : items) {
            machineIds.add(item.getMachineId());
        }
        Map<Long, ErpMachineDO> machineMap = new LinkedHashMap<>();
        for (Long machineId : machineIds) {
            machineService.getMachineForUpdate(machineId);
            machineMap.put(machineId, machineService.validateLeasedEnabledMachine(machineId));
        }
        // 4. 校验合同并构造台班，按同机同日分组
        List<ErpMachineShiftDO> shifts = new ArrayList<>(items.size());
        Map<MachineDateKey, List<ErpMachineShiftDO>> shiftsByKey = new LinkedHashMap<>();
        for (MachineShiftSaveReqVO item : items) {
            ErpMachineDO machine = machineMap.get(item.getMachineId());
            validateContract(item.getContractId(), item.getProjectId(), machine.getSupplierId());
            ErpMachineShiftDO shift = buildShiftDO(item, machine);
            shifts.add(shift);
            shiftsByKey.computeIfAbsent(
                    new MachineDateKey(shift.getMachineId(), shift.getWorkDate()),
                    key -> new ArrayList<>()).add(shift);
        }
        // 5. 同机同日累计超过 1 天时，本批涉及该组的每一行都必须确认并填写原因
        for (Map.Entry<MachineDateKey, List<ErpMachineShiftDO>> entry : shiftsByKey.entrySet()) {
            MachineDateKey key = entry.getKey();
            BigDecimal totalDays = sumShiftDays(
                    shiftMapper.selectListByMachineAndDate(key.machineId(), key.workDate()));
            for (ErpMachineShiftDO shift : entry.getValue()) {
                totalDays = totalDays.add(shift.getShiftDays());
            }
            if (totalDays.compareTo(MAX_DAILY_SHIFT_DAYS) > 0) {
                for (ErpMachineShiftDO shift : entry.getValue()) {
                    validateOvertimeConfirmed(shift);
                }
            }
        }
        // 6. 插入并返回编号
        List<Long> ids = new ArrayList<>(shifts.size());
        for (ErpMachineShiftDO shift : shifts) {
            insertShift(shift);
            ids.add(shift.getId());
        }
        return ids;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAndConfirmShift(MachineShiftSaveReqVO createReqVO) {
        // create 与 confirm 在同一事务内完成
        Long id = createShift(createReqVO);
        confirmShifts(Collections.singletonList(id));
        return id;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateShift(MachineShiftSaveReqVO updateReqVO) {
        // 1. 先无锁读取旧值确定新旧机械，再按 machineId 升序统一加锁，最后锁台班，
        //    与 createShift/batchCreateShifts 的锁序保持一致，避免改机械时 AB-BA 死锁。
        validateShiftFields(updateReqVO);
        ErpMachineShiftDO snapshot = validateShiftExists(updateReqVO.getId());
        Set<Long> machineIds = new TreeSet<>();
        if (snapshot.getMachineId() != null) {
            machineIds.add(snapshot.getMachineId());
        }
        machineIds.add(updateReqVO.getMachineId());
        Map<Long, ErpMachineDO> machineMap = new LinkedHashMap<>();
        for (Long machineId : machineIds) {
            machineService.getMachineForUpdate(machineId);
            machineMap.put(machineId, machineService.validateLeasedEnabledMachine(machineId));
        }
        // 2. 行锁并复核草稿、未结算
        ErpMachineShiftDO oldShift = getShiftForUpdate(updateReqVO.getId());
        if (oldShift.getSettlementId() != null) {
            throw exception(MACHINE_SHIFT_ALREADY_SETTLED, updateReqVO.getId());
        }
        if (!MachineShiftStatusEnum.DRAFT.getStatus().equals(oldShift.getStatus())) {
            throw exception(MACHINE_SHIFT_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        // 3. 校验项目、机械、合同并构造新值
        projectService.validateProjectExists(updateReqVO.getProjectId());
        ErpMachineDO machine = machineMap.get(updateReqVO.getMachineId());
        validateContract(updateReqVO.getContractId(), updateReqVO.getProjectId(), machine.getSupplierId());
        ErpMachineShiftDO newValues = buildShiftDO(updateReqVO, machine);
        // 3. 同机同日累计校验（库内排除自身）
        List<ErpMachineShiftDO> sameDayShifts = shiftMapper.selectListByMachineAndDate(
                newValues.getMachineId(), newValues.getWorkDate());
        BigDecimal existingDays = sumShiftDays(sameDayShifts.stream()
                .filter(shift -> !Objects.equals(shift.getId(), updateReqVO.getId()))
                .toList());
        validateOvertime(existingDays.add(newValues.getShiftDays()), newValues);
        // 4. 条件更新，显式 set 以便清空合同等可空字段
        int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, updateReqVO.getId())
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.DRAFT.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .set(ErpMachineShiftDO::getProjectId, newValues.getProjectId())
                .set(ErpMachineShiftDO::getMachineId, newValues.getMachineId())
                .set(ErpMachineShiftDO::getSupplierId, newValues.getSupplierId())
                .set(ErpMachineShiftDO::getContractId, newValues.getContractId())
                .set(ErpMachineShiftDO::getWorkDate, newValues.getWorkDate())
                .set(ErpMachineShiftDO::getPeriodYm, newValues.getPeriodYm())
                .set(ErpMachineShiftDO::getShiftDays, newValues.getShiftDays())
                .set(ErpMachineShiftDO::getDailyRate, newValues.getDailyRate())
                .set(ErpMachineShiftDO::getAmount, newValues.getAmount())
                .set(ErpMachineShiftDO::getOvertimeConfirmed, newValues.getOvertimeConfirmed())
                .set(ErpMachineShiftDO::getOvertimeReason, newValues.getOvertimeReason())
                .set(ErpMachineShiftDO::getOperatorName, newValues.getOperatorName())
                .set(ErpMachineShiftDO::getWorkContent, newValues.getWorkContent())
                .set(ErpMachineShiftDO::getRemark, newValues.getRemark()));
        if (updated == 0) {
            throw exception(MACHINE_SHIFT_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteShift(Long id) {
        // 1. 行锁并校验草稿、未结算
        ErpMachineShiftDO shift = getShiftForUpdate(id);
        if (shift.getSettlementId() != null) {
            throw exception(MACHINE_SHIFT_ALREADY_SETTLED, id);
        }
        if (!MachineShiftStatusEnum.DRAFT.getStatus().equals(shift.getStatus())) {
            throw exception(MACHINE_SHIFT_DELETE_FAIL_STATUS, id);
        }
        // 2. 逻辑删除
        shiftMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmShifts(List<Long> ids) {
        // 1. 空列表直接返回
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 2. 按 id 升序加锁，校验草稿且未结算
        Set<Long> sortedIds = new TreeSet<>();
        for (Long id : ids) {
            if (id != null) {
                sortedIds.add(id);
            }
        }
        if (sortedIds.isEmpty()) {
            return;
        }
        // 2. 先无锁读取本批台班，收集机械编号，按 machineId 升序锁机械（与录入/修改同序），
        //    再按 shiftId 升序锁台班并复核状态，避免与改机械并发时 AB-BA 死锁。
        List<ErpMachineShiftDO> snapshots = shiftMapper.selectBatchIds(sortedIds);
        Map<Long, ErpMachineShiftDO> snapshotMap = new LinkedHashMap<>();
        for (ErpMachineShiftDO snapshot : snapshots) {
            snapshotMap.put(snapshot.getId(), snapshot);
        }
        Set<Long> machineIds = new TreeSet<>();
        for (Long id : sortedIds) {
            ErpMachineShiftDO snapshot = snapshotMap.get(id);
            if (snapshot == null) {
                throw exception(MACHINE_SHIFT_NOT_EXISTS);
            }
            if (snapshot.getMachineId() != null) {
                machineIds.add(snapshot.getMachineId());
            }
        }
        for (Long machineId : machineIds) {
            machineService.getMachineForUpdate(machineId);
        }
        List<ErpMachineShiftDO> shifts = new ArrayList<>(sortedIds.size());
        for (Long id : sortedIds) {
            ErpMachineShiftDO shift = getShiftForUpdate(id);
            if (shift.getSettlementId() != null) {
                throw exception(MACHINE_SHIFT_ALREADY_SETTLED, id);
            }
            if (!MachineShiftStatusEnum.DRAFT.getStatus().equals(shift.getStatus())) {
                throw exception(MACHINE_SHIFT_CONFIRM_FAIL_STATUS, id);
            }
            shifts.add(shift);
        }
        // 3. 按同机同日分组复核累计天数（库内已含自身，不再重复累加）。
        //    超 1 天时整组至少有一条（含库中同日记录）已勾选加班确认并填写原因即可：
        //    同日先录的行在录入时可能尚未超限，不应要求每一行重复留痕。
        Map<MachineDateKey, List<ErpMachineShiftDO>> shiftsByKey = new LinkedHashMap<>();
        for (ErpMachineShiftDO shift : shifts) {
            shiftsByKey.computeIfAbsent(
                    new MachineDateKey(shift.getMachineId(), shift.getWorkDate()),
                    key -> new ArrayList<>()).add(shift);
        }
        for (Map.Entry<MachineDateKey, List<ErpMachineShiftDO>> entry : shiftsByKey.entrySet()) {
            MachineDateKey key = entry.getKey();
            List<ErpMachineShiftDO> sameDayShifts =
                    shiftMapper.selectListByMachineAndDate(key.machineId(), key.workDate());
            BigDecimal totalDays = sumShiftDays(sameDayShifts);
            if (totalDays.compareTo(MAX_DAILY_SHIFT_DAYS) > 0
                    && sameDayShifts.stream().noneMatch(ErpMachineShiftServiceImpl::isOvertimeConfirmed)) {
                throw exception(MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY,
                        key.machineId(), key.workDate());
            }
        }
        // 4. 逐条状态 0 -> 10
        ErpConfirmUserSupport.ConfirmStamp confirmStamp = confirmUserSupport.currentStamp();
        for (ErpMachineShiftDO shift : shifts) {
            int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                    .eq(ErpMachineShiftDO::getId, shift.getId())
                    .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.DRAFT.getStatus())
                    .isNull(ErpMachineShiftDO::getSettlementId)
                    .set(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                    .set(ErpMachineShiftDO::getConfirmTime, confirmStamp.confirmTime())
                    .set(ErpMachineShiftDO::getConfirmUserId, confirmStamp.userId())
                    .set(ErpMachineShiftDO::getConfirmedBy, confirmStamp.nickname()));
            if (updated == 0) {
                throw exception(MACHINE_SHIFT_CONFIRM_FAIL_STATUS, shift.getId());
            }
            // 确认即落项目成本并形成应付款；付款阶段只回写已付金额，不重复写成本。
            ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
            costReqVO.setProjectId(shift.getProjectId());
            costReqVO.setCostType(CostTypeEnum.MACHINE.getCostType());
            costReqVO.setCostCodeId(0L);
            costReqVO.setSourceType(DocumentBizTypeConstants.MACHINE_SHIFT);
            costReqVO.setSourceId(shift.getId());
            costReqVO.setSourceItemId(0L);
            costReqVO.setAmount(scale(shift.getAmount()));
            costReqVO.setBusinessDate(shift.getWorkDate());
            costReqVO.setPostingVersion(0);
            costReqVO.setRemark("机械台班 " + shift.getNo() + " 确认");
            // 反确认会生成反向分录；再次确认必须重新激活原分录并更新金额，不能按同键 addCost 直接返回。
            projectCostService.repostCost(costReqVO);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmShift(Long id) {
        unconfirmShift(id, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unconfirmShift(Long id, String returnReason) {
        // 1. 行锁并校验已确认且未被月结占用
        ErpMachineShiftDO shift = getShiftForUpdate(id);
        if (shift.getSettlementId() != null) {
            throw exception(MACHINE_SHIFT_ALREADY_SETTLED, id);
        }
        if (!MachineShiftStatusEnum.CONFIRMED.getStatus().equals(shift.getStatus())) {
            throw exception(MACHINE_SHIFT_UNCONFIRM_FAIL_STATUS, id);
        }
        if (hasPendingPayment(id)) {
            throw exception(MACHINE_SHIFT_PENDING_PAYMENT_EXISTS, id);
        }
        if (scale(shift.getPaidAmount()).signum() > 0) {
            throw exception(MACHINE_SHIFT_PAID_CANNOT_VOID, id);
        }
        // 2. 反冲确认时写入的项目成本
        projectCostService.reverseCost(DocumentBizTypeConstants.MACHINE_SHIFT, id);
        // 3. 状态 10 -> 0，清空确认时间与确认人（confirmed_by 非空约束，置空串）
        int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, id)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .set(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.DRAFT.getStatus())
                .set(ErpMachineShiftDO::getConfirmTime, null)
                .set(ErpMachineShiftDO::getConfirmUserId, null)
                .set(ErpMachineShiftDO::getConfirmedBy, ""));
        if (updated == 0) {
            throw exception(MACHINE_SHIFT_UNCONFIRM_FAIL_STATUS, id);
        }
        if (documentEventService != null) {
            documentEventService.record(DocumentBizTypeConstants.MACHINE_SHIFT, id, "RETURN",
                    MachineShiftStatusEnum.CONFIRMED.getStatus(), MachineShiftStatusEnum.DRAFT.getStatus(),
                    null, StrUtil.trimToNull(returnReason), null);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidShift(Long id) {
        // 1. 行锁并校验已确认且未被月结占用
        ErpMachineShiftDO shift = getShiftForUpdate(id);
        if (shift.getSettlementId() != null) {
            throw exception(MACHINE_SHIFT_ALREADY_SETTLED, id);
        }
        if (!MachineShiftStatusEnum.CONFIRMED.getStatus().equals(shift.getStatus())) {
            throw exception(MACHINE_SHIFT_VOID_FAIL_STATUS, id);
        }
        if (hasPendingPayment(id)) {
            throw exception(MACHINE_SHIFT_PENDING_PAYMENT_EXISTS, id);
        }
        if (scale(shift.getPaidAmount()).signum() > 0) {
            throw exception(MACHINE_SHIFT_PAID_CANNOT_VOID, id);
        }
        // 2. 反冲确认时写入的项目成本
        projectCostService.reverseCost(DocumentBizTypeConstants.MACHINE_SHIFT, id);
        // 3. 状态 10 -> 40
        int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, id)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .set(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.VOID.getStatus()));
        if (updated == 0) {
            throw exception(MACHINE_SHIFT_VOID_FAIL_STATUS, id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyPayment(Long shiftId, BigDecimal amount, Long paymentId) {
        ErpMachineShiftDO shift = getShiftForUpdate(shiftId);
        assertPayableShift(shift, shiftId);
        BigDecimal paymentAmount = scale(amount);
        BigDecimal paidAmount = scale(shift.getPaidAmount());
        BigDecimal payableAmount = scale(shift.getAmount());
        if (paymentAmount.signum() <= 0) {
            throw exception(MACHINE_SHIFT_OVER_PAID, shiftId, payableAmount.subtract(paidAmount));
        }
        if (paidAmount.add(paymentAmount).compareTo(payableAmount) > 0) {
            throw exception(MACHINE_SHIFT_OVER_PAID, shiftId,
                    payableAmount.subtract(paidAmount).max(BigDecimal.ZERO));
        }
        int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, shiftId)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .set(ErpMachineShiftDO::getPaidAmount, paidAmount.add(paymentAmount)));
        if (updated == 0) {
            throw exception(MACHINE_SHIFT_APPLY_PAYMENT_STATUS, shiftId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reversePayment(Long shiftId, BigDecimal amount, Long paymentId) {
        ErpMachineShiftDO shift = getShiftForUpdate(shiftId);
        assertPayableShift(shift, shiftId);
        BigDecimal paymentAmount = scale(amount).abs();
        BigDecimal paidAmount = scale(shift.getPaidAmount());
        if (paidAmount.compareTo(paymentAmount) < 0) {
            throw exception(MACHINE_SHIFT_REVERSE_AMOUNT_INVALID, shiftId,
                    paymentAmount.toPlainString(), paidAmount.toPlainString());
        }
        int updated = shiftMapper.update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, shiftId)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .set(ErpMachineShiftDO::getPaidAmount, paidAmount.subtract(paymentAmount)));
        if (updated == 0) {
            throw exception(MACHINE_SHIFT_APPLY_PAYMENT_STATUS, shiftId);
        }
    }

    private static void assertPayableShift(ErpMachineShiftDO shift, Long shiftId) {
        if (!MachineShiftStatusEnum.CONFIRMED.getStatus().equals(shift.getStatus())
                || shift.getSettlementId() != null) {
            throw exception(MACHINE_SHIFT_APPLY_PAYMENT_STATUS, shiftId);
        }
    }

    /**
     * 台班确认后即形成应付款；只要仍存在草稿/历史已审批未过账付款，就不能反确认或作废。
     */
    private boolean hasPendingPayment(Long shiftId) {
        return paymentReservationQuery != null
                && paymentReservationQuery.hasPendingPayment(DocumentBizTypeConstants.MACHINE_SHIFT, shiftId);
    }

    @Override
    public ErpMachineShiftDO validateShiftExists(Long id) {
        if (id == null) {
            throw exception(MACHINE_SHIFT_NOT_EXISTS);
        }
        ErpMachineShiftDO shift = shiftMapper.selectById(id);
        if (shift == null) {
            throw exception(MACHINE_SHIFT_NOT_EXISTS);
        }
        return shift;
    }

    @Override
    public ErpMachineShiftDO getShiftForUpdate(Long id) {
        if (id == null) {
            throw exception(MACHINE_SHIFT_NOT_EXISTS);
        }
        ErpMachineShiftDO shift = shiftMapper.selectByIdForUpdate(id);
        if (shift == null) {
            throw exception(MACHINE_SHIFT_NOT_EXISTS);
        }
        return shift;
    }

    @Override
    public List<ErpMachineShiftDO> getShiftList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return shiftMapper.selectBatchIds(ids);
    }

    @Override
    public MachineShiftRespVO getShift(Long id) {
        ErpMachineShiftDO shift = validateShiftExists(id);
        return buildShiftRespVOList(Collections.singletonList(shift)).get(0);
    }

    @Override
    public PageResult<MachineShiftRespVO> getShiftPage(MachineShiftPageReqVO pageReqVO) {
        PageResult<ErpMachineShiftDO> pageResult = shiftMapper.selectPage(pageReqVO);
        return new PageResult<>(buildShiftRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<MachineShiftRespVO> getUnsettleList(MachineShiftUnsettleListReqVO reqVO) {
        List<ErpMachineShiftDO> list = shiftMapper.selectUnsettleList(
                reqVO.getSupplierId(), reqVO.getProjectId(), reqVO.getPeriodYm());
        return buildShiftRespVOList(list);
    }

    /**
     * 校验台班基础字段
     */
    private static void validateShiftFields(MachineShiftSaveReqVO reqVO) {
        if (reqVO == null) {
            throw exception(MACHINE_SHIFT_DAYS_INVALID);
        }
        if (reqVO.getProjectId() == null) {
            throw exception(MACHINE_SHIFT_PROJECT_REQUIRED);
        }
        if (reqVO.getMachineId() == null) {
            throw exception(MACHINE_NOT_EXISTS);
        }
        if (reqVO.getWorkDate() == null) {
            throw exception(MACHINE_SHIFT_DATE_INVALID);
        }
        if (reqVO.getShiftDays() == null || reqVO.getShiftDays().signum() <= 0
                || reqVO.getDailyRate() == null || reqVO.getDailyRate().signum() < 0) {
            throw exception(MACHINE_SHIFT_DAYS_INVALID);
        }
        // 0 元台班没有业务意义，也会污染月结/成本口径；日租为 0 直接拒绝
        if (reqVO.getDailyRate().signum() == 0) {
            throw exception(MACHINE_SHIFT_AMOUNT_INVALID);
        }
    }

    /**
     * 构造台班 DO：供应商按机械档案快照，金额强制重算，账期由作业日期派生
     */
    private static ErpMachineShiftDO buildShiftDO(MachineShiftSaveReqVO reqVO, ErpMachineDO machine) {
        BigDecimal shiftDays = scale(reqVO.getShiftDays());
        BigDecimal dailyRate = scale(reqVO.getDailyRate());
        return ErpMachineShiftDO.builder()
                .projectId(reqVO.getProjectId())
                .machineId(reqVO.getMachineId())
                .supplierId(machine.getSupplierId())
                .contractId(reqVO.getContractId())
                .workDate(reqVO.getWorkDate())
                .periodYm(YearMonth.from(reqVO.getWorkDate()).toString())
                .shiftDays(shiftDays)
                .dailyRate(dailyRate)
                .amount(shiftDays.multiply(dailyRate).setScale(AMOUNT_ROUND_SCALE, RoundingMode.HALF_UP))
                .paidAmount(BigDecimal.ZERO)
                .overtimeConfirmed(Boolean.TRUE.equals(reqVO.getOvertimeConfirmed()))
                .overtimeReason(StrUtil.blankToDefault(reqVO.getOvertimeReason(), ""))
                .operatorName(StrUtil.blankToDefault(reqVO.getOperatorName(), ""))
                .workContent(StrUtil.blankToDefault(reqVO.getWorkContent(), ""))
                .status(MachineShiftStatusEnum.DRAFT.getStatus())
                .remark(StrUtil.blankToDefault(reqVO.getRemark(), ""))
                .build();
    }

    private void insertShift(ErpMachineShiftDO shift) {
        shift.setNo(noRedisDAO.generate(ErpNoRedisDAO.MACHINE_SHIFT_NO_PREFIX));
        shiftMapper.insert(shift);
    }

    /**
     * 校验可选租赁合同：存在、类型 LEASE、项目/供应商一致、已生效
     */
    private void validateContract(Long contractId, Long projectId, Long supplierId) {
        if (contractId == null) {
            return;
        }
        ErpContractDO contract = contractMapper.selectById(contractId);
        if (contract == null || !ContractTypeEnum.LEASE.getType().equals(contract.getContractType())) {
            throw exception(MACHINE_SHIFT_CONTRACT_INVALID, contractId);
        }
        if (!Objects.equals(contract.getProjectId(), projectId)
                || !Objects.equals(contract.getPartyId(), supplierId)) {
            throw exception(MACHINE_SHIFT_CONTRACT_MISMATCH, contractId);
        }
        if (!ContractStatusEnum.EFFECTIVE.getStatus().equals(contract.getStatus())) {
            throw exception(MACHINE_SHIFT_CONTRACT_STATUS_INVALID, contractId);
        }
    }

    /**
     * 同机同日累计超过 1 天时校验加班确认留痕
     */
    private static void validateOvertime(BigDecimal totalDays, ErpMachineShiftDO shift) {
        if (totalDays.compareTo(MAX_DAILY_SHIFT_DAYS) > 0) {
            validateOvertimeConfirmed(shift);
        }
    }

    private static void validateOvertimeConfirmed(ErpMachineShiftDO shift) {
        if (!isOvertimeConfirmed(shift)) {
            throw exception(MACHINE_SHIFT_DAILY_EXCEED_ONE_DAY,
                    shift.getMachineId(), shift.getWorkDate());
        }
    }

    private static boolean isOvertimeConfirmed(ErpMachineShiftDO shift) {
        return Boolean.TRUE.equals(shift.getOvertimeConfirmed())
                && StrUtil.isNotBlank(shift.getOvertimeReason());
    }

    private static BigDecimal sumShiftDays(Collection<ErpMachineShiftDO> shifts) {
        return shifts.stream()
                .map(ErpMachineShiftDO::getShiftDays)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * 将台班 DO 列表转换为 VO，并批量填充项目、机械、供应商、合同、月结单名称
     */
    private List<MachineShiftRespVO> buildShiftRespVOList(List<ErpMachineShiftDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        List<MachineShiftRespVO> result = BeanUtils.toBean(list, MachineShiftRespVO.class);
        Set<Long> projectIds = new LinkedHashSet<>();
        Set<Long> machineIds = new LinkedHashSet<>();
        Set<Long> supplierIds = new LinkedHashSet<>();
        Set<Long> contractIds = new LinkedHashSet<>();
        Set<Long> settlementIds = new LinkedHashSet<>();
        Set<Long> confirmUserIds = new LinkedHashSet<>();
        for (ErpMachineShiftDO shift : list) {
            if (shift.getProjectId() != null) {
                projectIds.add(shift.getProjectId());
            }
            if (shift.getMachineId() != null) {
                machineIds.add(shift.getMachineId());
            }
            if (shift.getSupplierId() != null) {
                supplierIds.add(shift.getSupplierId());
            }
            if (shift.getContractId() != null) {
                contractIds.add(shift.getContractId());
            }
            if (shift.getSettlementId() != null) {
                settlementIds.add(shift.getSettlementId());
            }
            if (shift.getConfirmUserId() != null) {
                confirmUserIds.add(shift.getConfirmUserId());
            }
        }
        Map<Long, ErpProjectDO> projectMap = projectIds.isEmpty() ? Collections.emptyMap()
                : convertMap(projectService.getProjectList(projectIds), ErpProjectDO::getId);
        Map<Long, ErpMachineDO> machineMap = machineIds.isEmpty() ? Collections.emptyMap()
                : convertMap(machineService.getMachineList(machineIds), ErpMachineDO::getId);
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        Map<Long, ErpContractDO> contractMap = contractIds.isEmpty() ? Collections.emptyMap()
                : convertMap(contractMapper.selectBatchIds(contractIds), ErpContractDO::getId);
        Map<Long, ErpMachineSettlementDO> settlementMap = settlementIds.isEmpty() ? Collections.emptyMap()
                : convertMap(settlementMapper.selectBatchIds(settlementIds), ErpMachineSettlementDO::getId);
        Map<Long, String> confirmUserNicknameMap = confirmUserSupport
                .resolveUserNicknameMap(confirmUserIds);
        for (int i = 0; i < list.size(); i++) {
            ErpMachineShiftDO shift = list.get(i);
            MachineShiftRespVO vo = result.get(i);
            ErpProjectDO project = projectMap.get(shift.getProjectId());
            vo.setProjectName(project != null ? project.getName() : null);
            ErpMachineDO machine = machineMap.get(shift.getMachineId());
            if (machine != null) {
                vo.setMachineNo(machine.getNo());
                vo.setMachineName(machine.getName());
            }
            ErpSupplierDO supplier = supplierMap.get(shift.getSupplierId());
            vo.setSupplierName(supplier != null ? supplier.getName() : null);
            ErpContractDO contract = contractMap.get(shift.getContractId());
            vo.setContractNo(contract != null ? contract.getNo() : null);
            ErpMachineSettlementDO settlement = settlementMap.get(shift.getSettlementId());
            vo.setSettlementNo(settlement != null ? settlement.getNo() : null);
            vo.setConfirmUserId(shift.getConfirmUserId());
            vo.setConfirmedBy(confirmUserSupport.resolveDisplayConfirmedBy(
                    shift.getConfirmUserId(), shift.getConfirmedBy(), confirmUserNicknameMap));
            vo.setStatusName(statusName(shift.getStatus()));
            vo.setUnpaidAmount(scale(shift.getAmount()).subtract(scale(shift.getPaidAmount()))
                    .max(BigDecimal.ZERO));
        }
        return result;
    }

    private static String statusName(Integer status) {
        if (status == null) {
            return null;
        }
        for (MachineShiftStatusEnum value : MachineShiftStatusEnum.values()) {
            if (value.getStatus().equals(status)) {
                return value.getName();
            }
        }
        return String.valueOf(status);
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private record MachineDateKey(Long machineId, LocalDate workDate) {
    }

}
