package cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - ERP 敏感字段按需查看 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensitiveRevealRespVO {

    @Schema(description = "明文值（记录不存在或字段为空时返回 null）")
    private String value;

}
