import type { FormValues } from '@vben/common-ui';
import type { VxeTableGridOptions } from '@vben/plugins/vxe-table';
import type { Recordable } from '@vben/types';

import type { ComponentPropsMap, ComponentType } from './component';

import {
  getCurrentInstance,
  h,
  nextTick,
  onActivated,
  onDeactivated,
  toRaw,
  watch,
} from 'vue';
import { useRoute } from 'vue-router';

import { IconifyIcon } from '@vben/icons';
import { $te } from '@vben/locales';
import {
  AsyncVxeColumn,
  AsyncVxeTable,
  createRequiredValidation,
  setupVbenVxeTable,
  useVbenVxeGrid as useGrid,
} from '@vben/plugins/vxe-table';
import {
  erpCountInputFormatter,
  erpNumberFormatter,
  fenToYuan,
  formatFileSize,
  formatPast2,
  isFunction,
  isString,
} from '@vben/utils';

import {
  Button,
  Image,
  ImagePreviewGroup,
  Popconfirm,
  Switch,
  Tag,
} from 'ant-design-vue';
import { getActivePinia } from 'pinia';

import { DictTag } from '#/components/dict-tag';
import { $t } from '#/locales';
import { useErpProjectStore } from '#/store/erp-project';
import { getWorkspaceFilterProjectId } from '#/views/erp/construction/shared/use-default-project';

import { useVbenForm } from './form';

