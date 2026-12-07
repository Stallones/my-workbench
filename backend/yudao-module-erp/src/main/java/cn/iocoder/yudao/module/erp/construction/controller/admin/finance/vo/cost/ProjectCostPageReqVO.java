package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 项目成本分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectCostPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "成本类型", example = "LABOR")
    private String costType;

    @Schema(description = "成本科目编号", example = "1024")
    private Long costCodeId;

    @Schema(description = "来源类型", example = "PAYROLL")
    private String sourceType;

    @Schema(description = "来源单据编号", example = "2048")
    private Long sourceId;

    @Schema(description = "来源单据明细编号", example = "0")
    private Long sourceItemId;

    @Schema(description = "方向：1 正向，-1 反向", example = "1")
    private Integer direction;

    @Schema(description = "业务日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] businessDate;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
