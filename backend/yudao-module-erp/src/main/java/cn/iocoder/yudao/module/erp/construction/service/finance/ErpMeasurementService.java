package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionCorrectReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementSaveReqVO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 月度计量 Service 接口
 *
 * 状态机：0 草稿 -> 10 已申报 -> 20 已审定；0/10/20 -> 40 已作废。
 * 审定同事务生成 MEASUREMENT 应收、累计质保金与 BOQ 已计量。
 */
public interface ErpMeasurementService {

    /**
     * 创建月度计量单（草稿）
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createMeasurement(@Valid MeasurementSaveReqVO createReqVO);

    /**
     * 更新月度计量单（仅草稿，整体替换明细）
     *
     * @param updateReqVO 更新信息
     */
    void updateMeasurement(@Valid MeasurementSaveReqVO updateReqVO);

    /**
     * 删除月度计量单（仅草稿，逻辑删除）
     *
     * @param id 编号
     */
    void deleteMeasurement(Long id);

    /**
     * 提交月度计量单：刷新 BOQ 快照、汇总申报金额、快照当月质保金率
     *
     * @param id 编号
     */
    void submitMeasurement(Long id);

    /**
     * 审定月度计量单：计算审定额/扣款/净额，累计 BOQ 与质保金，生成应收
     *
     * @param approveReqVO 审定信息
     */
    void approveMeasurement(@Valid MeasurementApproveReqVO approveReqVO);

    /**
     * 退回月度计量单回草稿：已申报直接回草稿；已审定先校验下游应收未收款并删除自动应收、反冲 BOQ/质保金/消耗流水与付款计划
     *
     * @param id 编号
     */
    void returnMeasurement(Long id);

    /**
     * 退回月度计量单回草稿（附带退回原因）
     *
     * @param id           编号
     * @param returnReason 退回原因
     */
    void returnMeasurement(Long id, String returnReason);

    /**
     * 从计量上游页面退回：仅允许已申报（DECLARED）回草稿；已审定须由财务在应收台账退回
     *
     * @param id 编号
     */
    void returnDeclaredMeasurement(Long id);

    /**
     * 作废月度计量单：0/10 直接作废；20 反冲应收、BOQ、质保金与付款计划
     *
     * @param id 编号
     */
    void voidMeasurement(Long id);

    /**
     * 修改材料消耗行（仅草稿/已申报）：整体替换消耗子行，不动计量数量与金额
     *
     * @param updateReqVO 消耗行列表
     */
    void updateConsumptions(@Valid MeasurementConsumptionSaveReqVO updateReqVO);

    /**
     * 更正已审定计量的材料消耗行（管理员）：按绝对数量差额补扣/退回原批次，
     * 写 104 更正流水与单据事件，不动计量金额/应收；更正后计量单不允许作废。
     *
     * @param correctReqVO 更正信息
     */
    void correctConsumption(@Valid MeasurementConsumptionCorrectReqVO correctReqVO);

    /**
     * 获得月度计量单（含明细）
     *
     * @param id 编号
     * @return 计量单
     */
    MeasurementRespVO getMeasurement(Long id);

    /**
     * 获得月度计量单分页
     *
     * @param pageReqVO 分页查询
     * @return 计量单分页
     */
    PageResult<MeasurementRespVO> getMeasurementPage(MeasurementPageReqVO pageReqVO);

    /**
     * 获得计量单明细列表
     *
     * @param measurementId 计量单编号
     * @return 明细列表
     */
    List<MeasurementItemRespVO> getMeasurementItemList(Long measurementId);

}
