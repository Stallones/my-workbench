import type { Ref } from 'vue';

import type { VbenFormSchema } from '#/adapter/form';
import type { ErpBankBranchApi } from '#/api/erp/finance/bank-branch';

import { markRaw, nextTick, ref } from 'vue';

import { useDebounceFn } from '@vueuse/core';

import {
  getBankNameList,
  getBankRegionList,
  searchBankBranchList,
} from '#/api/erp/finance/bank-branch';
import { COMMON_BANK_OPTIONS } from '#/views/erp/finance/account/bank-helpers';

import { formatBankCodeForDisplay } from './bank-code-format';
import BankCodeInput from './bank-code-input.vue';

export interface BankOptionItem {
  label: string;
  title?: string;
  value: string;
}

export interface BankFormValues {
  bankBranchName?: string;
  bankCity?: string;
  bankName?: string;
  bankProvince?: string;
  bankUnionNo?: string;
  [key: string]: any;
}

export interface BankCascadeFormApi {
  getValues: () => Promise<Record<string, any>>;
  setValues: (fields: Record<string, any>) => Promise<void>;
  updateSchema?: (schema: Partial<VbenFormSchema>[]) => void;
}

export interface BankBranchCascadeController {
  bankOptions: Ref<BankOptionItem[]>;
  branchList: Ref<ErpBankBranchApi.BankBranch[]>;
  branchLoading: Ref<boolean>;
  branchOptions: Ref<BankOptionItem[]>;
  cityOptions: Ref<BankOptionItem[]>;
  handleValuesChange: (
    values: BankFormValues,
    changedFields: string[],
  ) => Promise<void>;
  loadMeta: () => Promise<void>;
  onBranchSearch: (keyword: string) => void;
  onBranchSelect: (branchName: string) => Promise<void>;
  provinceOptions: Ref<BankOptionItem[]>;
  syncForInitialValues: (values?: BankFormValues) => Promise<void>;
}

/** 从省市级联数据构建省份下拉选项 */
export function buildProvinceOptions(
  regions: ErpBankBranchApi.BankRegion[],
): BankOptionItem[] {
  return regions
    .map((item) => item.province?.trim())
    .filter((province): province is string => Boolean(province))
    .map((province) => ({ label: province, value: province }));
}

/** 从省市级联数据构建指定省份的城市下拉选项 */
export function buildCityOptions(
  regions: ErpBankBranchApi.BankRegion[],
  province?: string,
): BankOptionItem[] {
  const normProvince = province?.trim();
  if (!normProvince) {
    return [];
  }
  const found = regions.find((item) => item.province === normProvince);
  if (!found) {
    return [];
  }
  return found.cities
    .map((city) => city?.trim())
    .filter((city): city is string => Boolean(city))
    .map((city) => ({ label: city, value: city }));
}

/** 构建支行下拉选项（label 展示支行全称与每 4 位分组的联行号，value 为支行全称快照） */
export function buildBranchOptions(
  branches: ErpBankBranchApi.BankBranch[],
): BankOptionItem[] {
  return branches.map((item) => ({
    label: `${item.branchName}（${formatBankCodeForDisplay(item.cnapsCode)}）`,
    title: `${item.branchName}（${formatBankCodeForDisplay(item.cnapsCode)}）`,
    value: item.branchName,
  }));
}

/** 判断是否需要向后端请求支行列表：选齐总行+城市立即拉取，或关键词/联行号 >= 2 字反查 */
export function shouldFetchBranches(params: {
  bankCity?: string;
  bankName?: string;
  bankProvince?: string;
  keyword?: string;
}): boolean {
  const bankName = params.bankName?.trim();
  const city = params.bankCity?.trim();
  const keyword = params.keyword?.trim() ?? '';
  if (bankName && city) {
    return true;
  }
  return keyword.length >= 2;
}

