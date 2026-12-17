package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixAttendanceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixCellRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixColumnRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixDayRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixGrandTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixMealRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixWorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_MONTH_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_PROJECT_PERIOD_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING;

@Service
@Validated
public class ErpAttendanceMealMatrixServiceImpl implements ErpAttendanceMealMatrixService {

    private static final int ATTENDANCE_DAYS_SCALE = 1;
    private static final int HOURS_SCALE = 2;
    private static final int AMOUNT_SCALE = 6;
    private static final BigDecimal HALF_ATTENDANCE_DAYS = new BigDecimal("0.5");
    private static final Integer WORK_LOG_CONFIRMED_STATUS = WorkLogStatusEnum.CONFIRMED.getStatus();
    private static final Integer WORK_LOG_VOIDED_STATUS = WorkLogStatusEnum.VOIDED.getStatus();
    private static final Integer MEAL_RECORD_CONFIRMED_STATUS = MealRecordStatusEnum.CONFIRMED.getStatus();

    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerMapper workerMapper;
    @Resource
    private ErpWorkLogMapper workLogMapper;
    @Resource
    private ErpWorkLogItemMapper workLogItemMapper;
    @Resource
    private ErpMealRecordMapper mealRecordMapper;
    @Resource
    private ErpMealRecordItemMapper mealRecordItemMapper;

