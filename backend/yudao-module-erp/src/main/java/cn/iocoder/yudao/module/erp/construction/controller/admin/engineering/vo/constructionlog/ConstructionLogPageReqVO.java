package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 施工日志分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ConstructionLogPageReqVO extends PageParam {

    @Schema(description = "所属项目编号", example = "2")
    private Long projectId;

    @Schema(description = "编号/版号", example = "HFL-WX-2026-001")
    private String logNo;

    @Schema(description = "日志日期区间")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] logDate;

    @Schema(description = "填报来源：MANUAL 人工 / AI 代填", example = "MANUAL")
    private String sourceType;

    @Schema(description = "关键字（工程名称/今日工作/明日计划/协调事项）")
    private String keyword;

}
