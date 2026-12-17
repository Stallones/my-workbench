package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 返工单 Response VO")
@Data
public class EngReworkRespVO {

    @Schema(description = "返工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "单号", example = "FG20261121000001")
    private String no;

    @Schema(description = "项目编号", example = "2048")
    private Long projectId;

    @Schema(description = "项目名称", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "合同编号", example = "4096")
    private Long contractId;

    @Schema(description = "合同编码", example = "HT20261121000001")
    private String contractNo;

    @Schema(description = "责任归属", example = "OWNER")
    private String liabilityType;

    @Schema(description = "责任归属名称", example = "甲方原因")
    private String liabilityTypeName;

    @Schema(description = "责任供应商编号", example = "8192")
    private Long supplierId;

    @Schema(description = "责任供应商名称", example = "某某材料商")
    private String supplierName;

    @Schema(description = "责任班组编号", example = "16384")
    private Long teamId;

    @Schema(description = "责任班组名称", example = "焊工一班")
    private String teamName;

    @Schema(description = "责任工人编号", example = "32768")
    private Long workerId;

    @Schema(description = "责任工人名称", example = "张三")
    private String workerName;

    @Schema(description = "返工部位/事项标题", example = "管道焊口返工")
    private String title;

    @Schema(description = "返工发生日期", example = "2026-11-20")
    private LocalDate occurDate;

    @Schema(description = "归属月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "返工核算金额", example = "200.000000")
    private BigDecimal totalAmount;

    @Schema(description = "已关联追偿/扣款金额", example = "100.000000")
    private BigDecimal deductAmount;

    @Schema(description = "未追偿金额", example = "100.000000")
    private BigDecimal undeductedAmount;

    @Schema(description = "关联扣款/赔款单据类型", example = "OTHER_ENTRY")
    private String deductSourceType;

    @Schema(description = "关联扣款/赔款单据编号", example = "5120")
    private Long deductSourceId;

    @Schema(description = "责任方展示名称/甲方指令人说明", example = "甲方张工")
    private String responsiblePartyName;

    @Schema(description = "返工原因与处理方案", example = "焊口未熔透，切割重焊")
    private String reason;

    @Schema(description = "追溯备注", example = "已登记现金赔款")
    private String linkedDeductNote;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "状态名称", example = "已确认")
    private String statusName;

    @Schema(description = "导入的月度计量单编号", example = "6144")
    private Long measurementId;

    @Schema(description = "导入的月度计量单号", example = "JL20261121000001")
    private String measurementNo;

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

    @Schema(description = "返工明细")
    private List<EngReworkItemRespVO> items;

    @Schema(description = "附件列表")
    private List<EngReworkAttachmentRespVO> attachments;

}
