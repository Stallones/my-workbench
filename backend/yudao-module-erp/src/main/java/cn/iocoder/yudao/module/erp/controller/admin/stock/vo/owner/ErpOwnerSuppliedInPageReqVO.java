package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 甲供入库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpOwnerSuppliedInPageReqVO extends PageParam {

    @Schema(description = "入库单号", example = "JG2026")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "甲方编号", example = "2048")
    private Long customerId;

    @Schema(description = "入库时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] inTime;

    @Schema(description = "状态", example = "20")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建者")
    private String creator;

}
