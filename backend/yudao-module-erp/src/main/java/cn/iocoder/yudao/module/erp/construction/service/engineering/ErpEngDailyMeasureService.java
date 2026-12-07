package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSelectableStockRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 每日计量 Service 接口
 *
 * 状态机：0 草稿 -> 10 已确认（实时扣减甲供库存 140） -> 40 已作废（红冲回库 141）；
 * 已导入月度计量单（measurement_id 非空）后禁止修改/反确认/作废。
 */
public interface ErpEngDailyMeasureService {

    /**
     * 查询项目 + 现场仓下当前可用甲供库存（PRICING 且 count > 0，不区分合同内外）
     */
    List<EngDailyMeasureSelectableStockRespVO> getSelectableOwnerStockList(Long projectId, Long warehouseId);

    Long createDailyMeasure(@Valid EngDailyMeasureSaveReqVO createReqVO);

    Long createAndConfirmDailyMeasure(@Valid EngDailyMeasureSaveReqVO createReqVO);

    void updateDailyMeasure(@Valid EngDailyMeasureSaveReqVO updateReqVO);

    void deleteDailyMeasure(Long id);

    void confirmDailyMeasure(Long id);

    void unconfirmDailyMeasure(Long id);

    void voidDailyMeasure(Long id);

    EngDailyMeasureRespVO getDailyMeasureDetail(Long id);

    PageResult<EngDailyMeasureRespVO> getDailyMeasurePage(EngDailyMeasurePageReqVO pageReqVO);

    List<EngDailyMeasureRespVO> getUnmeasuredDailyMeasureList(Long contractId, Long projectId);

    // ========== 月度计量跨服务契约 ==========

    ErpEngDailyMeasureDO getDailyMeasure(Long id);

    List<ErpEngDailyMeasureItemDO> getDailyMeasureItems(Long dailyMeasureId);

    ErpEngDailyMeasureDO lockForMeasurement(Long id, Long contractId, Long projectId,
                                             Long currentMeasurementId);

    ErpEngDailyMeasureDO claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId);

    void releaseForMeasurement(Long measurementId);

}
