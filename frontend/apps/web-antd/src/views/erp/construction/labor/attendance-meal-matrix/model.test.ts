import { describe, expect, it } from 'vitest';

import type { MatrixTotals, SplitSummary } from './model';

import {
  createEmptyTotals,
  getAttendanceCellMark,
  getAttendancePersonCount,
  getCellKey,
  getCellTone,
  getConfirmationLabel,
  isDateInWorkerRange,
  normalizeMatrixResponse,
  resolveMatrixView,
} from './model';

type RawMatrix = Parameters<typeof normalizeMatrixResponse>[0];
type RawCell = RawMatrix['cells'][number];

function makeTotals(overrides: Partial<MatrixTotals> = {}): MatrixTotals {
  return {
    ...createEmptyTotals(),
    ...overrides,
  };
}

function makeSplit(
  confirmed: Partial<MatrixTotals> = {},
  unconfirmed: Partial<MatrixTotals> = {},
): SplitSummary {
  return {
    confirmed: makeTotals(confirmed),
    unconfirmed: makeTotals(unconfirmed),
  };
}

function makeAttendance(
  overrides: Partial<NonNullable<RawCell['attendance']>> = {},
): NonNullable<RawCell['attendance']> {
  return {
    status: 10,
    attendanceType: 'FULL',
    normalHours: 8,
    overtimeHours: 0,
    amount: 100,
    remark: '正常出勤',
    workLogId: 1,
    itemId: 1,
    ...overrides,
  };
}

function makeMeal(
  overrides: Partial<NonNullable<RawCell['lunch']>> = {},
): NonNullable<RawCell['lunch']> {
  return {
    status: 10,
    mealPortions: 1,
    unitPrice: 20,
    amount: 20,
    remark: '工作餐',
    recordId: 1,
    itemId: 1,
    ...overrides,
  };
}

function attendanceOnlyTotals(totals: MatrixTotals): MatrixTotals {
  return makeTotals({
    attendanceCount: totals.attendanceCount,
    attendanceDays: totals.attendanceDays,
    fullDays: totals.fullDays,
    halfDays: totals.halfDays,
    leaveDays: totals.leaveDays,
    normalHours: totals.normalHours,
    overtimeHours: totals.overtimeHours,
    attendanceAmount: totals.attendanceAmount,
  });
}

function mealOnlyTotals(totals: MatrixTotals): MatrixTotals {
  return makeTotals({
    lunchPortions: totals.lunchPortions,
    dinnerPortions: totals.dinnerPortions,
    mealAmount: totals.mealAmount,
  });
}

const FULL_CONFIRMED = makeTotals({
  attendanceCount: 3,
  attendanceDays: 2,
  fullDays: 2,
  leaveDays: 1,
  normalHours: 16,
  overtimeHours: 2,
  attendanceAmount: 300,
  lunchPortions: 3,
  dinnerPortions: 1,
  mealAmount: 85,
});

const FULL_UNCONFIRMED = makeTotals({
  attendanceCount: 2,
  attendanceDays: 1.5,
  fullDays: 1,
  halfDays: 1,
  normalHours: 12,
  overtimeHours: 4,
  attendanceAmount: 380,
  lunchPortions: 2,
  dinnerPortions: 2,
  mealAmount: 90,
});

const WORKER1_CONFIRMED = makeTotals({
  attendanceCount: 2,
  attendanceDays: 1,
  fullDays: 1,
  leaveDays: 1,
  normalHours: 8,
  overtimeHours: 2,
  attendanceAmount: 200,
  lunchPortions: 2,
  dinnerPortions: 1,
  mealAmount: 65,
});

const WORKER1_UNCONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 0.5,
  halfDays: 1,
  normalHours: 4,
  attendanceAmount: 80,
  lunchPortions: 2,
  dinnerPortions: 1,
  mealAmount: 65,
});

