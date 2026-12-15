package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 统一应付台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class PayablePageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "应付来源类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/MACHINE_SETTLEMENT/MACHINE_SHIFT", example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "供应商编号（仅采购入库/退货）", example = "2048")
    private Long supplierId;

    @Schema(description = "应付状态：0 未付，10 部分付款，20 已付清", example = "0")
    private Integer status;

    @Schema(description = "工作台阶段：PENDING_PUSH 待发起付款 / IN_TRANSIT 待出纳确认 / PAID 已付清 / ALL 全部", example = "PENDING_PUSH")
    private String stage;

}
