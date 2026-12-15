package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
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
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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

/**
 * erp 机械档案 Service 实现类
 */
@Service
@Validated
public class ErpMachineServiceImpl implements ErpMachineService {

    private static final int AMOUNT_SCALE = 6;
    private static final String BILLING_UNIT_DAY = "DAY";
    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");
    @Resource
    private ErpMachineMapper machineMapper;
    @Resource
    private ErpMachineShiftMapper shiftMapper;
    @Resource
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Resource
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Resource
    private ErpProjectCostMapper projectCostMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMachine(MachineSaveReqVO createReqVO) {
        // 1. 校验并归一化字段（权属、供应商、计费方式、状态、日租单价）
        ErpMachineDO machine = buildMachineDO(createReqVO, null);
        // 2. 插入：编号由后端生成
        machine.setNo(noRedisDAO.generate(ErpNoRedisDAO.MACHINE_NO_PREFIX));
        machineMapper.insert(machine);
        return machine.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMachine(MachineSaveReqVO updateReqVO) {
        // 1. 行锁校验存在并归一化新值，避免与台班/月结并发修改档案
        ErpMachineDO oldMachine = getMachineForUpdate(updateReqVO.getId());
        ErpMachineDO updateObj = buildMachineDO(updateReqVO, oldMachine);
        // 2. 已被台班或月结明细引用的机械禁止修改权属类型（避免历史口径漂移）
        if (!Objects.equals(oldMachine.getOwnershipType(), updateObj.getOwnershipType())
                && (shiftMapper.selectCountByMachineId(updateReqVO.getId()) > 0
                || settlementItemMapper.selectCountByMachineId(updateReqVO.getId()) > 0)) {
            throw exception(MACHINE_UPDATE_OWNERSHIP_HAS_SHIFT, updateReqVO.getId());
        }
        // 3. 单条 UPDATE 原子更新可变字段；supplier_id 通过 wrapper 显式写入，
        //    保证 LEASED -> OWNED 时即使为 null 也能清空，避免触发 chk_erp_machine_ownership。
        Long resolvedSupplierId = updateObj.getSupplierId();
        updateObj.setSupplierId(null);
        updateObj.setUpdater(StrUtil.blankToDefault(SecurityFrameworkUtils.getLoginUserNickname(), ""));
        updateObj.setUpdateTime(LocalDateTime.now());
        machineMapper.update(updateObj, new LambdaUpdateWrapper<ErpMachineDO>()
                .eq(ErpMachineDO::getId, updateReqVO.getId())
                .set(ErpMachineDO::getSupplierId, resolvedSupplierId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMachine(Long id) {
        // 1. 行锁校验存在，避免与台班/月结并发新增引用
        getMachineForUpdate(id);
        // 2. 已被台班、月结明细、油修报销任意引用则禁止删除，提示改为停用
        boolean hasReference = shiftMapper.selectCountByMachineId(id) > 0
                || settlementItemMapper.selectCountByMachineId(id) > 0
                || reimburseItemMapper.selectCountByMachineId(id) > 0;
        if (hasReference) {
            throw exception(MACHINE_DELETE_HAS_REFERENCE, id);
        }
        machineMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMachineStatus(Long id, Integer status) {
        // 1. 校验状态合法
        if (!MachineStatusEnum.isValid(status)) {
            throw exception(MACHINE_STATUS_INVALID, status);
        }
        // 2. 行锁校验存在并更新
        getMachineForUpdate(id);
        machineMapper.update(null, new LambdaUpdateWrapper<ErpMachineDO>()
                .eq(ErpMachineDO::getId, id)
                .set(ErpMachineDO::getStatus, status));
    }

    @Override
    public ErpMachineDO validateMachineExists(Long id) {
        if (id == null) {
            throw exception(MACHINE_NOT_EXISTS);
        }
        ErpMachineDO machine = machineMapper.selectById(id);
        if (machine == null) {
            throw exception(MACHINE_NOT_EXISTS);
        }
        return machine;
    }

    @Override
    public ErpMachineDO getMachineForUpdate(Long id) {
        if (id == null) {
            throw exception(MACHINE_NOT_EXISTS);
        }
        ErpMachineDO machine = machineMapper.selectByIdForUpdate(id);
        if (machine == null) {
            throw exception(MACHINE_NOT_EXISTS);
        }
        return machine;
    }

    @Override
    public ErpMachineDO validateLeasedEnabledMachine(Long id) {
        ErpMachineDO machine = validateMachineExists(id);
        if (MachineOwnershipTypeEnum.OWNED.getType().equals(machine.getOwnershipType())) {
            throw exception(MACHINE_SHIFT_OWNED_NOT_ALLOWED, id);
        }
        if (!MachineStatusEnum.ENABLE.getStatus().equals(machine.getStatus())) {
            throw exception(MACHINE_DISABLED, id);
        }
        return machine;
    }

    @Override
    public List<ErpMachineDO> getMachineList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return machineMapper.selectBatchIds(ids);
    }

    @Override
    public MachineRespVO getMachine(Long id) {
        ErpMachineDO machine = validateMachineExists(id);
        return buildMachineRespVOList(Collections.singletonList(machine)).get(0);
    }

    @Override
    public PageResult<MachineRespVO> getMachinePage(MachinePageReqVO pageReqVO) {
        PageResult<ErpMachineDO> pageResult = machineMapper.selectPage(pageReqVO);
        return new PageResult<>(buildMachineRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<MachineSimpleRespVO> getMachineSimpleList(String ownershipType, Integer status) {
        // 下拉默认只返回启用机械
        Integer queryStatus = status != null ? status : MachineStatusEnum.ENABLE.getStatus();
        List<ErpMachineDO> list = machineMapper.selectSimpleList(ownershipType, queryStatus);
        return BeanUtils.toBean(list, MachineSimpleRespVO.class);
    }

    @Override
    public List<MachineCostSummaryRespVO> getMachineCostSummary(MachineCostSummaryReqVO reqVO) {
        MachineCostSummaryReqVO query = reqVO != null ? reqVO : new MachineCostSummaryReqVO();
        // 1. 解析可选账期 YYYY-MM
        YearMonth period = parsePeriod(query.getPeriodYm());
        LocalDate startDate = period != null ? period.atDay(1) : null;
        LocalDate endDate = period != null ? period.atEndOfMonth() : null;
        // 2. 以项目成本台账为唯一事实来源：cost_type=MACHINE 且尚未被有效反冲的原业务分录。
        //    这样自然包含已确认台班、已过账月结，排除未结清报销、已作废月结与付款失败反冲，
        //    且单机合计 + 公共兜底恒等于项目成本台账 MACHINE 总成本。
        List<ErpProjectCostDO> costs = projectCostMapper.selectListUnreversedByCostType(
                CostTypeEnum.MACHINE.getCostType(), query.getProjectId(), startDate, endDate);
        // 3. 收集需要回查机械归属的来源明细编号
        Set<Long> shiftIds = new TreeSet<>();
        Set<Long> settlementItemIds = new TreeSet<>();
        Set<Long> reimburseItemIds = new TreeSet<>();
        for (ErpProjectCostDO cost : costs) {
            if (DocumentBizTypeConstants.MACHINE_SHIFT.equals(cost.getSourceType())) {
                if (cost.getSourceId() != null) {
                    shiftIds.add(cost.getSourceId());
                }
            } else if (DocumentBizTypeConstants.MACHINE_SETTLEMENT.equals(cost.getSourceType())) {
                if (cost.getSourceItemId() != null) {
                    settlementItemIds.add(cost.getSourceItemId());
                }
            } else if (DocumentBizTypeConstants.REIMBURSE.equals(cost.getSourceType())) {
                if (cost.getSourceItemId() != null) {
                    reimburseItemIds.add(cost.getSourceItemId());
                }
            }
        }
        Map<Long, ErpMachineShiftDO> shiftMap = shiftIds.isEmpty() ? Collections.emptyMap()
                : convertMap(shiftMapper.selectBatchIds(shiftIds), ErpMachineShiftDO::getId);
        Map<Long, ErpMachineSettlementItemDO> settlementItemMap = settlementItemIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(settlementItemMapper.selectBatchIds(settlementItemIds),
                ErpMachineSettlementItemDO::getId);
        Map<Long, ErpFinReimburseItemDO> reimburseItemMap = reimburseItemIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(reimburseItemMapper.selectBatchIds(reimburseItemIds),
                ErpFinReimburseItemDO::getId);
        // 4. 按来源映射到机械；无机械维度或缺少明细的进入公共兜底行
        Map<Long, BigDecimal> settlementByMachine = new TreeMap<>();
        Map<Long, BigDecimal> reimburseByMachine = new TreeMap<>();
        BigDecimal publicSettlementAmount = BigDecimal.ZERO;
        BigDecimal publicReimburseAmount = BigDecimal.ZERO;
        BigDecimal publicOtherEntryAmount = BigDecimal.ZERO;
        for (ErpProjectCostDO cost : costs) {
            BigDecimal amount = nullToZero(cost.getAmount());
            if (DocumentBizTypeConstants.MACHINE_SHIFT.equals(cost.getSourceType())) {
                ErpMachineShiftDO shift = cost.getSourceId() != null
                        ? shiftMap.get(cost.getSourceId()) : null;
                Long machineId = shift != null ? shift.getMachineId() : null;
                if (machineId == null) {
                    publicSettlementAmount = publicSettlementAmount.add(amount);
                } else {
                    settlementByMachine.merge(machineId, amount, BigDecimal::add);
                }
                continue;
            }
            if (DocumentBizTypeConstants.MACHINE_SETTLEMENT.equals(cost.getSourceType())) {
                ErpMachineSettlementItemDO item = cost.getSourceItemId() != null
                        ? settlementItemMap.get(cost.getSourceItemId()) : null;
                if (item != null && Integer.valueOf(0).equals(item.getIsActive())) {
                    // 已作废月结的失活明细不纳入汇总
                    continue;
                }
                Long machineId = item != null ? item.getMachineId() : null;
                if (machineId == null) {
                    publicSettlementAmount = publicSettlementAmount.add(amount);
                } else {
                    settlementByMachine.merge(machineId, amount, BigDecimal::add);
                }
                continue;
            }
            if (DocumentBizTypeConstants.REIMBURSE.equals(cost.getSourceType())) {
                ErpFinReimburseItemDO item = cost.getSourceItemId() != null
                        ? reimburseItemMap.get(cost.getSourceItemId()) : null;
                Long machineId = item != null ? item.getMachineId() : null;
                if (machineId == null) {
                    publicReimburseAmount = publicReimburseAmount.add(amount);
                } else {
                    reimburseByMachine.merge(machineId, amount, BigDecimal::add);
                }
                continue;
            }
            // OTHER_ENTRY 及未知其他来源无机械维度，进入公共兜底行
            publicOtherEntryAmount = publicOtherEntryAmount.add(amount);
        }
        // 5. 组装单机行（按机械编号升序）
        Set<Long> machineIds = new TreeSet<>();
        machineIds.addAll(settlementByMachine.keySet());
        machineIds.addAll(reimburseByMachine.keySet());
        Map<Long, ErpMachineDO> machineMap = machineIds.isEmpty() ? Collections.emptyMap()
                : convertMap(machineMapper.selectBatchIds(machineIds), ErpMachineDO::getId);
        List<MachineCostSummaryRespVO> result = new ArrayList<>(machineIds.size() + 1);
        for (Long machineId : machineIds) {
            ErpMachineDO machine = machineMap.get(machineId);
            BigDecimal settlementAmount = scale(settlementByMachine.get(machineId));
            BigDecimal reimburseAmount = scale(reimburseByMachine.get(machineId));
            MachineCostSummaryRespVO vo = new MachineCostSummaryRespVO();
            vo.setMachineId(machineId);
            if (machine != null) {
                vo.setMachineNo(machine.getNo());
                vo.setMachineName(machine.getName());
                vo.setOwnershipType(machine.getOwnershipType());
            }
            vo.setSettlementAmount(settlementAmount);
            vo.setReimburseAmount(reimburseAmount);
            vo.setOtherEntryAmount(zero());
            vo.setTotalAmount(scale(settlementAmount.add(reimburseAmount)));
            vo.setPublicExpense(false);
            result.add(vo);
        }
        // 6. 公共成本兜底行：即使为 0 也返回，保证单机合计 + 公共 = 项目机械总成本
        BigDecimal publicSettlement = scale(publicSettlementAmount);
        BigDecimal publicReimburse = scale(publicReimburseAmount);
        BigDecimal publicOther = scale(publicOtherEntryAmount);
        BigDecimal publicAmount = scale(publicSettlement.add(publicReimburse).add(publicOther));
        MachineCostSummaryRespVO publicRow = new MachineCostSummaryRespVO();
        publicRow.setMachineId(null);
        publicRow.setMachineName("未指定机械公共成本");
        publicRow.setSettlementAmount(publicSettlement);
        publicRow.setReimburseAmount(publicReimburse);
        publicRow.setOtherEntryAmount(publicOther);
        publicRow.setTotalAmount(publicAmount);
        publicRow.setPublicExpense(true);
        result.add(publicRow);
        return result;
    }

    /**
     * 校验并构造机械档案字段
     *
     * 外租机械必须关联启用供应商；自有机械不关联供应商、不含油修、日租单价恒为 0。
     */
    private ErpMachineDO buildMachineDO(MachineSaveReqVO reqVO, ErpMachineDO existing) {
        // 1. 权属类型
        String ownershipType = StrUtil.blankToDefault(reqVO.getOwnershipType(),
                existing != null ? existing.getOwnershipType() : null);
        if (!MachineOwnershipTypeEnum.isValid(ownershipType)) {
            throw exception(MACHINE_OWNERSHIP_INVALID, ownershipType);
        }
        boolean leased = MachineOwnershipTypeEnum.LEASED.getType().equals(ownershipType);
        boolean wasLeased = existing != null
                && MachineOwnershipTypeEnum.LEASED.getType().equals(existing.getOwnershipType());
        // 2. 计费方式固定 DAY
        String billingUnit = StrUtil.blankToDefault(reqVO.getBillingUnit(),
                existing != null ? existing.getBillingUnit() : BILLING_UNIT_DAY);
        billingUnit = StrUtil.blankToDefault(billingUnit, BILLING_UNIT_DAY);
        if (!BILLING_UNIT_DAY.equals(billingUnit)) {
            throw exception(MACHINE_BILLING_UNIT_INVALID, billingUnit);
        }
        // 3. 状态：新建缺省启用；更新未传时保留原状态，避免静默重新启用停用机械
        Integer status = reqVO.getStatus() != null ? reqVO.getStatus()
                : (existing != null ? existing.getStatus() : MachineStatusEnum.ENABLE.getStatus());
        if (!MachineStatusEnum.isValid(status)) {
            throw exception(MACHINE_STATUS_INVALID, status);
        }
        // 4. 供应商、日租与含油/含修
        Long supplierId;
        BigDecimal defaultDailyRate;
        boolean fuelIncluded;
        boolean repairIncluded;
        if (leased) {
            Long resolvedSupplierId = reqVO.getSupplierId() != null
                    ? reqVO.getSupplierId() : (wasLeased ? existing.getSupplierId() : null);
            if (resolvedSupplierId == null) {
                throw exception(MACHINE_SUPPLIER_REQUIRED);
            }
            erpAdapter.validateSupplier(resolvedSupplierId);
            supplierId = resolvedSupplierId;
            defaultDailyRate = reqVO.getDefaultDailyRate() != null
                    ? reqVO.getDefaultDailyRate()
                    : (wasLeased && existing.getDefaultDailyRate() != null
                    ? existing.getDefaultDailyRate() : BigDecimal.ZERO);
            if (defaultDailyRate.signum() < 0) {
                throw exception(MACHINE_DAILY_RATE_INVALID);
            }
            fuelIncluded = reqVO.getFuelIncluded() != null
                    ? reqVO.getFuelIncluded()
                    : (wasLeased && Boolean.TRUE.equals(existing.getFuelIncluded()));
            repairIncluded = reqVO.getRepairIncluded() != null
                    ? reqVO.getRepairIncluded()
                    : (wasLeased && Boolean.TRUE.equals(existing.getRepairIncluded()));
        } else {
            if (reqVO.getSupplierId() != null) {
                throw exception(MACHINE_SUPPLIER_NOT_ALLOWED);
            }
            supplierId = null;
            fuelIncluded = false;
            repairIncluded = false;
            defaultDailyRate = BigDecimal.ZERO;
        }
        // 5. 字符串：新建/显式传值时落库；更新未传（null）时保留原值，避免局部更新误清空
        return ErpMachineDO.builder()
                .name(mergeStringField(reqVO.getName(), existing != null ? existing.getName() : null))
                .model(mergeStringField(reqVO.getModel(), existing != null ? existing.getModel() : null))
                .plateOrSerial(mergeStringField(reqVO.getPlateOrSerial(),
                        existing != null ? existing.getPlateOrSerial() : null))
                .ownershipType(ownershipType)
                .supplierId(supplierId)
                .billingUnit(billingUnit)
                .defaultDailyRate(defaultDailyRate)
                .fuelIncluded(fuelIncluded)
                .repairIncluded(repairIncluded)
                .status(status)
                .remark(mergeStringField(reqVO.getRemark(), existing != null ? existing.getRemark() : null))
                .build();
    }

    private static String mergeStringField(String incoming, String existingValue) {
        if (incoming != null) {
            return incoming;
        }
        return existingValue != null ? existingValue : "";
    }

    /**
     * 将机械 DO 列表转换为 VO，并批量填充供应商名称
     */
    private List<MachineRespVO> buildMachineRespVOList(List<ErpMachineDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Set<Long> supplierIds = convertSet(list, ErpMachineDO::getSupplierId);
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        return BeanUtils.toBean(list, MachineRespVO.class, vo -> {
            ErpSupplierDO supplier = supplierMap.get(vo.getSupplierId());
            if (supplier != null) {
                vo.setSupplierName(supplier.getName());
            }
        });
    }

    private static YearMonth parsePeriod(String periodYm) {
        if (StrUtil.isBlank(periodYm)) {
            return null;
        }
        try {
            return YearMonth.parse(periodYm, PERIOD_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw exception(MACHINE_COST_QUERY_DATE_INVALID);
        }
    }

    private static BigDecimal scale(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