/** 根据用户主动修改的字段，计算需要重置的下游字段（编辑回填时不得调用） */
export function computeCascadeResets(
  changedFields: string[],
  values: BankFormValues,
  regions: ErpBankBranchApi.BankRegion[],
): Partial<BankFormValues> {
  const resets: Partial<BankFormValues> = {};
  if (changedFields.includes('bankProvince')) {
    const validCities = buildCityOptions(regions, values.bankProvince).map(
      (o) => o.value,
    );
    const currentCity = values.bankCity?.trim();
    if (
      currentCity &&
      validCities.length > 0 &&
      !validCities.includes(currentCity)
    ) {
      resets.bankCity = undefined;
      resets.bankBranchName = undefined;
      resets.bankUnionNo = undefined;
    } else if (!values.bankProvince?.trim()) {
      resets.bankCity = undefined;
      resets.bankBranchName = undefined;
      resets.bankUnionNo = undefined;
    }
  }
  if (
    changedFields.includes('bankName') ||
    changedFields.includes('bankCity')
  ) {
    resets.bankBranchName = undefined;
    resets.bankUnionNo = undefined;
  }
  return resets;
}

/**
 * AutoComplete 过滤函数：
 * - 输入为空，或当前值与任一已选项完全相等（刚选完再点开下拉）时，展示全部候选，无需先清空；
 * - 用户正在输入部分关键词时，按 value/label 不区分大小写子串过滤。
 */
export function filterAutoCompleteWithExactBypass(
  input: string,
  option: any,
  allOptions: BankOptionItem[],
): boolean {
  const keyword = input.trim().toLowerCase();
  if (!keyword) {
    return true;
  }
  if (allOptions.some((item) => item.value.trim().toLowerCase() === keyword)) {
    return true;
  }
  return (
    String(option?.value ?? '')
      .toLowerCase()
      .includes(keyword) ||
    String(option?.label ?? '')
      .toLowerCase()
      .includes(keyword)
  );
}

// 模块级缓存：仅缓存非空结果；空结果（导入脚本尚未执行）允许下次重试
let cachedBanksPromise: null | Promise<string[]> = null;
let cachedRegionsPromise: null | Promise<ErpBankBranchApi.BankRegion[]> = null;

async function fetchMetaBanks(): Promise<string[]> {
  if (!cachedBanksPromise) {
    cachedBanksPromise = getBankNameList()
      .then((list) => {
        if (!list || list.length === 0) {
          cachedBanksPromise = null;
          return [];
        }
        return list;
      })
      .catch(() => {
        cachedBanksPromise = null;
        return [];
      });
  }
  return cachedBanksPromise;
}

async function fetchMetaRegions(): Promise<ErpBankBranchApi.BankRegion[]> {
  if (!cachedRegionsPromise) {
    cachedRegionsPromise = getBankRegionList()
      .then((list) => {
        if (!list || list.length === 0) {
          cachedRegionsPromise = null;
          return [];
        }
        return list;
      })
      .catch(() => {
        cachedRegionsPromise = null;
        return [];
      });
  }
  return cachedRegionsPromise;
}

/** 仅供单元测试重置模块缓存 */
export function resetBankMetaCacheForTest(): void {
  cachedBanksPromise = null;
  cachedRegionsPromise = null;
}

/**
 * 银行 -> 省份 -> 城市 -> 支行/联行号 联动控制器
 * - 业务表仅保存文本快照
 * - 所有字段均使用 AutoComplete/Input，字典缺失或空库时允许手填兜底
 */
