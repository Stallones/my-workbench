package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;

public interface ErpAttendanceMealMatrixService {

    AttendanceMealMatrixRespVO getMonthlyMatrix(Long projectId, String month);

}
