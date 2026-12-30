package cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - ERP 结算账户分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpAccountPageReqVO extends PageParam {

    @Schema(description = "账户编码", example = "A88")
    private String no;

    @Schema(description = "账户名称", example = "张三")
    private String name;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "账户类型：PUBLIC / PRIVATE", example = "PUBLIC")
    private String accountType;

    @Schema(description = "开户银行", example = "中国建设银行")
    private String bankName;

    @Schema(description = "银行账号/卡号", example = "420501")
    private String bankAccountNo;

}