export function useBankBranchCascade(
  getFormApi: () => BankCascadeFormApi,
  options: { initializing: Ref<boolean> },
): BankBranchCascadeController {
  const bankOptions = ref<BankOptionItem[]>([...COMMON_BANK_OPTIONS]);
  const regionList = ref<ErpBankBranchApi.BankRegion[]>([]);
  const provinceOptions = ref<BankOptionItem[]>([]);
  const cityOptions = ref<BankOptionItem[]>([]);
  const branchList = ref<ErpBankBranchApi.BankBranch[]>([]);
  const branchOptions = ref<BankOptionItem[]>([]);
  const branchLoading = ref(false);

  let latestRequestId = 0;

  function syncCityOptions(province?: string): void {
    cityOptions.value = buildCityOptions(regionList.value, province);
  }

  async function fetchBranches(params: {
    bankCity?: string;
    bankName?: string;
    bankProvince?: string;
    keyword?: string;
  }): Promise<void> {
    if (!shouldFetchBranches(params)) {
      latestRequestId++;
      branchList.value = [];
      branchOptions.value = [];
      return;
    }
    const requestId = ++latestRequestId;
    branchLoading.value = true;
    try {
      const list = await searchBankBranchList({
        bankName: params.bankName?.trim() || undefined,
        province: params.bankProvince?.trim() || undefined,
        city: params.bankCity?.trim() || undefined,
        keyword: params.keyword?.trim() || undefined,
        limit: 20,
      });
      if (requestId !== latestRequestId) {
        return;
      }
      branchList.value = list ?? [];
      branchOptions.value = buildBranchOptions(branchList.value);
    } catch {
      if (requestId !== latestRequestId) {
        return;
      }
      branchList.value = [];
      branchOptions.value = [];
    } finally {
      if (requestId === latestRequestId) {
        branchLoading.value = false;
      }
    }
  }

  const debouncedBranchSearch = useDebounceFn(
    async (keyword: string) => {
      const values = (await getFormApi().getValues()) as BankFormValues;
      await fetchBranches({
        bankName: values.bankName,
        bankProvince: values.bankProvince,
        bankCity: values.bankCity,
        keyword,
      });
    },
    250,
  );

  async function loadMeta(): Promise<void> {
    const [banks, regions] = await Promise.all([
      fetchMetaBanks(),
      fetchMetaRegions(),
    ]);
    if (banks.length > 0) {
      bankOptions.value = banks.map((name) => ({ label: name, value: name }));
    }
    if (regions.length > 0) {
      regionList.value = regions;
      provinceOptions.value = buildProvinceOptions(regions);
    }
  }

  async function syncForInitialValues(values?: BankFormValues): Promise<void> {
    if (!values) {
      cityOptions.value = [];
      branchList.value = [];
      branchOptions.value = [];
      return;
    }
    // 如果数据库当前只有一个省（如先导入湖北省），编辑老数据且已有城市时也保留城市选项
    syncCityOptions(values.bankProvince);
    if (values.bankName && values.bankCity) {
      await fetchBranches({
        bankName: values.bankName,
        bankProvince: values.bankProvince,
        bankCity: values.bankCity,
      });
    } else {
      branchList.value = [];
      branchOptions.value = [];
    }
  }

  async function handleValuesChange(
    values: BankFormValues,
    changedFields: string[],
  ): Promise<void> {
    if (options.initializing.value) {
      return;
    }
    const relevant = changedFields.some((f) =>
      f === 'bankName' || f === 'bankProvince' || f === 'bankCity',
    );
    if (!relevant) {
      return;
    }

    if (changedFields.includes('bankProvince')) {
      syncCityOptions(values.bankProvince);
    }

    const resets = computeCascadeResets(
      changedFields,
      values,
      regionList.value,
    );
    if (Object.keys(resets).length > 0) {
      const prevInit = options.initializing.value;
      options.initializing.value = true;
      try {
        await getFormApi().setValues(resets);
        await nextTick();
      } finally {
        options.initializing.value = prevInit;
      }
    }

    const nextCity =
      'bankCity' in resets ? resets.bankCity : values.bankCity;
    if (values.bankName && nextCity) {
      await fetchBranches({
        bankName: values.bankName,
        bankProvince: values.bankProvince,
        bankCity: nextCity,
      });
    } else {
      branchList.value = [];
      branchOptions.value = [];
    }
  }

  function onBranchSearch(keyword: string): void {
    void debouncedBranchSearch(keyword);
  }

  async function onBranchSelect(branchName: string): Promise<void> {
    const matched = branchList.value.find(
      (item) => item.branchName === branchName,
    );
    if (!matched) {
      return;
    }
    const values = (await getFormApi().getValues()) as BankFormValues;
    const patch: Partial<BankFormValues> = {
      bankBranchName: matched.branchName,
      bankUnionNo: matched.cnapsCode,
    };
    if (!values.bankName?.trim()) {
      patch.bankName = matched.bankName;
    }
    if (!values.bankProvince?.trim()) {
      patch.bankProvince = matched.province;
      syncCityOptions(matched.province);
    }
    if (!values.bankCity?.trim()) {
      patch.bankCity = matched.city;
    }
    const prevInit = options.initializing.value;
    options.initializing.value = true;
    try {
      await getFormApi().setValues(patch);
      await nextTick();
    } finally {
      options.initializing.value = prevInit;
    }
  }

  return {
    bankOptions,
    branchList,
    branchLoading,
    branchOptions,
    cityOptions,
    handleValuesChange,
    loadMeta,
    onBranchSearch,
    onBranchSelect,
    provinceOptions,
    syncForInitialValues,
  };
}

