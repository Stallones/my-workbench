package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 合同分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ContractPageReqVO extends PageParam {

    @Schema(description = "合同编码", example = "HT20261118001")
    private String no;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String name;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同类型", example = "OWNER")
    private String contractType;

    @Schema(description = "相对方类型", example = "CUSTOMER")
    private String partyType;

    @Schema(description = "相对方编号", example = "2048")
    private Long partyId;

    @Schema(description = "合同状态", example = "0")
    private Integer status;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
