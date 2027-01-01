package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 合同新增/修改 Request VO")
@Data
public class ContractSaveReqVO {

    @Schema(description = "合同编号", example = "1024")
    private Long id;

    @Schema(description = "合同编码，后端自动生成，传入值会被忽略", example = "HT20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "父合同编号", example = "2048")
    private Long parentContractId;

    @Schema(description = "合同类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "OWNER")
    @NotEmpty(message = "合同类型不能为空")
    private String contractType;

    @Schema(description = "相对方类型，业主合同可为空", example = "SUPPLIER")
    private String partyType;

    @Schema(description = "相对方编号", example = "2048")
    private Long partyId;

    @Schema(description = "发包方（手填）", example = "某某建设有限公司")
    @Size(max = 128, message = "发包方长度不能超过 128 个字符")
    private String employerName;

    @Schema(description = "承包方（手填）", example = "某某施工有限公司")
    @Size(max = 128, message = "承包方长度不能超过 128 个字符")
    private String contractorName;

    @Schema(description = "合同签订地点", example = "上海市浦东新区")
    @Size(max = 255, message = "合同签订地点长度不能超过 255 个字符")
    private String signLocation;

    @Schema(description = "税点（%），0~100", example = "9.00")
    private BigDecimal taxPercent;

    @Schema(description = "合同名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某工程业主合同")
    @NotEmpty(message = "合同名称不能为空")
    private String name;

    @Schema(description = "合同金额，单位：元", example = "1000000.00")
    private BigDecimal contractAmount;

    @Schema(description = "计价方式", example = "BOQ")
    private String pricingMethod;

    @Schema(description = "质保金比例，例如 0.05 表示 5%", example = "0.05")
    private BigDecimal retentionRate;

    @Schema(description = "预付款比例，例如 0.10 表示 10%", example = "0.10")
    private BigDecimal advanceRate;

    @Schema(description = "是否需要发票", example = "true")
    private Boolean invoiceRequired;

    @Schema(description = "开始日期", example = "2026-11-01")
    private LocalDate startDate;

    @Schema(description = "结束日期", example = "2027-06-30")
    private LocalDate endDate;

    @Schema(description = "签订日期", example = "2026-10-20")
    private LocalDate signDate;

    @Schema(description = "合同状态", example = "0")
    private Integer status;

    @Schema(description = "付款条款", example = "按月计量支付")
    private String paymentTerms;

    @Schema(description = "付款账期天数，默认 30", example = "30")
    private Integer paymentDays;

    @Schema(description = "合同文件地址", example = "https://example.com/contract.pdf")
    private String fileUrl;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