setupVbenVxeTable({
  configVxeTable: (vxeUI) => {
    vxeUI.setConfig({
      grid: {
        align: 'center',
        border: false,
        columnConfig: {
          resizable: true,
        },
        minHeight: 180,
        formConfig: {
          // 全局禁用vxe-table的表单配置，使用formOptions
          enabled: false,
        },
        toolbarConfig: {
          import: false, // 是否导入
          export: false, // 是否导出
          refresh: true, // 是否刷新
          print: false, // 是否打印
          zoom: true, // 是否缩放
          custom: true, // 是否自定义配置
        },
        customConfig: {
          mode: 'modal',
        },
        proxyConfig: {
          autoLoad: true,
          response: {
            result: 'list',
            total: 'total',
          },
          showActiveMsg: true,
          showResponseMsg: false,
        },
        pagerConfig: {
          enabled: true,
        },
        sortConfig: {
          multiple: true,
        },
        round: true,
        showOverflow: true,
        size: 'small',
      } as VxeTableGridOptions,
    });

    // 表格配置项可以用 cellRender: { name: 'CellImage' },
    vxeUI.renderer.add('CellImage', {
      renderTableDefault(renderOpts, params) {
        const { props } = renderOpts;
        const { column, row } = params;
        return h(Image, { src: row[column.field], ...props });
      },
    });

    vxeUI.renderer.add('CellImages', {
      renderTableDefault(_renderOpts, params) {
        const { column, row } = params;
        if (column && column.field && row[column.field]) {
          return h(ImagePreviewGroup, {}, () => {
            return row[column.field].map((item: any) =>
              h(Image, { src: item }),
            );
          });
        }
        return '';
      },
    });

    // 表格配置项可以用 cellRender: { name: 'CellLink' },
    vxeUI.renderer.add('CellLink', {
      renderTableDefault(renderOpts, params) {
        const { props } = renderOpts;
        const { column, row } = params;
        const label =
          props?.text ?? (column?.field ? row?.[column.field] : undefined);
        if (isFunction(props?.onClick)) {
          return h(
            Button,
            {
              class: '!px-0',
              size: 'small',
              type: 'link',
              onClick: (event: MouseEvent) => {
                event.stopPropagation();
                props.onClick(row);
              },
            },
            { default: () => label ?? '-' },
          );
        }
        return h(
          Button,
          { size: 'small', type: 'link' },
          { default: () => props?.text },
        );
      },
    });

    // 表格配置项可以用 cellRender: { name: 'CellTag' },
    vxeUI.renderer.add('CellTag', {
      renderTableDefault(renderOpts, params) {
        const { props } = renderOpts;
        const { column, row } = params;
        return h(Tag, { color: props?.color }, () => row[column.field]);
      },
    });

    vxeUI.renderer.add('CellTags', {
      renderTableDefault(renderOpts, params) {
        const { props } = renderOpts;
        const { column, row } = params;
        if (!row[column.field] || row[column.field].length === 0) {
          return '';
        }
        return h(
          'div',
          { class: 'flex items-center justify-center' },
          {
            default: () =>
              row[column.field].map((item: any) =>
                h(Tag, { color: props?.color }, { default: () => item }),
              ),
          },
        );
      },
    });

    // 表格配置项可以用 cellRender: { name: 'CellDict', props:{dictType: ''} },
    vxeUI.renderer.add('CellDict', {
      renderTableDefault(renderOpts, params) {
        const { props } = renderOpts;
        const { column, row } = params;
        if (!props) {
          return '';
        }
        // 使用 DictTag 组件替代原来的实现
        return h(DictTag, {
          type: props.type,
          value: row[column.field]?.toString(),
        });
      },
    });

    // 表格配置项可以用 cellRender: { name: 'CellSwitch', props: { beforeChange: () => {} } },
    // add by 芋艿：from https://github.com/vbenjs/vue-vben-admin/blob/main/playground/src/adapter/vxe-table.ts#L97-L123
    vxeUI.renderer.add('CellSwitch', {
      renderTableDefault({ attrs, props }, { column, row }) {
        const loadingKey = `__loading_${column.field}`;
        const finallyProps = {
          checkedChildren: $t('common.enabled'),
          checkedValue: 1,
          unCheckedChildren: $t('common.disabled'),
          unCheckedValue: 0,
          ...props,
          disabled:
            typeof props?.disabled === 'function'
              ? props.disabled(row)
              : props?.disabled,
          checked: row[column.field],
          loading: row[loadingKey] ?? false,
          'onUpdate:checked': onChange,
        };

        async function onChange(newVal: any) {
          row[loadingKey] = true;
          try {
            const result = await attrs?.beforeChange?.(newVal, row);
            if (result !== false) {
              row[column.field] = newVal;
            }
          } finally {
            row[loadingKey] = false;
          }
        }

        return h(Switch, finallyProps);
      },
    });

    // 注册表格的操作按钮渲染器 cellRender: { name: 'CellOperation', options: ['edit', 'delete'] }
    // add by 芋艿：from https://github.com/vbenjs/vue-vben-admin/blob/main/playground/src/adapter/vxe-table.ts#L125-L255
    vxeUI.renderer.add('CellOperation', {
      renderTableDefault({ attrs, options, props }, { column, row }) {
        const defaultProps = { size: 'small', type: 'link', ...props };
        let align: string;
        switch (column.align) {
          case 'center': {
            align = 'center';
            break;
          }
          case 'left': {
            align = 'start';
            break;
          }
          default: {
            align = 'end';
            break;
          }
        }
        const presets: Recordable<Recordable<any>> = {
          delete: {
            danger: true,
            text: $t('common.delete'),
          },
          edit: {
            text: $t('common.edit'),
          },
        };
        const operations: Array<Recordable<any>> = (
          options || ['edit', 'delete']
        )
          .map((opt) => {
            if (isString(opt)) {
              return presets[opt]
                ? { code: opt, ...presets[opt], ...defaultProps }
                : {
                    code: opt,
                    text: $te(`common.${opt}`) ? $t(`common.${opt}`) : opt,
                    ...defaultProps,
                  };
            } else {
              return { ...defaultProps, ...presets[opt.code], ...opt };
            }
          })
          .map((opt) => {
            const optBtn: Recordable<any> = {};
            Object.keys(opt).forEach((key) => {
              optBtn[key] = isFunction(opt[key]) ? opt[key](row) : opt[key];
            });
            return optBtn;
          })
          .filter((opt) => opt.show !== false);

        function renderBtn(opt: Recordable<any>, listen = true) {
          return h(
            Button,
            {
              ...props,
              ...opt,
              icon: undefined,
              onClick: listen
                ? () =>
                    attrs?.onClick?.({
                      code: opt.code,
                      row,
                    })
                : undefined,
            },
            {
              default: () => {
                const content = [];
                if (opt.icon) {
                  content.push(
                    h(IconifyIcon, { class: 'size-5', icon: opt.icon }),
                  );
                }
                content.push(opt.text);
                return content;
              },
            },
          );
        }

        function renderConfirm(opt: Recordable<any>) {
          return h(
            Popconfirm,
            {
              getPopupContainer(el) {
                return el.closest('tbody') || document.body;
              },
              placement: 'topLeft',
              title: $t('ui.actionTitle.delete', [attrs?.nameTitle || '']),
              ...props,
              ...opt,
              icon: undefined,
              onConfirm: () => {
                attrs?.onClick?.({
                  code: opt.code,
                  row,
                });
              },
            },
            {
              default: () => renderBtn({ ...opt }, false),
              description: () =>
                h(
                  'div',
                  { class: 'truncate' },
                  $t('ui.actionMessage.deleteConfirm', [
                    row[attrs?.nameField || 'name'],
                  ]),
                ),
            },
          );
        }

        const btns = operations.map((opt) =>
          opt.code === 'delete' ? renderConfirm(opt) : renderBtn(opt),
        );
        return h(
          'div',
          {
            class: 'flex table-operations',
            style: { justifyContent: align },
          },
          btns,
        );
      },
    });

    // 这里可以自行扩展 vxe-table 的全局配置，比如自定义格式化
    // vxeUI.formats.add

    vxeUI.formats.add('formatPast2', {
      tableCellFormatMethod({ cellValue }) {
        return formatPast2(cellValue);
      },
    });

    // add by 星语：数量格式化，保留 3 位
    vxeUI.formats.add('formatAmount3', {
      tableCellFormatMethod({ cellValue }) {
        return erpCountInputFormatter(cellValue);
      },
    });
    // 数量格式化，最多保留 4 位小数并去除末尾多余 0
    vxeUI.formats.add('formatAmount4', {
      tableCellFormatMethod({ cellValue }) {
        const formatted = erpNumberFormatter(cellValue, 4);
        return formatted ? formatted.replace(/\.?0+$/, '') : '';
      },
    });
    // add by 星语：数量格式化，保留 2 位
    vxeUI.formats.add('formatAmount2', {
      tableCellFormatMethod({ cellValue }, digits = 2) {
        return erpNumberFormatter(cellValue, digits);
      },
    });

    vxeUI.formats.add('formatFenToYuanAmount', {
      tableCellFormatMethod({ cellValue }, digits = 2) {
        return erpNumberFormatter(fenToYuan(cellValue), digits);
      },
    });

    // add by 星语：文件大小格式化
    vxeUI.formats.add('formatFileSize', {
      tableCellFormatMethod({ cellValue }, digits = 2) {
        return formatFileSize(cellValue, digits);
      },
    });
  },
  useVbenForm,
});

