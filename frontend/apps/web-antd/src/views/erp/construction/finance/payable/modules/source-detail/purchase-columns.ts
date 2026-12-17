import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { LinkFile } from './types';

import { formatMoney } from '../../../constants';

export interface PurchaseItemRow {
  id?: number;
  itemCode?: string;
  itemName?: string;
  spec?: string;
  unit?: string;
  count?: number;
  purchasePrice?: number;
  taxPercent?: number;
  taxPrice?: number;
  totalPrice?: number;
  remark?: string;
}

export const purchaseGridColumns: VxeTableGridOptions<PurchaseItemRow>['columns'] =
  [
    { type: 'seq', title: '序号', width: 60 },
    { field: 'itemCode', title: '材料编码', minWidth: 120 },
    { field: 'itemName', title: '材料名称', minWidth: 150 },
    { field: 'spec', title: '规格型号', minWidth: 120 },
    { field: 'unit', title: '单位', width: 80 },
    {
      field: 'count',
      title: '数量',
      minWidth: 100,
      align: 'right',
    },
    {
      field: 'purchasePrice',
      title: '单价',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'taxPercent',
      title: '税率',
      minWidth: 90,
      align: 'right',
      formatter: ({ cellValue }) =>
        cellValue === null || cellValue === undefined ? '-' : `${cellValue}%`,
    },
    {
      field: 'taxPrice',
      title: '税额',
      minWidth: 100,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    {
      field: 'totalPrice',
      title: '含税金额',
      minWidth: 110,
      align: 'right',
      formatter: ({ cellValue }) => formatMoney(cellValue),
    },
    { field: 'remark', title: '备注', minWidth: 140 },
  ];

export function extractPurchaseFiles(source?: {
  fileUrl?: string;
  invoiceFileUrl?: string;
}): LinkFile[] {
  if (!source) {
    return [];
  }
  const files: LinkFile[] = [];
  if (source.invoiceFileUrl) {
    files.push({ label: '发票附件', url: source.invoiceFileUrl });
  }
  if (source.fileUrl) {
    files.push({ label: '单据附件', url: source.fileUrl });
  }
  return files;
}