    @Override
    public AttendanceMealMatrixRespVO getMonthlyMatrix(Long projectId, String month) {
        YearMonth requestedMonth = parseMonth(month);
        ErpProjectDO project = projectService.validateProjectExists(projectId);
        LocalDate projectStartDate = project.getStartDate();
        LocalDate projectEndDate = project.getEndDate();
        if (projectStartDate == null) {
            throw exception(ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING, projectId);
        }
        if (projectEndDate != null && projectStartDate.isAfter(projectEndDate)) {
            throw exception(ATTENDANCE_MEAL_MATRIX_PROJECT_PERIOD_INVALID,
                    projectId, projectStartDate, projectEndDate);
        }

        LocalDate latestWorkLogDate = workLogMapper.selectLatestDateForAttendanceMatrix(
                projectId, projectStartDate, projectEndDate);
        LocalDate latestMealDate = mealRecordMapper.selectLatestDateByProjectAndDateRange(
                projectId, projectStartDate, projectEndDate);
        LocalDate latestRecordDate = laterDate(latestWorkLogDate, latestMealDate);
        if (latestRecordDate == null) {
            return buildEmptyRespVO(projectId, project);
        }

        YearMonth firstMonth = YearMonth.from(projectStartDate);
        YearMonth lastMonth = YearMonth.from(latestRecordDate);
        YearMonth selectedMonth = requestedMonth != null ? requestedMonth : lastMonth;
        if (selectedMonth.isBefore(firstMonth) || selectedMonth.isAfter(lastMonth)) {
            throw exception(ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE,
                    selectedMonth.toString(), firstMonth.toString(), lastMonth.toString());
        }

        LocalDate rangeStartDate = laterDate(selectedMonth.atDay(1), projectStartDate);
        LocalDate rangeEndDate = earlierDate(selectedMonth.atEndOfMonth(), projectEndDate);
        if (rangeStartDate.isAfter(rangeEndDate)) {
            throw exception(ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE,
                    selectedMonth.toString(), firstMonth.toString(), lastMonth.toString());
        }

        List<AttendanceMealMatrixDayRespVO> days = buildDays(rangeStartDate, rangeEndDate);
        List<ErpWorkerDO> workerList = nullToEmpty(workerMapper.selectListForAttendanceMatrix(
                rangeStartDate, rangeEndDate));
        List<AttendanceMealMatrixWorkerRespVO> workers = buildWorkers(workerList, rangeStartDate, rangeEndDate);
        Map<Long, AttendanceMealMatrixWorkerRespVO> workerMap = new HashMap<>();
        for (AttendanceMealMatrixWorkerRespVO worker : workers) {
            workerMap.put(worker.getWorkerId(), worker);
            worker.setConfirmed(newTotals());
            worker.setUnconfirmed(newTotals());
        }

        Map<LocalDate, AttendanceMealMatrixTotalsRespVO> columnConfirmed = new LinkedHashMap<>();
        Map<LocalDate, AttendanceMealMatrixTotalsRespVO> columnUnconfirmed = new LinkedHashMap<>();
        for (AttendanceMealMatrixDayRespVO day : days) {
            columnConfirmed.put(day.getDate(), newTotals());
            columnUnconfirmed.put(day.getDate(), newTotals());
        }
        AttendanceMealMatrixTotalsRespVO grandConfirmed = newTotals();
        AttendanceMealMatrixTotalsRespVO grandUnconfirmed = newTotals();

        Map<CellKey, AttendanceMealMatrixCellRespVO> cellMap = loadCells(
                projectId, rangeStartDate, rangeEndDate, workerMap);
        List<AttendanceMealMatrixCellRespVO> cells = new ArrayList<>();
        for (AttendanceMealMatrixWorkerRespVO worker : workers) {
            for (AttendanceMealMatrixDayRespVO day : days) {
                AttendanceMealMatrixCellRespVO cell = cellMap.get(
                        new CellKey(worker.getWorkerId(), day.getDate()));
                if (cell == null) {
                    continue;
                }
                cells.add(cell);
                accumulateCell(cell, worker.getConfirmed(), worker.getUnconfirmed(),
                        columnConfirmed.get(day.getDate()), columnUnconfirmed.get(day.getDate()),
                        grandConfirmed, grandUnconfirmed);
            }
        }

        for (AttendanceMealMatrixWorkerRespVO worker : workers) {
            normalizeTotals(worker.getConfirmed());
            normalizeTotals(worker.getUnconfirmed());
        }
        List<AttendanceMealMatrixColumnRespVO> columns = buildColumns(
                days, columnConfirmed, columnUnconfirmed);
        normalizeTotals(grandConfirmed);
        normalizeTotals(grandUnconfirmed);
        AttendanceMealMatrixGrandTotalsRespVO grandTotals = new AttendanceMealMatrixGrandTotalsRespVO();
        grandTotals.setConfirmed(grandConfirmed);
        grandTotals.setUnconfirmed(grandUnconfirmed);

        AttendanceMealMatrixRespVO resp = buildBaseRespVO(projectId, project);
        resp.setSelectedMonth(selectedMonth.toString());
        resp.setFirstMonth(firstMonth.toString());
        resp.setLastMonth(lastMonth.toString());
        resp.setRangeStartDate(rangeStartDate);
        resp.setRangeEndDate(rangeEndDate);
        resp.setHasRecords(true);
        resp.setDays(days);
        resp.setWorkers(workers);
        resp.setCells(cells);
        resp.setColumns(columns);
        resp.setGrandTotals(grandTotals);
        return resp;
    }

