package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 施工日志拉取甲供入库材料响应 VO")
@Data
public class ConstructionLogMaterialPullRespVO {

    @Schema(description = "当日到货材料设备摘要（无到货时为 /）")
    private String dailyArrivalText;

    @Schema(description = "截至日志日期的甲供到货汇总列表")
    private List<ConstructionLogMaterialRespVO> materials;

}
