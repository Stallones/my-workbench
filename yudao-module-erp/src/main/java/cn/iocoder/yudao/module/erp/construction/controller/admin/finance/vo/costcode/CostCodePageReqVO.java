package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 成本科目分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class CostCodePageReqVO extends PageParam {

    @Schema(description = "父科目编号", example = "0")
    private Long parentId;

    @Schema(description = "科目编码", example = "01")
    private String code;

    @Schema(description = "科目名称", example = "人工费")
    private String name;

    @Schema(description = "成本类型", example = "LABOR")
    private String costType;

    @Schema(description = "状态", example = "0")
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
