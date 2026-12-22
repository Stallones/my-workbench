package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftUnsettleListReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;

/**
 * erp 机械台班 Service 接口
 *
 * 台班确认后写项目成本并进入统一应付池；付款过账时回写已付金额。
 */
public interface ErpMachineShiftService {

    Long createShift(@Valid MachineShiftSaveReqVO createReqVO);

    List<Long> batchCreateShifts(@Valid List<MachineShiftSaveReqVO> items);

    Long createAndConfirmShift(@Valid MachineShiftSaveReqVO createReqVO);

    void updateShift(@Valid MachineShiftSaveReqVO updateReqVO);

    void deleteShift(Long id);

    void confirmShifts(List<Long> ids);

    void unconfirmShift(Long id);

    void unconfirmShift(Long id, String returnReason);

    void voidShift(Long id);

    /**
     * 付款过账：回写台班已付金额
     *
     * @param shiftId   台班编号
     * @param amount    本次付款金额
     * @param paymentId 付款单编号
     */
    void applyPayment(Long shiftId, BigDecimal amount, Long paymentId);

    /**
     * 付款回滚：回退台班已付金额
     *
     * @param shiftId   台班编号
     * @param amount    本次回滚金额
     * @param paymentId 付款单编号
     */
    void reversePayment(Long shiftId, BigDecimal amount, Long paymentId);

    ErpMachineShiftDO validateShiftExists(Long id);

    ErpMachineShiftDO getShiftForUpdate(Long id);

    List<ErpMachineShiftDO> getShiftList(List<Long> ids);

    MachineShiftRespVO getShift(Long id);

    PageResult<MachineShiftRespVO> getShiftPage(MachineShiftPageReqVO pageReqVO);

    List<MachineShiftRespVO> getUnsettleList(MachineShiftUnsettleListReqVO reqVO);

}
