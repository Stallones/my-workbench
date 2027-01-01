package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 工人 Response VO")
@Data
@ExcelIgnoreUnannotated
public class WorkerRespVO {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("工人编号")
    private Long id;

    @Schema(description = "工人工号", requiredMode = Schema.RequiredMode.REQUIRED, example = "W0001")
    @ExcelProperty("工人工号")
    private String no;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    @ExcelProperty("姓名")
    private String name;

    @Schema(description = "身份证号（默认脱敏）", example = "110***********1234")
    @ExcelProperty("身份证号")
    private String idCard;

    @Schema(description = "手机号", example = "13800138000")
    @ExcelProperty("手机号")
    private String mobile;

    @Schema(description = "工种编号", example = "1024")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "木工")
    @ExcelProperty("工种")
    private String workTypeName;

    @Schema(description = "默认日工价，单位：元/天；为空表示回退工种默认", example = "400.000000")
    @ExcelProperty("默认日工价")
    private BigDecimal defaultDailyWage;

    @Schema(description = "有效日工价，单位：元/天：工人默认优先，否则工种默认", example = "400.000000")
    @ExcelProperty("有效日工价")
    private BigDecimal effectiveDailyWage;

    @Schema(description = "工种默认日工价，单位：元/天", example = "350.000000")
    @ExcelProperty("工种默认日工价")
    private BigDecimal workTypeDefaultDailyWage;

    @Schema(description = "计薪方式：DAILY 按日记工，MONTHLY 固定月薪", example = "DAILY")
    @ExcelProperty("计薪方式")
    private String payMode;

    @Schema(description = "默认月薪，单位：元/月", example = "12000.000000")
    @ExcelProperty("默认月薪")
    private BigDecimal defaultMonthlySalary;

    @Schema(description = "开户行", example = "中国工商银行")
    @ExcelProperty("开户行")
    private String bankName;

    @Schema(description = "开户支行全称", example = "中国建设银行股份有限公司沙洋支行")
    @ExcelProperty("开户支行")
    private String bankBranchName;

    @Schema(description = "开户省份", example = "湖北省")
    @ExcelProperty("开户省份")
    private String bankProvince;

    @Schema(description = "开户城市/地区", example = "荆门市")
    @ExcelProperty("开户城市")
    private String bankCity;

    @Schema(description = "联行号（CNAPS）", example = "105538300304")
    @ExcelProperty("联行号")
    private String bankUnionNo;

    @Schema(description = "银行卡号（默认脱敏）", example = "************0000")
    @ExcelProperty("银行卡号")
    private String bankAccount;

    @Schema(description = "开户名", example = "张三")
    @ExcelProperty("开户名")
    private String bankAccountName;

    @Schema(description = "个税类型：NONE/SALARY/LABOR", example = "NONE")
    @ExcelProperty("个税类型")
    private String taxType;

    @Schema(description = "入场日期", example = "2026-11-18")
    @ExcelProperty("入场日期")
    private LocalDate entryDate;

    @Schema(description = "退场日期", example = "2027-11-18")
    @ExcelProperty("退场日期")
    private LocalDate leaveDate;

    @Schema(description = "状态：0 在职，10 退场，20 停用", example = "0")
    @ExcelProperty("状态")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
