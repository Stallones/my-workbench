package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 可付明细列表 Request VO")
@Data
public class PayableUnpaidListReqVO {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "应付来源类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/MACHINE_SETTLEMENT/MACHINE_SHIFT", example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "供应商编号（仅采购入库/退货）", example = "2048")
    private Long supplierId;

    @Schema(description = "收款对象类型：SUPPLIER/WORKER/TEAM/EMPLOYEE/OTHER", example = "SUPPLIER")
    private String payeeType;

    @Schema(description = "收款对象编号", example = "2048")
    private Long payeeId;

}
