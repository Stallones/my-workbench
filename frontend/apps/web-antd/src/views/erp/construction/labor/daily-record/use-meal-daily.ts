import type { ComputedRef } from 'vue';

import type { ErpConstructionMealApi } from '#/api/erp/construction/labor/meal-record';

import type { MealRosterRow, MealType, SaveResult } from './types';

import { reactive } from 'vue';

import { message } from 'ant-design-vue';

import {
  getMealDefaultUnitPrice,
  getMealRecordByDate,
  getMealRecordCandidates,
  saveAndConfirmMealRecord,
  saveMealRecord,
  unconfirmMealRecord,
} from '#/api/erp/construction/labor/meal-record';
import { MEAL_RECORD_STATUS_CONFIRMED } from '../meal-record/data';
import {
  buildMealItemsPayload,
  buildMealLoadKey,
  buildMealRows,
  validateMealRows,
} from './utils';

export interface MealDraftState {
  dirty: boolean;
  error: string;
  keyword: string;
  loadedKey: string;
  loading: boolean;
  mealType: MealType;
  payeeName: string;
  record?: ErpConstructionMealApi.MealRecord;
  remark: string;
  rows: MealRosterRow[];
  saving: boolean;
  selectedRowKeys: number[];
  unitPrice: number;
}

interface MealDailyOptions {
  canConfirm: ComputedRef<boolean>;
  canEdit: ComputedRef<boolean>;
  canQuery: ComputedRef<boolean>;
  canUnconfirm: ComputedRef<boolean>;
}

function createMealState(mealType: MealType): MealDraftState {
  return {
    dirty: false,
    error: '',
    keyword: '',
    loadedKey: '',
    loading: false,
    mealType,
    payeeName: '',
    record: undefined,
    remark: '',
    rows: [],
    saving: false,
    selectedRowKeys: [],
    unitPrice: 0,
  };
}

