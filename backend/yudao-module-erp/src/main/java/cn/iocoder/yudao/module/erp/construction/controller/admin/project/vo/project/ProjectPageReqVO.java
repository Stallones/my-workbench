package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 项目分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectPageReqVO extends PageParam {

    @Schema(description = "项目编码", example = "PRJ20261118001")
    private String no;

    @Schema(description = "项目名称", example = "某某工程")
    private String name;

    @Schema(description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用", example = "PROJECT")
    private String projectType;

    @Schema(description = "项目状态", example = "10")
    private Integer status;

    @Schema(description = "项目经理用户编号", example = "1")
    private Long managerUserId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
