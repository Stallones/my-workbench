package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 工人新增/修改 Request VO")
@Data
public class WorkerSaveReqVO {

    @Schema(description = "工人编号", example = "1024")
    private Long id;

    @Schema(description = "工人工号，后端自动生成，传入值会被忽略", example = "GR20261118000001")
    private String no;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    @NotEmpty(message = "姓名不能为空")
    private String name;

    @Schema(description = "身份证号；新增必填，修改时传空表示不修改", example = "110101199001011234")
    private String idCard;

    @Schema(description = "手机号", example = "13800138000")
    private String mobile;

    @Schema(description = "工种编号", example = "1024")
    private Long workTypeId;

    @Schema(description = "默认日工价，单位：元/天；为空时回退工种默认日工价", example = "400.000000")
    @DecimalMin(value = "0", message = "默认日工价不能为负")
    private BigDecimal defaultDailyWage;

    @Schema(description = "开户行", example = "中国工商银行")
    private String bankName;

    @Schema(description = "银行卡号；修改时传空表示不修改", example = "6222020000000000000")
    private String bankAccount;

    @Schema(description = "开户名", example = "张三")
    private String bankAccountName;

    @Schema(description = "个税类型：NONE/SALARY/LABOR", example = "NONE")
    private String taxType;

    @Schema(description = "入场日期", example = "2026-11-18")
    private LocalDate entryDate;

    @Schema(description = "退场日期", example = "2027-11-18")
    private LocalDate leaveDate;

    @Schema(description = "状态：0 在职，10 退场，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
