package cn.iocoder.yudao.module.erp.construction.service.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementProjectAmountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;

/**
 * erp 机械月结 Service 接口
 *
 * 确认是唯一成本过账点：按明细逐条写 MACHINE 成本并形成统一应付；
 * 付款只回写 paidAmount/status，不写项目成本。
 */
public interface ErpMachineSettlementService {

    Long createSettlement(@Valid MachineSettlementSaveReqVO createReqVO);

    void updateSettlement(@Valid MachineSettlementSaveReqVO updateReqVO);

    void deleteSettlement(Long id);

    void confirmSettlement(Long id);

    void voidSettlement(Long id);

    void voidSettlement(Long id, String returnReason);

    ErpMachineSettlementDO validateSettlementExists(Long id);

    ErpMachineSettlementDO getSettlementForUpdate(Long id);

    List<ErpMachineSettlementItemDO> getSettlementItemList(Long settlementId);

    MachineSettlementRespVO getSettlement(Long id);

    PageResult<MachineSettlementRespVO> getSettlementPage(MachineSettlementPageReqVO pageReqVO);

    List<MachineSettlementItemRespVO> getSettlementItems(Long settlementId);

    List<MachineSettlementProjectAmountRespVO> getSettlementProjectAmounts(Long settlementId);

    /**
     * 统一付款过账回写：增加已付金额并推进状态，不写成本
     */
    void applyPayment(Long settlementId, BigDecimal amount, Long paymentId);

    /**
     * 付款失败/重试回滚：减少已付金额并回退状态
     */
    void reversePayment(Long settlementId, BigDecimal amount, Long paymentId);

    /**
     * 是否存在有效付款记录（付款单未作废）
     */
    boolean hasActivePayment(Long settlementId);

}