    private Map<CellKey, AttendanceMealMatrixCellRespVO> loadCells(
            Long projectId, LocalDate rangeStartDate, LocalDate rangeEndDate,
            Map<Long, AttendanceMealMatrixWorkerRespVO> workerMap) {
        List<ErpWorkLogDO> workLogs = nullToEmpty(workLogMapper.selectListForAttendanceMatrix(
                projectId, rangeStartDate, rangeEndDate));
        Map<Long, ErpWorkLogDO> workLogMap = new HashMap<>();
        for (ErpWorkLogDO workLog : workLogs) {
            if (workLog.getId() == null || workLog.getTeamId() != null
                    || WORK_LOG_VOIDED_STATUS.equals(workLog.getStatus())
                    || workLog.getWorkDate() == null
                    || workLog.getWorkDate().isBefore(rangeStartDate)
                    || workLog.getWorkDate().isAfter(rangeEndDate)) {
                continue;
            }
            workLogMap.put(workLog.getId(), workLog);
        }
        List<ErpWorkLogItemDO> workLogItems = workLogMap.isEmpty()
                ? Collections.emptyList()
                : nullToEmpty(workLogItemMapper.selectListByLogIds(workLogMap.keySet()));

        List<ErpMealRecordDO> mealRecords = nullToEmpty(mealRecordMapper.selectListByMonth(
                projectId, rangeStartDate, rangeEndDate));
        Map<Long, ErpMealRecordDO> mealRecordMap = new HashMap<>();
        for (ErpMealRecordDO mealRecord : mealRecords) {
            if (mealRecord.getId() == null || mealRecord.getMealDate() == null
                    || mealRecord.getMealDate().isBefore(rangeStartDate)
                    || mealRecord.getMealDate().isAfter(rangeEndDate)) {
                continue;
            }
            mealRecordMap.put(mealRecord.getId(), mealRecord);
        }
        List<ErpMealRecordItemDO> mealRecordItems = mealRecordMap.isEmpty()
                ? Collections.emptyList()
                : nullToEmpty(mealRecordItemMapper.selectListByRecordIds(mealRecordMap.keySet()));

        Map<CellKey, AttendanceMealMatrixCellRespVO> cells = new HashMap<>();
        for (ErpWorkLogItemDO item : workLogItems) {
            ErpWorkLogDO workLog = workLogMap.get(item.getLogId());
            if (workLog == null) {
                continue;
            }
            AttendanceMealMatrixWorkerRespVO worker = workerMap.get(item.getWorkerId());
            if (worker == null || !isActiveOn(worker, workLog.getWorkDate())) {
                continue;
            }
            AttendanceMealMatrixCellRespVO cell = cells.computeIfAbsent(
                    new CellKey(worker.getWorkerId(), workLog.getWorkDate()),
                    key -> newCell(worker.getWorkerId(), workLog.getWorkDate()));
            cell.setAttendance(buildAttendance(workLog, item));
        }
        for (ErpMealRecordItemDO item : mealRecordItems) {
            ErpMealRecordDO mealRecord = mealRecordMap.get(item.getRecordId());
            if (mealRecord == null) {
                continue;
            }
            boolean lunch = MealTypeEnum.LUNCH.getType().equals(mealRecord.getMealType());
            boolean dinner = MealTypeEnum.DINNER.getType().equals(mealRecord.getMealType());
            if (!lunch && !dinner) {
                continue;
            }
            AttendanceMealMatrixWorkerRespVO worker = workerMap.get(item.getWorkerId());
            if (worker == null || !isActiveOn(worker, mealRecord.getMealDate())) {
                continue;
            }
            AttendanceMealMatrixCellRespVO cell = cells.computeIfAbsent(
                    new CellKey(worker.getWorkerId(), mealRecord.getMealDate()),
                    key -> newCell(worker.getWorkerId(), mealRecord.getMealDate()));
            AttendanceMealMatrixMealRespVO meal = buildMeal(mealRecord, item);
            if (lunch) {
                cell.setLunch(meal);
            } else {
                cell.setDinner(meal);
            }
        }
        return cells;
    }

