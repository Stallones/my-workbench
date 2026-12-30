package cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.module.system.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - ERP 结算账户 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ErpAccountRespVO {

    @Schema(description = "结算账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "28684")
    @ExcelProperty("结算账户编号")
    private Long id;

    @Schema(description = "账户名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    @ExcelProperty("账户名称")
    private String name;

    @Schema(description = "账户编码", example = "A88")
    @ExcelProperty("账户编码")
    private String no;

    @Schema(description = "备注", example = "随便")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "开启状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("开启状态")
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("排序")
    private Integer sort;

    @Schema(description = "是否默认", example = "1")
    @ExcelProperty("是否默认")
    private Boolean defaultStatus;

    @Schema(description = "账户类型：PUBLIC 银行公户 / PRIVATE 私户", example = "PUBLIC")
    @ExcelProperty("账户类型")
    private String accountType;

    @Schema(description = "持有人姓名", example = "老板微信")
    @ExcelProperty("持有人姓名")
    private String holderName;

    @Schema(description = "开户户名", example = "某某建筑工程有限公司")
    @ExcelProperty("开户户名")
    private String accountHolderName;

    @Schema(description = "银行账号/卡号", example = "42050123456700000123")
    @ExcelProperty("银行账号")
    private String bankAccountNo;

    @Schema(description = "开户银行", example = "中国建设银行")
    @ExcelProperty("开户银行")
    private String bankName;

    @Schema(description = "开户支行全称", example = "中国建设银行股份有限公司沙洋支行")
    @ExcelProperty("开户支行")
    private String bankBranchName;

    @Schema(description = "开户省份", example = "湖北省")
    @ExcelProperty("开户省份")
    private String bankProvince;

    @Schema(description = "开户城市/区县", example = "沙洋县")
    @ExcelProperty("开户城市")
    private String bankCity;

    @Schema(description = "联行号（CNAPS）", example = "105537000012")
    @ExcelProperty("联行号")
    private String bankUnionNo;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
