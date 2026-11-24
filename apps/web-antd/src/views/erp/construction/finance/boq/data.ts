/** 合同清单六分类（与 erp_boq_category 字典 sort 1-6 一致） */
export const BOQ_CATEGORIES = [
  { value: 'LOW_PRESSURE', label: '低压' },
  { value: 'MID_PRESSURE', label: '中压' },
  { value: 'NON_METAL', label: '非金属' },
  { value: 'ELECTRIC_INSTRUMENT', label: '电气仪表' },
  { value: 'OTHER', label: '其他' },
  { value: 'EQUIPMENT', label: '设备' },
] as const;
