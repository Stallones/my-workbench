package cn.iocoder.yudao.module.erp.construction.service.sensitive;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpSensitiveRevealServiceImplTest {

    @InjectMocks
    private ErpSensitiveRevealServiceImpl service;

    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpPayrollItemMapper payrollItemMapper;
    @Mock
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;

    private static SensitiveRevealReqVO req(String bizType, Long bizId, String field) {
        SensitiveRevealReqVO vo = new SensitiveRevealReqVO();
        vo.setBizType(bizType);
        vo.setBizId(bizId);
        vo.setField(field);
        return vo;
    }

    @Test
    void reveal_allSupportedBizTypes_returnPlaintextWhenAuthorized() {
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(true);
        when(securityFrameworkService.hasAnyPermissions("erp:account:query", "erp:fund-ledger:query")).thenReturn(true);
        when(securityFrameworkService.hasAnyPermissions("erp:fund-ledger:query", "erp:account:query")).thenReturn(true);
        when(securityFrameworkService.hasPermission("erp:supplier:query")).thenReturn(true);

        when(workerMapper.selectById(1L)).thenReturn(ErpWorkerDO.builder()
                .id(1L).mobile("13800138000").idCard("420101199001011234").bankAccount("6222021234567890").build());
        when(payrollItemMapper.selectById(2L)).thenReturn(ErpPayrollItemDO.builder()
                .id(2L).bankAccount("6222020000009999").build());
        when(erpAdapter.getAccount(3L)).thenReturn(ErpAccountDO.builder()
                .id(3L).bankAccountNo("42050123456700000123").build());
        when(accountTransferMapper.selectById(4L)).thenReturn(ErpFinAccountTransferDO.builder()
                .id(4L).fromBankAccountNo("42050123456700000111").toBankAccountNo("6228480012345678901").build());
        when(erpAdapter.getSupplier(5L)).thenReturn(ErpSupplierDO.builder()
                .id(5L).mobile("13900139000").telephone("0724-88889999").bankAccount("6217000011112222").build());

        assertThat(service.reveal(req("WORKER", 1L, "mobile"))).isEqualTo("13800138000");
        assertThat(service.reveal(req("WORKER", 1L, "idCard"))).isEqualTo("420101199001011234");
        assertThat(service.reveal(req("WORKER", 1L, "bankAccount"))).isEqualTo("6222021234567890");
        assertThat(service.reveal(req("PAYROLL_ITEM", 2L, "bankAccount"))).isEqualTo("6222020000009999");
        assertThat(service.reveal(req("ACCOUNT", 3L, "bankAccountNo"))).isEqualTo("42050123456700000123");
        assertThat(service.reveal(req("ACCOUNT_TRANSFER", 4L, "fromBankAccountNo"))).isEqualTo("42050123456700000111");
        assertThat(service.reveal(req("ACCOUNT_TRANSFER", 4L, "toBankAccountNo"))).isEqualTo("6228480012345678901");
        assertThat(service.reveal(req("SUPPLIER", 5L, "mobile"))).isEqualTo("13900139000");
        assertThat(service.reveal(req("SUPPLIER", 5L, "telephone"))).isEqualTo("0724-88889999");
        assertThat(service.reveal(req("SUPPLIER", 5L, "bankAccount"))).isEqualTo("6217000011112222");
    }

    @Test
    void reveal_unauthorized_throwsAccessDenied() {
        when(securityFrameworkService.hasPermission("erp:worker:sensitive")).thenReturn(false);
        assertThatThrownBy(() -> service.reveal(req("WORKER", 1L, "bankAccount")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void reveal_invalidBizTypeOrField_throwsBadRequest() {
        assertThatThrownBy(() -> service.reveal(req("UNKNOWN", 1L, "mobile")))
                .isInstanceOf(ServiceException.class);
        assertThatThrownBy(() -> service.reveal(req("WORKER", 1L, "idCardHash")))
                .isInstanceOf(ServiceException.class);
    }

}
