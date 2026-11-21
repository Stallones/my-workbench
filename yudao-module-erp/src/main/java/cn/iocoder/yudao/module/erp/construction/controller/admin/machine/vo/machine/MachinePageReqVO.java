package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 机械档案分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class MachinePageReqVO extends PageParam {

    @Schema(description = "机械编号", example = "JX20261121000001")
    private String no;

    @Schema(description = "机械名称", example = "25T汽车吊")
    private String name;

    @Schema(description = "车牌号/机身号", example = "苏A12345")
    private String plateOrSerial;

    @Schema(description = "权属类型：LEASED/OWNED", example = "LEASED")
    private String ownershipType;

    @Schema(description = "供应商编号", example = "1024")
    private Long supplierId;

    @Schema(description = "租金是否含油", example = "false")
    private Boolean fuelIncluded;

    @Schema(description = "租金是否含修", example = "false")
    private Boolean repairIncluded;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
