package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

/**
 * 往来方解析键：由往来方类型与主键组成，统一跨模块名称解析口径。
 */
public record CounterpartyKey(String counterpartyType, Long counterpartyId) {
}
