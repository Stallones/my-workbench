package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftUnsettleListReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 机械台班 Service 接口
 *
 * 台班仅是作业证据：创建/确认不写项目成本、应付或资金账。
 */
public interface ErpMachineShiftService {

    Long createShift(@Valid MachineShiftSaveReqVO createReqVO);

    List<Long> batchCreateShifts(@Valid List<MachineShiftSaveReqVO> items);

    Long createAndConfirmShift(@Valid MachineShiftSaveReqVO createReqVO);

    void updateShift(@Valid MachineShiftSaveReqVO updateReqVO);

    void deleteShift(Long id);

    void confirmShifts(List<Long> ids);

    void unconfirmShift(Long id);

    void voidShift(Long id);

    ErpMachineShiftDO validateShiftExists(Long id);

    ErpMachineShiftDO getShiftForUpdate(Long id);

    List<ErpMachineShiftDO> getShiftList(List<Long> ids);

    MachineShiftRespVO getShift(Long id);

    PageResult<MachineShiftRespVO> getShiftPage(MachineShiftPageReqVO pageReqVO);

    List<MachineShiftRespVO> getUnsettleList(MachineShiftUnsettleListReqVO reqVO);

}