export type BankFieldDependencies = Extract<
  VbenFormSchema,
  { component: 'AutoComplete' }
>['dependencies'];

export interface CreateBankBranchSchemasOptions {
  bankNameDependencies?: BankFieldDependencies;
  bankNameLabel?: string;
  bankNamePlaceholder?: string;
}

/** 生成 5 个银行联动表单项（总行 -> 省份 -> 城市 -> 支行 -> 联行号） */
export function createBankBranchSchemas(
  cascade: BankBranchCascadeController,
  options: CreateBankBranchSchemasOptions = {},
): VbenFormSchema[] {
  return [
    {
      fieldName: 'bankName',
      label: options.bankNameLabel ?? '开户银行',
      component: 'AutoComplete',
      dependencies: options.bankNameDependencies,
      componentProps: () => ({
        options: cascade.bankOptions.value,
        filterOption: (input: string, option: any) =>
          filterAutoCompleteWithExactBypass(
            input,
            option,
            cascade.bankOptions.value,
          ),
        placeholder: options.bankNamePlaceholder ?? '可选择或输入开户银行',
        allowClear: true,
      }),
    },
    {
      fieldName: 'bankProvince',
      label: '开户省份',
      component: 'AutoComplete',
      componentProps: () => ({
        options: cascade.provinceOptions.value,
        filterOption: (input: string, option: any) =>
          filterAutoCompleteWithExactBypass(
            input,
            option,
            cascade.provinceOptions.value,
          ),
        placeholder: '可选择或输入省份，如：湖北省',
        allowClear: true,
      }),
    },
    {
      fieldName: 'bankCity',
      label: '开户城市',
      component: 'AutoComplete',
      componentProps: () => ({
        options: cascade.cityOptions.value,
        filterOption: (input: string, option: any) =>
          filterAutoCompleteWithExactBypass(
            input,
            option,
            cascade.cityOptions.value,
          ),
        placeholder: '可选择或输入城市，如：荆门市',
        allowClear: true,
      }),
    },
    {
      fieldName: 'bankBranchName',
      label: '开户支行',
      component: 'AutoComplete',
      formItemClass: 'col-span-2',
      componentProps: () => ({
        options: cascade.branchOptions.value,
        filterOption: false,
        dropdownMatchSelectWidth: false,
        dropdownStyle: { minWidth: '460px', maxWidth: '640px' },
        placeholder: cascade.branchLoading.value
          ? '正在查询支行...'
          : '选好行/省/市自动带出，支持关键词或联行号搜索',
        allowClear: true,
        onSearch: (keyword: string) => cascade.onBranchSearch(keyword),
        onSelect: (value: string) => {
          void cascade.onBranchSelect(value);
        },
      }),
    },
    {
      fieldName: 'bankUnionNo',
      label: '联行号',
      component: markRaw(BankCodeInput),
      componentProps: {
        placeholder: '选择支行自动带出',
        allowClear: true,
      },
    },
  ];
}