const WORKER2_CONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 1,
  fullDays: 1,
  normalHours: 8,
  attendanceAmount: 100,
  lunchPortions: 1,
  mealAmount: 20,
});

const WORKER2_UNCONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 1,
  fullDays: 1,
  normalHours: 8,
  overtimeHours: 4,
  attendanceAmount: 300,
  dinnerPortions: 1,
  mealAmount: 25,
});

const DAY1_CONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 1,
  fullDays: 1,
  normalHours: 8,
  overtimeHours: 2,
  attendanceAmount: 200,
  lunchPortions: 1,
  mealAmount: 20,
});

const DAY1_UNCONFIRMED = makeTotals({
  dinnerPortions: 1,
  mealAmount: 25,
});

const DAY2_CONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 1,
  fullDays: 1,
  normalHours: 8,
  attendanceAmount: 100,
  lunchPortions: 1,
  mealAmount: 20,
});

const DAY2_UNCONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 0.5,
  halfDays: 1,
  normalHours: 4,
  attendanceAmount: 80,
  lunchPortions: 2,
  mealAmount: 40,
});

const DAY3_CONFIRMED = makeTotals({
  attendanceCount: 1,
  leaveDays: 1,
  lunchPortions: 1,
  dinnerPortions: 1,
  mealAmount: 45,
});

const DAY3_UNCONFIRMED = makeTotals({
  attendanceCount: 1,
  attendanceDays: 1,
  fullDays: 1,
  normalHours: 8,
  overtimeHours: 4,
  attendanceAmount: 300,
  dinnerPortions: 1,
  mealAmount: 25,
});

function createRawMatrix(): RawMatrix {
  return {
    projectId: 101,
    projectName: '滨江项目',
    projectStartDate: '2026-03-01',
    projectEndDate: '2026-03-31',
    selectedMonth: '2026-03',
    firstMonth: '2026-03',
    lastMonth: '2026-03',
    rangeStartDate: '2026-03-01',
    rangeEndDate: '2026-03-03',
    hasRecords: true,
    days: [
      { date: '2026-03-01', dayOfMonth: 1, weekday: 7 },
      { date: '2026-03-02', dayOfMonth: 2, weekday: 1 },
      { date: '2026-03-03', dayOfMonth: 3, weekday: 2 },
    ],
    workers: [
      {
        workerId: 1,
        workerName: '张三',
        entryDate: '2026-03-01',
        leaveDate: null,
        activeStartDate: '2026-03-01',
        activeEndDate: '2026-03-03',
        confirmed: WORKER1_CONFIRMED,
        unconfirmed: WORKER1_UNCONFIRMED,
      },
      {
        workerId: 2,
        workerName: '李四',
        entryDate: '2026-03-02',
        leaveDate: '2026-03-03',
        activeStartDate: '2026-03-02',
        activeEndDate: '2026-03-03',
        confirmed: WORKER2_CONFIRMED,
        unconfirmed: WORKER2_UNCONFIRMED,
      },
    ],
    cells: [
      {
        workerId: 1,
        date: '2026-03-01',
        attendance: makeAttendance({
          normalHours: 8,
          overtimeHours: 2,
          amount: 200,
        }),
        lunch: makeMeal({
          mealPortions: 1,
          unitPrice: 20,
          amount: 20,
        }),
        dinner: makeMeal({
          status: 0,
          mealPortions: 1,
          unitPrice: 25,
          amount: 25,
        }),
      },
      {
        workerId: 1,
        date: '2026-03-02',
        attendance: makeAttendance({
          status: 0,
          attendanceType: 'HALF',
          normalHours: 4,
          overtimeHours: 0,
          amount: 80,
        }),
        lunch: makeMeal({
          status: 0,
          mealPortions: 2,
          unitPrice: 20,
          amount: 40,
        }),
        dinner: null,
      },
      {
        workerId: 1,
        date: '2026-03-03',
        attendance: makeAttendance({
          attendanceType: 'LEAVE',
          normalHours: 0,
          overtimeHours: 0,
          amount: 0,
        }),
        lunch: makeMeal({
          mealPortions: 1,
          unitPrice: 20,
          amount: 20,
        }),
        dinner: makeMeal({
          mealPortions: 1,
          unitPrice: 25,
          amount: 25,
        }),
      },
      {
        workerId: 2,
        date: '2026-03-02',
        attendance: makeAttendance({
          normalHours: 8,
          overtimeHours: 0,
          amount: 100,
        }),
        lunch: makeMeal({
          mealPortions: 1,
          unitPrice: 20,
          amount: 20,
        }),
        dinner: null,
      },
      {
        workerId: 2,
        date: '2026-03-03',
        attendance: makeAttendance({
          status: 0,
          attendanceType: 'FULL',
          normalHours: 8,
          overtimeHours: 4,
          amount: 300,
        }),
        lunch: null,
        dinner: makeMeal({
          status: 0,
          mealPortions: 1,
          unitPrice: 25,
          amount: 25,
        }),
      },
      {
        workerId: 2,
        date: '2026-03-01',
        attendance: makeAttendance({
          normalHours: 0,
          overtimeHours: 0,
          amount: 999,
        }),
        lunch: null,
        dinner: null,
      },
    ],
    columns: [
      {
        date: '2026-03-01',
        confirmed: DAY1_CONFIRMED,
        unconfirmed: DAY1_UNCONFIRMED,
      },
      {
        date: '2026-03-02',
        confirmed: DAY2_CONFIRMED,
        unconfirmed: DAY2_UNCONFIRMED,
      },
      {
        date: '2026-03-03',
        confirmed: DAY3_CONFIRMED,
        unconfirmed: DAY3_UNCONFIRMED,
      },
    ],
    grandTotals: makeSplit(FULL_CONFIRMED, FULL_UNCONFIRMED),
  };
}

