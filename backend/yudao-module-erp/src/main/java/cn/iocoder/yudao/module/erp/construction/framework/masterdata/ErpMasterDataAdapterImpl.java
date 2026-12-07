package cn.iocoder.yudao.module.erp.construction.framework.masterdata;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinanceReceiptDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinanceReceiptMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpAccountMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * {@link ErpMasterDataAdapter} 基于 ERP Service 的实现
 */
@Component
public class ErpMasterDataAdapterImpl implements ErpMasterDataAdapter {

    @Resource
    private ErpCustomerService erpCustomerService;
    @Resource
    private ErpSupplierService erpSupplierService;
    @Resource
    private ErpWarehouseService erpWarehouseService;
    @Resource
    private ErpAccountService erpAccountService;
    @Resource
    private ErpFinanceReceiptMapper erpFinanceReceiptMapper;
    @Resource
    private ErpFinancePaymentMapper erpFinancePaymentMapper;
    @Resource
    private ErpAccountMapper erpAccountMapper;

    @Override
    public ErpCustomerDO getCustomer(Long id) {
        return erpCustomerService.getCustomer(id);
    }

    @Override
    public Map<Long, ErpCustomerDO> getCustomerMap(Collection<Long> ids) {
        return erpCustomerService.getCustomerMap(ids);
    }

    @Override
    public void validateCustomer(Long id) {
        erpCustomerService.validateCustomer(id);
    }

    @Override
    public ErpSupplierDO getSupplier(Long id) {
        return erpSupplierService.getSupplier(id);
    }

    @Override
    public Map<Long, ErpSupplierDO> getSupplierMap(Collection<Long> ids) {
        return erpSupplierService.getSupplierMap(ids);
    }

    @Override
    public void validateSupplier(Long id) {
        erpSupplierService.validateSupplier(id);
    }

    @Override
    public ErpWarehouseDO getWarehouse(Long id) {
        return erpWarehouseService.getWarehouse(id);
    }

    @Override
    public ErpAccountDO getAccount(Long id) {
        return erpAccountService.getAccount(id);
    }

    @Override
    public ErpAccountDO getAccountForUpdate(Long id) {
        return erpAccountMapper.selectByIdForUpdate(id);
    }

    @Override
    public void validateAccount(Long id) {
        erpAccountService.validateAccount(id);
    }

    @Override
    public Map<Long, ErpAccountDO> getAccountMap(Collection<Long> ids) {
        return erpAccountService.getAccountMap(ids);
    }

    @Override
    public List<ErpFinanceReceiptDO> getApprovedReceiptList(Long accountId, LocalDateTime beginTime,
                                                            LocalDateTime endTime) {
        return erpFinanceReceiptMapper.selectList(new LambdaQueryWrapperX<ErpFinanceReceiptDO>()
                .eq(ErpFinanceReceiptDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                .eqIfPresent(ErpFinanceReceiptDO::getAccountId, accountId)
                .geIfPresent(ErpFinanceReceiptDO::getReceiptTime, beginTime)
                .ltIfPresent(ErpFinanceReceiptDO::getReceiptTime, endTime));
    }

    @Override
    public List<ErpFinancePaymentDO> getApprovedPaymentList(Long accountId, LocalDateTime beginTime,
                                                            LocalDateTime endTime) {
        return erpFinancePaymentMapper.selectList(new LambdaQueryWrapperX<ErpFinancePaymentDO>()
                .eq(ErpFinancePaymentDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                .eqIfPresent(ErpFinancePaymentDO::getAccountId, accountId)
                .geIfPresent(ErpFinancePaymentDO::getPaymentTime, beginTime)
                .ltIfPresent(ErpFinancePaymentDO::getPaymentTime, endTime));
    }

}
