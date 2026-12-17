package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixAttendanceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixCellRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixColumnRespVO;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_MONTH_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_PROJECT_PERIOD_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpAttendanceMealMatrixServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final LocalDate PROJECT_START = LocalDate.of(2026, 10, 15);
    private static final LocalDate PROJECT_END = LocalDate.of(2027, 2, 20);

    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpWorkLogMapper workLogMapper;
    @Mock
    private ErpWorkLogItemMapper workLogItemMapper;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpMealRecordItemMapper mealRecordItemMapper;

    @InjectMocks
    private ErpAttendanceMealMatrixServiceImpl attendanceMealMatrixService;

    @Test
    void getMonthlyMatrix_defaultsToLatestRecordMonthAndBuildsCellsWithAllTotals() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project(PROJECT_START, PROJECT_END));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 3));
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 4));
        when(workerMapper.selectListForAttendanceMatrix(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(
                        worker(13L, "陈三", LocalDate.of(2026, 11, 1), null),
                        worker(11L, "安一", LocalDate.of(2026, 10, 20), null),
                        worker(12L, "白二", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 4))));
        when(workLogMapper.selectListForAttendanceMatrix(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(
                        workLog(100L, LocalDate.of(2026, 11, 2), WorkLogStatusEnum.CONFIRMED.getStatus()),
                        workLog(101L, LocalDate.of(2026, 11, 3), WorkLogStatusEnum.SUBMITTED.getStatus()),
                        workLog(103L, LocalDate.of(2026, 11, 1), WorkLogStatusEnum.VOIDED.getStatus()),
                        workLog(104L, LocalDate.of(2026, 11, 1), WorkLogStatusEnum.CONFIRMED.getStatus(), 9L)));
        when(workLogItemMapper.selectListByLogIds(anyCollection())).thenReturn(List.of(
                workLogItem(1001L, 100L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "1.50", "400.000000", "正常"),
                workLogItem(1002L, 100L, 12L, AttendanceTypeEnum.HALF.getType(), "4.50", "0.00", "200.000000", null),
                workLogItem(1011L, 101L, 11L, AttendanceTypeEnum.LEAVE.getType(), "0.00", "0.00", "0.000000", "请假"),
                workLogItem(1012L, 101L, 12L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(1031L, 103L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "999.000000", null),
                workLogItem(1041L, 104L, 12L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "888.000000", null)));
        when(mealRecordMapper.selectListByMonth(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(
                        mealRecord(200L, LocalDate.of(2026, 11, 2), MealTypeEnum.LUNCH.getType(),
                                MealRecordStatusEnum.CONFIRMED.getStatus()),
                        mealRecord(201L, LocalDate.of(2026, 11, 2), MealTypeEnum.DINNER.getType(),
                                MealRecordStatusEnum.DRAFT.getStatus()),
                        mealRecord(202L, LocalDate.of(2026, 11, 3), MealTypeEnum.LUNCH.getType(),
                                MealRecordStatusEnum.CONFIRMED.getStatus()),
                        mealRecord(203L, LocalDate.of(2026, 11, 4), MealTypeEnum.DINNER.getType(),
                                MealRecordStatusEnum.DRAFT.getStatus())));
        when(mealRecordItemMapper.selectListByRecordIds(anyCollection())).thenReturn(List.of(
                mealItem(2001L, 200L, 11L, 1, "20.000000", "20.000000"),
                mealItem(2002L, 200L, 12L, 2, "20.000000", "40.000000"),
                mealItem(2011L, 201L, 11L, 1, "25.000000", "25.000000"),
                mealItem(2021L, 202L, 12L, 1, "20.000000", "20.000000"),
                mealItem(2031L, 203L, 11L, 1, "25.000000", "25.000000")));

        AttendanceMealMatrixRespVO resp = attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null);

        assertThat(resp.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(resp.getProjectName()).isEqualTo("测试项目");
        assertThat(resp.getProjectStartDate()).isEqualTo(PROJECT_START);
        assertThat(resp.getProjectEndDate()).isEqualTo(PROJECT_END);
        assertThat(resp.getSelectedMonth()).isEqualTo("2026-11");
        assertThat(resp.getFirstMonth()).isEqualTo("2026-10");
        assertThat(resp.getLastMonth()).isEqualTo("2026-11");
        assertThat(resp.getRangeStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(resp.getRangeEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(resp.getHasRecords()).isTrue();
        assertThat(resp.getDays()).hasSize(30);
        assertThat(resp.getDays().get(0).getDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(resp.getDays().get(29).getDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(resp.getDays().get(0).getDayOfMonth()).isEqualTo(1);
        assertThat(resp.getDays().get(29).getDayOfMonth()).isEqualTo(30);

        assertThat(resp.getWorkers()).extracting(AttendanceMealMatrixWorkerRespVO::getWorkerId)
                .containsExactly(11L, 12L, 13L);
        AttendanceMealMatrixWorkerRespVO worker11 = resp.getWorkers().get(0);
        AttendanceMealMatrixWorkerRespVO worker12 = resp.getWorkers().get(1);
        AttendanceMealMatrixWorkerRespVO worker13 = resp.getWorkers().get(2);
        assertThat(worker11.getActiveStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(worker11.getActiveEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(worker12.getActiveStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(worker12.getActiveEndDate()).isEqualTo(LocalDate.of(2026, 11, 4));
        assertThat(worker13.getActiveStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(worker13.getActiveEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));

        assertThat(resp.getCells()).hasSize(5);
        AttendanceMealMatrixCellRespVO cell11Nov2 = findCell(resp, 11L, LocalDate.of(2026, 11, 2));
        AttendanceMealMatrixAttendanceRespVO attendance = cell11Nov2.getAttendance();
        assertThat(attendance.getStatus()).isEqualTo(10);
        assertThat(attendance.getAttendanceType()).isEqualTo(AttendanceTypeEnum.FULL.getType());
        assertThat(attendance.getNormalHours()).isEqualByComparingTo("9.00");
        assertThat(attendance.getOvertimeHours()).isEqualByComparingTo("1.50");
        assertThat(attendance.getAmount()).isEqualByComparingTo("400.000000");
        assertThat(attendance.getRemark()).isEqualTo("正常");
        assertThat(attendance.getWorkLogId()).isEqualTo(100L);
        assertThat(attendance.getItemId()).isEqualTo(1001L);
        AttendanceMealMatrixMealRespVO lunch = cell11Nov2.getLunch();
        assertThat(lunch.getStatus()).isEqualTo(10);
        assertThat(lunch.getMealPortions()).isEqualTo(1);
        assertThat(lunch.getUnitPrice()).isEqualByComparingTo("20.000000");
        assertThat(lunch.getAmount()).isEqualByComparingTo("20.000000");
        assertThat(lunch.getRecordId()).isEqualTo(200L);
        assertThat(lunch.getItemId()).isEqualTo(2001L);
        AttendanceMealMatrixMealRespVO dinner = cell11Nov2.getDinner();
        assertThat(dinner.getStatus()).isEqualTo(0);
        assertThat(dinner.getAmount()).isEqualByComparingTo("25.000000");
        assertThat(dinner.getRecordId()).isEqualTo(201L);
        assertThat(dinner.getItemId()).isEqualTo(2011L);
        AttendanceMealMatrixCellRespVO cell11Nov4 = findCell(resp, 11L, LocalDate.of(2026, 11, 4));
        assertThat(cell11Nov4.getAttendance()).isNull();
        assertThat(cell11Nov4.getLunch()).isNull();
        assertThat(cell11Nov4.getDinner().getAmount()).isEqualByComparingTo("25.000000");

        assertRowTotals(worker11.getConfirmed(), 1, "1.0", 1, 0, 0, "9.00", "1.50", "400.000000", 1, 0, "20.000000");
        assertRowTotals(worker11.getUnconfirmed(), 1, "0.0", 0, 0, 1, "0.00", "0.00", "0.000000", 0, 2, "50.000000");
        assertRowTotals(worker12.getConfirmed(), 1, "0.5", 0, 1, 0, "4.50", "0.00", "200.000000", 3, 0, "60.000000");
        assertRowTotals(worker12.getUnconfirmed(), 1, "1.0", 1, 0, 0, "9.00", "0.00", "350.000000", 0, 0, "0.000000");
        assertRowTotals(worker13.getConfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
        assertRowTotals(worker13.getUnconfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");

        assertThat(resp.getColumns()).hasSize(30);
        assertThat(resp.getColumns().get(29).getDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        AttendanceMealMatrixColumnRespVO nov2 = resp.getColumns().get(1);
        assertThat(nov2.getDate()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertRowTotals(nov2.getConfirmed(), 2, "1.5", 1, 1, 0, "13.50", "1.50", "600.000000", 3, 0, "60.000000");
        assertRowTotals(nov2.getUnconfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 1, "25.000000");
        AttendanceMealMatrixColumnRespVO nov3 = resp.getColumns().get(2);
        assertRowTotals(nov3.getConfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 1, 0, "20.000000");
        assertRowTotals(nov3.getUnconfirmed(), 2, "1.0", 1, 0, 1, "9.00", "0.00", "350.000000", 0, 0, "0.000000");
        AttendanceMealMatrixColumnRespVO nov4 = resp.getColumns().get(3);
        assertRowTotals(nov4.getConfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
        assertRowTotals(nov4.getUnconfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 1, "25.000000");

        assertRowTotals(resp.getGrandTotals().getConfirmed(),
                2, "1.5", 1, 1, 0, "13.50", "1.50", "600.000000", 4, 0, "80.000000");
        assertRowTotals(resp.getGrandTotals().getUnconfirmed(),
                2, "1.0", 1, 0, 1, "9.00", "0.00", "350.000000", 0, 2, "50.000000");

        verify(workerMapper).selectListForAttendanceMatrix(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        verify(workLogMapper).selectListForAttendanceMatrix(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        verify(workLogItemMapper).selectListByLogIds(anyCollection());
        verify(mealRecordMapper).selectListByMonth(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        verify(mealRecordItemMapper).selectListByRecordIds(anyCollection());
    }

    @Test
    void getMonthlyMatrix_earlierMonthUsesFullMonthAndClipsToProjectStart() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project(PROJECT_START, PROJECT_END));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 3));
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 3));
        when(workerMapper.selectListForAttendanceMatrix(
                LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of());
        when(workLogMapper.selectListForAttendanceMatrix(
                PROJECT_ID, LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of());
        when(mealRecordMapper.selectListByMonth(
                PROJECT_ID, LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of());

        AttendanceMealMatrixRespVO resp = attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, "2026-10");

        assertThat(resp.getSelectedMonth()).isEqualTo("2026-10");
        assertThat(resp.getFirstMonth()).isEqualTo("2026-10");
        assertThat(resp.getLastMonth()).isEqualTo("2026-11");
        assertThat(resp.getRangeStartDate()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(resp.getRangeEndDate()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(resp.getHasRecords()).isTrue();
        assertThat(resp.getDays()).hasSize(17);
        assertThat(resp.getDays().get(0).getDate()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(resp.getDays().get(16).getDate()).isEqualTo(LocalDate.of(2026, 10, 31));
        assertThat(resp.getDays().get(0).getWeekday()).isEqualTo(4);
        assertThat(resp.getColumns()).hasSize(17);
        assertThat(resp.getColumns()).allSatisfy(column -> {
            assertRowTotals(column.getConfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
            assertRowTotals(column.getUnconfirmed(), 0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
        });
        assertThat(resp.getWorkers()).isEmpty();
        assertThat(resp.getCells()).isEmpty();
        assertThat(resp.getGrandTotals().getConfirmed().getAttendanceCount()).isZero();
        assertThat(resp.getGrandTotals().getUnconfirmed().getAttendanceCount()).isZero();
    }

    @Test
    void getMonthlyMatrix_excludesVoidedTeamInactiveAndUnlistedWorkerRecords() {
        LocalDate rangeStart = LocalDate.of(2026, 11, 1);
        LocalDate rangeEnd = LocalDate.of(2026, 11, 30);
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(project(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(LocalDate.of(2026, 11, 10));
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(
                PROJECT_ID, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(LocalDate.of(2026, 11, 9));
        when(workerMapper.selectListForAttendanceMatrix(rangeStart, rangeEnd)).thenReturn(List.of(
                worker(12L, "白二", LocalDate.of(2026, 11, 1), null),
                worker(11L, "安一", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 8)),
                worker(13L, "无入场", null, null),
                worker(14L, "已退场", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31))));
        when(workLogMapper.selectListForAttendanceMatrix(PROJECT_ID, rangeStart, rangeEnd)).thenReturn(List.of(
                workLog(200L, LocalDate.of(2026, 11, 6), 10),
                workLog(201L, LocalDate.of(2026, 11, 4), 10),
                workLog(202L, LocalDate.of(2026, 11, 9), 10),
                workLog(203L, LocalDate.of(2026, 11, 7), WorkLogStatusEnum.VOIDED.getStatus()),
                workLog(204L, LocalDate.of(2026, 11, 6), 10, 9L),
                workLog(205L, LocalDate.of(2026, 11, 6), 5),
                workLog(206L, LocalDate.of(2026, 11, 6), 0)));
        when(workLogItemMapper.selectListByLogIds(anyCollection())).thenReturn(List.of(
                workLogItem(2001L, 200L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2011L, 201L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2021L, 202L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2031L, 203L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2041L, 204L, 11L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2051L, 205L, 99L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null),
                workLogItem(2061L, 206L, 12L, AttendanceTypeEnum.FULL.getType(), "9.00", "0.00", "350.000000", null)));
        when(mealRecordMapper.selectListByMonth(PROJECT_ID, rangeStart, rangeEnd)).thenReturn(List.of(
                mealRecord(300L, LocalDate.of(2026, 11, 6), MealTypeEnum.LUNCH.getType(), 10),
                mealRecord(301L, LocalDate.of(2026, 11, 6), MealTypeEnum.DINNER.getType(), 0),
                mealRecord(302L, LocalDate.of(2026, 11, 9), MealTypeEnum.DINNER.getType(), 10),
                mealRecord(303L, LocalDate.of(2026, 11, 2), MealTypeEnum.LUNCH.getType(), 10),
                mealRecord(304L, LocalDate.of(2026, 11, 3), MealTypeEnum.DINNER.getType(), 10)));
        when(mealRecordItemMapper.selectListByRecordIds(anyCollection())).thenReturn(List.of(
                mealItem(3001L, 300L, 11L, 1, "20.000000", "20.000000"),
                mealItem(3011L, 301L, 11L, 1, "25.000000", "25.000000"),
                mealItem(3021L, 302L, 11L, 1, "25.000000", "25.000000"),
                mealItem(3031L, 303L, 12L, 1, "20.000000", "20.000000"),
                mealItem(3041L, 304L, 99L, 1, "25.000000", "25.000000")));

        AttendanceMealMatrixRespVO resp = attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null);

        assertThat(resp.getWorkers()).extracting(AttendanceMealMatrixWorkerRespVO::getWorkerId)
                .containsExactly(11L, 12L);
        AttendanceMealMatrixWorkerRespVO worker11 = resp.getWorkers().get(0);
        assertThat(worker11.getActiveStartDate()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(worker11.getActiveEndDate()).isEqualTo(LocalDate.of(2026, 11, 8));
        assertThat(resp.getCells()).extracting(AttendanceMealMatrixCellRespVO::getWorkerId)
                .containsExactly(11L, 12L, 12L);
        assertThat(resp.getCells()).extracting(AttendanceMealMatrixCellRespVO::getDate)
                .containsExactly(
                        LocalDate.of(2026, 11, 6),
                        LocalDate.of(2026, 11, 2),
                        LocalDate.of(2026, 11, 6));
        assertThat(findCell(resp, 11L, LocalDate.of(2026, 11, 6)).getAttendance()).isNotNull();
        assertThat(findCell(resp, 11L, LocalDate.of(2026, 11, 6)).getLunch()).isNotNull();
        assertThat(findCell(resp, 11L, LocalDate.of(2026, 11, 6)).getDinner()).isNotNull();
        assertThat(resp.getCells()).noneMatch(cell -> cell.getWorkerId().equals(99L));
        assertThat(resp.getCells()).noneMatch(cell -> cell.getDate().equals(LocalDate.of(2026, 11, 4)));
        assertThat(resp.getCells()).noneMatch(cell -> cell.getDate().equals(LocalDate.of(2026, 11, 7)));
        assertThat(resp.getCells()).noneMatch(cell -> cell.getDate().equals(LocalDate.of(2026, 11, 9)));

        assertRowTotals(resp.getGrandTotals().getConfirmed(),
                1, "1.0", 1, 0, 0, "9.00", "0.00", "350.000000", 2, 0, "40.000000");
        assertRowTotals(resp.getGrandTotals().getUnconfirmed(),
                1, "1.0", 1, 0, 0, "9.00", "0.00", "350.000000", 0, 1, "25.000000");
    }

    @Test
    void getMonthlyMatrix_whenNoRecords_returnsEmptyWithoutErrorOrCurrentMonth() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project(PROJECT_START, PROJECT_END));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(null);
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(null);

        AttendanceMealMatrixRespVO withoutMonth =
                attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null);
        AttendanceMealMatrixRespVO withMonth =
                attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, "2026-10");

        for (AttendanceMealMatrixRespVO resp : List.of(withoutMonth, withMonth)) {
            assertThat(resp.getProjectId()).isEqualTo(PROJECT_ID);
            assertThat(resp.getProjectName()).isEqualTo("测试项目");
            assertThat(resp.getProjectStartDate()).isEqualTo(PROJECT_START);
            assertThat(resp.getProjectEndDate()).isEqualTo(PROJECT_END);
            assertThat(resp.getSelectedMonth()).isNull();
            assertThat(resp.getFirstMonth()).isNull();
            assertThat(resp.getLastMonth()).isNull();
            assertThat(resp.getRangeStartDate()).isNull();
            assertThat(resp.getRangeEndDate()).isNull();
            assertThat(resp.getHasRecords()).isFalse();
            assertThat(resp.getDays()).isEmpty();
            assertThat(resp.getWorkers()).isEmpty();
            assertThat(resp.getCells()).isEmpty();
            assertThat(resp.getColumns()).isEmpty();
            assertRowTotals(resp.getGrandTotals().getConfirmed(),
                    0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
            assertRowTotals(resp.getGrandTotals().getUnconfirmed(),
                    0, "0.0", 0, 0, 0, "0.00", "0.00", "0.000000", 0, 0, "0.000000");
        }
        verifyNoInteractions(workerMapper, workLogItemMapper, mealRecordItemMapper);
        verify(workLogMapper, never()).selectListForAttendanceMatrix(any(), any(), any());
        verify(mealRecordMapper, never()).selectListByMonth(any(), any(), any());
    }

    @Test
    void getMonthlyMatrix_whenProjectHasNoEndDate_queriesOpenEndedLatestRecords() {
        LocalDate rangeStart = LocalDate.of(2026, 11, 1);
        LocalDate rangeEnd = LocalDate.of(2026, 11, 30);
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project(PROJECT_START, null));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, null))
                .thenReturn(LocalDate.of(2026, 11, 4));
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, null))
                .thenReturn(LocalDate.of(2026, 11, 3));
        when(workerMapper.selectListForAttendanceMatrix(rangeStart, rangeEnd)).thenReturn(List.of());
        when(workLogMapper.selectListForAttendanceMatrix(PROJECT_ID, rangeStart, rangeEnd))
                .thenReturn(List.of());
        when(mealRecordMapper.selectListByMonth(PROJECT_ID, rangeStart, rangeEnd))
                .thenReturn(List.of());

        AttendanceMealMatrixRespVO resp = attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null);

        assertThat(resp.getProjectStartDate()).isEqualTo(PROJECT_START);
        assertThat(resp.getProjectEndDate()).isNull();
        assertThat(resp.getSelectedMonth()).isEqualTo("2026-11");
        assertThat(resp.getFirstMonth()).isEqualTo("2026-10");
        assertThat(resp.getLastMonth()).isEqualTo("2026-11");
        assertThat(resp.getRangeStartDate()).isEqualTo(rangeStart);
        assertThat(resp.getRangeEndDate()).isEqualTo(rangeEnd);
        assertThat(resp.getHasRecords()).isTrue();
        assertThat(resp.getDays()).hasSize(30);
        verify(workLogMapper).selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, null);
        verify(mealRecordMapper).selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, null);
    }

    @Test
    void getMonthlyMatrix_whenProjectPeriodMissingOrInvalid_throwsClearError() {
        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(project(null, PROJECT_END));

        assertThatThrownBy(() -> attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ATTENDANCE_MEAL_MATRIX_PROJECT_START_DATE_MISSING.getCode());

        when(projectService.validateProjectExists(PROJECT_ID))
                .thenReturn(project(PROJECT_END, PROJECT_START));

        assertThatThrownBy(() -> attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, null))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ATTENDANCE_MEAL_MATRIX_PROJECT_PERIOD_INVALID.getCode());

        verifyNoInteractions(workerMapper, workLogMapper, workLogItemMapper, mealRecordMapper, mealRecordItemMapper);
    }

    @Test
    void getMonthlyMatrix_invalidMonthFormat_throwsClearError() {
        assertThatThrownBy(() -> attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, "2026-13"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ATTENDANCE_MEAL_MATRIX_MONTH_INVALID.getCode());

        verifyNoInteractions(projectService, workerMapper, workLogMapper, workLogItemMapper,
                mealRecordMapper, mealRecordItemMapper);
    }

    @Test
    void getMonthlyMatrix_monthOutsideFirstAndLastMonth_throwsClearError() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(project(PROJECT_START, PROJECT_END));
        when(workLogMapper.selectLatestDateForAttendanceMatrix(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 3));
        when(mealRecordMapper.selectLatestDateByProjectAndDateRange(PROJECT_ID, PROJECT_START, PROJECT_END))
                .thenReturn(LocalDate.of(2026, 11, 3));

        assertThatThrownBy(() -> attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, "2026-09"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE.getCode());

        assertThatThrownBy(() -> attendanceMealMatrixService.getMonthlyMatrix(PROJECT_ID, "2026-12"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ATTENDANCE_MEAL_MATRIX_MONTH_OUT_OF_RANGE.getCode());
    }

    private static ErpProjectDO project(LocalDate startDate, LocalDate endDate) {
        return ErpProjectDO.builder()
                .id(PROJECT_ID)
                .name("测试项目")
                .startDate(startDate)
                .endDate(endDate)
                .build();
    }

    private static ErpWorkerDO worker(Long id, String name, LocalDate entryDate, LocalDate leaveDate) {
        return ErpWorkerDO.builder()
                .id(id)
                .name(name)
                .entryDate(entryDate)
                .leaveDate(leaveDate)
                .build();
    }

    private static ErpWorkLogDO workLog(Long id, LocalDate workDate, Integer status) {
        return workLog(id, workDate, status, null);
    }

    private static ErpWorkLogDO workLog(Long id, LocalDate workDate, Integer status, Long teamId) {
        return ErpWorkLogDO.builder()
                .id(id)
                .projectId(PROJECT_ID)
                .teamId(teamId)
                .workDate(workDate)
                .status(status)
                .build();
    }

    private static ErpWorkLogItemDO workLogItem(Long id, Long logId, Long workerId, String attendanceType,
                                                String normalHours, String overtimeHours, String amount, String remark) {
        return ErpWorkLogItemDO.builder()
                .id(id)
                .logId(logId)
                .workerId(workerId)
                .attendanceType(attendanceType)
                .normalHours(new BigDecimal(normalHours))
                .overtimeHours(new BigDecimal(overtimeHours))
                .amount(new BigDecimal(amount))
                .remark(remark)
                .build();
    }

    private static ErpMealRecordDO mealRecord(Long id, LocalDate mealDate, String mealType, Integer status) {
        return ErpMealRecordDO.builder()
                .id(id)
                .projectId(PROJECT_ID)
                .mealDate(mealDate)
                .mealType(mealType)
                .status(status)
                .build();
    }

    private static ErpMealRecordItemDO mealItem(Long id, Long recordId, Long workerId, int mealPortions,
                                                String unitPrice, String amount) {
        return ErpMealRecordItemDO.builder()
                .id(id)
                .recordId(recordId)
                .workerId(workerId)
                .mealPortions(mealPortions)
                .unitPrice(new BigDecimal(unitPrice))
                .amount(new BigDecimal(amount))
                .build();
    }

    private static AttendanceMealMatrixCellRespVO findCell(
            AttendanceMealMatrixRespVO resp, Long workerId, LocalDate date) {
        return resp.getCells().stream()
                .filter(cell -> cell.getWorkerId().equals(workerId) && cell.getDate().equals(date))
                .findFirst()
                .orElseThrow();
    }

    private static void assertRowTotals(AttendanceMealMatrixTotalsRespVO totals,
                                        long attendanceCount, String attendanceDays,
                                        long fullDays, long halfDays, long leaveDays,
                                        String normalHours, String overtimeHours, String attendanceAmount,
                                        long lunchPortions, long dinnerPortions, String mealAmount) {
        assertThat(totals.getAttendanceCount()).isEqualTo(attendanceCount);
        assertThat(totals.getAttendanceDays()).isEqualByComparingTo(attendanceDays);
        assertThat(totals.getFullDays()).isEqualTo(fullDays);
        assertThat(totals.getHalfDays()).isEqualTo(halfDays);
        assertThat(totals.getLeaveDays()).isEqualTo(leaveDays);
        assertThat(totals.getNormalHours()).isEqualByComparingTo(normalHours);
        assertThat(totals.getOvertimeHours()).isEqualByComparingTo(overtimeHours);
        assertThat(totals.getAttendanceAmount()).isEqualByComparingTo(attendanceAmount);
        assertThat(totals.getLunchPortions()).isEqualTo(lunchPortions);
        assertThat(totals.getDinnerPortions()).isEqualTo(dinnerPortions);
        assertThat(totals.getMealAmount()).isEqualByComparingTo(mealAmount);
    }

}