describe('attendance meal matrix model', () => {
  describe('normalizeMatrixResponse', () => {
    it('normalizes dates, workers, cells, backend totals, and skips invalid entries', () => {
      const raw: RawMatrix = {
        projectId: 42,
        projectName: '  测试项目  ',
        projectStartDate: '2026-03-01',
        projectEndDate: '2026-03-31',
        selectedMonth: '2026-03-01',
        firstMonth: '2026-03',
        lastMonth: '2026-04',
        rangeStartDate: '2026-03-01',
        rangeEndDate: '2026-03-02',
        hasRecords: true,
        days: [
          { date: '2026-03-01', dayOfMonth: 1, weekday: 7 },
          { date: '2026-03-02', dayOfMonth: 2, weekday: 'MONDAY' },
          { date: '2026-03-01', dayOfMonth: 9, weekday: 2 },
          { date: '', dayOfMonth: 3, weekday: 3 },
        ],
        workers: [
          {
            workerId: 1,
            workerName: '  张三  ',
            entryDate: '2026-03-01',
            leaveDate: null,
            activeStartDate: '2026-03-01',
            activeEndDate: '2026-03-02',
            confirmed: makeTotals({ normalHours: 8.126 }),
            unconfirmed: makeTotals(),
          },
          {
            workerId: 1,
            workerName: '重复工人',
            entryDate: '2026-03-01',
          },
          {
            workerId: Number.NaN,
            workerName: '无效工人',
            entryDate: '2026-03-01',
          },
          {
            workerId: 2,
            workerName: '   ',
            entryDate: '2026-03-02',
            leaveDate: '2026-03-02',
            activeStartDate: '2026-03-02',
            activeEndDate: '2026-03-02',
          },
        ],
        cells: [
          {
            workerId: 1,
            date: '2026-03-01',
            attendance: makeAttendance({ amount: 100 }),
            lunch: makeMeal(),
            dinner: null,
          },
          {
            workerId: 2,
            date: '2026-03-02',
            attendance: null,
            lunch: {},
            dinner: null,
          },
          {
            workerId: 99,
            date: '2026-03-02',
            attendance: makeAttendance(),
          },
          {
            workerId: 1,
            date: '2026-03-09',
            attendance: makeAttendance(),
          },
        ],
        columns: [
          {
            date: '2026-03-01',
            confirmed: makeTotals({ attendanceAmount: 100 }),
            unconfirmed: makeTotals(),
          },
          {
            date: '2026-03-09',
            confirmed: makeTotals(),
            unconfirmed: makeTotals(),
          },
        ],
        grandTotals: makeSplit({ attendanceCount: 1 }, { attendanceCount: 2 }),
      };
      const model = normalizeMatrixResponse(raw);

      expect(model.projectId).toBe(42);
      expect(model.projectName).toBe('测试项目');
      expect(model.selectedMonth).toBe('2026-03');
      expect(model.firstMonth).toBe('2026-03');
      expect(model.lastMonth).toBe('2026-04');
      expect(model.projectStartDate).toBe('2026-03-01');
      expect(model.projectEndDate).toBe('2026-03-31');
      expect(model.rangeStartDate).toBe('2026-03-01');
      expect(model.rangeEndDate).toBe('2026-03-02');
      expect(model.hasRecords).toBe(true);
      expect(model.days).toEqual([
        {
          date: '2026-03-01',
          dayOfMonth: 1,
          weekday: 7,
          weekdayLabel: '周日',
          isWeekend: true,
        },
        {
          date: '2026-03-02',
          dayOfMonth: 2,
          weekday: 1,
          weekdayLabel: '周一',
          isWeekend: false,
        },
      ]);

      const worker1 = model.workers.find((worker) => worker.workerId === 1);
      const worker2 = model.workers.find((worker) => worker.workerId === 2);
      expect(model.workers).toHaveLength(2);
      expect(worker1?.workerName).toBe('张三');
      expect(worker1?.confirmed.normalHours).toBe(8.13);
      expect(worker1?.hasBackendTotals).toBe(true);
      expect(worker2?.workerName).toBe('未命名工人');
      expect(worker2?.hasBackendTotals).toBe(false);
      expect(worker2?.confirmed).toEqual(makeTotals());

      expect(model.cells.size).toBe(1);
      const cell = model.cells.get(getCellKey(1, '2026-03-01'));
      expect(cell?.attendance?.amount).toBe(100);
      expect(cell?.lunch?.mealPortions).toBe(1);
      expect(cell?.dinner).toBeNull();

      expect(model.backendColumns.size).toBe(1);
      expect(model.backendColumns.get('2026-03-01')).toEqual(
        makeSplit({ attendanceAmount: 100 }),
      );
      expect(model.backendGrandTotals).toEqual(
        makeSplit({ attendanceCount: 1 }, { attendanceCount: 2 }),
      );
    });

    it('handles empty and partial responses without records', () => {
      const emptyRaw: RawMatrix = {
        projectId: 7,
        projectName: '   ',
        projectStartDate: '2026-03-01',
        projectEndDate: '2026-03-31',
        selectedMonth: null,
        firstMonth: null,
        lastMonth: null,
        rangeStartDate: null,
        rangeEndDate: null,
        hasRecords: false,
        days: [],
        workers: [],
        cells: [],
        columns: [],
        grandTotals: makeSplit(),
      };
      const emptyModel = normalizeMatrixResponse(emptyRaw);
      const emptyView = resolveMatrixView(emptyModel, 'all');

      expect(emptyModel.hasRecords).toBe(false);
      expect(emptyModel.projectName).toBe('项目 7');
      expect(emptyModel.days).toEqual([]);
      expect(emptyModel.workers).toEqual([]);
      expect(emptyModel.cells.size).toBe(0);
      expect(emptyModel.backendColumns.size).toBe(0);
      expect(emptyModel.backendGrandTotals).toEqual(makeSplit());
      expect(emptyView.cellParts.size).toBe(0);
      expect(emptyView.totals.grand).toEqual(makeSplit());
      expect(emptyView.totals.workers.size).toBe(0);
      expect(emptyView.totals.columns.size).toBe(0);

      const partialRaw = {
        projectId: 8,
        hasRecords: false,
      } as unknown as RawMatrix;
      const partialModel = normalizeMatrixResponse(partialRaw);
      const partialView = resolveMatrixView(partialModel, 'all');

      expect(partialModel.projectName).toBe('项目 8');
      expect(partialModel.days).toEqual([]);
      expect(partialModel.workers).toEqual([]);
      expect(partialModel.cells.size).toBe(0);
      expect(partialModel.backendColumns.size).toBe(0);
      expect(partialModel.backendGrandTotals).toBeUndefined();
      expect(partialView.totals.grand).toEqual(makeSplit());
    });
  });

  describe('resolveMatrixView', () => {
    it('uses backend totals for the unfiltered full view', () => {
      const model = normalizeMatrixResponse(createRawMatrix());
      const view = resolveMatrixView(model, 'all');

      expect(view.totals.grand).toEqual(
        makeSplit(FULL_CONFIRMED, FULL_UNCONFIRMED),
      );
      expect(view.totals.workers.get(1)).toEqual(
        makeSplit(WORKER1_CONFIRMED, WORKER1_UNCONFIRMED),
      );
      expect(view.totals.workers.get(2)).toEqual(
        makeSplit(WORKER2_CONFIRMED, WORKER2_UNCONFIRMED),
      );
      expect(view.totals.columns.get('2026-03-01')).toEqual(
        makeSplit(DAY1_CONFIRMED, DAY1_UNCONFIRMED),
      );
      expect(view.totals.columns.get('2026-03-02')).toEqual(
        makeSplit(DAY2_CONFIRMED, DAY2_UNCONFIRMED),
      );
      expect(view.totals.columns.get('2026-03-03')).toEqual(
        makeSplit(DAY3_CONFIRMED, DAY3_UNCONFIRMED),
      );
      expect(view.cellParts.get(getCellKey(1, '2026-03-01'))?.state).toBe(
        'mixed',
      );
    });

    it('focuses attendance totals without including meal metrics', () => {
      const model = normalizeMatrixResponse(createRawMatrix());
      const view = resolveMatrixView(model, 'attendance');

      expect(view.totals.grand).toEqual(
        makeSplit(
          attendanceOnlyTotals(FULL_CONFIRMED),
          attendanceOnlyTotals(FULL_UNCONFIRMED),
        ),
      );
      expect(view.totals.workers.get(1)).toEqual(
        makeSplit(
          attendanceOnlyTotals(WORKER1_CONFIRMED),
          attendanceOnlyTotals(WORKER1_UNCONFIRMED),
        ),
      );
      expect(view.totals.columns.get('2026-03-02')).toEqual(
        makeSplit(
          attendanceOnlyTotals(DAY2_CONFIRMED),
          attendanceOnlyTotals(DAY2_UNCONFIRMED),
        ),
      );

      const cell = view.cellParts.get(getCellKey(1, '2026-03-01'));
      expect(cell?.attendance).not.toBeNull();
      expect(cell?.lunch).toBeNull();
      expect(cell?.dinner).toBeNull();
      expect(cell?.rawLunch).toBeNull();
      expect(cell?.rawDinner).toBeNull();
      expect(cell?.state).toBe('confirmed');
      expect(cell?.hasRawInFocus).toBe(true);
      expect(cell?.filterHidden).toBe(false);
    });

    it('focuses meal totals without including attendance metrics', () => {
      const model = normalizeMatrixResponse(createRawMatrix());
      const view = resolveMatrixView(model, 'meal');

      expect(view.totals.grand).toEqual(
        makeSplit(
          mealOnlyTotals(FULL_CONFIRMED),
          mealOnlyTotals(FULL_UNCONFIRMED),
        ),
      );
      expect(view.totals.workers.get(1)).toEqual(
        makeSplit(
          mealOnlyTotals(WORKER1_CONFIRMED),
          mealOnlyTotals(WORKER1_UNCONFIRMED),
        ),
      );
      expect(view.totals.columns.get('2026-03-01')).toEqual(
        makeSplit(
          mealOnlyTotals(DAY1_CONFIRMED),
          mealOnlyTotals(DAY1_UNCONFIRMED),
        ),
      );

      const mixedCell = view.cellParts.get(getCellKey(1, '2026-03-01'));
      expect(mixedCell?.attendance).toBeNull();
      expect(mixedCell?.rawAttendance).toBeNull();
      expect(mixedCell?.lunch).not.toBeNull();
      expect(mixedCell?.dinner).not.toBeNull();
      expect(mixedCell?.state).toBe('mixed');

      const mealOnlyCell = view.cellParts.get(getCellKey(2, '2026-03-03'));
      expect(mealOnlyCell?.attendance).toBeNull();
      expect(mealOnlyCell?.lunch).toBeNull();
      expect(mealOnlyCell?.dinner).not.toBeNull();
      expect(mealOnlyCell?.state).toBe('unconfirmed');
    });

    it('recomputes focused totals instead of using stale backend totals', () => {
      const model = normalizeMatrixResponse(createRawMatrix());
      const staleConfirmed = makeTotals({
        attendanceCount: 99,
        attendanceDays: 99,
        normalHours: 99,
        attendanceAmount: 99,
        lunchPortions: 99,
        dinnerPortions: 99,
        mealAmount: 99,
      });
      const staleUnconfirmed = makeTotals({
        attendanceCount: 88,
        attendanceDays: 88,
        attendanceAmount: 88,
        mealAmount: 88,
      });
      const staleSplit = {
        confirmed: staleConfirmed,
        unconfirmed: staleUnconfirmed,
      };
      model.backendGrandTotals = staleSplit;
      model.backendColumns.set('2026-03-02', staleSplit);
      const worker1 = model.workers.find((worker) => worker.workerId === 1);
      if (worker1) {
        worker1.confirmed = staleConfirmed;
        worker1.unconfirmed = staleUnconfirmed;
      }

      const fullView = resolveMatrixView(model, 'all');
      expect(fullView.totals.grand).toEqual(staleSplit);
      expect(fullView.totals.workers.get(1)).toEqual(staleSplit);
      expect(fullView.totals.columns.get('2026-03-02')).toEqual(staleSplit);

      const focusedView = resolveMatrixView(model, 'attendance');
      expect(focusedView.totals.grand).toEqual(
        makeSplit(
          attendanceOnlyTotals(FULL_CONFIRMED),
          attendanceOnlyTotals(FULL_UNCONFIRMED),
        ),
      );
      expect(focusedView.totals.workers.get(1)).toEqual(
        makeSplit(
          attendanceOnlyTotals(WORKER1_CONFIRMED),
          attendanceOnlyTotals(WORKER1_UNCONFIRMED),
        ),
      );
      expect(focusedView.totals.columns.get('2026-03-02')).toEqual(
        makeSplit(
          attendanceOnlyTotals(DAY2_CONFIRMED),
          attendanceOnlyTotals(DAY2_UNCONFIRMED),
        ),
      );
    });

    it('excludes cells outside a worker active range from totals', () => {
      const model = normalizeMatrixResponse(createRawMatrix());
      const view = resolveMatrixView(model, 'attendance');

      expect(view.totals.workers.get(2)?.confirmed).toEqual(
        attendanceOnlyTotals(WORKER2_CONFIRMED),
      );
      expect(view.totals.workers.get(2)?.unconfirmed).toEqual(
        attendanceOnlyTotals(WORKER2_UNCONFIRMED),
      );
      expect(view.totals.columns.get('2026-03-01')?.confirmed).toEqual(
        attendanceOnlyTotals(DAY1_CONFIRMED),
      );
      expect(view.totals.columns.get('2026-03-01')?.unconfirmed).toEqual(
        attendanceOnlyTotals(DAY1_UNCONFIRMED),
      );
      expect(view.totals.grand.confirmed).toEqual(
        attendanceOnlyTotals(FULL_CONFIRMED),
      );
      expect(view.totals.grand.unconfirmed).toEqual(
        attendanceOnlyTotals(FULL_UNCONFIRMED),
      );
      expect(
        view.cellParts.get(getCellKey(2, '2026-03-01'))?.attendance?.amount,
      ).toBe(999);
    });
  });

  describe('isDateInWorkerRange', () => {
    it('prefers active dates and falls back to entry and leave dates', () => {
      const workerWithActiveDates = {
        entryDate: '2026-03-01',
        leaveDate: '2026-03-10',
        activeStartDate: '2026-03-03',
        activeEndDate: '2026-03-08',
      };
      expect(isDateInWorkerRange(workerWithActiveDates, '2026-03-02')).toBe(
        false,
      );
      expect(isDateInWorkerRange(workerWithActiveDates, '2026-03-03')).toBe(
        true,
      );
      expect(isDateInWorkerRange(workerWithActiveDates, '2026-03-08')).toBe(
        true,
      );
      expect(isDateInWorkerRange(workerWithActiveDates, '2026-03-09')).toBe(
        false,
      );

      const workerWithLeaveDates = {
        entryDate: '2026-03-05',
        leaveDate: '2026-03-06',
      };
      expect(isDateInWorkerRange(workerWithLeaveDates, '2026-03-04')).toBe(
        false,
      );
      expect(isDateInWorkerRange(workerWithLeaveDates, '2026-03-05')).toBe(
        true,
      );
      expect(isDateInWorkerRange(workerWithLeaveDates, '2026-03-06')).toBe(
        true,
      );
      expect(isDateInWorkerRange(workerWithLeaveDates, '2026-03-07')).toBe(
        false,
      );
      expect(isDateInWorkerRange({}, '2026-03-01')).toBe(true);
    });
  });
});