export { createRequiredValidation };

export const [VxeTable, VxeColumn] = [AsyncVxeTable, AsyncVxeColumn];

export interface NumericToneOptions {
  positiveColor?: boolean;
}

export interface NumericColumnOptions extends NumericToneOptions {
  field?: string;
}

/**
 * 解析表格数字单元格语义样式（统一 tabular-nums 等宽对齐）
 */
export function getNumericToneClass(
  value: unknown,
  options?: NumericToneOptions,
): string {
  if (
    value === null ||
    value === undefined ||
    value === '' ||
    typeof value === 'boolean'
  ) {
    return 'tabular-nums text-muted-foreground';
  }
  const num =
    typeof value === 'string'
      ? value.trim() === ''
        ? Number.NaN
        : Number(value.replaceAll(',', '').trim())
      : Number(value);
  if (!Number.isFinite(num)) {
    return 'tabular-nums text-muted-foreground';
  }
  if (num < 0) {
    return 'tabular-nums text-destructive font-medium';
  }
  if (num === 0) {
    return 'tabular-nums text-muted-foreground';
  }
  return options?.positiveColor
    ? 'tabular-nums text-emerald-600 dark:text-emerald-400 font-medium'
    : 'tabular-nums text-foreground font-medium';
}

/**
 * 表格数值列标准配置（右对齐 + 表头右对齐 + 语义色 + tabular-nums）
 * 不使用自定义 cellRender，保留原生 .vxe-cell--label 与 Excel 复制行为
 */
