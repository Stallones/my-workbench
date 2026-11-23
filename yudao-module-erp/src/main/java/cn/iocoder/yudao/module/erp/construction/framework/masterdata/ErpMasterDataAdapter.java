package cn.iocoder.yudao.module.erp.construction.framework.masterdata;

import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * erp 访问 ERP 主数据/账户的适配器
 *
 * 所有 erp 对 ERP 的调用集中到这里，只调用 DO 级 Service 方法，
 * 禁止调用吃 Controller VO 的方法（例如 getProductVOList、getStockPage、create*）。
 */
public interface ErpMasterDataAdapter {

    /**
     * 获得客户
     *
     * @param id 编号
     * @return 客户
     */
    ErpCustomerDO getCustomer(Long id);

    /**
     * 获得客户 Map
     *
     * @param ids 编号数组
     * @return 客户 Map
     */
    Map<Long, ErpCustomerDO> getCustomerMap(Collection<Long> ids);

    /**
     * 校验客户存在且启用
     *
     * @param id 编号
     */
    void validateCustomer(Long id);

    /**
     * 获得供应商
     *
     * @param id 编号
     * @return 供应商
     */
    ErpSupplierDO getSupplier(Long id);

    /**
     * 获得供应商 Map
     *
     * @param ids 编号数组
     * @return 供应商 Map
     */
    Map<Long, ErpSupplierDO> getSupplierMap(Collection<Long> ids);

    /**
     * 校验供应商存在且启用
     *
     * @param id 编号
     */
    void validateSupplier(Long id);

    /**
     * 获得仓库
     *
     * @param id 编号
     * @return 仓库
     */
    ErpWarehouseDO getWarehouse(Long id);

    /**
     * 获得结算账户
     *
     * @param id 编号
     * @return 结算账户
     */
    ErpAccountDO getAccount(Long id);

    /**
     * 获得结算账户并加行锁（必须在事务内调用）
     *
     * @param id 编号
     * @return 结算账户
     */
    ErpAccountDO getAccountForUpdate(Long id);

    /**
     * 校验结算账户存在且启用
     *
     * @param id 编号
     */
    void validateAccount(Long id);

    /**
     * 获得结算账户 Map
     *
     * @param ids 编号数组
     * @return 结算账户 Map
     */
    Map<Long, ErpAccountDO> getAccountMap(Collection<Long> ids);

    /**
     * 查询指定账户、时间范围内已审核的 ERP 收款单
     *
     * @param accountId 账户编号，为空时不过滤
     * @param beginTime 开始时间（含），为空时不过滤
     * @param endTime   结束时间（不含），为空时不过滤
     * @return 收款单列表
     */
    List<ErpFinanceReceiptDO> getApprovedReceiptList(Long accountId, LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询指定账户、时间范围内已审核的 ERP 付款单
     *
     * @param accountId 账户编号，为空时不过滤
     * @param beginTime 开始时间（含），为空时不过滤
     * @param endTime   结束时间（不含），为空时不过滤
     * @return 付款单列表
     */
    List<ErpFinancePaymentDO> getApprovedPaymentList(Long accountId, LocalDateTime beginTime, LocalDateTime endTime);

    // P3 再补：
    // ErpStockDO getStock(Long productId, Long warehouseId);
    // void createStockRecord(ErpStockRecordCreateBO bo);

}
