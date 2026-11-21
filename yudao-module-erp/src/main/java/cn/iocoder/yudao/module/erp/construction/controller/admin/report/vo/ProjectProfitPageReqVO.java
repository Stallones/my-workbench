package cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目毛利报表分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectProfitPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称，模糊匹配", example = "某某工程")
    private String projectName;

    @Schema(description = "项目状态：0 未开工，10 在建，20 已完工，30 已结算，40 已关闭", example = "10")
    private Integer projectStatus;

}
