import type { VbenFormSchema } from '#/adapter/form';

import { getDictOptions } from '@vben/hooks';

import { ERP_OWNER_DICT } from '../owner-constants';

/** 合同清单六分类（与 erp_boq_category 字典 sort 1-6 一致） */
export const BOQ_CATEGORIES = [
  { value: 'LOW_PRESSURE', label: '低压' },
  { value: 'MID_PRESSURE', label: '中压' },
  { value: 'NON_METAL', label: '非金属' },
  { value: 'ELECTRIC_INSTRUMENT', label: '电气仪表' },
  { value: 'OTHER', label: '其他' },
  { value: 'EQUIPMENT', label: '设备' },
] as const;

/** 列表的搜索表单：项目/合同由左侧树驱动 */
export function useGridFormSchema(): VbenFormSchema[] {
  return [
    {
      fieldName: 'itemCode',
      label: '编码',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入编码',
      },
    },
    {
      fieldName: 'category',
      label: '分类',
      component: 'Select',
      componentProps: {
        options: getDictOptions(ERP_OWNER_DICT.BOQ_CATEGORY),
        allowClear: true,
        placeholder: '请选择分类',
      },
    },
    {
      fieldName: 'itemName',
      label: '设备名',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入设备名',
      },
    },
    {
      fieldName: 'material',
      label: '材质',
      component: 'Input',
      componentProps: {
        allowClear: true,
        placeholder: '请输入材质',
      },
    },
  ];
}
