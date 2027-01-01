package cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 银行地区级联 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ErpBankRegionRespVO {

    @Schema(description = "省份", example = "湖北省")
    private String province;

    @Schema(description = "城市列表", example = "[\"武汉市\", \"荆门市\"]")
    private List<String> cities;

}
