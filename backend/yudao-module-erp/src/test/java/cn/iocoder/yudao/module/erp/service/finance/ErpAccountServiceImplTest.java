package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.account.ErpAccountSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpAccountMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_HOLDER_NAME_REQUIRED;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_PUBLIC_BANK_ACCOUNT_NO_REQUIRED;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_PUBLIC_BANK_HOLDER_REQUIRED;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_PUBLIC_BANK_NAME_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpAccountServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpAccountServiceImplTest {

    @Mock
    private ErpAccountMapper accountMapper;
    @Mock
    private ErpMasterDataReferenceMapper referenceMapper;

    @InjectMocks
    private ErpAccountServiceImpl accountService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpAccountDO.class);
    }

    @Test
    void createPublicAccount_missingHolder_throws() {
        ErpAccountSaveReqVO reqVO = validPublicReq();
        reqVO.setAccountHolderName("   ");

        assertThatThrownBy(() -> accountService.createAccount(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ACCOUNT_PUBLIC_BANK_HOLDER_REQUIRED.getCode());
        verify(accountMapper, never()).insert(any(ErpAccountDO.class));
    }

    @Test
    void createPublicAccount_missingBankAccountNo_throws() {
        ErpAccountSaveReqVO reqVO = validPublicReq();
        reqVO.setBankAccountNo("   ");

        assertThatThrownBy(() -> accountService.createAccount(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ACCOUNT_PUBLIC_BANK_ACCOUNT_NO_REQUIRED.getCode());
        verify(accountMapper, never()).insert(any(ErpAccountDO.class));
    }

    @Test
    void createPublicAccount_missingBankName_throws() {
        ErpAccountSaveReqVO reqVO = validPublicReq();
        reqVO.setBankName(null);

        assertThatThrownBy(() -> accountService.createAccount(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ACCOUNT_PUBLIC_BANK_NAME_REQUIRED.getCode());
        verify(accountMapper, never()).insert(any(ErpAccountDO.class));
    }

    @Test
    void createPublicAccount_success_normalizesBankNoAndClearsOldDefault() {
        ErpAccountSaveReqVO reqVO = validPublicReq();
        reqVO.setBankAccountNo("4205 0123 4567 0000 0123");
        reqVO.setBankUnionNo(" 1055 3700 0012 ");
        reqVO.setDefaultStatus(true);

        when(accountMapper.selectByDefaultStatus())
                .thenReturn(ErpAccountDO.builder().id(10L).defaultStatus(true).build());
        doAnswer(invocation -> {
            ErpAccountDO account = invocation.getArgument(0);
            account.setId(20L);
            return 1;
        }).when(accountMapper).insert(any(ErpAccountDO.class));

        Long id = accountService.createAccount(reqVO);

        assertThat(id).isEqualTo(20L);
        ArgumentCaptor<ErpAccountDO> oldDefaultCaptor = ArgumentCaptor.forClass(ErpAccountDO.class);
        verify(accountMapper).updateById(oldDefaultCaptor.capture());
        assertThat(oldDefaultCaptor.getValue().getId()).isEqualTo(10L);
        assertThat(oldDefaultCaptor.getValue().getDefaultStatus()).isFalse();

        ArgumentCaptor<ErpAccountDO> insertCaptor = ArgumentCaptor.forClass(ErpAccountDO.class);
        verify(accountMapper).insert(insertCaptor.capture());
        ErpAccountDO saved = insertCaptor.getValue();
        assertThat(saved.getAccountType()).isEqualTo("PUBLIC");
        assertThat(saved.getAccountHolderName()).isEqualTo("某某建筑工程有限公司");
        assertThat(saved.getBankAccountNo()).isEqualTo("42050123456700000123");
        assertThat(saved.getBankUnionNo()).isEqualTo("105537000012");
        assertThat(saved.getBankName()).isEqualTo("中国建设银行");
        assertThat(saved.getBankBranchName()).isEqualTo("中国建设银行股份有限公司沙洋支行");
        assertThat(saved.getDefaultStatus()).isTrue();
    }

    @Test
    void createPrivateAccount_withoutBankFields_success() {
        ErpAccountSaveReqVO reqVO = new ErpAccountSaveReqVO();
        reqVO.setName("老板微信");
        reqVO.setAccountType("PRIVATE");
        reqVO.setHolderName("张三");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setSort(1);

        doAnswer(invocation -> {
            ErpAccountDO account = invocation.getArgument(0);
            account.setId(30L);
            return 1;
        }).when(accountMapper).insert(any(ErpAccountDO.class));

        Long id = accountService.createAccount(reqVO);

        assertThat(id).isEqualTo(30L);
        ArgumentCaptor<ErpAccountDO> captor = ArgumentCaptor.forClass(ErpAccountDO.class);
        verify(accountMapper).insert(captor.capture());
        assertThat(captor.getValue().getAccountType()).isEqualTo("PRIVATE");
        assertThat(captor.getValue().getHolderName()).isEqualTo("张三");
        assertThat(captor.getValue().getBankAccountNo()).isNull();
    }

    @Test
    void createPrivateAccount_missingHolderName_throws() {
        ErpAccountSaveReqVO reqVO = new ErpAccountSaveReqVO();
        reqVO.setName("备用金");
        reqVO.setAccountType("PRIVATE");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setSort(1);

        assertThatThrownBy(() -> accountService.createAccount(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", ACCOUNT_HOLDER_NAME_REQUIRED.getCode());
    }

    @Test
    void updateAccount_clearsOptionalFieldsWithWrapper() {
        ErpAccountSaveReqVO reqVO = new ErpAccountSaveReqVO();
        reqVO.setId(31L);
        reqVO.setName("张三农行卡");
        reqVO.setAccountType("PRIVATE");
        reqVO.setHolderName("张三");
        reqVO.setBankName("   ");
        reqVO.setBankBranchName("  ");
        reqVO.setRemark("");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setSort(2);

        when(accountMapper.selectById(31L)).thenReturn(ErpAccountDO.builder().id(31L).build());

        accountService.updateAccount(reqVO);

        ArgumentCaptor<ErpAccountDO> entityCaptor = ArgumentCaptor.forClass(ErpAccountDO.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<ErpAccountDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(accountMapper).update(entityCaptor.capture(), wrapperCaptor.capture());
        assertThat(entityCaptor.getValue().getBankName()).isNull();
        assertThat(entityCaptor.getValue().getBankBranchName()).isNull();
        assertThat(entityCaptor.getValue().getRemark()).isNull();
        String sqlSet = wrapperCaptor.getValue().getSqlSet();
        assertThat(sqlSet).contains("bank_name", "bank_branch_name", "remark");
    }

    private static ErpAccountSaveReqVO validPublicReq() {
        ErpAccountSaveReqVO reqVO = new ErpAccountSaveReqVO();
        reqVO.setName("建行基本户");
        reqVO.setAccountType("PUBLIC");
        reqVO.setAccountHolderName("某某建筑工程有限公司");
        reqVO.setBankAccountNo("42050123456700000123");
        reqVO.setBankName("中国建设银行");
        reqVO.setBankBranchName("中国建设银行股份有限公司沙洋支行");
        reqVO.setBankProvince("湖北省");
        reqVO.setBankCity("沙洋县");
        reqVO.setBankUnionNo("105537000012");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setSort(0);
        return reqVO;
    }

}
