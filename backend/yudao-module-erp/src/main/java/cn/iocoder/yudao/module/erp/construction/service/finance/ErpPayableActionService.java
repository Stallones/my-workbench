package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableReturnReqVO;
import jakarta.validation.Valid;

/**
 * 统一应付台账动作 Service 接口
 */
public interface ErpPayableActionService {

    /**
     * 从应付台账将未付款且无待出纳确认付款单的应付源单退回上一节点，并记录退回原因。
     *
     * @param reqVO 退回请求
     */
    void returnPayable(@Valid PayableReturnReqVO reqVO);

}
