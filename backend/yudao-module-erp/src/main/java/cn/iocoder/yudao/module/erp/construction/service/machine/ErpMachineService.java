package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineCostSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp 机械档案 Service 接口
 */
public interface ErpMachineService {

    Long createMachine(@Valid MachineSaveReqVO createReqVO);

    void updateMachine(@Valid MachineSaveReqVO updateReqVO);

    void deleteMachine(Long id);

    void updateMachineStatus(Long id, Integer status);

    ErpMachineDO validateMachineExists(Long id);

    /**
     * 加行锁获得机械，必须在事务中调用
     */
    ErpMachineDO getMachineForUpdate(Long id);

    /**
     * 校验机械为启用状态的外租机械；自有/停用机械禁止录台班
     */
    ErpMachineDO validateLeasedEnabledMachine(Long id);

    List<ErpMachineDO> getMachineList(Collection<Long> ids);

    MachineRespVO getMachine(Long id);

    PageResult<MachineRespVO> getMachinePage(MachinePageReqVO pageReqVO);

    List<MachineSimpleRespVO> getMachineSimpleList(String ownershipType, Integer status);

    /**
     * 按单台机械统计全口径成本：台班月结 + 指定该机械的油修报销；
     * 末行/首行单列未指定机械的公共油修。
     */
    List<MachineCostSummaryRespVO> getMachineCostSummary(MachineCostSummaryReqVO reqVO);

}
