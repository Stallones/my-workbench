package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 变更签证单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EngChangeOrderPageReqVO extends PageParam {

    @Schema(description = "单号", example = "BG20261121000001")
    private String no;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "变更类型", example = "OWNER_CHANGE")
    private String changeType;

    @Schema(description = "主题", example = "新增设备基础")
    private String title;

    @Schema(description = "归属月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "是否已导入计量单")
    private Boolean measured;

    @Schema(description = "发生日期区间")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] occurDate;

}
