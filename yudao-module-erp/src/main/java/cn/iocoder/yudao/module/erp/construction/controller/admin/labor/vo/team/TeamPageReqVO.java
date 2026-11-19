package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 班组分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class TeamPageReqVO extends PageParam {

    @Schema(description = "班组编码", example = "T0001")
    private String no;

    @Schema(description = "班组名称", example = "木工一班")
    private String name;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "工种编号", example = "2048")
    private Long workTypeId;

    @Schema(description = "班组长工人编号", example = "4096")
    private Long leaderWorkerId;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