    private static List<AttendanceMealMatrixWorkerRespVO> buildWorkers(
            List<ErpWorkerDO> workerList, LocalDate rangeStartDate, LocalDate rangeEndDate) {
        List<AttendanceMealMatrixWorkerRespVO> workers = new ArrayList<>();
        for (ErpWorkerDO worker : workerList) {
            if (worker.getId() == null || worker.getEntryDate() == null) {
                continue;
            }
            LocalDate activeStartDate = laterDate(worker.getEntryDate(), rangeStartDate);
            LocalDate activeEndDate = worker.getLeaveDate() == null
                    ? rangeEndDate : earlierDate(worker.getLeaveDate(), rangeEndDate);
            if (activeStartDate.isAfter(activeEndDate)) {
                continue;
            }
            AttendanceMealMatrixWorkerRespVO vo = new AttendanceMealMatrixWorkerRespVO();
            vo.setWorkerId(worker.getId());
            vo.setWorkerName(worker.getName());
            vo.setEntryDate(worker.getEntryDate());
            vo.setLeaveDate(worker.getLeaveDate());
            vo.setActiveStartDate(activeStartDate);
            vo.setActiveEndDate(activeEndDate);
            workers.add(vo);
        }
        workers.sort(Comparator
                .comparing(AttendanceMealMatrixWorkerRespVO::getWorkerName,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(AttendanceMealMatrixWorkerRespVO::getWorkerId,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return workers;
    }

    private static AttendanceMealMatrixAttendanceRespVO buildAttendance(
            ErpWorkLogDO workLog, ErpWorkLogItemDO item) {
        AttendanceMealMatrixAttendanceRespVO vo = new AttendanceMealMatrixAttendanceRespVO();
        vo.setStatus(workLog.getStatus());
        vo.setAttendanceType(item.getAttendanceType());
        vo.setNormalHours(scale(item.getNormalHours(), HOURS_SCALE));
        vo.setOvertimeHours(scale(item.getOvertimeHours(), HOURS_SCALE));
        vo.setAmount(scale(item.getAmount(), AMOUNT_SCALE));
        vo.setRemark(item.getRemark());
        vo.setWorkLogId(workLog.getId());
        vo.setItemId(item.getId());
        return vo;
    }

    private static AttendanceMealMatrixMealRespVO buildMeal(
            ErpMealRecordDO mealRecord, ErpMealRecordItemDO item) {
        AttendanceMealMatrixMealRespVO vo = new AttendanceMealMatrixMealRespVO();
        vo.setStatus(mealRecord.getStatus());
        vo.setMealPortions(item.getMealPortions() != null ? item.getMealPortions() : 0);
        vo.setUnitPrice(scale(item.getUnitPrice(), AMOUNT_SCALE));
        vo.setAmount(scale(item.getAmount(), AMOUNT_SCALE));
        vo.setRemark(item.getRemark());
        vo.setRecordId(mealRecord.getId());
        vo.setItemId(item.getId());
        return vo;
    }

    private static void accumulateCell(
            AttendanceMealMatrixCellRespVO cell,
            AttendanceMealMatrixTotalsRespVO rowConfirmed,
            AttendanceMealMatrixTotalsRespVO rowUnconfirmed,
            AttendanceMealMatrixTotalsRespVO columnConfirmed,
            AttendanceMealMatrixTotalsRespVO columnUnconfirmed,
            AttendanceMealMatrixTotalsRespVO grandConfirmed,
            AttendanceMealMatrixTotalsRespVO grandUnconfirmed) {
        if (cell.getAttendance() != null) {
            boolean confirmed = WORK_LOG_CONFIRMED_STATUS.equals(cell.getAttendance().getStatus());
            addAttendance(confirmed ? rowConfirmed : rowUnconfirmed, cell.getAttendance());
            addAttendance(confirmed ? columnConfirmed : columnUnconfirmed, cell.getAttendance());
            addAttendance(confirmed ? grandConfirmed : grandUnconfirmed, cell.getAttendance());
        }
        if (cell.getLunch() != null) {
            boolean confirmed = MEAL_RECORD_CONFIRMED_STATUS.equals(cell.getLunch().getStatus());
            addMeal(confirmed ? rowConfirmed : rowUnconfirmed, cell.getLunch(), true);
            addMeal(confirmed ? columnConfirmed : columnUnconfirmed, cell.getLunch(), true);
            addMeal(confirmed ? grandConfirmed : grandUnconfirmed, cell.getLunch(), true);
        }
        if (cell.getDinner() != null) {
            boolean confirmed = MEAL_RECORD_CONFIRMED_STATUS.equals(cell.getDinner().getStatus());
            addMeal(confirmed ? rowConfirmed : rowUnconfirmed, cell.getDinner(), false);
            addMeal(confirmed ? columnConfirmed : columnUnconfirmed, cell.getDinner(), false);
            addMeal(confirmed ? grandConfirmed : grandUnconfirmed, cell.getDinner(), false);
        }
    }

    private static void addAttendance(AttendanceMealMatrixTotalsRespVO totals,
                                      AttendanceMealMatrixAttendanceRespVO attendance) {
        totals.setAttendanceCount(totals.getAttendanceCount() + 1);
        if (AttendanceTypeEnum.FULL.getType().equals(attendance.getAttendanceType())) {
            totals.setFullDays(totals.getFullDays() + 1);
            totals.setAttendanceDays(totals.getAttendanceDays().add(BigDecimal.ONE));
        } else if (AttendanceTypeEnum.HALF.getType().equals(attendance.getAttendanceType())) {
            totals.setHalfDays(totals.getHalfDays() + 1);
            totals.setAttendanceDays(totals.getAttendanceDays().add(HALF_ATTENDANCE_DAYS));
        } else if (AttendanceTypeEnum.LEAVE.getType().equals(attendance.getAttendanceType())) {
            totals.setLeaveDays(totals.getLeaveDays() + 1);
        }
        totals.setNormalHours(totals.getNormalHours().add(nullToZero(attendance.getNormalHours())));
        totals.setOvertimeHours(totals.getOvertimeHours().add(nullToZero(attendance.getOvertimeHours())));
        totals.setAttendanceAmount(totals.getAttendanceAmount().add(nullToZero(attendance.getAmount())));
    }

    private static void addMeal(AttendanceMealMatrixTotalsRespVO totals,
                                AttendanceMealMatrixMealRespVO meal, boolean lunch) {
        long portions = meal.getMealPortions() != null ? meal.getMealPortions() : 0L;
        if (lunch) {
            totals.setLunchPortions(totals.getLunchPortions() + portions);
        } else {
            totals.setDinnerPortions(totals.getDinnerPortions() + portions);
        }
        totals.setMealAmount(totals.getMealAmount().add(nullToZero(meal.getAmount())));
    }

    private static List<AttendanceMealMatrixDayRespVO> buildDays(LocalDate startDate, LocalDate endDate) {
        List<AttendanceMealMatrixDayRespVO> days = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            AttendanceMealMatrixDayRespVO day = new AttendanceMealMatrixDayRespVO();
            day.setDate(date);
            day.setDayOfMonth(date.getDayOfMonth());
            day.setWeekday(date.getDayOfWeek().getValue());
            days.add(day);
        }
        return days;
    }

    private static List<AttendanceMealMatrixColumnRespVO> buildColumns(
            List<AttendanceMealMatrixDayRespVO> days,
            Map<LocalDate, AttendanceMealMatrixTotalsRespVO> confirmedByDate,
            Map<LocalDate, AttendanceMealMatrixTotalsRespVO> unconfirmedByDate) {
        List<AttendanceMealMatrixColumnRespVO> columns = new ArrayList<>(days.size());
        for (AttendanceMealMatrixDayRespVO day : days) {
            AttendanceMealMatrixTotalsRespVO confirmed = confirmedByDate.get(day.getDate());
            AttendanceMealMatrixTotalsRespVO unconfirmed = unconfirmedByDate.get(day.getDate());
            normalizeTotals(confirmed);
            normalizeTotals(unconfirmed);
            AttendanceMealMatrixColumnRespVO column = new AttendanceMealMatrixColumnRespVO();
            column.setDate(day.getDate());
            column.setConfirmed(confirmed);
            column.setUnconfirmed(unconfirmed);
            columns.add(column);
        }
        return columns;
    }

    private static AttendanceMealMatrixRespVO buildEmptyRespVO(Long projectId, ErpProjectDO project) {
        AttendanceMealMatrixRespVO resp = buildBaseRespVO(projectId, project);
        resp.setHasRecords(false);
        resp.setDays(Collections.emptyList());
        resp.setWorkers(Collections.emptyList());
        resp.setCells(Collections.emptyList());
        resp.setColumns(Collections.emptyList());
        AttendanceMealMatrixTotalsRespVO confirmed = newTotals();
        AttendanceMealMatrixTotalsRespVO unconfirmed = newTotals();
        normalizeTotals(confirmed);
        normalizeTotals(unconfirmed);
        AttendanceMealMatrixGrandTotalsRespVO grandTotals = new AttendanceMealMatrixGrandTotalsRespVO();
        grandTotals.setConfirmed(confirmed);
        grandTotals.setUnconfirmed(unconfirmed);
        resp.setGrandTotals(grandTotals);
        return resp;
    }

    private static AttendanceMealMatrixRespVO buildBaseRespVO(Long projectId, ErpProjectDO project) {
        AttendanceMealMatrixRespVO resp = new AttendanceMealMatrixRespVO();
        resp.setProjectId(projectId);
        resp.setProjectName(project.getName());
        resp.setProjectStartDate(project.getStartDate());
        resp.setProjectEndDate(project.getEndDate());
        return resp;
    }

    private static AttendanceMealMatrixTotalsRespVO newTotals() {
        AttendanceMealMatrixTotalsRespVO totals = new AttendanceMealMatrixTotalsRespVO();
        totals.setAttendanceCount(0L);
        totals.setAttendanceDays(BigDecimal.ZERO);
        totals.setFullDays(0L);
        totals.setHalfDays(0L);
        totals.setLeaveDays(0L);
        totals.setNormalHours(BigDecimal.ZERO);
        totals.setOvertimeHours(BigDecimal.ZERO);
        totals.setAttendanceAmount(BigDecimal.ZERO);
        totals.setLunchPortions(0L);
        totals.setDinnerPortions(0L);
        totals.setMealAmount(BigDecimal.ZERO);
        return totals;
    }

    private static void normalizeTotals(AttendanceMealMatrixTotalsRespVO totals) {
        totals.setAttendanceDays(scale(totals.getAttendanceDays(), ATTENDANCE_DAYS_SCALE));
        totals.setNormalHours(scale(totals.getNormalHours(), HOURS_SCALE));
        totals.setOvertimeHours(scale(totals.getOvertimeHours(), HOURS_SCALE));
        totals.setAttendanceAmount(scale(totals.getAttendanceAmount(), AMOUNT_SCALE));
        totals.setMealAmount(scale(totals.getMealAmount(), AMOUNT_SCALE));
    }

    private static AttendanceMealMatrixCellRespVO newCell(Long workerId, LocalDate date) {
        AttendanceMealMatrixCellRespVO cell = new AttendanceMealMatrixCellRespVO();
        cell.setWorkerId(workerId);
        cell.setDate(date);
        return cell;
    }

    private static boolean isActiveOn(AttendanceMealMatrixWorkerRespVO worker, LocalDate date) {
        return !date.isBefore(worker.getActiveStartDate()) && !date.isAfter(worker.getActiveEndDate());
    }

    private static YearMonth parseMonth(String month) {
        String value = StrUtil.trimToNull(month);
        if (value == null) {
            return null;
        }
        try {
            return YearMonth.parse(value);
        } catch (DateTimeParseException ex) {
            throw exception(ATTENDANCE_MEAL_MATRIX_MONTH_INVALID, value);
        }
    }

    private static LocalDate laterDate(LocalDate first, LocalDate second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return first.isAfter(second) ? first : second;
    }

    private static LocalDate earlierDate(LocalDate first, LocalDate second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return first.isBefore(second) ? first : second;
    }

    private static BigDecimal scale(BigDecimal value, int scale) {
        return (value != null ? value : BigDecimal.ZERO).setScale(scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static <T> List<T> nullToEmpty(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }

    private record CellKey(Long workerId, LocalDate date) {
    }

}
