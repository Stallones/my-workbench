package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableReturnReqVO;
import jakarta.validation.Valid;

/**
 * 应收台账动作 Service 接口
 */
public interface ErpReceivableActionService {

    /**
     * 从应收台账退回自动来源（计量单）生成的应收，反冲下游效应并将源单退回草稿。
     *
     * @param reqVO 退回请求
     */
    void returnReceivable(@Valid ReceivableReturnReqVO reqVO);

}
