package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 新建施工日志默认带出值 Response VO")
@Data
public class ConstructionLogDefaultsRespVO {

    @Schema(description = "默认编号/版号")
    private String logNo;

    @Schema(description = "默认工程名称")
    private String engineeringName;

    @Schema(description = "默认施工单位")
    private String constructionUnit;

    @Schema(description = "当日到货材料设备摘要（无到货时为 /）")
    private String dailyArrivalText;

    @Schema(description = "截至日志日期的甲供到货汇总列表")
    private List<ConstructionLogMaterialRespVO> materials;

}