export function createNumericColumnOptions(options?: NumericColumnOptions) {
  return {
    align: 'right' as const,
    headerAlign: 'right' as const,
    className: ({ row, column }: any) => {
      const key = options?.field ?? column?.field;
      return getNumericToneClass(key ? row?.[key] : undefined, options);
    },
  };
}

export const numericAmountColumnClass = getNumericToneClass;

const ROUTE_QUERY_WHITELIST = [
  'projectId',
  'status',
  'no',
  'bizId',
  'id',
  'keyword',
] as const;

type RouteQueryWhitelistKey = (typeof ROUTE_QUERY_WHITELIST)[number];

function getFirstQueryString(value: unknown): string | undefined {
  const raw = Array.isArray(value) ? value[0] : value;
  if (raw === null || raw === undefined) {
    return undefined;
  }
  const str = String(raw).trim();
  return str === '' ? undefined : str;
}

function coerceQueryValue(
  key: RouteQueryWhitelistKey,
  raw: string,
  schemaItem: any,
): number | string | undefined {
  if (key === 'projectId' || key === 'id' || key === 'bizId') {
    const num = Number(raw);
    return Number.isFinite(num) ? num : undefined;
  }
  if (key === 'status') {
    if (/^-?\d+$/.test(raw)) {
      const options = schemaItem?.componentProps?.options;
      if (Array.isArray(options) && options.length > 0) {
        const hasStringOption = options.some(
          (opt: any) => typeof opt?.value === 'string',
        );
        if (hasStringOption) {
          return raw;
        }
      }
      const num = Number(raw);
      return Number.isFinite(num) ? num : raw;
    }
    return raw;
  }
  return raw;
}

function extractWhitelistedQuery(
  query: Record<string, unknown> | undefined,
  schemaMap: Map<string, any>,
): Record<string, number | string> {
  const result: Record<string, number | string> = {};
  if (!query || schemaMap.size === 0) {
    return result;
  }
  for (const key of ROUTE_QUERY_WHITELIST) {
    const schemaItem = schemaMap.get(key);
    if (!schemaItem) {
      continue;
    }
    const raw = getFirstQueryString(query[key]);
    if (raw === undefined) {
      continue;
    }
    const coerced = coerceQueryValue(key, raw, schemaItem);
    if (coerced !== undefined) {
      result[key] = coerced;
    }
  }
  return result;
}

function resolveSafeRoute() {
  const instance = getCurrentInstance();
  if (!instance) {
    return undefined;
  }
  if (!('$route' in instance.appContext.config.globalProperties)) {
    return undefined;
  }
  try {
    return useRoute();
  } catch {
    return undefined;
  }
}

function resolveSafeErpProjectStore() {
  if (!getActivePinia()) {
    return undefined;
  }
  try {
    return useErpProjectStore();
  } catch {
    return undefined;
  }
}

async function applyQueryBackfill(
  formApi: any,
  queryValues: Record<string, number | string>,
): Promise<void> {
  for (const [key, val] of Object.entries(queryValues)) {
    await formApi?.setFieldValue?.(key, val);
  }
}