export function useMealDaily(options: MealDailyOptions) {
  const states = reactive<Record<MealType, MealDraftState>>({
    LUNCH: createMealState('LUNCH'),
    DINNER: createMealState('DINNER'),
  });
  const requestSeq: Record<MealType, number> = { DINNER: 0, LUNCH: 0 };
  let cachedCandidateKey = '';
  let cachedCandidates: ErpConstructionMealApi.MealRecordCandidate[] = [];
  let candidateRequestSeq = 0;
  let inflightCandidateKey = '';
  let inflightCandidatePromise: null | Promise<
    ErpConstructionMealApi.MealRecordCandidate[]
  > = null;
  let checkedInSnapshot:
    | { checkedInByWorkerId: Map<number, boolean>; key: string }
    | undefined;

  function resetMeal(mealType: MealType) {
    requestSeq[mealType] += 1;
    const state = states[mealType];
    state.dirty = false;
    state.error = '';
    state.keyword = '';
    state.loadedKey = '';
    state.loading = false;
    state.payeeName = '';
    state.record = undefined;
    state.remark = '';
    state.rows = [];
    state.saving = false;
    state.selectedRowKeys = [];
    state.unitPrice = 0;
  }

  function resetAll() {
    resetMeal('LUNCH');
    resetMeal('DINNER');
    candidateRequestSeq += 1;
    cachedCandidateKey = '';
    cachedCandidates = [];
    inflightCandidateKey = '';
    inflightCandidatePromise = null;
    checkedInSnapshot = undefined;
  }

  function isLocked(state: MealDraftState) {
    return state.record?.status === MEAL_RECORD_STATUS_CONFIRMED;
  }

  function canModify(state: MealDraftState) {
    return (
      options.canQuery.value &&
      options.canEdit.value &&
      !isLocked(state) &&
      !state.loading &&
      !state.saving
    );
  }

  function applyCheckedInSnapshot(
    projectId: number,
    date: string,
    candidates: ErpConstructionMealApi.MealRecordCandidate[],
  ) {
    const snapshot = checkedInSnapshot;
    if (!snapshot || snapshot.key !== `${projectId}|${date}`) {
      return candidates;
    }
    return candidates.map((candidate) => {
      const checkedIn = snapshot.checkedInByWorkerId.get(candidate.workerId);
      return checkedIn === undefined
        ? candidate
        : { ...candidate, checkedInToday: checkedIn };
    });
  }

  async function loadCandidates(projectId: number, date: string) {
    const key = `${projectId}|${date}`;
    if (cachedCandidateKey === key) {
      return cachedCandidates;
    }
    if (inflightCandidatePromise && inflightCandidateKey === key) {
      return inflightCandidatePromise;
    }
    const seq = ++candidateRequestSeq;
    const request = getMealRecordCandidates({
      projectId,
      mealDate: date,
    })
      .then((list) => {
        const result = applyCheckedInSnapshot(projectId, date, list ?? []);
        if (seq === candidateRequestSeq) {
          cachedCandidateKey = key;
          cachedCandidates = result;
        }
        return result;
      })
      .finally(() => {
        if (inflightCandidatePromise === request) {
          inflightCandidateKey = '';
          inflightCandidatePromise = null;
        }
      });
    inflightCandidateKey = key;
    inflightCandidatePromise = request;
    return request;
  }

  async function load(
    mealType: MealType,
    projectId: number,
    date: string,
    force = false,
  ) {
    const state = states[mealType];
    const key = buildMealLoadKey(projectId, date, mealType);
    if (!options.canQuery.value) {
      resetMeal(mealType);
      return;
    }
    if (!force && state.loadedKey === key) {
      return;
    }
    const seq = ++requestSeq[mealType];
    const isNewContext = state.loadedKey !== key;
    if (isNewContext) {
      state.dirty = false;
      state.keyword = '';
      state.loadedKey = '';
      state.payeeName = '';
      state.record = undefined;
      state.remark = '';
      state.rows = [];
      state.selectedRowKeys = [];
      state.unitPrice = 0;
    }
    state.loading = true;
    state.error = '';
    try {
      const [candidates, record] = await Promise.all([
        loadCandidates(projectId, date),
        getMealRecordByDate({ projectId, mealDate: date, mealType }),
      ]);
      let defaultPrice: null | number = null;
      if (!record) {
        defaultPrice = await getMealDefaultUnitPrice({
          projectId,
          mealType,
        }).catch(() => null);
      }
      if (seq !== requestSeq[mealType]) {
        return;
      }
      state.record = record ?? undefined;
      state.rows = buildMealRows(candidates, record);
      if (record) {
        state.unitPrice = record.unitPrice ?? 0;
        state.payeeName = record.payeeName ?? '';
        state.remark = record.remark ?? '';
      } else {
        const fallback =
          defaultPrice !== null && defaultPrice > 0 ? defaultPrice : 20;
        state.unitPrice = fallback;
        state.payeeName = '';
        state.remark = '';
      }
      state.selectedRowKeys = [];
      state.dirty = false;
      state.loadedKey = key;
    } catch {
      if (seq !== requestSeq[mealType]) {
        return;
      }
      state.error = '餐费数据加载失败，请重试';
      state.record = undefined;
      state.rows = [];
      state.payeeName = '';
      state.remark = '';
      state.selectedRowKeys = [];
      state.dirty = false;
      state.loadedKey = '';
    } finally {
      if (seq === requestSeq[mealType]) {
        state.loading = false;
      }
    }
  }

  function setKeyword(mealType: MealType, value: string) {
    const state = states[mealType];
    state.keyword = value;
    state.selectedRowKeys = [];
  }

  function setSelection(mealType: MealType, keys: number[]) {
    states[mealType].selectedRowKeys = keys;
  }

  function setDined(mealType: MealType, row: MealRosterRow, dined: boolean) {
    const state = states[mealType];
    if (!canModify(state)) {
      return;
    }
    row.dined = dined;
    if (
      dined &&
      (!Number.isFinite(Number(row.mealPortions)) ||
        Number(row.mealPortions) < 1)
    ) {
      row.mealPortions = 1;
    }
    state.dirty = true;
  }

  function setPortions(
    mealType: MealType,
    row: MealRosterRow,
    value: null | number | string | undefined,
  ) {
    const state = states[mealType];
    if (!canModify(state) || !row.dined) {
      return;
    }
    if (value === null || value === undefined || value === '') {
      row.mealPortions = undefined;
    } else {
      const num = Number(value);
      row.mealPortions = Number.isFinite(num) ? num : undefined;
    }
    state.dirty = true;
  }

  function setRemark(mealType: MealType, row: MealRosterRow, value: string) {
    const state = states[mealType];
    if (!canModify(state) || !row.dined) {
      return;
    }
    row.remark = value;
    state.dirty = true;
  }

  function setUnitPrice(
    mealType: MealType,
    value: null | number | string | undefined,
  ) {
    const state = states[mealType];
    if (!canModify(state)) {
      return;
    }
    if (value === null || value === undefined || value === '') {
      state.unitPrice = 0;
    } else {
      const num = Number(value);
      state.unitPrice = Number.isFinite(num) ? num : 0;
    }
    state.dirty = true;
  }

  function setPayeeName(mealType: MealType, value: string) {
    const state = states[mealType];
    if (!canModify(state)) {
      return;
    }
    state.payeeName = value;
    state.dirty = true;
  }

  function setOrderRemark(mealType: MealType, value: string) {
    const state = states[mealType];
    if (!canModify(state)) {
      return;
    }
    state.remark = value;
    state.dirty = true;
  }

  function batchSetDined(mealType: MealType, dined: boolean) {
    const state = states[mealType];
    if (!canModify(state)) {
      return;
    }
    const selected = new Set(state.selectedRowKeys);
    if (selected.size === 0) {
      message.warning('请先勾选要批量设置的工人');
      return;
    }
    let count = 0;
    for (const row of state.rows) {
      if (!selected.has(row.workerId)) {
        continue;
      }
      row.dined = dined;
      if (
        dined &&
        (!Number.isFinite(Number(row.mealPortions)) ||
          Number(row.mealPortions) < 1)
      ) {
        row.mealPortions = 1;
      }
      count += 1;
    }
    if (count > 0) {
      state.dirty = true;
      message.success(`已将 ${count} 人设为${dined ? '已就餐' : '未就餐'}`);
    }
  }

  function validate(mealType: MealType) {
    const state = states[mealType];
    return validateMealRows(state.rows, state.unitPrice);
  }

  function syncCheckedInToday(
    projectId: number,
    date: string,
    checkedInByWorkerId: Map<number, boolean>,
  ) {
    checkedInSnapshot = {
      checkedInByWorkerId: new Map(checkedInByWorkerId),
      key: `${projectId}|${date}`,
    };
    if (cachedCandidateKey === checkedInSnapshot.key) {
      cachedCandidates = applyCheckedInSnapshot(
        projectId,
        date,
        cachedCandidates,
      );
    }
    for (const mealType of ['LUNCH', 'DINNER'] as const) {
      const state = states[mealType];
      if (state.loadedKey !== buildMealLoadKey(projectId, date, mealType)) {
        continue;
      }
      for (const row of state.rows) {
        const checkedIn = checkedInByWorkerId.get(row.workerId);
        if (checkedIn !== undefined) {
          row.checkedInToday = checkedIn;
        }
      }
    }
  }

  function buildPayload(
    mealType: MealType,
    projectId: number,
    date: string,
  ): ErpConstructionMealApi.MealRecordSaveReq {
    const state = states[mealType];
    return {
      projectId,
      mealDate: date,
      mealType,
      unitPrice: state.unitPrice,
      payeeName: state.payeeName.trim() || undefined,
      remark: state.remark.trim() || undefined,
      items: buildMealItemsPayload(state.rows),
    };
  }

  async function save(
    mealType: MealType,
    projectId: number,
    date: string,
    mode: 'confirm' | 'draft',
    config?: { reload?: boolean },
  ): Promise<SaveResult> {
    const state = states[mealType];
    if (!options.canQuery.value) {
      return {
        ok: false,
        notify: true,
        message: '缺少餐费查询权限',
      };
    }
    if (!options.canEdit.value) {
      return {
        ok: false,
        notify: true,
        message: '缺少餐费新增或修改权限',
      };
    }
    if (isLocked(state)) {
      return {
        ok: false,
        notify: true,
        message: '餐费记录已确认，不能直接保存',
      };
    }
    if (state.saving) {
      return { ok: false, notify: true, message: '正在保存，请稍候' };
    }
    if (mode === 'confirm' && !options.canConfirm.value) {
      return {
        ok: false,
        notify: true,
        message: '缺少餐费确认权限',
      };
    }
    const validationError = validate(mealType);
    if (validationError) {
      return { ok: false, notify: true, message: validationError };
    }
    state.saving = true;
    try {
      const payload = buildPayload(mealType, projectId, date);
      await (mode === 'confirm'
        ? saveAndConfirmMealRecord(payload)
        : saveMealRecord(payload));
      state.dirty = false;
      if (config?.reload !== false) {
        await load(mealType, projectId, date, true);
      }
      return { ok: true };
    } catch {
      return { ok: false, notify: false, message: '保存失败，请稍后重试' };
    } finally {
      state.saving = false;
    }
  }

  async function unconfirm(
    mealType: MealType,
    projectId: number,
    date: string,
  ): Promise<SaveResult> {
    const state = states[mealType];
    if (!state.record?.id) {
      return {
        ok: false,
        notify: true,
        message: '当前没有可反确认的餐费记录',
      };
    }
    if (!options.canQuery.value) {
      return { ok: false, notify: true, message: '缺少餐费查询权限' };
    }
    if (!options.canUnconfirm.value) {
      return { ok: false, notify: true, message: '缺少餐费反确认权限' };
    }
    if (!isLocked(state)) {
      return {
        ok: false,
        notify: true,
        message: '只有已确认的餐费记录可以反确认',
      };
    }
    if ((state.record.paidAmount ?? 0) > 0) {
      return {
        ok: false,
        notify: true,
        message: '该餐费记录已有付款金额，不能反确认',
      };
    }
    if (state.saving) {
      return { ok: false, notify: true, message: '正在处理，请稍候' };
    }
    state.saving = true;
    try {
      await unconfirmMealRecord(state.record.id);
      state.dirty = false;
      await load(mealType, projectId, date, true);
      return { ok: true };
    } catch {
      return { ok: false, notify: false, message: '反确认失败，请稍后重试' };
    } finally {
      state.saving = false;
    }
  }

  return {
    states,
    isLocked,
    load,
    resetAll,
    save,
    syncCheckedInToday,
    unconfirm,
    validate,
    setDined,
    setKeyword,
    setOrderRemark,
    setPayeeName,
    setPortions,
    setRemark,
    setSelection,
    setUnitPrice,
    batchSetDined,
  };
}
