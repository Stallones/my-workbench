package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankBranchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankRegionRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.SystemBankBranchDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.SystemBankBranchMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpBankBranchServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpBankBranchServiceImplTest {

    @Mock
    private SystemBankBranchMapper bankBranchMapper;

    @InjectMocks
    private ErpBankBranchServiceImpl bankBranchService;

    @Test
    void getBankNameList_ordersMajorBanksFirst() {
        when(bankBranchMapper.selectDistinctBankNames()).thenReturn(List.of(
                "汇丰银行", "汉口银行", "中国建设银行", "中国工商银行", "农商银行", "渣打银行"
        ));

        List<String> result = bankBranchService.getBankNameList();

        assertThat(result).containsExactly(
                "中国工商银行", "中国建设银行", "农商银行", "汉口银行", "汇丰银行", "渣打银行"
        );
    }

    @Test
    void getRegionList_groupsByProvinceAndMovesWuhanFirst() {
        when(bankBranchMapper.selectDistinctRegions("中国建设银行")).thenReturn(List.of(
                SystemBankBranchDO.builder().province("湖北省").city("宜昌市").build(),
                SystemBankBranchDO.builder().province("湖北省").city("荆门市").build(),
                SystemBankBranchDO.builder().province("湖北省").city("武汉市").build(),
                SystemBankBranchDO.builder().province("湖北省").city("荆门市").build()
        ));

        List<ErpBankRegionRespVO> result = bankBranchService.getRegionList("  中国建设银行  ");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getProvince()).isEqualTo("湖北省");
        assertThat(result.get(0).getCities()).containsExactly("武汉市", "宜昌市", "荆门市");
    }

    @Test
    void getBranchList_allFiltersBlank_returnsEmptyWithoutQueryingMapper() {
        List<ErpBankBranchRespVO> result = bankBranchService.getBranchList(" ", null, "", "   ", 20);

        assertThat(result).isEmpty();
        verifyNoInteractions(bankBranchMapper);
    }

    @Test
    void getBranchList_clampsLimitAndDelegatesTrimmedFilters() {
        when(bankBranchMapper.selectBranchList("中国建设银行", "湖北省", "荆门市", "沙洋", 50))
                .thenReturn(List.of(SystemBankBranchDO.builder()
                        .cnapsCode("105538300304")
                        .bankName("中国建设银行")
                        .province("湖北省")
                        .city("荆门市")
                        .branchName("中国建设银行股份有限公司沙洋支行")
                        .build()));

        List<ErpBankBranchRespVO> result = bankBranchService.getBranchList(
                " 中国建设银行 ", " 湖北省 ", " 荆门市 ", " 沙洋 ", 999);

        assertThat(result).singleElement().satisfies(item -> {
            assertThat(item.getCnapsCode()).isEqualTo("105538300304");
            assertThat(item.getBranchName()).isEqualTo("中国建设银行股份有限公司沙洋支行");
        });
        verify(bankBranchMapper).selectBranchList("中国建设银行", "湖北省", "荆门市", "沙洋", 50);

        when(bankBranchMapper.selectBranchList("中国建设银行", null, null, null, 20))
                .thenReturn(List.of());
        bankBranchService.getBranchList("中国建设银行", null, null, null, 0);
        verify(bankBranchMapper).selectBranchList("中国建设银行", null, null, null, 20);
    }

}
