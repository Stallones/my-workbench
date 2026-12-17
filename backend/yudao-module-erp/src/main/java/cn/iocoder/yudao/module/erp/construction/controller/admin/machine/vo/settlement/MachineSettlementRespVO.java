package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 机械月结 Response VO")
@Data
public class MachineSettlementRespVO {

    @Schema(description = "结算单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "结算单号", example = "JXJS20261121000001")
    private String no;

    @Schema(description = "供应商编号", example = "4096")
    private Long supplierId;

    @Schema(description = "供应商名称", example = "某某机械租赁")
    private String supplierName;

    @Schema(description = "单项目快捷字段；跨项目时为空", example = "1024")
    private Long projectId;

    @Schema(description = "单项目名称；跨项目时为空", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "租赁合同编号", example = "8192")
    private Long contractId;

    @Schema(description = "租赁合同编号", example = "HT20261121000001")
    private String contractNo;

    @Schema(description = "结算月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "结算日期", example = "2026-11-30")
    private LocalDate settleDate;

    @Schema(description = "台班汇总金额", example = "12000.000000")
    private BigDecimal shiftAmount;

    @Schema(description = "调整汇总金额", example = "-500.000000")
    private BigDecimal adjustAmount;

    @Schema(description = "应付金额", example = "11500.000000")
    private BigDecimal payableAmount;

    @Schema(description = "累计已付金额", example = "5000.000000")
    private BigDecimal paidAmount;

    @Schema(description = "未付金额", example = "6500.000000")
    private BigDecimal unpaidAmount;

    @Schema(description = "状态", example = "10")
    private Integer status;

    @Schema(description = "状态名称", example = "已确认")
    private String statusName;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "确认人", example = "admin")
    private String confirmedBy;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "结算明细")
    private List<MachineSettlementItemRespVO> items;

    @Schema(description = "按项目汇总金额分布")
    private List<MachineSettlementProjectAmountRespVO> projectAmounts;

    @Schema(description = "关联付款记录")
    private List<MachineSettlementPaymentRespVO> payments;

}