async function setProjectFieldValue(
  formApi: any,
  projectId: number | undefined,
): Promise<void> {
  await formApi?.setFieldValue?.('projectId', projectId);
}

async function syncLatestSubmissionValues(formApi: any): Promise<void> {
  if (!formApi?.getValues || !formApi?.setLatestSubmissionValues) {
    return;
  }
  const values = (await formApi.getValues()) ?? {};
  formApi.setLatestSubmissionValues(toRaw(values));
}

export * from '#/components/table-action';
export const useVbenVxeGrid = <
  T extends Record<string, any>,
  TFormValues extends FormValues = FormValues,
  TSubmitValues extends FormValues = TFormValues,
>(
  ...rest: Parameters<
    typeof useGrid<
      T,
      ComponentType,
      ComponentPropsMap,
      TFormValues,
      TSubmitValues
    >
  >
) => {
  const [options, ...otherArgs] = rest;
  const rawFormOptions = options?.formOptions;
  const formOptions = rawFormOptions
    ? {
        ...rawFormOptions,
        commonConfig: {
          labelWidth: 96,
          ...rawFormOptions.commonConfig,
        },
      }
    : undefined;
  const normalizedOptions = formOptions
    ? ({ ...options, formOptions } as typeof options)
    : options;
  const schemaList = Array.isArray(formOptions?.schema)
    ? formOptions.schema
    : [];
  const whitelistSchemaMap = new Map<string, any>();
  for (const item of schemaList) {
    if (
      item?.fieldName &&
      (ROUTE_QUERY_WHITELIST as readonly string[]).includes(item.fieldName)
    ) {
      whitelistSchemaMap.set(item.fieldName, item);
    }
  }
  const hasWhitelistSchema = whitelistSchemaMap.size > 0;
  const hasProjectFilter = schemaList.some(
    (item: any) =>
      item?.fieldName === 'projectId' && item?.defaultValue === undefined,
  );

  if (!formOptions || (!hasProjectFilter && !hasWhitelistSchema)) {
    return useGrid<
      T,
      ComponentType,
      ComponentPropsMap,
      TFormValues,
      TSubmitValues
    >(normalizedOptions, ...otherArgs);
  }

  const instance = getCurrentInstance();
  const route = resolveSafeRoute();
  const erpProjectStore = hasProjectFilter
    ? resolveSafeErpProjectStore()
    : undefined;

  let initialLoadDone = false;
  let isActive = true;
  let isSyncingFromStore = false;
  let projectDirty = false;
  let lastSyncedProjectId: number | undefined;
  let lastQuerySignature = '';

  async function applyProjectFieldSafely(
    formApi: any,
    nextId: number | undefined,
  ): Promise<void> {
    isSyncingFromStore = true;
    try {
      await setProjectFieldValue(formApi, nextId);
      await nextTick();
    } finally {
      isSyncingFromStore = false;
    }
  }

  function normalizeProjectId(value: unknown): number | undefined {
    if (value === undefined || value === null || value === '') {
      return undefined;
    }
    const num = typeof value === 'number' ? value : Number(value);
    return Number.isSafeInteger(num) && num > 0 ? num : undefined;
  }

  const prevBeforeAutoLoad = formOptions.beforeAutoLoad;
  const prevHandleValuesChange = formOptions.handleValuesChange;
  const enhancedOptions = {
    ...options,
    formOptions: {
      ...formOptions,
      beforeAutoLoad: async (formApi: any) => {
        const queryValues = extractWhitelistedQuery(
          route?.query as Record<string, unknown> | undefined,
          whitelistSchemaMap,
        );
        isSyncingFromStore = true;
        try {
          await applyQueryBackfill(formApi, queryValues);

          if (hasProjectFilter) {
            if ('projectId' in queryValues) {
              lastSyncedProjectId = normalizeProjectId(queryValues.projectId);
            } else {
              const workspaceProjectId = await getWorkspaceFilterProjectId();
              await setProjectFieldValue(formApi, workspaceProjectId);
              lastSyncedProjectId = workspaceProjectId;
            }
          }
          await nextTick();
        } finally {
          isSyncingFromStore = false;
        }

        lastQuerySignature = JSON.stringify(queryValues);
        if (prevBeforeAutoLoad) {
          await prevBeforeAutoLoad(formApi);
        }
        initialLoadDone = true;
      },
      handleValuesChange: (
        values: any,
        fieldsChanged: string[],
        getFormattedValues: any,
      ) => {
        prevHandleValuesChange?.(values, fieldsChanged, getFormattedValues);
        if (
          hasProjectFilter &&
          initialLoadDone &&
          !isSyncingFromStore &&
          isActive &&
          erpProjectStore &&
          Array.isArray(fieldsChanged) &&
          fieldsChanged.includes('projectId')
        ) {
          const nextId = normalizeProjectId(values?.projectId);
          lastSyncedProjectId = nextId;
          erpProjectStore.setCurrentProject(nextId);
        }
      },
    },
  };

  const gridResult = useGrid<
    T,
    ComponentType,
    ComponentPropsMap,
    TFormValues,
    TSubmitValues
  >(enhancedOptions, ...otherArgs);
  const gridApi = gridResult[1];

  if (instance) {
    onDeactivated(() => {
      isActive = false;
    });

    onActivated(async () => {
      isActive = true;
      if (!initialLoadDone) {
        return;
      }
      if (hasProjectFilter && erpProjectStore && !erpProjectStore.loaded) {
        await erpProjectStore.init();
      }
      const nextQueryValues = extractWhitelistedQuery(
        route?.query as Record<string, unknown> | undefined,
        whitelistSchemaMap,
      );
      const nextQuerySignature = JSON.stringify(nextQueryValues);
      if (hasWhitelistSchema && nextQuerySignature !== lastQuerySignature) {
        lastQuerySignature = nextQuerySignature;
        isSyncingFromStore = true;
        try {
          await applyQueryBackfill(gridApi.formApi, nextQueryValues);
          if (hasProjectFilter) {
            if ('projectId' in nextQueryValues) {
              lastSyncedProjectId = normalizeProjectId(
                nextQueryValues.projectId,
              );
              projectDirty = false;
            } else if (
              erpProjectStore &&
              (projectDirty ||
                lastSyncedProjectId !== erpProjectStore.currentProjectId)
            ) {
              const nextId = erpProjectStore.currentProjectId;
              await setProjectFieldValue(gridApi.formApi, nextId);
              lastSyncedProjectId = nextId;
              projectDirty = false;
            }
          }
          await nextTick();
        } finally {
          isSyncingFromStore = false;
        }
        await syncLatestSubmissionValues(gridApi.formApi);
        await gridApi.reload();
        return;
      }

      if (
        hasProjectFilter &&
        erpProjectStore &&
        (projectDirty ||
          lastSyncedProjectId !== erpProjectStore.currentProjectId)
      ) {
        const nextId = erpProjectStore.currentProjectId;
        lastSyncedProjectId = nextId;
        projectDirty = false;
        await applyProjectFieldSafely(gridApi.formApi, nextId);
        await syncLatestSubmissionValues(gridApi.formApi);
        await gridApi.reload();
      }
    });

    if (hasProjectFilter && erpProjectStore) {
      watch(
        () => erpProjectStore.currentProjectId,
        async (nextId) => {
          if (!initialLoadDone) {
            return;
          }
          if (nextId === lastSyncedProjectId && !projectDirty) {
            return;
          }
          if (!isActive) {
            projectDirty = true;
            return;
          }
          lastSyncedProjectId = nextId;
          projectDirty = false;
          await applyProjectFieldSafely(gridApi.formApi, nextId);
          await syncLatestSubmissionValues(gridApi.formApi);
          await gridApi.reload();
        },
      );
    }
  }

  return gridResult;
};

export type * from '@vben/plugins/vxe-table';
