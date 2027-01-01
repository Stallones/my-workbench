package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.enums.AccountTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT;

/**
 * 账户资金闸门：统一校验业务日期不早于账户期初日期，并对公户对外支出校验可用余额（私户允许负余额垫付）。
 */
@Service
public class ErpFundBalanceGuard {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpFundLedgerService fundLedgerService;
    @Resource
    private ErpFinAccountOpeningMapper accountOpeningMapper;

    /**
     * 校验指定账户在业务日期是否可流出：先锁账户并校验业务日期 >= 期初日期（公私户均拦截），再校验公户可用余额。
     */
    public void validateSufficient(Long accountId, BigDecimal amount, LocalDate bizDate) {
        if (accountId == null) {
            return;
        }
        // 锁账户行，串行化同一账户的并发流水与期初日期修改；余额取当前全历史余额，避免倒签业务日期绕过透支校验。
        ErpAccountDO account = erpAdapter.getAccountForUpdate(accountId);
        validateBizDateNotBeforeOpening(accountId, bizDate);
        validatePublicBalance(account, accountId, amount);
    }

    /**
     * 校验指定账户的资金流入业务日期不早于期初日期（先锁账户行，与 saveAccountOpening 串行化）。
     */
    public void validateAccountFlowDate(Long accountId, LocalDate bizDate) {
        if (accountId == null || bizDate == null) {
            return;
        }
        erpAdapter.getAccountForUpdate(accountId);
        validateBizDateNotBeforeOpening(accountId, bizDate);
    }

    /**
     * 校验账户间转账：按账户 ID 升序加锁防死锁，校验转出/转入双方业务日期均不早于各自期初日期，并校验转出公户余额。
     */
    public void validateTransfer(Long fromAccountId, Long toAccountId,
                                 BigDecimal totalOutAmount, LocalDate transferDate) {
        if (fromAccountId == null || toAccountId == null) {
            return;
        }
        Long firstId = fromAccountId <= toAccountId ? fromAccountId : toAccountId;
        Long secondId = fromAccountId <= toAccountId ? toAccountId : fromAccountId;
        ErpAccountDO firstAccount = erpAdapter.getAccountForUpdate(firstId);
        ErpAccountDO secondAccount = Objects.equals(firstId, secondId)
                ? firstAccount : erpAdapter.getAccountForUpdate(secondId);
        ErpAccountDO fromAccount = Objects.equals(fromAccountId, firstId) ? firstAccount : secondAccount;
        validateBizDateNotBeforeOpening(fromAccountId, transferDate);
        validateBizDateNotBeforeOpening(toAccountId, transferDate);
        validatePublicBalance(fromAccount, fromAccountId, totalOutAmount);
    }

    /**
     * 校验业务日期不早于账户期初日期；若账户未设置期初或期初日期为空则放行。
     */
    public void validateBizDateNotBeforeOpening(Long accountId, LocalDate bizDate) {
        if (accountId == null || bizDate == null || accountOpeningMapper == null) {
            return;
        }
        ErpFinAccountOpeningDO opening = accountOpeningMapper.selectByAccountId(accountId);
        if (opening != null && opening.getOpeningDate() != null
                && bizDate.isBefore(opening.getOpeningDate())) {
            ErpAccountDO account = erpAdapter != null ? erpAdapter.getAccount(accountId) : null;
            String accountLabel = account != null && StrUtil.isNotBlank(account.getName())
                    ? account.getName() : "#" + accountId;
            throw exception(FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING,
                    accountLabel, opening.getOpeningDate(), bizDate);
        }
    }

    private void validatePublicBalance(ErpAccountDO account, Long accountId, BigDecimal amount) {
        BigDecimal payAmount = nullToZero(amount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (payAmount.signum() <= 0 || account == null
                || AccountTypeEnum.isPrivate(account.getAccountType())) {
            return;
        }
        FundLedgerSummaryReqVO reqVO = new FundLedgerSummaryReqVO();
        reqVO.setAccountId(accountId);
        FundLedgerSummaryRespVO summary = fundLedgerService.getFundLedgerSummary(reqVO);
        BigDecimal available = nullToZero(summary.getBalance()).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (available.compareTo(payAmount) < 0) {
            throw exception(FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT,
                    account.getName(), payAmount.toPlainString(), available.toPlainString());
        }
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
