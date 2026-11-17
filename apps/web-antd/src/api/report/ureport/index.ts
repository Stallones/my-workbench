import type { PageParam, PageResult } from '@vben/request';

import { requestClient } from '#/api/request';

export namespace ReportUReportFileApi {
  /** UReport2 报表模板 */
  export interface UReportFile {
    id: number;
    name: string; // 模板名称，不包含存储前缀
    createTime: Date;
    updateTime: Date;
  }
}

/** 查询 UReport2 报表模板分页 */
export function getUReportFilePage(params: PageParam) {
  return requestClient.get<PageResult<ReportUReportFileApi.UReportFile>>(
    '/report/ureport2/file/page',
    { params },
  );
}

/** 删除 UReport2 报表模板 */
export function deleteUReportFile(id: number) {
  return requestClient.delete(`/report/ureport2/file/delete?id=${id}`);
}
