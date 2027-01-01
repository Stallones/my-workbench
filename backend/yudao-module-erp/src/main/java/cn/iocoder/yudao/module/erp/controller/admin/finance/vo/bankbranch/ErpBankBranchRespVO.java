package cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 银行支行 Response VO")
@Data
public class ErpBankBranchRespVO {

    @Schema(description = "12 位 CNAPS 联行号", example = "105538300304")
    private String cnapsCode;

    @Schema(description = "归一化总行名称", example = "中国建设银行")
    private String bankName;

    @Schema(description = "省份", example = "湖北省")
    private String province;

    @Schema(description = "城市/地区", example = "荆门市")
    private String city;

    @Schema(description = "支行全称", example = "中国建设银行股份有限公司沙洋支行")
    private String branchName;

}