describe('matrix display semantics', () => {
  it('counts full and half attendance as person times but excludes leave', () => {
    expect(
      getAttendancePersonCount(
        makeTotals({ fullDays: 3, halfDays: 2, leaveDays: 1 }),
      ),
    ).toBe(5);
  });

  it('uses single-character attendance marks and never marks leave as present', () => {
    expect(getAttendanceCellMark('FULL')).toBe('班');
    expect(getAttendanceCellMark('HALF')).toBe('班');
    expect(getAttendanceCellMark('LEAVE')).toBe('假');
    expect(getAttendanceCellMark('UNKNOWN')).toBe('');
  });

  it('uses the two confirmation labels exposed by the matrix UI', () => {
    expect(getConfirmationLabel('confirmed')).toBe('已确认');
    expect(getConfirmationLabel('unconfirmed')).toBe('待确认');
  });

  it('uses type colors for confirmed cells and gray for pending cells', () => {
    expect(getCellTone('confirmed', 'attendance')).toBe('attendance');
    expect(getCellTone('confirmed', 'overtime')).toBe('overtime');
    expect(getCellTone('confirmed', 'meal')).toBe('meal');
    expect(getCellTone('unconfirmed', 'attendance')).toBe('unconfirmed');
    expect(getCellTone('unconfirmed', 'overtime')).toBe('unconfirmed');
    expect(getCellTone('unconfirmed', 'meal')).toBe('unconfirmed');
    expect(getCellTone(null, 'meal')).toBeNull();
  });
});
