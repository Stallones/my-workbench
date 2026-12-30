package cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - ERP 结算账户新增/修改 Request VO")
@Data
public class ErpAccountSaveReqVO {

    @Schema(description = "结算账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "28684")
    private Long id;

    @Schema(description = "账户名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    @NotEmpty(message = "账户名称不能为空")
    @Size(max = 64, message = "账户名称长度不能超过 64 个字符")
    private String name;

    @Schema(description = "账户编码", example = "A88")
    @Size(max = 64, message = "账户编码长度不能超过 64 个字符")
    private String no;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @Schema(description = "开启状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "开启状态不能为空")
    @InEnum(value = CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排序不能为空")
    private Integer sort;

    @Schema(description = "是否默认", example = "false")
    private Boolean defaultStatus;

    @Schema(description = "账户类型：PUBLIC 银行公户 / PRIVATE 私户", example = "PUBLIC")
    private String accountType;

    @Schema(description = "持有人姓名（私户必填）", example = "老板微信")
    @Size(max = 64, message = "持有人姓名长度不能超过 64 个字符")
    private String holderName;

    @Schema(description = "开户户名（公户必填，私户选填）", example = "某某建筑工程有限公司")
    @Size(max = 128, message = "开户户名长度不能超过 128 个字符")
    private String accountHolderName;

    @Schema(description = "银行账号/卡号（公户必填，私户选填）", example = "42050123456700000123")
    @Size(max = 64, message = "银行账号长度不能超过 64 个字符")
    private String bankAccountNo;

    @Schema(description = "开户银行（公户必填，私户选填）", example = "中国建设银行")
    @Size(max = 64, message = "开户银行长度不能超过 64 个字符")
    private String bankName;

    @Schema(description = "开户支行全称", example = "中国建设银行股份有限公司沙洋支行")
    @Size(max = 128, message = "开户支行全称长度不能超过 128 个字符")
    private String bankBranchName;

    @Schema(description = "开户省份", example = "湖北省")
    @Size(max = 64, message = "开户省份长度不能超过 64 个字符")
    private String bankProvince;

    @Schema(description = "开户城市/区县", example = "沙洋县")
    @Size(max = 64, message = "开户城市长度不能超过 64 个字符")
    private String bankCity;

    @Schema(description = "联行号（CNAPS）", example = "105537000012")
    @Size(max = 32, message = "联行号长度不能超过 32 个字符")
    private String bankUnionNo;

}