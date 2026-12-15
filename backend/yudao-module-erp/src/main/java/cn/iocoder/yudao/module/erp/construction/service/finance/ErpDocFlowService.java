package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowTraceRespVO;

/**
 * erp 单据流转轨迹 Service 接口（只读）
 */
public interface ErpDocFlowService {

    /**
     * 查询单据上下游流转轨迹
     *
     * @param docType 单据类型
     * @param docId   单据编号
     * @return 流转轨迹
     */
    DocFlowTraceRespVO getTrace(String docType, Long docId);

}
