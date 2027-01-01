package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 工人分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class WorkerPageReqVO extends PageParam {

    @Schema(description = "工人工号", example = "W0001")
    private String no;

    @Schema(description = "姓名", example = "张三")
    private String name;

    @Schema(description = "手机号", example = "13800138000")
    private String mobile;

    @Schema(description = "工种编号", example = "1024")
    private Long workTypeId;

    @Schema(description = "默认班组编号", example = "2048")
    private Long defaultTeamId;

    @Schema(description = "状态：0 在职，10 退场，20 停用", example = "0")
    private Integer status;

    @Schema(description = "计薪方式：DAILY 按日记工，MONTHLY 固定月薪", example = "DAILY")
    private String payMode;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
