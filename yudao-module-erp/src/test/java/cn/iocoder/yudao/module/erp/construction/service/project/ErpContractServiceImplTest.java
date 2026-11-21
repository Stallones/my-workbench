package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpMachineSettlementMapper machineSettlementMapper;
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
    void createContract_ownerWithoutParty() {
        when(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX))
                .thenReturn("HT20261118000003");
        ContractSaveReqVO createReqVO = buildReqVO("HANDMADE004");
        // 业主合同：甲方即项目主体，不传相对方
        createReqVO.setPartyType(null);
        createReqVO.setPartyId(null);

        contractService.createContract(createReqVO);

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).insert(captor.capture());
        assertThat(captor.getValue().getPartyType()).isNull();
        assertThat(captor.getValue().getPartyId()).isNull();
    }

    @Test
    void createContract_supplementWithoutParty() {
        when(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX))
                .thenReturn("HT20261118000006");
        ContractSaveReqVO createReqVO = buildReqVO("HANDMADE006");
        // 补充合同：甲方即项目主体，不传相对方
        createReqVO.setContractType(ContractTypeEnum.SUPPLEMENT.getType());
        createReqVO.setPartyType(null);
        createReqVO.setPartyId(null);

        contractService.createContract(createReqVO);

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).insert(captor.capture());
        assertThat(captor.getValue().getPartyType()).isNull();
        assertThat(captor.getValue().getPartyId()).isNull();
    }

    @Test
    void createContract_subcontractWithOtherParty() {
        when(noRedisDAO.generate(ErpNoRedisDAO.CONTRACT_NO_PREFIX))
                .thenReturn("HT20261118000007");
        ContractSaveReqVO createReqVO = buildReqVO("HANDMADE007");
        // 分包合同：相对方类型固定 OTHER，不传 partyId
        createReqVO.setContractType(ContractTypeEnum.SUBCONTRACT.getType());
        createReqVO.setPartyType(ContractPartyTypeEnum.OTHER.getPartyType());
        createReqVO.setPartyId(null);

        contractService.createContract(createReqVO);

        ArgumentCaptor<ErpContractDO> captor =
                ArgumentCaptor.forClass(ErpContractDO.class);
        verify(contractMapper).insert(captor.capture());
        assertThat(captor.getValue().getPartyType())
                .isEqualTo(ContractPartyTypeEnum.OTHER.getPartyType());
        assertThat(captor.getValue().getPartyId()).isNull();
    }

    @Test
    void createContract_supplierWithoutSupplier() {
        ContractSaveReqVO createReqVO = buildReqVO("HANDMADE005");
        createReqVO.setContractType(ContractTypeEnum.SUPPLIER.getType());
        createReqVO.setPartyType(ContractPartyTypeEnum.SUPPLIER.getPartyType());
        createReqVO.setPartyId(null);

        assertThatThrownBy(() -> contractService.createContract(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasMessage("供应商合同必须选择供应商");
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
        when(machineShiftMapper.selectCountByContractId(CONTRACT_ID)).thenReturn(0L);
        when(machineSettlementMapper.selectCountByContractId(CONTRACT_ID)).thenReturn(0L);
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

    @Test
    void deleteContract_referencedByMachineShift_shouldThrow() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .no("HT20261118000002")
                .projectId(PROJECT_ID)
                .name("25T 汽车吊租赁")
                .contractType(ContractTypeEnum.LEASE.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(contractMapper.selectCountByParentContractId(CONTRACT_ID)).thenReturn(0L);
        when(machineShiftMapper.selectCountByContractId(CONTRACT_ID)).thenReturn(1L);

        assertThatThrownBy(() -> contractService.deleteContract(CONTRACT_ID))
                .isInstanceOf(ServiceException.class)
                .hasMessageContaining("已被台班或机械月结引用");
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
