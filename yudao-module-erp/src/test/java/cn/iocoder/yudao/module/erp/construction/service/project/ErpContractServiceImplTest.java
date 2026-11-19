package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpContractServiceImpl} 的单元测试：合同编号由后端生成且更新时不改号
 */
@ExtendWith(MockitoExtension.class)
class ErpContractServiceImplTest {

    private static final Long CONTRACT_ID = 2L;
    private static final Long PROJECT_ID = 1L;

    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpContractServiceImpl contractService;

    @Test
    void createContract_generatesNoAndIgnoresRequestNo() {
        when(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX))
                .thenReturn("HT20261118000001");
        ContractSaveReqVO createReqVO = buildReqVO("HANDMADE001");
        createReqVO.setPaymentDays(45);

        contractService.createContract(createReqVO);

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).insert(captor.capture());
        assertThat(captor.getValue().getNo()).isEqualTo("HT20261118000001");
        assertThat(captor.getValue().getPaymentDays()).isEqualTo(45);
    }

    @Test
    void createContract_defaultsPaymentDaysTo30() {
        when(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX))
                .thenReturn("HT20261118000002");

        contractService.createContract(buildReqVO("HANDMADE003"));

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).insert(captor.capture());
        assertThat(captor.getValue().getPaymentDays()).isEqualTo(30);
    }

    @Test
    void updateContract_ignoresRequestNo() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .no("HT20261118000001")
                .projectId(PROJECT_ID)
                .name("某某工程业主合同")
                .contractType(ContractTypeEnum.OWNER.getType())
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
                .status(ContractStatusEnum.DRAFT.getStatus())
                .build());
        ContractSaveReqVO updateReqVO = buildReqVO("HANDMADE002");
        updateReqVO.setId(CONTRACT_ID);
        updateReqVO.setPaymentDays(60);

        contractService.updateContract(updateReqVO);

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getPaymentDays()).isEqualTo(60);
    }

    private static ContractSaveReqVO buildReqVO(String no) {
        ContractSaveReqVO reqVO = new ContractSaveReqVO();
        reqVO.setNo(no);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setName("某某工程业主合同");
        reqVO.setContractType(ContractTypeEnum.OWNER.getType());
        reqVO.setPartyType(ContractPartyTypeEnum.CUSTOMER.getPartyType());
        reqVO.setStatus(ContractStatusEnum.DRAFT.getStatus());
        return reqVO;
    }

}
