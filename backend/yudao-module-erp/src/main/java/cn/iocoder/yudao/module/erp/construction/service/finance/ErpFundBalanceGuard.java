package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.enums.AccountTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT;

/**
 * 账户资金闸门：公户对外支出前校验可用余额，私户允许负余额垫付。
 */
@Service
public class ErpFundBalanceGuard {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private ErpFundLedgerService fundLedgerService;

    /**
     * 校验指定账户在业务日期是否足够支付。
     */
    public void validateSufficient(Long accountId, BigDecimal amount, LocalDate bizDate) {
        BigDecimal payAmount = nullToZero(amount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (payAmount.signum() <= 0) {
            return;
        }
        // 锁账户行，串行化同一公户的并发付款；余额取当前全历史余额，避免倒签业务日期绕过透支校验。
        ErpAccountDO account = erpAdapter.getAccountForUpdate(accountId);
        if (account == null || AccountTypeEnum.isPrivate(account.getAccountType())) {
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
