package cn.iocoder.yudao.module.erp.construction.service.sensitive;

import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo.SensitiveRevealReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

/**
 * ERP 敏感字段按需揭盲 Service 实现类
 *
 * 严格白名单校验 bizType + field 与对应模块权限；
 * 审计日志仅记录 userId / bizType / bizId / field，严禁记录明文值。
 */
@Service
@Validated
@Slf4j
public class ErpSensitiveRevealServiceImpl implements ErpSensitiveRevealService {

    private static final String PERM_WORKER_SENSITIVE = "erp:worker:sensitive";
    private static final String PERM_ACCOUNT_QUERY = "erp:account:query";
    private static final String PERM_FUND_LEDGER_QUERY = "erp:fund-ledger:query";
    private static final String PERM_SUPPLIER_QUERY = "erp:supplier:query";

    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Resource
    private ErpWorkerMapper workerMapper;
    @Resource
    private ErpPayrollItemMapper payrollItemMapper;
    @Resource
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;

    @Override
    public String reveal(SensitiveRevealReqVO reqVO) {
        String bizType = reqVO.getBizType().trim();
        Long bizId = reqVO.getBizId();
        String field = reqVO.getField().trim();

        String value = switch (bizType) {
            case "WORKER" -> revealWorker(bizId, field);
            case "PAYROLL_ITEM" -> revealPayrollItem(bizId, field);
            case "ACCOUNT" -> revealAccount(bizId, field);
            case "ACCOUNT_TRANSFER" -> revealAccountTransfer(bizId, field);
            case "SUPPLIER" -> revealSupplier(bizId, field);
            default -> throw invalidTarget(bizType, field);
        };

        log.info("[reveal][userId={} bizType={} bizId={} field={}]",
                SecurityFrameworkUtils.getLoginUserId(), bizType, bizId, field);
        return value;
    }

    private String revealWorker(Long bizId, String field) {
        assertValidField("WORKER", field, "mobile", "idCard", "bankAccount");
        assertPermission(securityFrameworkService.hasPermission(PERM_WORKER_SENSITIVE));
        ErpWorkerDO worker = workerMapper.selectById(bizId);
        if (worker == null) {
            return null;
        }
        return switch (field) {
            case "mobile" -> worker.getMobile();
            case "idCard" -> worker.getIdCard();
            case "bankAccount" -> worker.getBankAccount();
            default -> throw invalidTarget("WORKER", field);
        };
    }

    private String revealPayrollItem(Long bizId, String field) {
        assertValidField("PAYROLL_ITEM", field, "bankAccount");
        assertPermission(securityFrameworkService.hasPermission(PERM_WORKER_SENSITIVE));
        ErpPayrollItemDO item = payrollItemMapper.selectById(bizId);
        return item == null ? null : item.getBankAccount();
    }

    private String revealAccount(Long bizId, String field) {
        assertValidField("ACCOUNT", field, "bankAccountNo");
        assertPermission(securityFrameworkService.hasAnyPermissions(PERM_ACCOUNT_QUERY, PERM_FUND_LEDGER_QUERY));
        ErpAccountDO account = erpAdapter.getAccount(bizId);
        return account == null ? null : account.getBankAccountNo();
    }

    private String revealAccountTransfer(Long bizId, String field) {
        assertValidField("ACCOUNT_TRANSFER", field, "fromBankAccountNo", "toBankAccountNo");
        assertPermission(securityFrameworkService.hasAnyPermissions(PERM_FUND_LEDGER_QUERY, PERM_ACCOUNT_QUERY));
        ErpFinAccountTransferDO transfer = accountTransferMapper.selectById(bizId);
        if (transfer == null) {
            return null;
        }
        return switch (field) {
            case "fromBankAccountNo" -> transfer.getFromBankAccountNo();
            case "toBankAccountNo" -> transfer.getToBankAccountNo();
            default -> throw invalidTarget("ACCOUNT_TRANSFER", field);
        };
    }

    private String revealSupplier(Long bizId, String field) {
        assertValidField("SUPPLIER", field, "mobile", "telephone", "bankAccount");
        assertPermission(securityFrameworkService.hasPermission(PERM_SUPPLIER_QUERY));
        ErpSupplierDO supplier = erpAdapter.getSupplier(bizId);
        if (supplier == null) {
            return null;
        }
        return switch (field) {
            case "mobile" -> supplier.getMobile();
            case "telephone" -> supplier.getTelephone();
            case "bankAccount" -> supplier.getBankAccount();
            default -> throw invalidTarget("SUPPLIER", field);
        };
    }

    private static void assertValidField(String bizType, String field, String... allowed) {
        for (String item : allowed) {
            if (item.equals(field)) {
                return;
            }
        }
        throw invalidTarget(bizType, field);
    }

    private static void assertPermission(boolean allowed) {
        if (!allowed) {
            throw new AccessDeniedException("无权查看该敏感字段");
        }
    }

    private static RuntimeException invalidTarget(String bizType, String field) {
        return exception0(GlobalErrorCodeConstants.BAD_REQUEST.getCode(),
                "不支持查看该敏感字段: " + bizType + "." + field);
    }

}
