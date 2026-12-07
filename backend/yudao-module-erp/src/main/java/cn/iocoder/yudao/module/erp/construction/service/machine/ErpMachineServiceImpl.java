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
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineOwnershipTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MachineStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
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
    /**
     * 已过账（已确认/部分付款/已付清）的月结状态
     */
    private static final List<Integer> POSTED_SETTLEMENT_STATUSES = List.of(
            MachineSettlementStatusEnum.CONFIRMED.getStatus(),
            MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
            MachineSettlementStatusEnum.PAID.getStatus());
    /**
     * 机械油修报销费用类型
     */
    private static final List<String> MACHINE_EXPENSE_CATEGORIES = List.of(
            ExpenseCategoryEnum.MACHINE_FUEL.getCategory(),
            ExpenseCategoryEnum.MACHINE_REPAIR.getCategory());

    @Resource
    private ErpMachineMapper machineMapper;
    @Resource
    private ErpMachineShiftMapper shiftMapper;
    @Resource
    private ErpMachineSettlementMapper settlementMapper;
    @Resource
    private ErpMachineSettlementItemMapper settlementItemMapper;
    @Resource
    private ErpFinReimburseMapper reimburseMapper;
    @Resource
    private ErpFinReimburseItemMapper reimburseItemMapper;
    @Resource
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMachine(MachineSaveReqVO createReqVO) {
        // 1. 校验并归一化字段（权属、供应商、计费方式、状态、日租单价）
        ErpMachineDO machine = buildMachineDO(createReqVO);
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
        ErpMachineDO updateObj = buildMachineDO(updateReqVO);
        // 2. 已被台班或月结明细引用的机械禁止修改权属类型（避免历史口径漂移）
        if (!Objects.equals(oldMachine.getOwnershipType(), updateObj.getOwnershipType())
                && (shiftMapper.selectCountByMachineId(updateReqVO.getId()) > 0
                || settlementItemMapper.selectCountByMachineId(updateReqVO.getId()) > 0)) {
            throw exception(MACHINE_UPDATE_OWNERSHIP_HAS_SHIFT, updateReqVO.getId());
        }
        // 3. 单条 UPDATE 原子更新全部可变字段（含 supplier_id = null）
        // updateById 默认 NOT_NULL 策略会跳过 null 字段，导致 LEASED -> OWNED 时
        // ownership_type 已改而 supplier_id 未清空，直接触发 chk_erp_machine_ownership。
        machineMapper.update(null, new LambdaUpdateWrapper<ErpMachineDO>()
                .eq(ErpMachineDO::getId, updateReqVO.getId())
                .set(ErpMachineDO::getName, updateObj.getName())
                .set(ErpMachineDO::getModel, updateObj.getModel())
                .set(ErpMachineDO::getPlateOrSerial, updateObj.getPlateOrSerial())
                .set(ErpMachineDO::getOwnershipType, updateObj.getOwnershipType())
                .set(ErpMachineDO::getSupplierId, updateObj.getSupplierId())
                .set(ErpMachineDO::getBillingUnit, updateObj.getBillingUnit())
                .set(ErpMachineDO::getDefaultDailyRate, updateObj.getDefaultDailyRate())
                .set(ErpMachineDO::getFuelIncluded, updateObj.getFuelIncluded())
                .set(ErpMachineDO::getRepairIncluded, updateObj.getRepairIncluded())
                .set(ErpMachineDO::getStatus, updateObj.getStatus())
                .set(ErpMachineDO::getRemark, updateObj.getRemark())
                .set(ErpMachineDO::getUpdater,
                        StrUtil.blankToDefault(SecurityFrameworkUtils.getLoginUserNickname(), ""))
                .set(ErpMachineDO::getUpdateTime, LocalDateTime.now()));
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
        // 2. 台班月结租金：已过账月结 -> 明细 -> 按机械汇总。
        //    账期按 settle_date 判断（月结成本也按 settle_date 过账），不能用 period_ym：
        //    跨月补结/提前结算时 period_ym 与成本归属期间不一致。
        Map<Long, BigDecimal> settlementByMachine = new TreeMap<>();
        List<ErpMachineSettlementDO> settlements = settlementMapper
                .selectListByStatuses(POSTED_SETTLEMENT_STATUSES);
        List<Long> settlementIds = new ArrayList<>();
        for (ErpMachineSettlementDO settlement : settlements) {
            if (period != null && (settlement.getSettleDate() == null
                    || !period.equals(YearMonth.from(settlement.getSettleDate())))) {
                continue;
            }
            settlementIds.add(settlement.getId());
        }
        List<ErpMachineSettlementItemDO> settlementItems = settlementItemMapper
                .selectListBySettlementIds(settlementIds);
        BigDecimal publicSettlementAmount = BigDecimal.ZERO;
        for (ErpMachineSettlementItemDO item : settlementItems) {
            if (query.getProjectId() != null && !Objects.equals(query.getProjectId(), item.getProjectId())) {
                continue;
            }
            // 未明确挂机械的调整项进入公共兜底行，保证单机合计 + 公共 = 项目机械总成本
            if (item.getMachineId() == null) {
                publicSettlementAmount = publicSettlementAmount.add(nullToZero(item.getAmount()));
                continue;
            }
            settlementByMachine.merge(item.getMachineId(), nullToZero(item.getAmount()), BigDecimal::add);
        }
        // 3. 油修报销：已审批/已付款的报销头（含随工资发放）-> 按审批金额分摊明细 -> 按机械汇总。
        //    必须用 ErpReimburseAllocator 的审批金额分摊结果，不能用明细原始金额：
        //    审批金额可能低于申报总额，成本台账只写分摊后的金额。
        Map<Long, BigDecimal> reimburseByMachine = new TreeMap<>();
        BigDecimal publicReimburseAmount = BigDecimal.ZERO;
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseDO>()
                        .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                                ReimburseStatusEnum.PAID.getStatus())
                        .ge(period != null, ErpFinReimburseDO::getReimburseDate,
                                period != null ? period.atDay(1) : null)
                        .le(period != null, ErpFinReimburseDO::getReimburseDate,
                                period != null ? period.atEndOfMonth() : null)
                        .orderByAsc(ErpFinReimburseDO::getId));
        if (CollUtil.isNotEmpty(reimburses)) {
            Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(reimburses, ErpFinReimburseDO::getId);
            List<ErpFinReimburseItemDO> reimburseItems = reimburseItemMapper.selectListByReimburseIds(
                    convertSet(reimburses, ErpFinReimburseDO::getId));
            Map<Long, List<ErpFinReimburseItemDO>> itemsByReimburse = new LinkedHashMap<>();
            for (ErpFinReimburseItemDO item : reimburseItems) {
                itemsByReimburse.computeIfAbsent(item.getReimburseId(), key -> new ArrayList<>())
                        .add(item);
            }
            for (Map.Entry<Long, List<ErpFinReimburseItemDO>> entry : itemsByReimburse.entrySet()) {
                ErpFinReimburseDO reimburse = reimburseMap.get(entry.getKey());
                if (reimburse == null) {
                    continue;
                }
                List<ErpFinReimburseItemDO> items = entry.getValue();
                BigDecimal approvedAmount = reimburse.getApprovedAmount() != null
                        ? reimburse.getApprovedAmount()
                        : items.stream().map(item -> nullToZero(item.getAmount()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                Map<Long, BigDecimal> allocatedAmounts =
                        ErpReimburseAllocator.allocate(items, approvedAmount);
                for (ErpFinReimburseItemDO item : items) {
                    if (!MACHINE_EXPENSE_CATEGORIES.contains(item.getExpenseCategory())) {
                        continue;
                    }
                    BigDecimal amount = allocatedAmounts.get(item.getId());
                    if (amount == null || amount.signum() <= 0) {
                        continue;
                    }
                    Long projectId = item.getProjectId() != null ? item.getProjectId()
                            : reimburse.getProjectId();
                    // 与项目成本台账口径一致：无项目归属的报销不写成本，也不进入机械成本汇总
                    if (projectId == null
                            || (query.getProjectId() != null
                            && !Objects.equals(query.getProjectId(), projectId))) {
                        continue;
                    }
                    if (item.getMachineId() == null) {
                        publicReimburseAmount = publicReimburseAmount.add(amount);
                    } else {
                        reimburseByMachine.merge(item.getMachineId(), amount, BigDecimal::add);
                    }
                }
            }
        }
        // 4. 其他支出中计入 MACHINE 成本的部分（如机械赔款、调整），无机械维度，进入公共兜底行
        BigDecimal publicOtherEntryAmount = BigDecimal.ZERO;
        List<ErpFinOtherEntryDO> otherEntries = otherEntryMapper.selectList(
                new LambdaQueryWrapper<ErpFinOtherEntryDO>()
                        .eq(ErpFinOtherEntryDO::getStatus, ErpFinOtherEntryMapper.STATUS_ACTIVE)
                        .eq(ErpFinOtherEntryDO::getDirection, "OUT")
                        .eq(ErpFinOtherEntryDO::getIncludeInCost, true)
                        .eq(ErpFinOtherEntryDO::getCostType, CostTypeEnum.MACHINE.getCostType())
                        .eq(query.getProjectId() != null, ErpFinOtherEntryDO::getProjectId,
                                query.getProjectId())
                        .ge(period != null, ErpFinOtherEntryDO::getEntryDate,
                                period != null ? period.atDay(1) : null)
                        .le(period != null, ErpFinOtherEntryDO::getEntryDate,
                                period != null ? period.atEndOfMonth() : null));
        for (ErpFinOtherEntryDO entry : otherEntries) {
            publicOtherEntryAmount = publicOtherEntryAmount.add(nullToZero(entry.getAmount()));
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
    private ErpMachineDO buildMachineDO(MachineSaveReqVO reqVO) {
        // 1. 权属类型
        String ownershipType = reqVO.getOwnershipType();
        if (!MachineOwnershipTypeEnum.isValid(ownershipType)) {
            throw exception(MACHINE_OWNERSHIP_INVALID, ownershipType);
        }
        boolean leased = MachineOwnershipTypeEnum.LEASED.getType().equals(ownershipType);
        // 2. 计费方式固定 DAY
        String billingUnit = StrUtil.blankToDefault(reqVO.getBillingUnit(), BILLING_UNIT_DAY);
        if (!BILLING_UNIT_DAY.equals(billingUnit)) {
            throw exception(MACHINE_BILLING_UNIT_INVALID, billingUnit);
        }
        // 3. 状态缺省启用
        Integer status = reqVO.getStatus() != null ? reqVO.getStatus() : MachineStatusEnum.ENABLE.getStatus();
        if (!MachineStatusEnum.isValid(status)) {
            throw exception(MACHINE_STATUS_INVALID, status);
        }
        // 4. 默认日租单价缺省 0，不能为负；自有机械恒为 0
        BigDecimal defaultDailyRate = reqVO.getDefaultDailyRate() != null
                ? reqVO.getDefaultDailyRate() : BigDecimal.ZERO;
        if (defaultDailyRate.signum() < 0) {
            throw exception(MACHINE_DAILY_RATE_INVALID);
        }
        // 5. 供应商与含油/含修
        Long supplierId;
        boolean fuelIncluded;
        boolean repairIncluded;
        if (leased) {
            if (reqVO.getSupplierId() == null) {
                throw exception(MACHINE_SUPPLIER_REQUIRED);
            }
            erpAdapter.validateSupplier(reqVO.getSupplierId());
            supplierId = reqVO.getSupplierId();
            fuelIncluded = Boolean.TRUE.equals(reqVO.getFuelIncluded());
            repairIncluded = Boolean.TRUE.equals(reqVO.getRepairIncluded());
        } else {
            if (reqVO.getSupplierId() != null) {
                throw exception(MACHINE_SUPPLIER_NOT_ALLOWED);
            }
            supplierId = null;
            fuelIncluded = false;
            repairIncluded = false;
            defaultDailyRate = BigDecimal.ZERO;
        }
        // 6. 字符串统一缺省空串，避免 null
        return ErpMachineDO.builder()
                .name(StrUtil.blankToDefault(reqVO.getName(), ""))
                .model(StrUtil.blankToDefault(reqVO.getModel(), ""))
                .plateOrSerial(StrUtil.blankToDefault(reqVO.getPlateOrSerial(), ""))
                .ownershipType(ownershipType)
                .supplierId(supplierId)
                .billingUnit(billingUnit)
                .defaultDailyRate(defaultDailyRate)
                .fuelIncluded(fuelIncluded)
                .repairIncluded(repairIncluded)
                .status(status)
                .remark(StrUtil.blankToDefault(reqVO.getRemark(), ""))
                .build();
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
