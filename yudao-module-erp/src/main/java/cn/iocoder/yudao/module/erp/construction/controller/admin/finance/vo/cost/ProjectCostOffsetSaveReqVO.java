package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 管理后台 - 项目成本负向分录（冲减）新增 Request VO
 *
 * 语义与 {@link ProjectCostSaveReqVO} 一致，但 amount 以正数传入，
 * 落库时统一转为 -abs(amount)、direction = -1、reversal_of = null 的原业务负向分录，
 * 例如采购退货按原批次成本冲减 MATERIAL、退货价差冲减 OTHER。
 */
@Schema(description = "管理后台 - 项目成本负向分录（冲减）新增 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCostOffsetSaveReqVO extends ProjectCostSaveReqVO {
}
