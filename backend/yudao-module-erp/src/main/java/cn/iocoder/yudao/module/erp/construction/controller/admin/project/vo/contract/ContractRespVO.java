package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 合同 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ContractRespVO {

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("合同编号")
    private Long id;

    @Schema(description = "合同编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "HT20261118001")
    @ExcelProperty("合同编码")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "父合同编号", example = "2048")
    private Long parentContractId;

    @Schema(description = "父合同编码", example = "HT20261118000")
    private String parentContractNo;

    @Schema(description = "合同类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "OWNER")
    @ExcelProperty("合同类型")
    private String contractType;

    @Schema(description = "相对方类型，业主合同为空", example = "SUPPLIER")
    @ExcelProperty("相对方类型")
    private String partyType;

    @Schema(description = "相对方编号", example = "2048")
    private Long partyId;

    @Schema(description = "相对方名称", example = "某某建设集团")
    private String partyName;

    @Schema(description = "发包方（手填）", example = "某某建设有限公司")
    @ExcelProperty("发包方")
    private String employerName;

    @Schema(description = "承包方（手填）", example = "某某施工有限公司")
    @ExcelProperty("承包方")
    private String contractorName;

    @Schema(description = "合同签订地点", example = "上海市浦东新区")
    @ExcelProperty("签订地点")
    private String signLocation;

    @Schema(description = "税点（%），0~100", example = "9.00")
    @ExcelProperty("税点(%)")
    private BigDecimal taxPercent;

    @Schema(description = "合同名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某工程业主合同")
    @ExcelProperty("合同名称")
    private String name;

    @Schema(description = "合同金额，单位：元", example = "1000000.00")
    @ExcelProperty("合同金额")
    private BigDecimal contractAmount;

    @Schema(description = "计价方式", example = "BOQ")
    @ExcelProperty("计价方式")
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
    @ExcelProperty("合同状态")
    private Integer status;

    @Schema(description = "付款条款", example = "按月计量支付")
    private String paymentTerms;

    @Schema(description = "付款账期天数", example = "30")
    private Integer paymentDays;

    @Schema(description = "合同文件地址", example = "https://example.com/contract.pdf")
    private String fileUrl;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
